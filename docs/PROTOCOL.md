# Giao thức ExamFlow TCP — envelope phiên bản1, mở rộng ứng dụng1.4

Hai phía dùng DataInputStream/DataOutputStream. Mỗi Socket có một reader; toàn bộ thao tác ghi một thông điệp được đồng bộ trên DataOutputStream, gồm cả flush. Server1.4 có thêm writer nền và hàng đợi hữu hạn riêng cho từng kết nối. TCP là dòng byte: flush không tạo ranh giới gói TCP hoặc xác nhận giao dịch nghiệp vụ.

## Khung thông điệp

1. writeUTF(type): tên lệnh ASCII viết hoa và dấu gạch dưới, 2–40 ký tự.
2. writeLong(requestId): Client dùng số dương tăng dần, Server phản hồi cùng mã; thông báo đẩy dùng0.
3. writeInt(fieldCount): 0–256.
4. Lặp fieldCount lần writeUTF(value): mỗi giá trị tối đa12000 Java chars. Đây là định dạng modified UTF-8 của Data Streams.

Giá trị số trong phần fields được chuyển thành chuỗi và parse có kiểm tra; envelope giữ kiểu UTF/long/int. Không dùng ObjectStream hoặc Reader khác trên cùng Socket. Giới hạn được kiểm tra trước khi ghi, và khi đọc.

## Lệnh Client

| Lệnh | fields theo đúng thứ tự | Phản hồi |
| --- | --- | --- |
| CMD_HELLO | Không có, một trường RESUME, hoặc hai trường RESUME,REVIEW_OPTIONS | OK: SERVER,1,ExamFlow,SQL_SERVER hoặc DEMO |
| CMD_SQL_CONFIG | host,port,database,user,password,trustCertificate; authMode tùy chọn SQL/WINDOWS | OK: DATABASE,description,storageMode |
| CMD_STUDENT_INFO | id,fullName,phone | OK: STUDENT,id |
| CMD_TOPICS | Không có; cần cấu hình nguồn dữ liệu | CMD_TOPICS: các cặp tên chủ đề,số câu hoạt động |
| CMD_START_EXAM | Không có hoặc tên chủ đề | Nếu bật RESUME: CMD_SESSION; sau đó CMD_QUESTION với mã yêu cầu START |
| CMD_SUBMIT_ANSWER | attemptId,questionId,selected (A–D hoặc rỗng) | CMD_ANSWER_ACK: accepted,message; sau đó đẩy câu tiếp hoặc kết quả |
| CMD_PING | Không có | OK: PONG |
| CMD_RESUME | attemptId,token; sau HELLO RESUME | CMD_RESUMED rồi câu hiện tại hoặc kết quả |
| CMD_ABANDON | Không có | Hủy lượt đang gắn, OK: ABANDONED; giữ Socket |
| CMD_QUIT | Không có | Hủy lượt đang gắn, OK: BYE rồi đóng kết nối |

Trình tự: HELLO → SQL_CONFIG → STUDENT_INFO → START_EXAM. Có thể thi lại sau khi hoàn tất; không thay cấu hình/sinh viên khi bài đang diễn ra. SQL_CONFIG mặc định authMode=SQL khi chỉ có6trường. WINDOWS dùng tài khoản máy chạy Java Server, không dùng tài khoản Windows của Client ở xa.

## Sự kiện Server

CMD_QUESTION có **11trường**: attemptId,number,total,questionId,text,a,b,c,d,deadlineEpochMillis,durationSeconds. Không có đáp án đúng. Câu đầu phản hồi START; các câu sau có requestId0. Server dùng nanoTime để xét hạn; epoch milliseconds giúp Client hiển thị đồng hồ. Máy demo/LAN cần đồng bộ giờ hệ thống; Server vẫn là bên quyết định nhận hay từ chối đáp án.

CMD_RESULT có13trường đầu: attemptId,studentId,fullName,phone,correct,incorrect,skipped,total,score,startedAt,finishedAt,storageMode,reviewCount. Sau đó mỗi câu có6trường: number,questionText,selected,correctAnswer,correct,timedOut. Chỉ gửi sau khi chấm và ghi kết quả thành công. Các cờ boolean ghi true/false; thời gian là epoch milliseconds.

Từ ứng dụng 1.4.2, transport đã chọn `HELLO RESUME,REVIEW_OPTIONS` nhận thêm phần đuôi: marker `REVIEW_OPTIONS_V1`, sau đó bốn nội dung A,B,C,D cho từng câu theo thứ tự review. Prefix 13+6×reviewCount không thay đổi. Với 10 câu có đầy đủ snapshot, frame mới có 114 trường; transport cũ vẫn nhận 73 trường. Parser chỉ chấp nhận frame cũ hoặc phần đuôi đầy đủ, đúng marker; không gửi thông tin nửa chừng hoặc tự đoán phương án còn thiếu.

