-- Existing installations: run this once before using topic selection or the bank editor.
-- Safe to rerun; never drops catalog rows or saved attempts.
USE [QuizTcpNhom9];
GO
SET XACT_ABORT ON;
GO
-- Adds topics once; existing question text, answers, activity and exam snapshots are preserved.
IF COL_LENGTH(N'dbo.CauHoi', N'ChuDe') IS NULL
BEGIN
    ALTER TABLE dbo.CauHoi ADD ChuDe NVARCHAR(80) NOT NULL
        CONSTRAINT DF_CauHoi_ChuDe DEFAULT(N'Tổng hợp') WITH VALUES;
    EXEC(N'UPDATE dbo.CauHoi SET ChuDe=N''Mạng TCP'' WHERE NoiDung IN (N''Lớp nào dùng để lắng nghe kết nối TCP trong Java?'',N''Phương thức accept() trả về đối tượng nào?'',N''Giao thức nào cung cấp một dòng byte tin cậy, có thứ tự?'',N''Địa chỉ IPv4 loopback thường dùng khi thử trên một máy là gì?'',N''Lớp InetAddress thuộc gói nào?'',N''Phương thức nào lấy địa chỉ IP dạng chuỗi từ InetAddress?'',N''Phương thức nào lấy luồng nhận từ Socket?'',N''Đơn vị xác định dịch vụ trên một máy chủ mạng là gì?'',N''Cổng mặc định thường dùng cho SQL Server là gì?'',N''Khi mở ServerSocket vào một cổng đang được dùng, thường gặp lỗi nào?'',N''DNS phục vụ mục đích nào?'',N''Đối tượng Socket do accept() trả về dùng để làm gì?'',N''SSL/TLS được dùng nhằm mục đích nào?'',N''Truststore lưu thông tin nào phục vụ TLS?'',N''Khi triển khai qua LAN, Client cần nhập địa chỉ nào?'') AND ChuDe=N''Tổng hợp'';');
    EXEC(N'UPDATE dbo.CauHoi SET ChuDe=N''Java và dữ liệu'' WHERE NoiDung IN (N''Phương thức nào khởi chạy một luồng Java mới?'',N''Cặp luồng nào phù hợp để gửi và nhận số nguyên có kiểu?'',N''Bên gửi gọi writeInt(), bên nhận cần gọi gì tiếp theo?'',N''Trong mô hình ba tầng của đồ án, thành phần nào truy cập JDBC?'',N''Lệnh flush() có tác dụng gì với luồng xuất có bộ đệm?'',N''Để giao diện Swing không đứng khi chờ mạng, nên làm gì?'',N''JDBC là giao diện dùng chủ yếu cho công việc nào?'',N''PreparedStatement hỗ trợ điều gì?'',N''Client nên làm gì khi kết nối Server thất bại?'',N''Runnable khai báo phương thức nào để mô tả công việc của luồng?'',N''Server đa luồng giúp thực hiện điều gì?'',N''Khi dùng readLine(), bên gửi cần đánh dấu kết thúc dòng bằng gì?'',N''Tầng nào nên quyết định điểm bài thi trong đồ án này?'',N''Một kết nối TCP đang đọc bằng DataInputStream nên được tổ chức thế nào?'',N''Trong bài thi 10 câu, mỗi câu đúng 1 điểm, đúng 7 câu được bao nhiêu điểm?'') AND ChuDe=N''Tổng hợp'';');
END;
GO
IF NOT EXISTS (SELECT 1 FROM sys.check_constraints WHERE parent_object_id=OBJECT_ID(N'dbo.CauHoi') AND name=N'CK_CauHoi_ChuDe')
    ALTER TABLE dbo.CauHoi ADD CONSTRAINT CK_CauHoi_ChuDe CHECK(LEN(LTRIM(RTRIM(ChuDe)))>0);
GO
PRINT N'ExamFlow question-bank upgrade is ready.';
GO
