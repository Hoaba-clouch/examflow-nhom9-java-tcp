# SQL Server cho ExamFlow

## Nâng cấp1.4

CSDL đã có từ phiên bản cũ: chạy `database/04_upgrade.sql` bằng tài khoản có quyền ALTER/UPDATE. Script thêm `CauHoi.ChuDe` (NVARCHAR80), phân loại hai nhóm câu mẫu nhận diện được và không thay nội dung/đáp án hoặc snapshot bài cũ. Chạy lại không tạo trùng cột/ràng buộc. CSDL mới vẫn chạy `01_schema.sql` rồi `02_seed.sql`; seed có hai chủ đề15câu.

Ngân hàng câu hỏi trên dashboard dùng kết nối quản trị SQL độc lập. Thêm/sửa/ngừng/kích hoạt áp dụng cho lượt bắt đầu sau đó; các lượt đã bắt đầu dùng snapshot trong `ChiTietLuotThi`. Không xóa cứng câu đã có lịch sử. DEMO dùng RAM, không phải kết nối SQL dự phòng.

Nối lại1.4 giữ Attempt và Connection ở bộ nhớ Java Server khi rớt Socket. Nó không đọc lại token/deadline từ SQL sau khi Server khởi động lại. Lượt hoàn tất offline vẫn được lưu bằng cùng transaction như lượt đang kết nối; gửi lại kết quả không ghi thêm một lượt.

## Tạo CSDL

Chạy lần lượt `database/01_schema.sql` và `database/02_seed.sql` bằng SSMS hoặc SQLCMD với tài khoản có quyền tạo CSDL. Database dành riêng cho đồ án là `QuizTcpNhom9`.

```powershell
sqlcmd -S localhost -E -C -b -f 65001 -i database/01_schema.sql
sqlcmd -S localhost -E -C -b -f 65001 -i database/02_seed.sql
```

Hai script không xóa bảng, không xóa database và không ghi đè câu hỏi hiện có. Seed thêm câu hỏi khi chưa có nội dung tương ứng; chạy lại không tạo thêm cùng câu hỏi. `03_verify.sql` chỉ đọc câu hỏi, lượt thi và chi tiết để kiểm tra kết quả. Thời gian `BatDau`, `KetThuc`, `TraLoiLuc` lưu dưới dạng epoch millisecond, lấy từ Java Server.

## Các bảng

| Bảng | Vai trò |
| --- | --- |
| `SinhVien` | Mã sinh viên, họ tên, số điện thoại; cập nhật khi bắt đầu một lượt thi. |
| `CauHoi` | Ngân hàng 30 câu mẫu, bốn lựa chọn, đáp án đúng A–D và cờ hoạt động. |
| `LuotThi` | Thời gian, trạng thái, số đúng/sai/bỏ trống và điểm tổng. |
| `ChiTietLuotThi` | Đúng 10 câu có thứ tự của mỗi lượt; ảnh chụp nội dung/lựa chọn/đáp án tại lúc bắt đầu; lựa chọn và thời điểm chốt câu. |

Ảnh chụp câu hỏi bảo đảm việc sửa ngân hàng câu hỏi không làm thay đổi cách chấm một lượt đã bắt đầu. Khóa duy nhất `(MaLuot, MaCau)` ngăn câu hỏi trùng trong cùng lượt thi. Khóa chính `(MaLuot, ThuTu)` xác định vị trí câu 1–10.

## Xác thực SQL và Windows

Client gửi cấu hình SQL đến Java Server. Tài khoản SQL và mật khẩu được dùng bởi JDBC trên Java Server; Client không truy cập JDBC trực tiếp.

- Chế độ `SQL`: dùng username/password SQL theo yêu cầu đề. Máy SQL Server phải cho phép SQL Server Authentication và tài khoản phải được cấp quyền trong database.
- Chế độ bổ sung `WINDOWS`: JDBC dùng tài khoản Windows đang chạy **Java Server**, không phải tài khoản Windows của máy Client. Cần đúng phiên bản `mssql-jdbc_auth-...-x64.dll` đi kèm driver và nạp qua `java.library.path`.
- Giao thức chấp nhận sáu trường cấu hình ban đầu hoặc trường thứ bảy `SQL`/`WINDOWS`. Bỏ trường thứ bảy tương đương `SQL`.
- Không cần thay đổi chế độ xác thực toàn cục của SQL Server chỉ để thử dự án khi Windows Authentication đã hoạt động.

