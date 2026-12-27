"""Runs a converted model with LiteRT on this computer, and checks which weights the files come from."""

import hashlib
import sys
from pathlib import Path

import numpy as np
import torch

import photo_set as ps
import zero_shot as zs

# The text file convert_models.py writes next to the models.
SOURCE = "models.json"
# On what a model runs. LiteRT computes in 32 bits on the processor, whatever the weights are kept in, and in 16 bits on
# the graphics card, with the engine it uses on phones too.
PLACES = ("cpu", "gpu")


class Model:
    """A function from one RGB image as bytes to the model's answer."""

    def __init__(self, path, place, threads=6):
        self.path, self.place = path, place
        from ai_edge_litert import cpu_options, options
        from ai_edge_litert.compiled_model import CompiledModel
        from ai_edge_litert.hardware_accelerator import HardwareAccelerator

        if place == "cpu":
            chosen = options.Options(
                hardware_accelerators=HardwareAccelerator.CPU,
                cpu_options=cpu_options.CpuOptions(num_threads=threads),
            )
        else:
            # Without the processor beside it, a model the GPU can't run whole fails instead of running in 32 bits.
            chosen = options.Options(hardware_accelerators=HardwareAccelerator.GPU)
        self.model = CompiledModel.from_file(str(path), options=chosen)
        ran = [x for x in self.model.get_delegation_metrics()["accelerators"] if x["delegated_node_count"]]
        self.nodes = {x["accelerator_name"]: x["delegated_node_count"] for x in ran}
        self.total = self.model.get_delegation_metrics()["total_node_count"]
        if place == "gpu" and sum(n for name, n in self.nodes.items() if "GPU" in name) != self.total:
            sys.exit(f"{path} doesn't run whole on the GPU: {self.nodes} of {self.total} operations")
        key, names = next(iter(self.model.get_signature_list().items()))
        self.shapes = [
            tuple(int(n) for n in details(key)[names[side][0]]["shape"])
            for side, details in (
                ("inputs", self.model.get_input_tensor_details),
                ("outputs", self.model.get_output_tensor_details),
            )
        ]
        self.inputs, self.outputs = self.model.create_input_buffers(0), self.model.create_output_buffers(0)

    def __call__(self, rgb):
        given, answered = self.shapes
        self.inputs[0].write(np.ascontiguousarray(rgb, np.float32).reshape(given))
        self.model.run_by_index(0, self.inputs, self.outputs)
        answer = self.outputs[0].read(int(np.prod(answered)), np.float32).reshape(answered[1:]).copy()
        if not np.isfinite(answer).all():
            sys.exit(f"{self.path} on the {self.place} gives answers that aren't numbers")
        return answer


def pixels(x):
    """The RGB bytes that zero_shot.to_tensor normalized, images x height x width x 3."""
    x = x.permute(0, 2, 3, 1).cpu().double()
    return ((x * torch.from_numpy(zs.STD) + torch.from_numpy(zs.MEAN)) * 255).round().to(torch.uint8).numpy()


def embedder(run):
    """The image model as zero_shot.py calls one: a function from normalized images to one embedding each."""
    return lambda x: torch.from_numpy(np.stack([run(rgb) for rgb in pixels(x)]))


def sources(folder, weights):
    """What models.json says of each model. Stops the script if a file isn't the one it describes, or doesn't come from
    these weights. weights: the weights file of each model, by the name of the converted one."""
    models = ps.read_json(Path(folder, SOURCE)).get("models", {})
    for name, path in weights.items():
        converted = Path(folder, name)
        for file in (converted, path):
            if not Path(file).exists():
                sys.exit(f"{file} is missing")
        if name not in models or hashlib.sha256(converted.read_bytes()).hexdigest() != models[name]["sha256"]:
            sys.exit(f"{converted} isn't the file {SOURCE} describes: run convert_models.py again")
        if hashlib.sha256(Path(path).read_bytes()).hexdigest() != models[name]["weights"]["sha256"]:
            sys.exit(f"{converted} doesn't come from {path}: run convert_models.py again")
    return models
