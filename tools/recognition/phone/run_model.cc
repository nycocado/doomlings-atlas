// Runs a converted model on a phone from a shell, without installing anything: reads images from a file, writes the
// answers to another, and says how long it took and how much memory. phone_check.py builds it and runs it.
//
// run_model <model> <cpu|gpu> <threads> <images> <answers> [option of the GPU, such as precision=2] ...
//
// images: RGB bytes, one image after the other. answers: 32-bit floats, one answer after the other.

#include <unistd.h>

#include <chrono>
#include <cstdint>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <string>
#include <vector>

#include "litert/c/litert_common.h"
#include "litert/c/litert_compiled_model.h"
#include "litert/c/litert_environment.h"
#include "litert/c/litert_environment_options.h"
#include "litert/c/litert_model.h"
#include "litert/c/litert_opaque_options.h"
#include "litert/c/litert_options.h"
#include "litert/c/litert_tensor_buffer.h"
#include "litert/c/litert_tensor_buffer_requirements.h"

namespace {

using Clock = std::chrono::steady_clock;

double Since(Clock::time_point start) {
  return std::chrono::duration<double, std::milli>(Clock::now() - start).count();
}

void Check(LiteRtStatus status, const char* what) {
  if (status != kLiteRtStatusOk) {
    fprintf(stderr, "%s failed: status %d\n", what, static_cast<int>(status));
    exit(1);
  }
}

void Require(bool ok, const char* what) {
  if (!ok) {
    perror(what);
    exit(1);
  }
}

// The buffer of the model's only input or output, on the memory the accelerator asks for.
LiteRtTensorBuffer Buffer(LiteRtEnvironment env, LiteRtCompiledModel compiled, LiteRtSignature signature, bool input) {
  LiteRtTensor tensor;
  LiteRtTensorBufferRequirements needs;
  if (input) {
    Check(LiteRtGetSignatureInputTensorByIndex(signature, 0, &tensor), "input");
    Check(LiteRtGetCompiledModelInputBufferRequirements(compiled, 0, 0, &needs), "input buffer");
  } else {
    Check(LiteRtGetSignatureOutputTensorByIndex(signature, 0, &tensor), "output");
    Check(LiteRtGetCompiledModelOutputBufferRequirements(compiled, 0, 0, &needs), "output buffer");
  }
  LiteRtRankedTensorType type;
  Check(LiteRtGetRankedTensorType(tensor, &type), "tensor type");
  LiteRtTensorBuffer buffer;
  Check(LiteRtCreateManagedTensorBufferFromRequirements(env, &type, needs, &buffer), "buffer");
  return buffer;
}

size_t Floats(LiteRtTensorBuffer buffer) {
  size_t bytes;
  Check(LiteRtGetTensorBufferPackedSize(buffer, &bytes), "buffer size");
  return bytes / sizeof(float);
}

void PrintMemory() {
  // The highest resident memory of the process, which leaves out what the GPU's driver holds for it.
  FILE* status = fopen("/proc/self/status", "r");
  Require(status != nullptr, "/proc/self/status");
  char line[256];
  while (fgets(line, sizeof line, status)) {
    long kb;
    if (sscanf(line, "VmHWM: %ld kB", &kb) == 1) printf("peak_kb %ld\n", kb);
  }
  fclose(status);
#ifdef __ANDROID__
  // What Android counts for the process now, not its highest. The GPU's memory is in it only if the driver says so.
  FILE* seen = popen(("dumpsys meminfo " + std::to_string(getpid())).c_str(), "r");
  Require(seen != nullptr, "dumpsys");
  while (fgets(line, sizeof line, seen)) printf("meminfo %s", line);
  pclose(seen);
#endif
}

}  // namespace

