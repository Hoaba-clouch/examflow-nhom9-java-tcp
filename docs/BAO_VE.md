# Ghi chú giải thích và thực nghiệm

## Bổ sung cần trình bày ở bản1.4

1. **Server push:** `broadcast` xếp `CMD_NOTICE` vào hàng đợi writer của từng Client; không cần Client polling thông báo. Một Client đọc chậm không được chặn việc gửi cho các Client khác.
2. **Hai vòng đời:** `Attempt` giữ bài thi và thời hạn, `ClientHandler` giữ kết nối hiện tại. Rớt TCP tách kết nối; token hợp lệ mới được gắn lại. Timer vẫn chạy trên Server, không cộng thời gian và không chấm lặp.
3. **Đề theo chủ đề:** thêm `CauHoi.ChuDe`, đếm câu hoạt động, kiểm tra ít nhất10câu rồi chọn ngẫu nhiên10mã. Sửa ngân hàng không đổi snapshot lượt đang thi.
4. **Tra cứu:** bộ lọc tác động hàng nhìn thấy của JTable, không đổi kiểu Double/Instant. CSV chụp hàng đã lọc/sắp xếp trên EDT rồi ghi file ở luồng nền; có UTF-8 BOM và bảo vệ trường giống công thức.
5. **Giới hạn:** nối lại trong tiến trình, không qua restart; chưa TLS Socket; dashboard/CSV chỉ gồm kết quả của tiến trình hiện tại. Không nói đã khôi phục SQL sau restart hoặc gửi thông báo offline.

Hướng dẫn thao tác: [NANG_CAP_1_4.md](NANG_CAP_1_4.md). Tài liệu mô tả bản cũ cần đối chiếu phần này, đặc biệt vị trí mã nguồn và hành vi ngắt kết nối.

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
2. Mỗi Socket có một DataInputStream. Thứ tự ghi và đọc envelope là UTF, long, int, rồi các UTF fields; hai phía cần khớp hoàn toàn. Flush đẩy byte đang đệm; fieldCount và writeUTF/readUTF phân khung, không dựa ranh giới gói TCP.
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
8. Với một bài thử khác, làm gián đoạn TCP nhưng giữ Client và Server chạy, rồi phục hồi mạng để thấy nối lại giữ hạn giờ. Phân biệt với nút ngắt/thoát có chủ ý (`CMD_QUIT`), khi đó Server kết thúc lượt dưới trạng thái gián đoạn và giữ phần đã ghi.

## Đề cương báo cáo theo cẩm nang

- Chương1: Tổng quan đề tài, mục tiêu, phạm vi.
- Chương2: Client–Server, TCP, Socket, Data Streams, Thread, Swing, JDBC.
- Chương3: Sơ đồ máy có IP/cổng thật, công cụ/phiên bản, các bước chạy và các kịch bản với ảnh kết quả thật. Localhost ghi rõ127.0.0.1; chưa kiểm thử LAN thì không ghi đã triển khai LAN.
- Chương4: Kết quả và giới hạn của thông báo, lọc/CSV, quản trị/chủ đề, nối lại trong tiến trình; hướng phát triển TLS/JSSE, khôi phục sau restart và lịch sử SQL trên dashboard.

Đây là ghi chú kỹ thuật chuẩn bị bảo vệ, chưa phải báo cáoPDF hay slidePPTX. Bảng phân công phải phản ánh đóng góp thật của nhóm; kiểm tra lại quy định nộp trên thông báo lớp trước khi đóng gói.
