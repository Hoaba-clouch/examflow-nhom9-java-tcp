# Giao thức ExamFlow TCP — phiên bản1

Hai phía dùng DataInputStream/DataOutputStream. Mỗi Socket có một reader; toàn bộ thao tác ghi một thông điệp được đồng bộ trên DataOutputStream, gồm cả flush.

## Khung thông điệp

1. writeUTF(type): tên lệnh ASCII viết hoa và dấu gạch dưới, 2–40 ký tự.
2. writeLong(requestId): Client dùng số dương tăng dần, Server phản hồi cùng mã; thông báo đẩy dùng0.
3. writeInt(fieldCount): 0–256.
4. Lặp fieldCount lần writeUTF(value): mỗi giá trị tối đa12000 Java chars. Đây là định dạng modified UTF-8 của Data Streams.

Giá trị số trong phần fields được chuyển thành chuỗi và parse có kiểm tra; envelope giữ kiểu UTF/long/int. Không dùng ObjectStream hoặc Reader khác trên cùng Socket. Giới hạn được kiểm tra trước khi ghi, và khi đọc.

## Lệnh Client

| Lệnh | fields theo đúng thứ tự | Phản hồi |
| --- | --- | --- |
| CMD_HELLO | Không có | OK: SERVER,1,ExamFlow,SQL_SERVER hoặc DEMO,serverEpochMillis (tùy chọn) |
| CMD_SQL_CONFIG | host,port,database,user,password,trustCertificate; authMode tùy chọn SQL/WINDOWS | OK: DATABASE,description,storageMode |
| CMD_STUDENT_INFO | id,fullName,phone | OK: STUDENT,id |
| CMD_START_EXAM | Không có | CMD_QUESTION với mã yêu cầu này |
| CMD_SUBMIT_ANSWER | attemptId,questionId,selected (A–D hoặc rỗng) | CMD_ANSWER_ACK: accepted,message; sau đó đẩy câu tiếp hoặc kết quả |
| CMD_PING | Không có | OK: PONG |
| CMD_QUIT | Không có | OK: BYE rồi đóng kết nối |

Trình tự: HELLO → SQL_CONFIG → STUDENT_INFO → START_EXAM. Có thể thi lại sau khi hoàn tất; không thay cấu hình/sinh viên khi bài đang diễn ra. SQL_CONFIG mặc định authMode=SQL khi chỉ có6trường. WINDOWS dùng tài khoản máy chạy Java Server, không dùng tài khoản Windows của Client ở xa.

## Sự kiện Server

CMD_QUESTION có **11trường**: attemptId,number,total,questionId,text,a,b,c,d,deadlineEpochMillis,durationSeconds. Không có đáp án đúng. Câu đầu phản hồi START; các câu sau có requestId0. Server dùng nanoTime để xét hạn; epoch milliseconds giúp Client hiển thị đồng hồ. Máy demo/LAN cần đồng bộ giờ hệ thống; Server vẫn là bên quyết định nhận hay từ chối đáp án.

CMD_RESULT có13trường đầu: attemptId,studentId,fullName,phone,correct,incorrect,skipped,total,score,startedAt,finishedAt,storageMode,reviewCount. Sau đó mỗi câu có6trường: number,questionText,selected,correctAnswer,correct,timedOut. Chỉ gửi sau khi chấm và ghi kết quả thành công. Các cờ boolean ghi true/false; thời gian là epoch milliseconds.

ERROR có2trường: code,message. Mã phản hồi cùng request khi có yêu cầu; lỗi từ bộ đếm giờ dùng requestId0. Lỗi frame không hợp lệ có thể đóng kết nối, listener vẫn phục vụ Client khác. Không đưa chuỗi kết nối hoặc mật khẩu vào lỗi gửi Client.

## Chống chốt hai lần

Client gửi mã lượt và mã câu hiện tại. Handler kiểm tra chúng trước khi tác động trạng thái. Handler và tác vụ hết giờ cùng giữ khóa phiên khi chốt; chỉ một bên ghi nhận câu đó. ACK từ câu cũ không được thay trạng thái điều khiển của câu mới. CSDL cập nhật câu có trạng thái PENDING trong transaction.
