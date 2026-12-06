-- Generated from QuestionBank.java. Safe to rerun; no deletion or overwriting.
USE [QuizTcpNhom9];
GO
SET XACT_ABORT ON;
BEGIN TRANSACTION;
IF NOT EXISTS (SELECT 1 FROM dbo.CauHoi WHERE NoiDung=N'Lớp nào dùng để lắng nghe kết nối TCP trong Java?')
    INSERT INTO dbo.CauHoi(ChuDe,NoiDung,PhuongAnA,PhuongAnB,PhuongAnC,PhuongAnD,DapAnDung)
    VALUES (N'Mạng TCP',N'Lớp nào dùng để lắng nghe kết nối TCP trong Java?',N'ServerSocket',N'DatagramPacket',N'FileReader',N'JFrame',N'A');
IF NOT EXISTS (SELECT 1 FROM dbo.CauHoi WHERE NoiDung=N'Phương thức accept() trả về đối tượng nào?')
    INSERT INTO dbo.CauHoi(ChuDe,NoiDung,PhuongAnA,PhuongAnB,PhuongAnC,PhuongAnD,DapAnDung)
    VALUES (N'Mạng TCP',N'Phương thức accept() trả về đối tượng nào?',N'Thread',N'Socket',N'ServerSocket',N'InetAddress',N'B');
IF NOT EXISTS (SELECT 1 FROM dbo.CauHoi WHERE NoiDung=N'Phương thức nào khởi chạy một luồng Java mới?')
    INSERT INTO dbo.CauHoi(ChuDe,NoiDung,PhuongAnA,PhuongAnB,PhuongAnC,PhuongAnD,DapAnDung)
    VALUES (N'Java và dữ liệu',N'Phương thức nào khởi chạy một luồng Java mới?',N'run()',N'sleep()',N'start()',N'wait()',N'C');
IF NOT EXISTS (SELECT 1 FROM dbo.CauHoi WHERE NoiDung=N'Giao thức nào cung cấp một dòng byte tin cậy, có thứ tự?')
    INSERT INTO dbo.CauHoi(ChuDe,NoiDung,PhuongAnA,PhuongAnB,PhuongAnC,PhuongAnD,DapAnDung)
    VALUES (N'Mạng TCP',N'Giao thức nào cung cấp một dòng byte tin cậy, có thứ tự?',N'UDP',N'ICMP',N'ARP',N'TCP',N'D');
IF NOT EXISTS (SELECT 1 FROM dbo.CauHoi WHERE NoiDung=N'Cặp luồng nào phù hợp để gửi và nhận số nguyên có kiểu?')
    INSERT INTO dbo.CauHoi(ChuDe,NoiDung,PhuongAnA,PhuongAnB,PhuongAnC,PhuongAnD,DapAnDung)
    VALUES (N'Java và dữ liệu',N'Cặp luồng nào phù hợp để gửi và nhận số nguyên có kiểu?',N'DataOutputStream / DataInputStream',N'FileWriter / FileReader',N'PrintStream / Scanner',N'Object / Class',N'A');
IF NOT EXISTS (SELECT 1 FROM dbo.CauHoi WHERE NoiDung=N'Bên gửi gọi writeInt(), bên nhận cần gọi gì tiếp theo?')
    INSERT INTO dbo.CauHoi(ChuDe,NoiDung,PhuongAnA,PhuongAnB,PhuongAnC,PhuongAnD,DapAnDung)
    VALUES (N'Java và dữ liệu',N'Bên gửi gọi writeInt(), bên nhận cần gọi gì tiếp theo?',N'readUTF()',N'readInt()',N'readLine()',N'readBoolean()',N'B');
IF NOT EXISTS (SELECT 1 FROM dbo.CauHoi WHERE NoiDung=N'Địa chỉ IPv4 loopback thường dùng khi thử trên một máy là gì?')
    INSERT INTO dbo.CauHoi(ChuDe,NoiDung,PhuongAnA,PhuongAnB,PhuongAnC,PhuongAnD,DapAnDung)
    VALUES (N'Mạng TCP',N'Địa chỉ IPv4 loopback thường dùng khi thử trên một máy là gì?',N'192.168.0.255',N'0.0.0.0',N'127.0.0.1',N'255.255.255.255',N'C');
IF NOT EXISTS (SELECT 1 FROM dbo.CauHoi WHERE NoiDung=N'Lớp InetAddress thuộc gói nào?')
    INSERT INTO dbo.CauHoi(ChuDe,NoiDung,PhuongAnA,PhuongAnB,PhuongAnC,PhuongAnD,DapAnDung)
    VALUES (N'Mạng TCP',N'Lớp InetAddress thuộc gói nào?',N'java.io',N'javax.swing',N'java.sql',N'java.net',N'D');
