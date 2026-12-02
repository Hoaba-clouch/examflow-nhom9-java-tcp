# Thông tin phân phối

ExamFlow là đồ án thực hành quản lý thi trắc nghiệm bằng Java Swing, TCP và SQL Server.
Repository này chia sẻ mã nguồn và tài liệu kỹ thuật của đồ án. Chưa chỉ định giấy phép
mã nguồn mở chung cho phần mã ứng dụng.

Giao diện và thông số chuyển động tham khảo ứng dụng Marlo được cung cấp làm mẫu;
phần giao diện ở đây triển khai bằng Swing/Java2D. Repository không kèm mã nguồn,
ảnh hoặc gói ứng dụng web Marlo. Các ghi chép buổi học và đề bài gốc là tài liệu
tham khảo riêng, không đính kèm bản công khai này.

Font Urbanist, Noto Sans và font dẫn xuất ExamFlow Urbanist có thông tin bản quyền
và giấy phép SIL Open Font License 1.1 riêng trong
`common/src/main/resources/vn/nhom9/quiz/ui/fonts/`. Giữ các thông báo đó khi
phân phối các font.

Microsoft JDBC không được commit vào repository. Script `scripts/setup-jdbc.ps1`
tải driver từ bản phát hành Microsoft; thư viện đi kèm điều khoản của nhà cung cấp.