JDBC sử dụng `Properties` để truyền tên máy/database/tài khoản, không ghép các trường người dùng thành câu truy vấn SQL. Các thao tác dữ liệu dùng `PreparedStatement`. Thời gian chờ đăng nhập là 5 giây; mỗi truy vấn tối đa 5 giây và thời gian chờ Socket JDBC là 10 giây.

Tài khoản chạy thường ngày chỉ cần quyền đọc `CauHoi`; đọc/thêm/sửa `SinhVien`, `LuotThi`, `ChiTietLuotThi`. Việc tạo database và seed do tài khoản quản trị thực hiện riêng. Không đưa tài khoản thật hoặc mật khẩu thật vào source hay tài liệu bàn giao.

## Chứng chỉ và phạm vi mã hóa

JDBC đặt `encrypt=true`. Tùy chọn `trustServerCertificate=true` chỉ thích hợp cho phòng lab với chứng chỉ tự ký; môi trường triển khai cần chứng chỉ hợp lệ và đặt tùy chọn này thành `false`.

Mã hóa JDBC bảo vệ **Java Server → SQL Server**. Kênh **Client → Java Server** ở phiên bản TCP cơ bản chưa có TLS; thông tin SQL đi qua kênh này. Dùng trong localhost/LAN thực hành được kiểm soát, không mở trực tiếp cổng ra Internet. Phần JSSE/TLS trong cẩm nang là mốc tăng cường riêng; chưa thể coi chỉ bật JDBC encrypt là đã mã hóa toàn hệ thống.

## Lưu dữ liệu và lỗi

- Khi bắt đầu: một transaction ghi sinh viên, lượt thi và đủ 10 câu đã chọn.
- Sau mỗi câu: một transaction chốt chi tiết và cập nhật các bộ đếm trên lượt thi. Điều kiện `TrangThai='PENDING'` ngăn chốt trùng.
- Sau câu 10: transaction hoàn tất chỉ thành công khi đủ 10 chi tiết đã được chốt.
- Ngắt kết nối hoặc dừng Server bình thường: giữ mọi câu đã ghi và đánh dấu lượt đang thi `INTERRUPTED`.
- Lỗi ghi SQL: Server thông báo lỗi, ngừng lượt đó và không gửi kết quả giả là đã lưu thành công. Những transaction đã commit vẫn còn.
- Nếu tiến trình hoặc hệ điều hành bị tắt cưỡng bức, shutdown không được bảo đảm; có thể còn lượt mang trạng thái `IN_PROGRESS` và cần kiểm tra trước khi kết luận đó là lượt đang hoạt động.

## DEMO

`--demo` dùng ngân hàng mẫu và lưu trong bộ nhớ của Server, được gắn nhãn `DEMO` trong bắt tay, phản hồi CSDL và kết quả. Không có cơ chế tự rơi sang DEMO khi SQL lỗi. DEMO phục vụ thử UI/TCP/đa luồng/thời gian khi chưa cấu hình CSDL; không thay thế kiểm thử SQL và không phải bằng chứng đã lưu dữ liệu bền vững.

## Lỗi thường gặp

- **Thiếu driver:** chạy `scripts/setup-jdbc.ps1` rồi mở lại Server bằng launcher để có thư viện trong classpath.
- **Sai tên bảng/cột:** chạy schema và seed đúng database. Script không tự sửa một bảng cũ có cấu trúc khác.
- **Login failed:** kiểm tra SQL/Windows Authentication, tài khoản và quyền database.
- **Không kết nối TCP SQL:** kiểm tra TCP/IP trong SQL Server Configuration Manager, cổng thực tế và Firewall. IP SQL được hiểu từ máy Java Server.
- **Native authentication:** DLL phải khớp phiên bản driver và kiến trúc JVM; khởi động lại Java Server sau khi cài.
- **Chứng chỉ:** kiểm tra cấu hình chứng chỉ/truststore; chỉ dùng tùy chọn tin chứng chỉ tự ký cho lab.
