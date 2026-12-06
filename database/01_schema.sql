-- ExamFlow / Nhom 9. Run with a database administrator using SQLCMD or SSMS.
-- Safe to rerun: creates missing objects; does not drop or truncate existing data.
IF DB_ID(N'QuizTcpNhom9') IS NULL
    EXEC(N'CREATE DATABASE [QuizTcpNhom9]');
GO
USE [QuizTcpNhom9];
GO
SET XACT_ABORT ON;
GO
IF OBJECT_ID(N'dbo.SinhVien', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.SinhVien (
        MaSV NVARCHAR(32) NOT NULL CONSTRAINT PK_SinhVien PRIMARY KEY,
        HoTen NVARCHAR(120) NOT NULL,
        SDT VARCHAR(20) NOT NULL
    );
END;
GO
IF OBJECT_ID(N'dbo.CauHoi', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.CauHoi (
        MaCau INT IDENTITY(1,1) NOT NULL CONSTRAINT PK_CauHoi PRIMARY KEY,
        NoiDung NVARCHAR(2000) NOT NULL,
        PhuongAnA NVARCHAR(500) NOT NULL,
        PhuongAnB NVARCHAR(500) NOT NULL,
        PhuongAnC NVARCHAR(500) NOT NULL,
        PhuongAnD NVARCHAR(500) NOT NULL,
        DapAnDung CHAR(1) NOT NULL CONSTRAINT CK_CauHoi_DapAn CHECK(DapAnDung IN ('A','B','C','D')),
        HoatDong BIT NOT NULL CONSTRAINT DF_CauHoi_HoatDong DEFAULT(1)
    );
END;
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
IF OBJECT_ID(N'dbo.LuotThi', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.LuotThi (
        MaLuot VARCHAR(36) NOT NULL CONSTRAINT PK_LuotThi PRIMARY KEY,
        MaSV NVARCHAR(32) NOT NULL CONSTRAINT FK_LuotThi_SinhVien REFERENCES dbo.SinhVien(MaSV),
        BatDau BIGINT NOT NULL,
        KetThuc BIGINT NULL,
        TrangThai VARCHAR(20) NOT NULL CONSTRAINT CK_LuotThi_TrangThai CHECK(TrangThai IN ('IN_PROGRESS','COMPLETED','INTERRUPTED')),
        TongCau INT NOT NULL CONSTRAINT DF_LuotThi_TongCau DEFAULT(10) CONSTRAINT CK_LuotThi_TongCau CHECK(TongCau=10),
        SoDung INT NOT NULL CONSTRAINT DF_LuotThi_SoDung DEFAULT(0),
        SoSai INT NOT NULL CONSTRAINT DF_LuotThi_SoSai DEFAULT(0),
        BoTrong INT NOT NULL CONSTRAINT DF_LuotThi_BoTrong DEFAULT(0),
        Diem DECIMAL(4,1) NOT NULL CONSTRAINT DF_LuotThi_Diem DEFAULT(0),
        CONSTRAINT CK_LuotThi_Diem CHECK(Diem>=0 AND Diem<=10),
        CONSTRAINT CK_LuotThi_Counts CHECK(SoDung>=0 AND SoSai>=0 AND BoTrong>=0 AND SoDung+SoSai+BoTrong<=10)
    );
    CREATE INDEX IX_LuotThi_SinhVien ON dbo.LuotThi(MaSV,BatDau DESC);
END;
GO
IF OBJECT_ID(N'dbo.ChiTietLuotThi', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.ChiTietLuotThi (
        MaLuot VARCHAR(36) NOT NULL CONSTRAINT FK_ChiTiet_LuotThi REFERENCES dbo.LuotThi(MaLuot),
        ThuTu INT NOT NULL CONSTRAINT CK_ChiTiet_ThuTu CHECK(ThuTu BETWEEN 1 AND 10),
        MaCau INT NOT NULL CONSTRAINT FK_ChiTiet_CauHoi REFERENCES dbo.CauHoi(MaCau),
        NoiDung NVARCHAR(2000) NOT NULL,
        PhuongAnA NVARCHAR(500) NOT NULL,
        PhuongAnB NVARCHAR(500) NOT NULL,
        PhuongAnC NVARCHAR(500) NOT NULL,
        PhuongAnD NVARCHAR(500) NOT NULL,
        DapAnDung CHAR(1) NOT NULL CONSTRAINT CK_ChiTiet_DapAnDung CHECK(DapAnDung IN ('A','B','C','D')),
        DapAnChon CHAR(1) NULL CONSTRAINT CK_ChiTiet_DapAnChon CHECK(DapAnChon IN ('A','B','C','D')),
        Dung BIT NULL,
        TrangThai VARCHAR(16) NOT NULL CONSTRAINT CK_ChiTiet_TrangThai CHECK(TrangThai IN ('PENDING','ANSWERED','TIMED_OUT','SKIPPED')),
        TraLoiLuc BIGINT NULL,
        CONSTRAINT PK_ChiTietLuotThi PRIMARY KEY(MaLuot,ThuTu),
        CONSTRAINT UQ_ChiTietLuotThi_Question UNIQUE(MaLuot,MaCau)
    );
END;
GO
PRINT N'ExamFlow schema is ready. Run 02_seed.sql next.';
GO
