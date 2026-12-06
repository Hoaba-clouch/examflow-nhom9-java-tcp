USE [QuizTcpNhom9];
GO
SELECT COUNT(*) AS ActiveQuestions FROM dbo.CauHoi WHERE HoatDong=1;
SELECT ChuDe, COUNT(*) AS ActiveQuestions, CASE WHEN COUNT(*)>=10 THEN N'Đủ câu hỏi' ELSE N'Cần ít nhất 10 câu' END AS ExamReadiness
FROM dbo.CauHoi WHERE HoatDong=1 GROUP BY ChuDe ORDER BY ChuDe;
SELECT MaCau, ChuDe, NoiDung, DapAnDung, HoatDong FROM dbo.CauHoi ORDER BY MaCau;
SELECT MaLuot,MaSV,TrangThai,SoDung,SoSai,BoTrong,Diem,BatDau,KetThuc
FROM dbo.LuotThi ORDER BY BatDau DESC;
SELECT MaLuot,ThuTu,MaCau,DapAnChon,Dung,TrangThai,TraLoiLuc
FROM dbo.ChiTietLuotThi ORDER BY MaLuot,ThuTu;
GO