int main(int argc, char** argv) {
  if (argc < 6) {
    fprintf(stderr, "run_model <model> <cpu|gpu> <threads> <images> <answers>\n");
    return 2;
  }
  // Each line goes out at once, so a crash of the GPU's driver doesn't take the times with it.
  setvbuf(stdout, nullptr, _IOLBF, 0);
  const std::string place = argv[2];
  const std::string folder = std::string(argv[0]).substr(0, std::string(argv[0]).rfind('/'));

  auto start = Clock::now();
  LiteRtEnvOption where;
  where.tag = kLiteRtEnvOptionTagRuntimeLibraryDir;
  where.value.type = kLiteRtAnyTypeString;
  where.value.str_value = folder.c_str();
  LiteRtEnvironment env;
  Check(LiteRtCreateEnvironment(1, &where, &env), "environment");
  LiteRtModel model;
  Check(LiteRtCreateModelFromFile(env, argv[1], &model), "model");
  LiteRtOptions options;
  Check(LiteRtCreateOptions(&options), "options");
  // Without the processor beside it, a model the GPU can't run whole fails instead of being split without notice.
  Check(LiteRtSetOptionsHardwareAccelerators(options, place == "gpu" ? kLiteRtHwAcceleratorGpu : kLiteRtHwAcceleratorCpu),
        "accelerator");
  if (place == "cpu") {
    // The options of the processor travel as text, which LiteRT reads.
    char* text = strdup(("num_threads = " + std::string(argv[3]) + "\n").c_str());
    LiteRtOpaqueOptions threads;
    Check(LiteRtCreateOpaqueOptions("xnnpack", text, free, &threads), "threads");
    Check(LiteRtAddOpaqueOptions(options, threads), "threads");
  } else if (argc > 6) {
    // Also text. The names and values are those of litert/c/options/litert_gpu_options.cc.
    std::string lines;
    for (int i = 6; i < argc; ++i) lines += std::string(argv[i]) + "\n";
    LiteRtOpaqueOptions gpu;
    Check(LiteRtCreateOpaqueOptions("gpu_options", strdup(lines.c_str()), free, &gpu), "GPU options");
    Check(LiteRtAddOpaqueOptions(options, gpu), "GPU options");
  }
  LiteRtCompiledModel compiled;
  Check(LiteRtCreateCompiledModel(env, model, options, &compiled), "compiling the model");
  LiteRtSignature signature;
  Check(LiteRtGetModelSignature(model, 0, &signature), "signature");
  LiteRtTensorBuffer input = Buffer(env, compiled, signature, true);
  LiteRtTensorBuffer output = Buffer(env, compiled, signature, false);
  printf("load_ms %.1f\n", Since(start));

  LiteRtDelegationMetricsConst metrics;
  Check(LiteRtCompiledModelGetDelegationMetrics(compiled, &metrics), "metrics");
  int total;
  Check(LiteRtGetDelegationMetricsTotalNodeCount(metrics, &total), "metrics");
  printf("operations %d\n", total);
  LiteRtParamIndex count;
  Check(LiteRtGetNumDelegationMetricsAccelerators(metrics, &count), "metrics");
  for (LiteRtParamIndex i = 0; i < count; ++i) {
    LiteRtAcceleratorDelegationMetricsConst one;
    const char* name;
    int nodes;
    Check(LiteRtGetDelegationMetricsAccelerator(metrics, i, &one), "metrics");
    Check(LiteRtGetAcceleratorDelegationMetricsName(one, &name), "metrics");
    Check(LiteRtGetAcceleratorDelegationMetricsDelegatedNodeCount(one, &nodes), "metrics");
    printf("ran_on %d %s\n", nodes, name);
  }

  std::vector<uint8_t> image(Floats(input));
  const size_t answer = Floats(output);
  FILE* in = fopen(argv[4], "rb");
  Require(in != nullptr, argv[4]);
  FILE* out = fopen(argv[5], "wb");
  Require(out != nullptr, argv[5]);
  while (fread(image.data(), 1, image.size(), in) == image.size()) {
    start = Clock::now();
    void* memory;
    Check(LiteRtLockTensorBuffer(input, &memory, kLiteRtTensorBufferLockModeWrite), "writing the image");
    for (size_t i = 0; i < image.size(); ++i) static_cast<float*>(memory)[i] = image[i];
    Check(LiteRtUnlockTensorBuffer(input), "writing the image");
    Check(LiteRtRunCompiledModel(compiled, 0, 1, &input, 1, &output), "running the model");
    // Reading waits for the GPU, so it counts in the time.
    Check(LiteRtLockTensorBuffer(output, &memory, kLiteRtTensorBufferLockModeRead), "reading the answer");
    const bool wrote = fwrite(memory, sizeof(float), answer, out) == answer;
    Check(LiteRtUnlockTensorBuffer(output), "reading the answer");
    printf("run_ms %.2f\n", Since(start));
    Require(wrote, argv[5]);
  }
  fclose(in);
  Require(fclose(out) == 0, argv[5]);
  PrintMemory();
  // Ends without the cleanup of the libraries, where a driver may crash after everything was done.
  fflush(stdout);
  _exit(0);
}
