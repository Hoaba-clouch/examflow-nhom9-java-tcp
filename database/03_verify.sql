USE [QuizTcpNhom9];
GO
SELECT COUNT(*) AS ActiveQuestions FROM dbo.CauHoi WHERE HoatDong=1;
SELECT MaLuot,MaSV,TrangThai,SoDung,SoSai,BoTrong,Diem,BatDau,KetThuc
FROM dbo.LuotThi ORDER BY BatDau DESC;
SELECT MaLuot,ThuTu,MaCau,DapAnChon,Dung,TrangThai,TraLoiLuc
FROM dbo.ChiTietLuotThi ORDER BY MaLuot,ThuTu;
GO