IF NOT EXISTS (SELECT 1 FROM dbo.CauHoi WHERE NoiDung=N'Phương thức nào lấy địa chỉ IP dạng chuỗi từ InetAddress?')
    INSERT INTO dbo.CauHoi(ChuDe,NoiDung,PhuongAnA,PhuongAnB,PhuongAnC,PhuongAnD,DapAnDung)
    VALUES (N'Mạng TCP',N'Phương thức nào lấy địa chỉ IP dạng chuỗi từ InetAddress?',N'getHostAddress()',N'getPort()',N'getInputStream()',N'getLocalPort()',N'A');
IF NOT EXISTS (SELECT 1 FROM dbo.CauHoi WHERE NoiDung=N'Trong mô hình ba tầng của đồ án, thành phần nào truy cập JDBC?')
    INSERT INTO dbo.CauHoi(ChuDe,NoiDung,PhuongAnA,PhuongAnB,PhuongAnC,PhuongAnD,DapAnDung)
    VALUES (N'Java và dữ liệu',N'Trong mô hình ba tầng của đồ án, thành phần nào truy cập JDBC?',N'Client Swing',N'Java Server',N'Chỉ trình duyệt',N'Cả hai Client trực tiếp',N'B');
IF NOT EXISTS (SELECT 1 FROM dbo.CauHoi WHERE NoiDung=N'Lệnh flush() có tác dụng gì với luồng xuất có bộ đệm?')
    INSERT INTO dbo.CauHoi(ChuDe,NoiDung,PhuongAnA,PhuongAnB,PhuongAnC,PhuongAnD,DapAnDung)
    VALUES (N'Java và dữ liệu',N'Lệnh flush() có tác dụng gì với luồng xuất có bộ đệm?',N'Xóa CSDL',N'Đóng Socket',N'Đẩy dữ liệu đang đệm ra luồng dưới',N'Mở thêm một cổng',N'C');
IF NOT EXISTS (SELECT 1 FROM dbo.CauHoi WHERE NoiDung=N'Để giao diện Swing không đứng khi chờ mạng, nên làm gì?')
    INSERT INTO dbo.CauHoi(ChuDe,NoiDung,PhuongAnA,PhuongAnB,PhuongAnC,PhuongAnD,DapAnDung)
    VALUES (N'Java và dữ liệu',N'Để giao diện Swing không đứng khi chờ mạng, nên làm gì?',N'Gọi readUTF() trên EDT',N'Dùng vòng lặp vô hạn trên EDT',N'Tắt repaint()',N'Đọc mạng trên luồng nền',N'D');
IF NOT EXISTS (SELECT 1 FROM dbo.CauHoi WHERE NoiDung=N'Phương thức nào lấy luồng nhận từ Socket?')
    INSERT INTO dbo.CauHoi(ChuDe,NoiDung,PhuongAnA,PhuongAnB,PhuongAnC,PhuongAnD,DapAnDung)
    VALUES (N'Mạng TCP',N'Phương thức nào lấy luồng nhận từ Socket?',N'getInputStream()',N'getOutputStream()',N'accept()',N'bind()',N'A');
IF NOT EXISTS (SELECT 1 FROM dbo.CauHoi WHERE NoiDung=N'Đơn vị xác định dịch vụ trên một máy chủ mạng là gì?')
    INSERT INTO dbo.CauHoi(ChuDe,NoiDung,PhuongAnA,PhuongAnB,PhuongAnC,PhuongAnD,DapAnDung)
    VALUES (N'Mạng TCP',N'Đơn vị xác định dịch vụ trên một máy chủ mạng là gì?',N'Tên bảng SQL',N'Số cổng (port)',N'Tên biến Java',N'Màu của cửa sổ',N'B');
IF NOT EXISTS (SELECT 1 FROM dbo.CauHoi WHERE NoiDung=N'Cổng mặc định thường dùng cho SQL Server là gì?')
    INSERT INTO dbo.CauHoi(ChuDe,NoiDung,PhuongAnA,PhuongAnB,PhuongAnC,PhuongAnD,DapAnDung)
    VALUES (N'Mạng TCP',N'Cổng mặc định thường dùng cho SQL Server là gì?',N'80',N'3306',N'1433',N'53',N'C');
IF NOT EXISTS (SELECT 1 FROM dbo.CauHoi WHERE NoiDung=N'JDBC là giao diện dùng chủ yếu cho công việc nào?')
    INSERT INTO dbo.CauHoi(ChuDe,NoiDung,PhuongAnA,PhuongAnB,PhuongAnC,PhuongAnD,DapAnDung)
    VALUES (N'Java và dữ liệu',N'JDBC là giao diện dùng chủ yếu cho công việc nào?',N'Vẽ giao diện',N'Mã hóa ảnh',N'Phân giải DNS',N'Kết nối và thao tác cơ sở dữ liệu',N'D');
