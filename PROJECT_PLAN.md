# Kế hoạch đồ án Nhóm 9 — Đề tài 2

Đây là kế hoạch ban đầu theo đề bài và cẩm nang. Mã nguồn đã được triển khai;
hiện trạng, cách chạy và kết quả kiểm chứng nằm trong README.md và docs/VERIFICATION.md.

## 1. Căn cứ và thứ tự ưu tiên

1. Yêu cầu Đề tài 2 do người dùng cung cấp trong cuộc trao đổi: Java, Client–Server, TCP, SQL Server, 10 câu và 30 giây/câu.
2. Cẩm nang tổng hợp của nhóm, đặc biệt các mục 1.1–1.5 và 2.2–2.3 (tài liệu riêng, không kèm repository công khai).
3. Các bản ghi chép năm buổi học do nhóm cung cấp (tài liệu riêng).

Cẩm nang là bản tổng hợp buổi học và có cả phần gợi ý triển khai. Không coi mọi gợi ý trong đó là yêu cầu bắt buộc của đề. Khi có khác biệt, bám đề gốc; các quy định nộp bài cần đối chiếu thông báo chính thức trước khi nộp.

## 2. Kiến thức học trên lớp và cách áp dụng

| Kiến thức trong cẩm nang | Áp dụng trong đồ án |
| --- | --- |
| IP, DNS, Port, TCP, InetAddress | Nhập IP/tên máy và cổng; hiển thị địa chỉ Server; giải thích kết nối và lỗi mạng khi bảo vệ. |
| Socket, ServerSocket | Client chủ động kết nối; Server lắng nghe và accept từng kết nối. |
| DataInputStream, DataOutputStream | Gửi mã lệnh và các trường dữ liệu có kiểu; thống nhất thứ tự ghi/đọc. |
| Thread, Runnable | ClientHandler riêng cho từng Client; nhận dữ liệu trên luồng nền ở Client. |
| Java Swing | Giao diện Client và bảng giám sát Server; cập nhật giao diện trên EDT. |
| JDBC và bài thực hành CSDL | Server đọc câu hỏi, lưu sinh viên, lượt thi và câu trả lời vào SQL Server. |
| Socket Options, xử lý ngoại lệ | Giới hạn thời gian kết nối, báo lỗi dễ hiểu, đóng tài nguyên đúng cách. |
| LAN, máy ảo, Firewall | Kiểm thử trên localhost rồi trên LAN hoặc máy ảo; ghi lại sơ đồ và kết quả thật. |
| JSSE, TLS, Keystore, Truststore | Mốc bảo mật sau khi hoàn thành luồng thi; đối chiếu phần học cuối khóa. |

## 3. Lựa chọn kỹ thuật

- Java Swing cho cả Client và Server. Maven quản lý build và thư viện JDBC. Phiên bản JDK chốt sau khi kiểm tra môi trường thực tế.
- Mô hình ba tầng: Client Swing → Java TCP Server → SQL Server.
- SQL Server được chọn theo đề bài; bài MySQL trong ghi chép dùng làm nền về JDBC và thao tác CSDL.
- Client dùng new Socket() rồi connect(endpoint, 3000), thực hiện trên luồng nền.
- Server dùng ServerSocket và vòng lặp accept(); mỗi Client có ClientHandler implements Runnable riêng.
- Dữ liệu mạng dùng DataInputStream/DataOutputStream. Bản đầu không cần JSON/Gson.
- Giao thức sử dụng writeUTF/readUTF cho mã lệnh và chuỗi, writeInt/readInt cho số nguyên; các kiểu khác chỉ thêm khi có nhu cầu cụ thể.
- Mỗi kết nối có một nơi đọc dữ liệu. Việc ghi từ nhiều luồng phải đi qua một hàm gửi được đồng bộ để tránh xen kẽ nội dung thông điệp.
- Mỗi Client có cấu hình SQL, tài nguyên kết nối và trạng thái thi riêng. Không dùng một biến kết nối toàn cục để các Client ghi đè nhau.
- Không ghi mật khẩu SQL vào log, mã nguồn hoặc tài liệu bàn giao.

Năm cách tạo Socket và bốn cách tạo ServerSocket là nội dung để hiểu, lựa chọn và giải thích; ứng dụng chỉ dùng cách phù hợp cho luồng hoạt động của mình.

## 4. Luồng chức năng bắt buộc

1. Client nhập IP/tên máy, cổng Java Server; nếu thất bại thì báo lỗi và cho nhập lại.
2. Client nhập địa chỉ, cổng, tên database, username và password SQL; gửi tới Java Server.
3. Java Server thử kết nối SQL Server và trả trạng thái. Địa chỉ SQL được hiểu từ máy Java Server.
4. Client nhập họ tên, mã sinh viên và số điện thoại; Server kiểm tra và ghi nhận.
5. Server tạo lượt thi, chọn 10 câu không trùng và lần lượt gửi từng câu.
6. Client hiển thị câu hỏi, các lựa chọn, thứ tự câu và đồng hồ; gửi câu trả lời khi xác nhận.
7. Server chốt từng câu, ghi CSDL và chuyển sang câu tiếp theo. Hết thời hạn mà chưa trả lời thì ghi nhận bỏ trống.
8. Sau câu 10, Server tính điểm, lưu kết quả và gửi kết quả tới Client.

Các quy tắc lựa chọn của thiết kế, chưa phải yêu cầu chi tiết trong đề: bốn phương án A–D, một đáp án đúng, mỗi câu đúng một điểm, không quay lại câu đã chốt, cho phép một sinh viên có nhiều lượt thi.

