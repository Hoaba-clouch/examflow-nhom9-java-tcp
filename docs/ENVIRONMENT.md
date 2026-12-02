# Môi trường thực hành — ngày01/12/2026

- Đây là môi trường mẫu đã kiểm chứng, không phải cấu hình mặc định trên máy vừa clone. Xem README.md để bắt đầu bằng DEMO và thiết lập SQL riêng.
- JDK23.0.2 có sẵn; mã compile release17. Có bộ build trực tiếp JDK vì Maven chưa có trong PATH.
- SQL Server2022 bản16.0.1000.6, dịch vụ MSSQLSERVER. Chế độ xác thực hiện tại Windows-only; không bật Mixed Mode và không tạo/đổi mật khẩu SQL login.
- Đã tạo database mới QuizTcpNhom9, bốn bảng riêng và30câu hỏi mẫu. Không drop/truncate CSDL có sẵn.
- Ban đầu SQL TCP/IP tắt. Sau khi xác nhận không có phiên người dùng SQL khác, đã bật TCP/IP và khởi động lại dịch vụ để áp dụng. Đã kiểm tra kết nối tcp:localhost,1433. Không thêm luật firewall mở SQL ra mạng ngoài.
- Microsoft JDBC13.2.0.jre11 và thư viện mssql-jdbc_auth13.2.0 x64 nằm trong lib; không cài nativeDLL vào thư mục hệ thống.
- Tài khoản Windows chạy Server cần quyền trên database. Khi triển khai LAN, ưu tiên đặt SQL cùng máy Java Server; Client chỉ cần truy cập cổng ứng dụng5000.

Các bộ kiểm thử SQL tạo các bản ghi sinh viên có tiền tố kiểm thử và lưu lại để kiểm chứng; không xóa dữ liệu khác. Chế độ DEMO không dùngSQL và không tạo dữ liệu bền vững.