IF NOT EXISTS (SELECT 1 FROM dbo.CauHoi WHERE NoiDung=N'PreparedStatement hỗ trợ điều gì?')
    INSERT INTO dbo.CauHoi(ChuDe,NoiDung,PhuongAnA,PhuongAnB,PhuongAnC,PhuongAnD,DapAnDung)
    VALUES (N'Java và dữ liệu',N'PreparedStatement hỗ trợ điều gì?',N'Truyền tham số truy vấn tách khỏi câu SQL',N'Tự mở mọi cổng Firewall',N'Tự tạo Thread giao diện',N'Thay thế TCP',N'A');
IF NOT EXISTS (SELECT 1 FROM dbo.CauHoi WHERE NoiDung=N'Khi mở ServerSocket vào một cổng đang được dùng, thường gặp lỗi nào?')
    INSERT INTO dbo.CauHoi(ChuDe,NoiDung,PhuongAnA,PhuongAnB,PhuongAnC,PhuongAnD,DapAnDung)
    VALUES (N'Mạng TCP',N'Khi mở ServerSocket vào một cổng đang được dùng, thường gặp lỗi nào?',N'NullPointerException',N'BindException',N'ClassCastException',N'ArithmeticException',N'B');
IF NOT EXISTS (SELECT 1 FROM dbo.CauHoi WHERE NoiDung=N'DNS phục vụ mục đích nào?')
    INSERT INTO dbo.CauHoi(ChuDe,NoiDung,PhuongAnA,PhuongAnB,PhuongAnC,PhuongAnD,DapAnDung)
    VALUES (N'Mạng TCP',N'DNS phục vụ mục đích nào?',N'Lưu điểm bài thi',N'Đồng bộ giao diện',N'Phân giải tên miền thành địa chỉ IP',N'Thay đổi đáp án đúng',N'C');
IF NOT EXISTS (SELECT 1 FROM dbo.CauHoi WHERE NoiDung=N'Client nên làm gì khi kết nối Server thất bại?')
    INSERT INTO dbo.CauHoi(ChuDe,NoiDung,PhuongAnA,PhuongAnB,PhuongAnC,PhuongAnD,DapAnDung)
    VALUES (N'Java và dữ liệu',N'Client nên làm gì khi kết nối Server thất bại?',N'Tự cho điểm tối đa',N'Giả lập đã kết nối',N'Đóng ứng dụng ngay',N'Thông báo lỗi và cho nhập lại',N'D');
IF NOT EXISTS (SELECT 1 FROM dbo.CauHoi WHERE NoiDung=N'Runnable khai báo phương thức nào để mô tả công việc của luồng?')
    INSERT INTO dbo.CauHoi(ChuDe,NoiDung,PhuongAnA,PhuongAnB,PhuongAnC,PhuongAnD,DapAnDung)
    VALUES (N'Java và dữ liệu',N'Runnable khai báo phương thức nào để mô tả công việc của luồng?',N'run()',N'accept()',N'paint()',N'executeQuery()',N'A');
IF NOT EXISTS (SELECT 1 FROM dbo.CauHoi WHERE NoiDung=N'Server đa luồng giúp thực hiện điều gì?')
    INSERT INTO dbo.CauHoi(ChuDe,NoiDung,PhuongAnA,PhuongAnB,PhuongAnC,PhuongAnD,DapAnDung)
    VALUES (N'Java và dữ liệu',N'Server đa luồng giúp thực hiện điều gì?',N'Mỗi người dùng có một ServerSocket bắt buộc',N'Phục vụ nhiều Client đồng thời',N'Bỏ hoàn toàn Socket',N'Chấm điểm ngay trên Client',N'B');
IF NOT EXISTS (SELECT 1 FROM dbo.CauHoi WHERE NoiDung=N'Đối tượng Socket do accept() trả về dùng để làm gì?')
    INSERT INTO dbo.CauHoi(ChuDe,NoiDung,PhuongAnA,PhuongAnB,PhuongAnC,PhuongAnD,DapAnDung)
    VALUES (N'Mạng TCP',N'Đối tượng Socket do accept() trả về dùng để làm gì?',N'Thay cho ngân hàng câu hỏi',N'Tạo giao diện Swing',N'Trao đổi dữ liệu với Client vừa kết nối',N'Chỉ lấy IP của máy chủ',N'C');
