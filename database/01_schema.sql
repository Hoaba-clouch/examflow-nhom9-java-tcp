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
