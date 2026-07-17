# Retained Evidence

Thư mục này giữ các số đo, kết luận và quyết định còn hữu ích cho current runtime. Đây không phải command log hay chronology đầy đủ; raw history vẫn có trong Git.

## Reading order

1. [Streaming ASR latency](2026-05-23-streaming-asr-latency.md): vì sao incremental decode và partial policy được giữ mặc định, còn coalescing tắt mặc định.
2. [Realtime pipeline and final output](2026-05-24-realtime-pipeline-and-final-output.md): contract raw final → punctuated final và bottleneck VPCD.
3. [Model quantization and artifact refresh](2026-05-24-model-quantization-and-artifact-refresh.md): artifact conclusions đã được canonical naming/checksum thay thế.
4. [VPCD realtime acceleration](2026-05-25-vpcd-realtime-acceleration.md): quality/latency decisions cho punctuation strategy.
5. [QNN runtime validation](2026-06-22-qnn-runtime-validation.md): Android HTP proof và release delivery truth.

Nếu evidence mâu thuẫn manifest hiện tại hoặc kết quả test mới, manifest checksum và fresh verification thắng. Evidence không tự động là deployment default.
