# Thuật ngữ chung

Sinh từ terms.csv. Chỉ sửa dữ liệu nguồn đã duyệt.

| Thuật ngữ | Viết tắt | Giải thích |
|---|---|---|
| Machine Learning | ML | Phương pháp học quy luật từ dữ liệu để dự đoán hoặc quyết định |
| Deep Learning | DL | Nhánh học máy dùng nhiều lớp biến đổi liên tiếp |
| Neural Network | NN | Mô hình gồm các lớp phép tính nối tiếp |
| Parameter |  | Giá trị số được học và lưu trong mô hình |
| Inference |  | Giai đoạn dùng tham số cố định để tính đầu ra cho dữ liệu mới |
| Tensor |  | Khối dữ liệu số có dtype và shape xác định |
| Operator |  | Bước biến đổi tensor đầu vào thành tensor đầu ra |
| Computation graph |  | Đồ thị có nút là operator và cạnh mang tensor |
| Central Processing Unit | CPU | Bộ xử lý đa dụng và linh hoạt |
| Graphics Processing Unit | GPU | Bộ xử lý song song cho nhiều phép tính giống nhau |
| Neural Processing Unit | NPU | Bộ gia tốc chuyên cho phép tính mạng nơ-ron |
| Quantization |  | Ánh xạ giá trị sang tập mức rời rạc ít bit hơn |
| Latency |  | Thời gian từ khi gửi yêu cầu đến khi nhận kết quả |
| Throughput |  | Số yêu cầu hoàn thành trên một đơn vị thời gian |
| Startup time |  | Thời gian chuẩn bị trước lần chạy hữu ích đầu tiên |
| Memory footprint |  | Tổng bộ nhớ sống ở một thời điểm |
| Energy consumption |  | Năng lượng dùng để hoàn thành công việc |
| Bit |  | Đơn vị thông tin nhận giá trị 0 hoặc 1 |
| Byte |  | Đơn vị lưu trữ gồm tám bit |
| Binary representation |  | Cách viết số bằng các lũy thừa của 2 |
| Unsigned integer |  | Số nguyên dùng toàn bộ bit cho giá trị không âm |
| Signed integer |  | Số nguyên biểu diễn cả giá trị âm và không âm |
| Two's complement |  | Quy ước số có dấu với trọng số bit cao nhất âm |
| Data type | dtype | Quy tắc diễn giải bit và phép toán hợp lệ |
| INT8 | INT8 | Dtype số nguyên có dấu rộng tám bit |
| UINT8 | UINT8 | Dtype không dấu tám bit |
| INT16 | INT16 | Dtype bù hai mười sáu bit |
| FP16 | FP16 | Tên thường dùng cho dtype dấu phẩy động 16 bit |
| FP32 | FP32 | Tên thường dùng cho dtype dấu phẩy động 32 bit |
| Fixed-point number |  | Biểu diễn dùng hệ số tỷ lệ cố định và bước đều |
| Floating-point number |  | Biểu diễn dùng thang lũy thừa với độ phân giải thay đổi |
| Sign |  | Phần khái niệm xác định dấu của số dấu phẩy động |
| Exponent |  | Phần khái niệm chọn thang độ lớn |
| Significand |  | Phần khái niệm giữ các chữ số có nghĩa |
| Representable range |  | Tập giá trị dtype có thể chứa |
| Resolution |  | Khoảng cách giữa hai mức kề nhau |
| Rounding |  | Chọn một mức hữu hạn cho giá trị giữa các mức |
| Round to nearest, ties to even |  | Quy tắc chọn mã chẵn khi điểm hòa |
| Clipping |  | Giới hạn giá trị vào khoảng đã chọn |
| Saturation |  | Trả về biên dtype khi kết quả vượt miền |
| Overflow |  | Kết quả vượt khả năng biểu diễn |
| Underflow |  | Giá trị khác 0 quá nhỏ để biểu diễn bình thường |
| Scalar |  | Một giá trị đơn |
| Vector |  | Dãy một chiều có thứ tự |
| Matrix |  | Mảng hai chiều theo hàng và cột |
| Rank |  | Số axis của tensor |
| Shape |  | Bộ độ dài theo từng axis |
| Axis |  | Một hướng đánh chỉ số tensor |
| Broadcasting |  | Quy tắc lặp logic chiều thiếu hoặc bằng 1 |
| Weight |  | Parameter nhân với đầu vào |
| Bias |  | Parameter được cộng sau kết hợp trọng số |
| Activation |  | Tensor sinh ra khi xử lý một đầu vào |
| MatMul |  | Operator tạo tổng các tích của hàng và cột |
| General Matrix Multiplication | Gemm | Operator kết hợp nhân ma trận và các thành phần bổ sung |
| Multiply--Accumulate | MAC | Nhân hai phần tử rồi cộng vào tổng |
| Accumulator |  | Nơi giữ tổng trung gian của nhiều MAC |
| Normalization |  | Biến đổi activation về thang hoặc thống kê kiểm soát |
| Softmax |  | Biến vector điểm thành giá trị không âm tổng bằng 1 |
| Affine quantization |  | Ánh xạ tuyến tính có scale và zero-point từ giá trị thực sang mã nguyên |
| Dequantization |  | Dùng encoding để biến mã nguyên thành giá trị thực xấp xỉ |
| Scale |  | Khoảng cách theo đơn vị tensor thực giữa hai mã nguyên kề nhau |
| Zero-point |  | Mã nguyên đại diện cho giá trị thực bằng không |
| Quantized range |  | Khoảng mã nguyên từ q-min đến q-max mà dtype cho phép |
| Quantization error |  | Hiệu giữa giá trị gốc và giá trị tái tạo |
| Quantization encoding |  | Tập scale zero-point dtype và granularity dùng để diễn giải mã nguyên |
| Symmetric quantization |  | Chọn khoảng thực đối xứng quanh 0 và thường dùng zero-point 0 cho kiểu có dấu |
| Asymmetric quantization |  | Cho phép khoảng thực không đối xứng và zero-point khác 0 |
| Quantization granularity |  | Quy tắc xác định nhóm phần tử dùng chung một encoding |
| Per-tensor quantization |  | Toàn bộ tensor dùng chung một encoding |
| Per-channel quantization |  | Mỗi channel theo axis đã chọn có encoding riêng |
| Per-axis quantization |  | Mỗi lát tensor dọc một axis có encoding riêng |
| Histogram |  | Bảng hoặc đồ thị đếm số giá trị trong từng khoảng |
| Outlier |  | Giá trị có độ lớn xa phần lớn dữ liệu |
| Clipping threshold |  | Biên chủ động dùng để giới hạn dữ liệu trước khi lượng tử hóa |
| Dynamic range |  | Khoảng từ giá trị nhỏ nhất đến lớn nhất được xét |
| Mean Squared Error | MSE | Trung bình bình phương sai số từng phần tử |
| Mean Absolute Error | MAE | Trung bình trị tuyệt đối sai số từng phần tử |
| Cosine similarity |  | Tỷ số dot product trên tích độ dài hai vector |
| Signal-to-Quantization-Noise Ratio | SQNR | Tỷ số năng lượng tín hiệu trên năng lượng sai số lượng tử |
| INT32 | INT32 | Dtype bù hai rộng ba mươi hai bit |
| Bias quantization |  | Mã hóa bias theo scale tích của input và weight |
| Requantization |  | Chuyển accumulator từ scale tích sang encoding đầu ra |
| Saturation arithmetic |  | Quy tắc trả về biên gần nhất thay vì quấn vòng khi kết quả vượt range |
| Post-Training Quantization | PTQ | Nhóm phương pháp lượng tử hóa mô hình đã huấn luyện mà không cập nhật weight bằng huấn luyện lại |
| Calibration dataset |  | Tập input đại diện dùng để thu thống kê activation và chọn encoding |
| Validation dataset |  | Tập dữ liệu tách biệt dùng để đo chất lượng nhiệm vụ sau khi chốt cấu hình |
| Observer |  | Thành phần ghi thống kê tensor khi chạy mẫu calibration |
| MinMax calibration |  | Cách chọn range từ giá trị nhỏ nhất và lớn nhất đã quan sát |
| Percentile calibration |  | Cách chọn ngưỡng từ một phân vị của phân bố đã quan sát |
| Entropy calibration |  | Cách thử các ngưỡng rồi chọn phân bố lượng tử gần phân bố tham chiếu theo tiêu chí thông tin |
| Kullback--Leibler divergence | KL | Đại lượng đo mức mất thông tin khi dùng một phân bố xấp xỉ thay phân bố tham chiếu |
| Static quantization |  | Cách chốt encoding activation trước inference từ calibration |
| Dynamic quantization |  | Cách tính encoding activation từ dữ liệu hiện tại trong lúc inference |
| Quantize--DeQuantize | QDQ | Cách biểu diễn graph chèn cặp QuantizeLinear và DequantizeLinear quanh tensor |
| Quantized Operator | QOperator | Cách biểu diễn thay operator float bằng operator có ngữ nghĩa quantized riêng |
| Quantization-Aware Training | QAT | Quá trình fine-tune mô hình khi đường forward mô phỏng quantization noise |
| Fake quantization |  | Phép quantize rồi dequantize trong graph huấn luyện trong khi tensor lưu và phép toán chính vẫn ở float |
| Straight-Through Estimator | STE | Quy ước dùng đạo hàm xấp xỉ để truyền gradient qua phép làm tròn không khả vi |
| Layer sensitivity |  | Mức thay đổi chất lượng khi cấu hình quantization của một layer được thay đổi riêng |
| Mixed precision |  | Cấu hình dùng nhiều bit-width hoặc dtype trong cùng graph |
| Weight 8-bit Activation 8-bit | W8A8 | Cấu hình lượng tử hóa weight và activation đều tám bit |
| Weight 8-bit Activation 16-bit | W8A16 | Cấu hình weight tám bit và activation mười sáu bit |
| Hardware accelerator |  | Khối tính toán chuyên dụng cho một lớp workload |
| Execution Provider | EP | Thành phần ONNX Runtime nhận và thực thi các node hoặc subgraph trên backend |
| Backend |  | Thư viện hoặc implementation nhận graph đã chuyển đổi để chạy trên một loại thiết bị |
| Compiler |  | Thành phần chuyển và tối ưu graph sang biểu diễn mà backend có thể thực thi |
| Operator attribute |  | Giá trị cấu hình gắn với operator nhưng không phải tensor input |
| Graph partition |  | Subgraph liên thông được giao cho một execution provider |
| Fallback |  | Cơ chế chuyển node không được backend ưu tiên nhận sang provider khác thường là CPU |
| Host--device transfer |  | Sao chép hoặc đồng bộ tensor giữa bộ xử lý điều phối và accelerator |
| Fixed shape |  | Shape có mọi chiều được chốt trước khi tạo session hoặc compile |
| Dynamic shape |  | Shape có ít nhất một chiều được quyết định khi chạy |
| Context binary |  | Artifact backend đã biên dịch có thể được nạp lại thay vì chuyển đổi graph từ đầu |
| EPContext | EPContext | Operator thuộc miền Microsoft đóng gói hoặc tham chiếu context do execution provider tạo |
| Qualcomm Neural Network | QNN | Tên SDK và API Qualcomm dùng để xây dựng graph cho các backend Qualcomm |
| QNN Execution Provider | QNN EP | Execution Provider của ONNX Runtime dùng QNN SDK để dựng graph và gọi backend Qualcomm |
| Qualcomm AI Runtime | QAIRT | Bộ SDK Qualcomm hợp nhất các API và công cụ xử lý mô hình |
| Hexagon Tensor Processor | HTP | Backend tensor của Qualcomm Hexagon dùng để offload compute lên NPU |
| Automatic Speech Recognition | ASR | Nhiệm vụ biến tín hiệu tiếng nói thành chuỗi ký hiệu hoặc văn bản |
| Waveform |  | Dãy mẫu biên độ của tín hiệu âm thanh theo thời gian |
| Sample rate |  | Số mẫu âm thanh được ghi trong một giây |
| Frame |  | Đoạn ngắn gồm các mẫu liên tiếp được dùng như một đơn vị phân tích cục bộ |
| Short-Time Fourier Transform | STFT | Phép biến đổi Fourier trên từng frame có cửa sổ để mô tả nội dung tần số theo thời gian |
| Window function |  | Dãy hệ số nhân với một frame trước biến đổi Fourier để kiểm soát biên đoạn tín hiệu |
| Mel filterbank |  | Tập bộ lọc theo thang Mel gộp năng lượng các bin phổ thành các dải tần |
| Log-Mel feature |  | Logarit của năng lượng sau Mel filterbank với ngưỡng sàn dương để tránh logarit của không |
| Encoder |  | Thành phần biến chuỗi frame đặc trưng thành biểu diễn âm học bậc cao |
| Decoder |  | Thành phần dùng lịch sử output để tạo biểu diễn ngữ cảnh nhãn hoặc dự đoán ký hiệu |
| Joiner |  | Thành phần kết hợp biểu diễn encoder và decoder để tạo điểm số nhãn |
| Autoregressive loop |  | Vòng lặp tạo output tiếp theo dựa trên các output đã tạo trước đó |
| Cache or state |  | Tensor lưu thông tin từ các bước thời gian trước để tái sử dụng ở bước tiếp theo |
| Chunk |  | Nhóm frame liên tiếp được đưa qua mô hình trong một lượt streaming |
| Context window |  | Phạm vi frame quá khứ hoặc tương lai mà phép tính được phép sử dụng |
| Word Error Rate | WER | Tổng số thay thế xóa và chèn chia cho số từ trong câu tham chiếu |
| Character Error Rate | CER | Công thức edit error rate áp dụng với đơn vị ký tự sau quy tắc chuẩn hóa đã chốt |
| Real-Time Factor | RTF | Tỷ số thời gian xử lý trên thời lượng âm thanh tại cùng đơn vị |
| Baseline |  | Cấu hình và protocol được khóa để làm mốc so sánh mọi biến thể |
| Parity |  | Mức hai cấu hình đáp ứng cùng một contract đầu ra hoặc metric đã công bố |
| Exact parity |  | Yêu cầu hai output giống hệt theo quy tắc so sánh đã định nghĩa |
| Debugging |  | Quá trình thu hẹp nguyên nhân sai khác bằng các phép đo và đối chứng có kiểm soát |
| Task quality |  | Mức đạt yêu cầu ứng dụng đo bằng metric miền bài toán như WER hoặc CER |
| Latency percentile |  | Giá trị mà một tỷ lệ đã chọn của các mẫu độ trễ không vượt quá theo quy tắc percentile đã công bố |
| 50th percentile | p50 | Phân vị 50 phần trăm thường dùng làm trung vị theo quy ước đã chọn |
| 95th percentile | p95 | Phân vị 95 phần trăm theo estimator đã công bố |
| 99th percentile | p99 | Phân vị 99 phần trăm theo estimator đã công bố |
| Warm-up |  | Các lượt chạy chuẩn bị cache kernel memory hoặc trạng thái runtime trước giai đoạn đo ổn định |
| Startup latency |  | Thời gian tạo session nạp artifact và chuẩn bị backend trước lượt inference đầu tiên |
| Steady-state latency |  | Độ trễ mỗi lượt sau khi các chi phí khởi tạo và warm-up đã được xử lý theo protocol |
| Peak memory |  | Mức bộ nhớ lớn nhất quan sát trong boundary đo đã định nghĩa |
| Provider coverage |  | Tỷ lệ hoặc danh sách operator partition thực sự được giao cho provider mục tiêu |
| Provenance |  | Bản ghi nối nguồn recipe checksum toolchain và kết quả kiểm định của artifact |
| Checksum |  | Giá trị băm dùng để nhận diện nội dung byte của tệp |
| Acceptance gate |  | Tập điều kiện định lượng phải đạt trước khi artifact được phép đi tiếp |
