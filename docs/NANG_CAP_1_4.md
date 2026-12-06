# ExamFlow 1.4.2 — Các chức năng bổ sung

Kiến trúc giữ nguyên Java 17 Swing → TCP Java Server → SQL Server. Mỗi lượt lấy ngẫu nhiên **10 câu đang hoạt động**, mỗi câu **30 giây** ở cấu hình thông thường. Chỉ Server chốt thời hạn, ghi nhận đáp án và tính điểm.

## Mở đúng bản mới

Sau khi hoàn tất bài thi đang làm, đóng các cửa sổ bản cũ rồi chạy `CHAY_DEMO.cmd` để thử bằng bộ nhớ, hoặc `CHAY_SERVER.cmd` và `CHAY_CLIENT.cmd` để dùng SQL. Kiểm tra tiêu đề cả hai cửa sổ có **1.4.2**. Bộ JAR mới nằm trong `dist`; cửa sổ 1.4.0/1.4.1 đang mở không tự nhận mã mới.

## 1. Giảng viên gửi thông báo

Từ dashboard Server, mở **Gửi thông báo**, nhập 1–1000 ký tự rồi gửi. Server đẩy `CMD_NOTICE` trên những kết nối đã bắt tay. Số hiển thị sau gửi là số kết nối đã được xếp hàng gửi, **không phải xác nhận mọi sinh viên đã đọc**.

Client có thanh thông báo cố định ở phía trên. Tin mới không mở modal tự động, không đổi câu, không xóa lựa chọn và không đặt lại đồng hồ. Nút **Xem** mở tối đa 20 tin gần nhất; thời gian thi vẫn chạy khi đọc. Client offline không nhận bù tin đã gửi trong thời gian đó.

## 2. Tra cứu và xuất bảng điểm

Ở **Kết quả bài thi**, nhập mã sinh viên hoặc tên; tìm kiếm không phân biệt hoa/thường và dấu tiếng Việt. Kết hợp bộ lọc điểm và bấm tiêu đề cột để sắp xếp. Điểm được sắp xếp theo số, thời gian theo thời điểm thật.

**Xuất CSV** ghi đúng các hàng đang hiển thị, theo thứ tự tại thời điểm bấm xuất. File dùng UTF-8 có BOM và CRLF; dấu phẩy, dấu nháy và xuống dòng được escape. Văn bản có đầu giống công thức Excel được thêm dấu nháy đơn bảo vệ. Cột thời gian ghi rõ UTC+07:00. CSV không tự cập nhật khi có bài mới hoàn thành.

Dashboard chỉ có các kết quả của tiến trình Server hiện tại (tối đa 1000 kết quả gần nhất). Bộ lọc và CSV không tự truy vấn toàn bộ lịch sử SQL sau khi khởi động lại Server.

## 3. Quản lý ngân hàng câu hỏi

Mở **Ngân hàng câu hỏi** trên Server để tìm, thêm, sửa, ngừng hoạt động hoặc kích hoạt lại câu hỏi. Mỗi câu có chủ đề, nội dung, bốn lựa chọn và đáp án đúng A–D. Không xóa cứng câu hỏi đã được tham chiếu bởi lịch sử thi.

Từ 1.4.2, trình quản lý dùng khung Marlo bo góc với nền phủ, nút X và hiệu ứng mở/đóng như các modal khác. Có thể đóng bằng **Đóng**, **X** hoặc **Esc**; bản nháp chưa lưu được hỏi xác nhận. Bật **Giảm chuyển động** trước khi mở nếu muốn chuyển trạng thái ngay. Thao tác cơ sở dữ liệu vẫn chạy ở luồng nền; đóng trình quản lý không dừng Java Server hoặc bài thi đang diễn ra.

- **DEMO:** dùng chung ngân hàng trong RAM của Server đang chạy. Đóng trình quản lý không xóa ngân hàng; tắt Server làm mất sửa đổi DEMO.
- **SQL:** trình quản lý yêu cầu kết nối quản trị riêng. Nhập SQL host nhìn từ máy Java Server, database `QuizTcpNhom9` và tài khoản có quyền đọc/thêm/sửa `CauHoi`, hoặc chọn Windows Authentication của máy Server. Không dùng lại thông tin đăng nhập của Client.
- **Lượt đang thi:** danh sách và nội dung câu hỏi đã được chụp lúc bắt đầu; sửa/ngừng câu trong ngân hàng không thay đề hoặc đáp án của lượt này.

CSDL cũ cần chạy `database/04_upgrade.sql` trước khi dùng bản 1.4. Script thêm `CauHoi.ChuDe`, phân loại các câu mẫu nhận diện được và giữ nguyên nội dung/đáp án/chi tiết lượt thi. CSDL mới chạy `01_schema.sql` rồi `02_seed.sql`.

## 4. Chọn đề theo chủ đề

