# Bộ sơ đồ thiết kế ExamFlow — Nhóm 09, Đề tài 02

Bộ hình phục vụ báo cáo và bảo vệ đồ án **quản lý thi trắc nghiệm bằng Java trên mô hình Client–Server, giao thức TCP**. Nội dung được đối chiếu với mã nguồn hiện tại và `database/01_schema.sql`, không dùng nguyên các tên lớp hoặc mô hình năm bảng trong đề cương gợi ý.

Phong cách: nền trắng, chữ Arial, nét kỹ thuật đơn giản; xanh đậm ở tiêu đề và xanh rất nhạt ở đầu khối. Không có gradient, bóng đổ hoặc hình trang trí. Các hình có thể in thang xám.

## Tệp để sử dụng

- `output/pdf/ExamFlow-Bo-so-do.pdf`: 10 trang vector, có mục lục điều hướng. Có thể phóng to mà chữ và nét không vỡ.
- `output/so-do/png/`: 10 ảnh PNG độ phân giải gấp đôi kích thước thiết kế, dùng để chèn vào Word/PowerPoint. Giữ đúng tỉ lệ khi chèn.
- `output/so-do/svg/`: 10 hình vector, có thể chèn trực tiếp vào Word/PowerPoint có hỗ trợ SVG.
- `output/so-do/ExamFlow-Bo-so-do.drawio`: 10 trang sơ đồ chỉnh sửa được bằng diagrams.net/draw.io. Hộp, chữ, đường nối là các phần tử riêng; không phải một ảnh nền.
- `output/so-do/ExamFlow-So-do-Nhom09.zip`: gói toàn bộ PDF, PNG, SVG, draw.io, hướng dẫn và nguồn tạo hình.

PDF giữ tỉ lệ của từng hình, có cả trang ngang và trang dọc, với khổ trang tùy biến để chữ không quá nhỏ. Khi in giấy A3/A4, chọn **Fit to page**; với sơ đồ lớp/ERD nên dùng A3 hoặc xem trên màn hình. Nên chèn ảnh/SVG gốc vào báo cáo, tránh chụp lại màn hình PDF.

## Danh mục và chú thích gợi ý cho báo cáo

| Số | Tên tệp | Nội dung |
|---|---|---|
| 01 | `01-kien-truc-he-thong` | Kiến trúc Java Client → TCP → Java Server → JDBC → SQL Server |
| 02 | `02-use-case` | Hai tác nhân: sinh viên và người vận hành Server; 10 ca sử dụng |
| 03 | `03-quy-trinh-thi` | Lưu đồ từ kết nối đến hoàn tất, có nhánh nhập lại và vòng lặp 10 câu |
| 04 | `04-sequence-ket-noi` | Trình tự kết nối TCP và cấu hình CSDL, gồm nhánh thành công/thất bại |
| 05 | `05-sequence-khoi-tao-luot-thi` | Nhập thông tin SV, lấy chủ đề, chọn 10 câu và tạo lượt thi |
| 06 | `06-sequence-lam-bai-cham-luu` | Đáp án/timeout, lưu từng câu, chấm và lưu kết quả cuối |
| 07 | `07-class-ket-noi-phien-thi` | Lớp giao diện, kết nối TCP và vòng đời Attempt |
| 08 | `08-class-du-lieu-luu-tru` | Repository và các đối tượng dữ liệu nghiệp vụ |
| 09 | `09-erd-csdl` | ERD vật lý: 4 bảng, PK/FK, kiểu SQL và ràng buộc |
| 10 | `10-trien-khai` | Mô hình triển khai minh họa, có thể chạy một máy hoặc qua LAN |

**Hình 01 — Kiến trúc hệ thống.** Java Client chỉ giao tiếp với Java Server qua Socket TCP. Java Server tiếp nhận kết nối, quản lý thời hạn, chấm điểm và truy cập SQL bằng JDBC. Chế độ DEMO dùng RAM, không tự thay thế khi SQL lỗi.

**Hình 02 — Ca sử dụng.** Sinh viên kết nối, cấu hình CSDL, khai báo thông tin, làm bài và xem kết quả. Người vận hành sử dụng giao diện Server để quản lý hoạt động, gửi thông báo, quản lý ngân hàng và xuất bảng điểm. Sơ đồ ca sử dụng mô tả phạm vi chức năng, không biểu diễn thứ tự xử lý.

**Hình 03 — Lưu đồ quy trình thi.** Lỗi TCP hoặc SQL cho phép sửa cấu hình và thử lại. Sau khi tạo lượt hợp lệ, Server lặp qua 10 câu. Mỗi câu được chốt bằng đáp án hợp lệ hoặc timeout; đủ 10 câu mới tổng kết và trả kết quả.

**Hình 04 — Trình tự kết nối.** Client mở Socket và thương lượng giao thức bằng `CMD_HELLO`, sau đó gửi `CMD_SQL_CONFIG`. Java Server là thành phần mở kết nối JDBC. Tài khoản SQL không phải tài khoản đăng nhập sinh viên.

**Hình 05 — Trình tự khởi tạo.** `CMD_STUDENT_INFO` kiểm tra và giữ thông tin trong RAM. Đến `CMD_START_EXAM`, giao dịch `SqlRepository.begin()` mới ghi sinh viên, lượt thi và 10 chi tiết snapshot. COMMIT thành công mới gửi thông tin phiên và câu đầu.