IF NOT EXISTS (SELECT 1 FROM dbo.CauHoi WHERE NoiDung=N'Khi dùng readLine(), bên gửi cần đánh dấu kết thúc dòng bằng gì?')
    INSERT INTO dbo.CauHoi(ChuDe,NoiDung,PhuongAnA,PhuongAnB,PhuongAnC,PhuongAnD,DapAnDung)
    VALUES (N'Java và dữ liệu',N'Khi dùng readLine(), bên gửi cần đánh dấu kết thúc dòng bằng gì?',N'Một dấu cách',N'Một byte bất kỳ',N'Tên máy chủ',N'Ký tự xuống dòng',N'D');
IF NOT EXISTS (SELECT 1 FROM dbo.CauHoi WHERE NoiDung=N'SSL/TLS được dùng nhằm mục đích nào?')
    INSERT INTO dbo.CauHoi(ChuDe,NoiDung,PhuongAnA,PhuongAnB,PhuongAnC,PhuongAnD,DapAnDung)
    VALUES (N'Mạng TCP',N'SSL/TLS được dùng nhằm mục đích nào?',N'Bảo vệ dữ liệu trên kênh truyền',N'Thay thế mọi kiểm tra đầu vào',N'Tăng số câu hỏi tự động',N'Tắt xác thực chứng chỉ',N'A');
IF NOT EXISTS (SELECT 1 FROM dbo.CauHoi WHERE NoiDung=N'Truststore lưu thông tin nào phục vụ TLS?')
    INSERT INTO dbo.CauHoi(ChuDe,NoiDung,PhuongAnA,PhuongAnB,PhuongAnC,PhuongAnD,DapAnDung)
    VALUES (N'Mạng TCP',N'Truststore lưu thông tin nào phục vụ TLS?',N'Mật khẩu SQL của mọi sinh viên',N'Các chứng chỉ được tin cậy',N'Danh sách câu trả lời',N'Các cửa sổ đang mở',N'B');
IF NOT EXISTS (SELECT 1 FROM dbo.CauHoi WHERE NoiDung=N'Khi triển khai qua LAN, Client cần nhập địa chỉ nào?')
    INSERT INTO dbo.CauHoi(ChuDe,NoiDung,PhuongAnA,PhuongAnB,PhuongAnC,PhuongAnD,DapAnDung)
    VALUES (N'Mạng TCP',N'Khi triển khai qua LAN, Client cần nhập địa chỉ nào?',N'Luôn là localhost của Client',N'Địa chỉ MAC của Switch',N'IP hoặc tên máy chạy Java Server',N'Tên database thay IP',N'C');
IF NOT EXISTS (SELECT 1 FROM dbo.CauHoi WHERE NoiDung=N'Tầng nào nên quyết định điểm bài thi trong đồ án này?')
    INSERT INTO dbo.CauHoi(ChuDe,NoiDung,PhuongAnA,PhuongAnB,PhuongAnC,PhuongAnD,DapAnDung)
    VALUES (N'Java và dữ liệu',N'Tầng nào nên quyết định điểm bài thi trong đồ án này?',N'Client của sinh viên',N'Giao diện đồng hồ',N'File cấu hình người dùng',N'Java Server',N'D');
IF NOT EXISTS (SELECT 1 FROM dbo.CauHoi WHERE NoiDung=N'Một kết nối TCP đang đọc bằng DataInputStream nên được tổ chức thế nào?')
    INSERT INTO dbo.CauHoi(ChuDe,NoiDung,PhuongAnA,PhuongAnB,PhuongAnC,PhuongAnD,DapAnDung)
    VALUES (N'Java và dữ liệu',N'Một kết nối TCP đang đọc bằng DataInputStream nên được tổ chức thế nào?',N'Một nơi đọc, phân phối các thông điệp nhận được',N'Mọi nút bấm tự tạo một reader trên cùng Socket',N'Dùng đồng thời ba Scanner',N'Không cần thống nhất thứ tự kiểu',N'A');
IF NOT EXISTS (SELECT 1 FROM dbo.CauHoi WHERE NoiDung=N'Trong bài thi 10 câu, mỗi câu đúng 1 điểm, đúng 7 câu được bao nhiêu điểm?')
    INSERT INTO dbo.CauHoi(ChuDe,NoiDung,PhuongAnA,PhuongAnB,PhuongAnC,PhuongAnD,DapAnDung)
    VALUES (N'Java và dữ liệu',N'Trong bài thi 10 câu, mỗi câu đúng 1 điểm, đúng 7 câu được bao nhiêu điểm?',N'3',N'7',N'10',N'70',N'B');
COMMIT TRANSACTION;
GO
SELECT COUNT(*) AS ActiveQuestions FROM dbo.CauHoi WHERE HoatDong=1;
GO