## 5. Thời gian, tính điểm và đồng thời

- Client dùng javax.swing.Timer để hiển thị đếm ngược. Server quyết định thời hạn và tính hợp lệ của câu trả lời.
- Hạn 30 giây của mỗi câu được Server ghi nhận khi phát câu hỏi; Client nhận thông tin thời hạn để hiển thị. Cách tính cụ thể phải thống nhất trong giao thức và kiểm thử trên LAN.
- Không gửi đáp án đúng trong thông điệp câu hỏi cho Client.
- Mỗi câu trả lời có mã lượt thi và mã câu hỏi để kiểm tra đúng phiên, đúng câu và tránh ghi trùng.
- Xử lý nguyên tử việc chốt câu khi sự kiện hết giờ và sự kiện nộp đáp án xảy ra sát nhau.
- Lưu câu trả lời hoặc trạng thái bỏ trống sau từng câu; cuối bài lưu kết quả tổng.
- Mất kết nối thì giữ dữ liệu đã ghi và đánh dấu lượt thi gián đoạn. Khôi phục để tiếp tục thi là phần mở rộng.
- Timeout kết nối và thời hạn trả lời là hai cơ chế khác nhau. Không đặt timeout đọc ngắn khiến phiên đang chờ sinh viên trả lời bị ngắt sai.

## 6. CSDL và giao thức dự kiến

Bốn bảng: SinhVien, CauHoi, LuotThi, ChiTietLuotThi. Khi bắt đầu bài, ghi nhận danh sách 10 câu và thứ tự của lượt thi; sau mỗi câu cập nhật lựa chọn, trạng thái và thời điểm chốt.

Các lệnh dự kiến: CMD_SQL_CONFIG, CMD_STUDENT_INFO, CMD_START_EXAM, CMD_QUESTION, CMD_SUBMIT_ANSWER, CMD_ANSWER_ACK, CMD_RESULT, CMD_ERROR.

Trước khi viết hai phía, lập đặc tả cho mỗi lệnh: chiều gửi, danh sách trường, kiểu dữ liệu, thứ tự trường, phản hồi và điều kiện lỗi. Hai phía phải ghi/đọc cùng thứ tự. Giới hạn độ dài dữ liệu và kiểm tra đầu vào phải được xác định khi viết đặc tả.

## 7. Các mốc thực hiện và điều kiện kiểm tra

| Mốc | Sản phẩm | Kiểm tra hoàn thành |
| --- | --- | --- |
| 1. Thiết kế | Sơ đồ lớp, CSDL và đặc tả giao thức | Mỗi yêu cầu của đề có nơi xử lý và kịch bản kiểm tra. |
| 2. TCP cơ bản | Server lắng nghe, Client kết nối và gửi nhận lệnh | Kết nối đúng; nhập sai địa chỉ/cổng thì báo lỗi và thử lại được. |
| 3. SQL | Script tạo bảng, dữ liệu mẫu, kết nối JDBC phía Server | Cấu hình đúng hoạt động; sai tài khoản/database được báo rõ. |
| 4. Luồng thi | Đủ 10 câu, thời gian, nộp đáp án, chấm điểm và ghi từng câu | Một lượt thi chạy xuyên suốt, điểm khớp dữ liệu đã lưu. |
| 5. Swing | Đủ màn hình Client; Server có trạng thái, danh sách Client, nhật ký và kết quả | Thao tác mạng không làm đứng giao diện; thông báo và trạng thái rõ ràng. |
| 6. Đồng thời và lỗi | Kiểm thử ít nhất ba Client; hết giờ, gửi trùng, ngắt kết nối | Phiên thi độc lập, không chấm trùng và không làm mất phần đã lưu. |
| 7. Mạng và bảo mật | Demo LAN hoặc máy ảo; mốc TLS dùng JSSE, Keystore/Truststore | Ghi nhận cấu hình và bằng chứng chạy thật; không dùng TrustAll. |
| 8. Hồ sơ nộp | Source, SQL, báo cáo PDF, slide và video demo | Tài liệu khớp phiên bản ứng dụng đã kiểm thử. |

TLS là phần tăng cường dựa trên nội dung đã học; đề người dùng gửi chưa nêu đây là yêu cầu bắt buộc riêng của Đề tài 2. Chưa đưa NAT/VPS vào phạm vi cơ bản.

## 8. Báo cáo, vấn đáp và phối hợp

- Báo cáo bám bốn chương trong cẩm nang: Tổng quan; Cơ sở lý thuyết; Kết quả thực nghiệm; Kết luận và hướng phát triển; kèm tài liệu tham khảo.
- Lưu ảnh và nhật ký kiểm thử sau từng mốc, phục vụ chương thực nghiệm và video demo.
- Chuẩn bị giải thích: vòng lặp accept; vai trò Socket được accept; thứ tự stream; flush; Thread.start; xử lý nhiều Client; timeout; JDBC; nơi giữ đáp án và nơi chấm điểm.
- Phân công dự kiến: Codex phụ trách giao thức, Server, CSDL, nghiệp vụ và tích hợp; Antigravity phụ trách giao diện Client theo đặc tả chung. Đây là kế hoạch phối hợp, chưa xác nhận có phiên Antigravity được kết nối.
- Khi triển khai, bàn giao qua tài liệu giao thức và danh sách nhiệm vụ với phạm vi file, đầu vào, đầu ra và điều kiện kiểm tra rõ ràng.
- Mục tiêu: mỗi phần mã nguồn đều truy ngược được về kiến thức đã học hoặc được ghi rõ là phần thiết kế bổ sung, để người thực hiện hiểu và giải thích khi bảo vệ.