**Hình 06 — Trình tự làm bài, chấm và lưu.** Đáp án và timer cùng khóa `Attempt`, tránh chốt hai lần. Server lưu chi tiết và số đếm trong giao dịch trước ACK. Sau câu 10, Server lưu trạng thái `COMPLETED`; chỉ sau COMMIT mới gửi `CMD_RESULT` cùng đáp án đúng để xem lại.

**Hình 07 — Lớp kết nối và phiên thi.** `ClientHandler` quản lý transport còn `Attempt` quản lý bài thi. Hai đối tượng có vòng đời riêng, cho phép giữ phiên và tiếp tục tính giờ khi TCP tạm mất. Đường TCP giữa hai tiến trình không phải lời gọi phương thức Java trực tiếp.

**Hình 08 — Lớp dữ liệu và lưu trữ.** `SqlRepository` và `DemoRepository` thực hiện cùng giao diện `ExamRepository`. `Question` gửi khi thi chỉ có nội dung và bốn lựa chọn; khóa đáp án nằm phía Server và chỉ xuất hiện trong review sau khi hoàn tất.

**Hình 09 — ERD.** CSDL thực tế gồm `SinhVien`, `CauHoi`, `LuotThi`, `ChiTietLuotThi`. Không có bảng `PhuongAn` riêng: A–D là các cột. Chi tiết lưu bản chụp nội dung, lựa chọn và khóa đáp án để sửa ngân hàng không làm đổi lịch sử lượt thi. Khóa chính ghép là `(MaLuot, ThuTu)`.

**Hình 10 — Triển khai.** Đây là cấu hình LAN minh họa, không phải biên bản xác nhận một hệ thống đã triển khai thực tế. Client kết nối cổng TCP ứng dụng; chỉ máy Java Server truy cập SQL. SQL có thể cùng máy hoặc khác máy với Java Server. Chạy thử một máy có thể dùng `localhost`.

## Các điểm cần diễn đạt đúng khi bảo vệ

1. Bài thi luôn có **10 câu, 30 giây/câu**. Server đặt deadline trước khi xếp câu vào hàng gửi; độ trễ mạng không làm khởi động lại thời hạn. Đồng hồ Client mang tính hiển thị.
2. Giao thức dùng `DataInputStream`/`DataOutputStream`: `writeUTF(type)` → `writeLong(requestId)` → `writeInt(fieldCount)` → các `writeUTF(value)`. Không phải JSON hoặc Java Object Serialization.
3. Hết giờ không có lệnh `CMD_TIMEOUT` riêng. Server ghi `TIMED_OUT`, rồi gửi câu tiếp theo hoặc kết quả cuối.
4. Trong SQL, `TongCau=10`; PK ghép và `CHECK ThuTu BETWEEN 1 AND 10` giới hạn tối đa 10 chi tiết mỗi lượt. Yêu cầu **tạo đủ 10 và đã chốt đủ 10 mới hoàn tất** được chương trình kiểm tra; không diễn đạt thành FK tự bắt buộc luôn có đủ 10 dòng.
5. SQL lỗi không báo hoàn thành giả, không tự đổi sang DEMO. Bảng điểm giao diện Server phản ánh kết quả đang giữ trong lần chạy, không phải truy vấn toàn bộ lịch sử SQL.
6. RESUME dùng token và phiên giữ trong RAM của cùng tiến trình Server. Nối lại không gia hạn câu; không phục hồi sau Server restart hoặc khi Client mất token.
7. Người vận hành dùng giao diện Server cục bộ; hiện không có chức năng đăng nhập/phân quyền quản trị. Chức năng quản trị ngân hàng không được công khai cho thí sinh qua TCP.
8. TCP ứng dụng hiện chưa có TLS. Việc bật mã hóa cho JDBC không đồng nghĩa đoạn Client → Java Server được mã hóa.

## Nguồn đối chiếu

- `common/src/main/java/vn/nhom9/quiz/common/Models.java`, `Message.java`, `Wire.java`
- `client/src/main/java/vn/nhom9/quiz/client/ClientWindow.java`, `ClientConnection.java`
- `server/src/main/java/vn/nhom9/quiz/server/ExamServer.java`, `ExamRepository.java`, `SqlRepository.java`, `DemoRepository.java`, `QuestionBankStore.java`
- `database/01_schema.sql`
- `docs/PROTOCOL.md`

## Tạo lại bộ hình

Nguồn hình nằm trong `docs/so-do/nguon/`; `build_diagrams.py` tạo tất cả định dạng từ cùng một mô hình hình học. Cần Python 3, `Pillow`, `reportlab` và font Arial của Windows. Không đóng gói font vào bộ nguồn.

Tại thư mục gốc dự án, chạy:

```powershell
python docs/so-do/nguon/build_diagrams.py
```

Mỗi trang trong `.drawio` là một sơ đồ độc lập. Có thể chỉnh trực tiếp trong draw.io; lưu ý sửa `.drawio` không tự cập nhật các tệp Python. Nếu thay đổi nội dung thiết kế, nên sửa nguồn Python và tạo lại các định dạng để chúng đồng bộ.