Sau khi lưu thông tin sinh viên, Client lấy chủ đề từ nguồn dữ liệu đã cấu hình. Chọn **Tất cả chủ đề** hoặc chủ đề có ít nhất 10 câu hoạt động. Hai chủ đề mẫu là **Mạng TCP** và **Java và dữ liệu**, mỗi chủ đề 15 câu.

Server kiểm tra lại số câu lúc bắt đầu. Nếu quản trị viên vừa ngừng câu khiến chủ đề không còn đủ 10 câu, Server báo lỗi; không tự lấy câu từ chủ đề khác hoặc giảm số câu. Không tuyên bố cân bằng độ khó hoặc đảo vị trí đáp án.

## 5. Nối lại bài thi sau rớt mạng

Client 1.4 bật khôi phục khi bắt tay. Server cấp mã lượt và token ngẫu nhiên 256 bit; Client giữ token **trong RAM**, không ghi log hoặc cấu hình. Sau lỗi TCP, Client thử nối lại tối đa 12 lần với khoảng chờ tăng dần. Nếu chưa thành công, kiểm tra mạng/Server rồi bấm **Nối lại** để thử tiếp.

- Server vẫn chốt câu hết hạn và tiếp tục câu kế tiếp. Nối lại không cộng thêm 30 giây và không cho làm lại câu đã chốt.
- Nếu vẫn là câu cũ chưa được ghi nhận, Client giữ thẻ câu và lựa chọn chưa nộp; người thi xác nhận lại. Nếu đáp án đã được lưu trước khi rớt mạng, Client nhận câu sau thay vì ghi trùng.
- Nếu bài đã kết thúc lúc offline, nối lại nhận kết quả đã tính. Muốn thi lượt mới sau trường hợp này, cấu hình nguồn dữ liệu lại trên kết nối mới.
- Mỗi lượt chỉ gắn một kết nối hoạt động. Sai token bị từ chối. Đóng Client làm mất token; kết thúc/thoát khi mạng còn hoạt động gửi yêu cầu hủy phiên theo khả năng của mạng.
- Đây là **nối lại khi các tiến trình còn chạy**, không phải khôi phục sau Server/Client restart. Token và đồng hồ không được phục hồi từ SQL. Kết quả giữ để nối lại tối đa 15 phút; kho có giới hạn 1000 lượt và có thể loại kết quả cũ sớm khi đầy.
- TCP ứng dụng chưa có TLS. Không coi token hoặc cấu hình SQL là bí mật an toàn trước người có thể nghe lén mạng; chỉ dùng mạng/tài khoản thực hành tin cậy.

## 6. Xem lại bài thi rõ từng phương án

Mỗi câu có trạng thái bằng chữ **Đúng**, **Sai**, **Bỏ trống** hoặc **Hết giờ**. Bên dưới là đầy đủ bốn phương án A–D: đáp án đúng có nhãn xanh; nếu chọn sai, phương án đã chọn có nhãn đỏ. Câu hết giờ vẫn được tính bỏ trống theo quy tắc chấm của Server, nhưng phần xem lại phân biệt nguyên nhân.

Ba bộ lọc **Tất cả**, **Cần xem lại**, **Đúng** giữ thứ tự câu ban đầu. Cần xem lại gồm câu sai, bỏ trống và hết giờ. Lọc chỉ đổi phần hiển thị, không tính lại điểm hay thay đổi bài đã nộp. Nội dung dài tự xuống dòng và cuộn dọc, không thu nhỏ chữ.

Server gửi nội dung phương án từ snapshot của chính lượt thi sau khi hoàn tất chấm và lưu. Sửa ngân hàng sau đó không làm sai phần xem lại. Khi nối tới Server cũ, Client vẫn hiển thị trạng thái và ký hiệu đáp án, đồng thời ghi rõ chưa có nội dung phương án; không tự đoán từ ngân hàng hiện tại. Không cần thay schema SQL cho phần nâng cấp này.

## Kịch bản trình diễn

1. Mở Server DEMO và hai Client với hai mã sinh viên thử nghiệm khác nhau.
2. Trên Server, thêm một câu vào chủ đề mẫu; sửa rồi ngừng câu tự tạo. Giải thích câu hoạt động và câu đã ngừng.
3. Client chọn chủ đề đủ câu và bắt đầu. Server gửi thông báo; lựa chọn và đồng hồ Client giữ nguyên.
4. Làm gián đoạn kết nối thử nghiệm, giữ các tiến trình chạy rồi phục hồi mạng. Server vẫn tính giờ, Client nhận lại trạng thái.
5. Hoàn tất bài; lọc theo tên/điểm, sắp xếp, xuất CSV và kiểm tra tiếng Việt/thứ tự hàng.
6. Nếu demo SQL, chạy migration và đối chiếu bảng bằng `03_verify.sql`; không dùng DEMO làm bằng chứng lưu SQL.

Kết quả kiểm thử thực chạy ở [VERIFICATION.md](VERIFICATION.md). Chỉ ngắt kết nối thử nghiệm của nhóm, tránh ảnh hưởng các phiên khác.
