# Testing

Chọn gate theo truth cần chứng minh. Không dùng test rẻ hơn để thay claim của test đắt hơn.

## Test matrix

| Lớp | Môi trường | Chứng minh chính | Ví dụ |
|---|---|---|---|
| JVM unit | local Gradle | pure logic, config, manifests, provider decisions | config/decoder/runtime tests |
| Emulator instrumentation | `cpuCompat` | Android lifecycle, UI, sample timeline, CPU-safe integration | `CpuCompatLaneSmokeTest` |
| Package verification | local Gradle | runtime libraries/assets có thể đóng gói | `verifyQnnRuntimePackageInputs` |
| Snapdragon strict | physical/QDC device | QNN HTP session và không CPU fallback | strict ASR/VPCD tests |
| App smoke | physical/QDC device | user-visible flow với artifact thật | precompiled lane smoke |
| Model benchmark | QDC Automated Job | latency/memory/quality của một model invocation | Appium benchmark harness |

## Local baseline

```bash
./gradlew :app:testCpuCompatDebugUnitTest
./gradlew :app:testQnnOfficialArm64BenchmarkUnitTest
./gradlew :app:verifyQnnRuntimePackageInputs
./gradlew :app:assembleQnnOfficialArm64Benchmark
```

Chạy unit suite sở hữu vùng code trước, sau đó mới chạy baseline đầy đủ. `git diff --check` và docs integrity là gate bắt buộc cho mọi tracked change liên quan.

## Emulator truth

Emulator phù hợp để xác minh:

- activity/ViewModel lifecycle;
- selector/default config;
- realtime partial xuất hiện trước final;
- raw final và punctuated final theo đúng thứ tự;
- CPU provider assignment và error handling.

Emulator không chứng minh QNN HTP, Hexagon version hay compiled artifact compatibility.

## Physical Snapdragon truth

Một strict proof hợp lệ cần đồng thời:

- `QNN_HTP_STRICT` hoặc tương đương `session.disable_cpu_ep_fallback=1`;
- artifact target đúng chipset/runtime;
- session creation thành công;
- output quality fixture đạt;
- diagnostics/profiling xác nhận component dự kiến chạy QNN HTP.

Provider registration một mình không đủ. Test “không crash” cũng không đủ nếu output rỗng/collapse hoặc fallback được phép.

## Quality boundaries

- Zipformer strict/integration: transcript và token contract trên fixture đã pin; benchmark hiện chỉ timing encoder.
- VPCD strict/integration: restored output/top-1 contract; benchmark hiện chỉ timing một model invocation, không tính toàn autoregressive loop.
- App end-to-end: sample/audio scheduling, decode loop, punctuation và UI lifecycle đều nằm trong scope.

Do đó không so trực tiếp model invocation latency với `finalTotalMs` rồi gọi là app speedup.

## Khi sửa module

| Vùng sửa | Gate tối thiểu | Gate bổ sung khi behavior/provider đổi |
|---|---|---|
| Config/catalog | config, loader, catalog unit tests | emulator selector smoke |
| Audio/VAD/pipeline | focused unit + CPU suite | sample-flow instrumentation |
| Decoder/inference | graph/I/O/decoder tests + CPU suite | golden fixture; strict device nếu compiled path đổi |
| Punctuation | engine/runtime tests + quality fixture | strict VPCD và app smoke |
| Bundle/packaging | manifest/checksum tests + package verification | install/split delivery smoke |
| QNN provider | runtime unit + package verification | physical strict proof bắt buộc |
| Benchmark | schema/statistics/fake-device tests | physical smoke trước Automated Job |

## Evidence discipline

Mỗi claim phải ghi command/test, artifact checksum, device/runtime và kết quả quan sát. Failed hoặc mixed-placement run vẫn được lưu để chẩn đoán nhưng không được dùng công bố NPU speedup. Evidence bền vững được chắt lọc vào [evidence](evidence/README.md); raw logs/generated results không commit.
