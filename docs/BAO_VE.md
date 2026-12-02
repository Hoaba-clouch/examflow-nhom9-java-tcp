# Ghi chú giải thích và thực nghiệm

## Liên hệ với kiến thức đã học

| Nội dung cẩm nang | Nơi xem mã |
| --- | --- |
| Socket, timeout kết nối, đọc/ghi Stream | client/.../ClientConnection.java |
| DataInputStream, DataOutputStream và flush | common/.../common/Wire.java |
| accept, Thread, Runnable và phiên Client | server/.../ExamServer.java |
| Swing, sự kiện và luồng giao diện | client/.../ClientWindow.java; server/.../ServerWindow.java |
| Đồng hồ hiển thị và animation | ClientWindow; common/.../ui/MotionPanel.java, ActionButton.java |
| JDBC và transaction | server/.../SqlRepository.java |
| CSDL tự tạo | database/01_schema.sql, 02_seed.sql |

## Các câu cần tự giải thích được

1. ServerSocket chỉ lắng nghe; Socket trả về từ accept dùng để giao tiếp với một Client. Vòng lặp nhận kết nối tạo một ClientHandler Runnable và chạy bằng Thread.start().
2. Mỗi Socket có một DataInputStream. Thứ tự ghi và đọc envelope là UTF, long, int, rồi các UTF fields; hai phía cần khớp hoàn toàn. Flush kết thúc lần gửi thông điệp.
3. Kết nối và nhận dữ liệu ở Client chạy trên luồng nền. SwingUtilities.invokeLater chuyển xử lý giao diện về EDT; Swing Timer chỉ làm cập nhật hình ảnh.
4. Client là giao diện, Java Server là tầng nghiệp vụ, SQL Server là tầng dữ liệu. Client không chứa JDBC và không trực tiếp truy vấn DB.
5. Hạn câu hỏi dùng nanoTime ở Server; timeout kết nối là thời gian chờ tạo kết nối, không phải bộ đếm30giây của câu thi.
6. Dùng attemptId và questionId để chống đáp án câu cũ áp dụng lên câu mới. Handler và timer đồng bộ khi chốt. Mỗi câu có snapshot và chỉ cập nhật từ PENDING.
7. Câu hỏi gửi Client không có đáp án đúng. Server mới so sánh và tính điểm. Sau kết quả mới cung cấp review.
8. JDBC dùng PreparedStatement; tạo lượt và chốt từng câu là các transaction. Mất kết nối không xóa phần đã lưu.
9. DEMO chỉ là kho trong bộ nhớ có gắn nhãn; không chứng minh lưu SQL. Kiểm thử SQL có kiểm tra lại bảng độc lập.
10. Phải phân biệt mã hóa JDBC với bảo mật Socket Client–Server. TLS chưa có ở kênh ứng dụng bản này.

## Kịch bản quay demo

1. Khởi động dashboard Server SQL, trình bày cổng và chế độ.
2. Client thử sai cổng để thấy báo lỗi, sửa đúng và kết nối.
3. Gửi cấu hình SQL; giải thích tài khoản SQL hoặc Windows của máy Server.
4. Nhập sinh viên và bắt đầu thi; mở thêm hai Client để chứng minh đa luồng.
5. Trả lời một câu, bỏ qua một câu; để một câu hết30giây để chứng minh tự chuyển.
6. Hoàn tất bài, đối chiếu số đúng/sai/bỏ trống và review.
7. Xem dashboard và chạy database/03_verify.sql để đối chiếu dữ liệu thật.
8. Với bài đang thi khác, ngắt Client và kiểm tra trạng thái gián đoạn cùng chi tiết đã ghi.

## Đề cương báo cáo theo cẩm nang

- Chương1: Tổng quan đề tài, mục tiêu, phạm vi.
- Chương2: Client–Server, TCP, Socket, Data Streams, Thread, Swing, JDBC.
- Chương3: Sơ đồ máy có IP/cổng thật, công cụ/phiên bản, các bước chạy và các kịch bản với ảnh kết quả thật. Localhost ghi rõ127.0.0.1; chưa kiểm thử LAN thì không ghi đã triển khai LAN.
- Chương4: Kết quả, hạn chế, hướng phát triển: TLS/JSSE, khôi phục phiên, quản trị câu hỏi, lịch sử trên dashboard.

Đây là ghi chú kỹ thuật chuẩn bị bảo vệ, chưa phải báo cáoPDF hay slidePPTX. Bảng phân công phải phản ánh đóng góp thật của nhóm; kiểm tra lại quy định nộp trên thông báo lớp trước khi đóng gói.
