"""The two trained models in the form LiteRT runs whole on a GPU: same weights, same answers.

Both take one image as RGB from 0 to 255, 1 x height x width x 3, so the app only has to cut and resize. What differs
from the trained networks, and why, is in README.md (Models for the Phone). convert_models.py converts them.
"""

import torch
from torch import nn
from torch.nn.utils.fusion import fuse_conv_bn_eval
from torchvision.ops import Conv2dNormActivation

import zero_shot as zs


class TanhGelu(nn.Module):
    """GELU by its tanh formula, written out: the ready-made operation wasn't tried on the GPU of every phone."""

    def forward(self, x):
        return 0.5 * x * (1 + torch.tanh(0.7978845608 * x * (1 + 0.044715 * x * x)))


class ImageModel(nn.Module):
    """The class token of a DINOv2, for an image of the size of zero_shot.to_tensor. Whoever compares it normalizes it,
    in 32 bits. Takes over the parts of the model it is given."""

    def __init__(self, dino):
        super().__init__()
        e = dino.embeddings
        self.patches = e.patch_embeddings.projection
        # The place of each patch depends only on the size of the image. Worked out here once, as the GPU can't.
        tokens = 1 + zs.IN_H // e.patch_size * (zs.IN_W // e.patch_size)
        places = e.interpolate_pos_encoding(torch.empty(1, tokens, e.cls_token.shape[-1]), zs.IN_H, zs.IN_W).detach()
        self.register_buffer("first", e.cls_token.detach() + places[:, :1])
        self.register_buffer("places", places[:, 1:].clone())
        self.layers = dino.encoder.layer
        for layer in self.layers:
            layer.mlp.activation_fn = TanhGelu()
        self.norm = dino.layernorm
        self.register_buffer("mean", torch.tensor(255 * zs.MEAN, dtype=torch.float32))
        self.register_buffer("std", torch.tensor(255 * zs.STD, dtype=torch.float32))

    def forward(self, rgb):
        x = self.patches(((rgb - self.mean) / self.std).permute(0, 3, 1, 2)).flatten(2).transpose(1, 2)
        x = torch.cat([self.first, x + self.places], 1)
        for layer in self.layers:
            x = layer(x)
        return self.norm(x[:, :1])[:, 0]


class CornerModel(nn.Module):
    """A CornerNet that takes height x width x 3 and gives its maps, 1 x 4 x cells x cells. Takes over the network it is
    given, and puts each batch norm into the convolution before it."""

    def __init__(self, net):
        super().__init__()
        self.net = net.eval()
        for part in net.modules():
            if isinstance(part, Conv2dNormActivation) and len(part) > 1 and isinstance(part[1], nn.BatchNorm2d):
                part[0], part[1] = fuse_conv_bn_eval(part[0], part[1]), nn.Identity()

    def forward(self, rgb):
        return self.net(rgb.permute(0, 3, 1, 2))