Phương án được lấy từ snapshot của Attempt, kể cả khi ngân hàng đã bị sửa hoặc kết quả được gửi lại sau nối mạng. Transport khôi phục tự thương lượng capability; token không tự cho phép Client cũ nhận định dạng mới. Client 1.4.2 gặp Server cũ từ chối capability bằng `INVALID_INPUT` chỉ thử lại một lần với `HELLO RESUME`, giữ nguyên hạn chờ bắt tay 8 giây. Không gửi đáp án đúng trong `CMD_QUESTION`.

ERROR có2trường: code,message. Mã phản hồi cùng request khi có yêu cầu; lỗi từ bộ đếm giờ dùng requestId0. Lỗi frame không hợp lệ có thể đóng kết nối, listener vẫn phục vụ Client khác. Không đưa chuỗi kết nối hoặc mật khẩu vào lỗi gửi Client.

`DATABASE_ERROR` và `SESSION_ERROR` là lỗi kết thúc lượt hiện tại ở Client: dừng đồng hồ, xóa thông tin nối lại trong RAM và cho người dùng cấu hình lại. `SESSION_ERROR` cũng bao phủ lỗi bất ngờ của repository/tác vụ hết giờ; Server hủy lượt và dọn tài nguyên thay vì tiếp tục chấm trên trạng thái không an toàn.

## Chống chốt hai lần

Client gửi mã lượt và mã câu hiện tại. Handler kiểm tra chúng trước khi tác động trạng thái. Handler và tác vụ hết giờ cùng giữ khóa phiên khi chốt; chỉ một bên ghi nhận câu đó. ACK từ câu cũ không được thay trạng thái điều khiển của câu mới. CSDL cập nhật câu có trạng thái PENDING trong transaction.

## Các sự kiện bổ sung1.4

- CMD_SESSION: 2trường attemptId,token; requestId0, trước câu đầu và chỉ khi Client chọn HELLO RESUME. Token32byte ngẫu nhiên, biểu diễn64ký tự hex, không ghi log.
- CMD_TOPICS: các cặp tên chủ đề,số câu đang hoạt động, tối đa128chủ đề trong một frame. Client chỉ hiện chủ đề có ít nhất10câu; Server kiểm tra lại lúc START. Không chủ đề nghĩa là toàn ngân hàng. Không tự lấy DEMO thay SQL lỗi.
- CMD_NOTICE: 3trường UUID,epochMillis,nội dung1–1000ký tự; requestId0. Cho xuống dòng LF, không cho ký tự điều khiển khác. Gửi đến kết nối đã bắt tay, không có lịch sử gửi bù cho Client offline hay xác nhận đã đọc.
- CMD_RESUMED: 5trường attemptId,studentId,fullName,phone,storageMode; cùng requestId của RESUME. Tiếp theo gửi CMD_QUESTION mã0 với deadline cũ hoặc CMD_RESULT đã hoàn thành. Không gửi lại mật khẩu SQL.
- ERROR khôi phục dùng RESUME_INVALID, RESUME_ACTIVE, RESUME_EXPIRED; kho phiên đầy dùng SERVER_BUSY.

Quản trị ngân hàng là giao diện cục bộ trên Server. Không có lệnh TCP từ thí sinh để xem/sửa khóa đáp án.

## Vòng đời Attempt và kết nối

Server1.4 tách Attempt (bộ câu hỏi snapshot, sinh viên, review, repository và deadline) khỏi ClientHandler (Socket/reader/writer). Chốt câu và timeout cùng khóa Attempt. Đứt TCP của Client bật RESUME chỉ tách transport; timer vẫn chốt câu hết hạn và đi tiếp. RESUME xác minh token và chỉ cho một kết nối hoạt động; không gia hạn câu, không chốt lại câu đã lưu.

Kho tối đa1000lượt; kết quả giữ tối đa15phút để gửi lại, có thể loại kết quả cũ khi đầy. Đóng Server hủy bài hoạt động và dọn tài nguyên. Client cũ không bật RESUME giữ hành vi ngắt mạng thì đánh dấu gián đoạn. Nối lại sau bài đã hoàn tất chỉ phục hồi kết quả; cần cấu hình nguồn dữ liệu lại để bắt đầu lượt mới trên kết nối đó.

Mỗi writer có hàng đợi64frame. Hàng đợi đầy hoặc ghi kẹt khoảng3giây (bảo trì kiểm tra mỗi giây) sẽ đóng transport, không chặn writer Client khác hoặc cộng thêm thời gian. Xếp hàng thành công không phải xác nhận đã nhận/đọc. Client1.4 PING khoảng4giây, không phản hồi khoảng20giây thì thử nối lại; các mốc hiển thị còn phụ thuộc EDT/OS lên lịch.

Client còn có hạn chờ bắt tay HELLO/RESUME 8 giây sau khi TCP kết nối thành công, để không mắc kẹt khi peer nhận Socket nhưng im lặng. Hạn này tách khỏi timeout tạo kết nối 3 giây và hạn 30 giây của câu thi; các Timer đều được dọn khi kết nối bị thay/đóng hoặc cửa sổ dispose.

Khôi phục chỉ trong vòng đời tiến trình, không phục hồi sau Server restart hay Client mất token. Socket ứng dụng chưa có TLS; mã hóa JDBC không bảo vệ thay đoạn Client → Java Server.
