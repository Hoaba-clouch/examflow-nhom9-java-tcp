# ExamFlow — Thi trắc nghiệm TCP

Đồ án Nhóm 9, Đề tài 2: Java Swing → Java TCP Server → SQL Server. Bài thi có10 câu, tối đa30 giây mỗi câu; Server chốt thời hạn, chấm điểm và lưu dữ liệu. Bản hiện tại: **1.4.2**.

## Chức năng mới1.4

- Server gửi thông báo chung qua TCP; Client nhận trên thanh cố định, không bị che câu hoặc đặt lại đồng hồ.
- Tìm bảng điểm theo mã/tên không phân biệt dấu, lọc điểm và xuất CSV theo đúng hàng/thứ tự đang hiển thị.
- Quản lý ngân hàng trên Server: thêm, sửa, ngừng/kích hoạt câu; SQL có kết nối quản trị riêng, DEMO dùng chung RAM.
- Chọn đề theo chủ đề đủ ít nhất10câu; bộ mẫu có hai chủ đề15câu. Server vẫn chọn10câu không trùng,30giây/câu.
- Tự nối lại sau rớt TCP bằng token trong bộ nhớ. Server vẫn tính giờ khi Client offline; nối lại lấy câu với hạn cũ hoặc kết quả đã hoàn tất.
- Xem lại bài thi có đủ nội dung A–D, nhãn Đúng/Sai/Bỏ trống/Hết giờ, đánh dấu đáp án đã chọn và đáp án đúng; lọc nhanh những câu cần xem lại. Cần cả Client và Server 1.4.2 để nhận đủ nội dung phương án.
- Ngân hàng câu hỏi mở trong khung modal Marlo bo góc, có nền phủ và chuyển động mở/đóng; cấu hình SQL và xác nhận bỏ thay đổi dùng cùng kiểu khung. Tùy chọn giảm chuyển động vẫn được tôn trọng.

Xem [hướng dẫn thao tác và giới hạn nối lại](docs/NANG_CAP_1_4.md). **CSDL đã tạo bằng bản cũ cần chạy `database/04_upgrade.sql`** trước khi mở bản1.4. Khôi phục không áp dụng sau khi khởi động lại Server/Client; không có TLS cho Socket ứng dụng.

## Tải về và chạy DEMO trên máy mới

Cần Windows có giao diện đồ họa và **JDK17 trở lên**. Kiểm tra `java -version` và `javac -version` đều chạy được; không bắt buộc có Maven, SQL Server hoặc Python để thử DEMO.

```powershell
git clone https://github.com/Hoaba-clouch/examflow-nhom9-java-tcp.git
cd examflow-nhom9-java-tcp
.\CHAY_DEMO.cmd
```

Hoặc tải **Code → Download ZIP**, giải nén toàn bộ rồi mở `CHAY_DEMO.cmd`. Lần đầu script tự biên dịch cả Client/Server bằng JDK. Thư mục và tên file có dấu/khoảng trắng được hỗ trợ.

DEMO mở Server và Client ở cổng5000. Nếu Server chưa khởi động, chọn **Khởi động**; Client nhập `localhost`, cổng`5000` rồi kết nối, nhập thông tin sinh viên và làm bài. DEMO dùng bộ nhớ, không yêu cầu SQL và không lưu lại kết quả sau khi tắt Server.

## Dùng SQL Server để lưu kết quả

1. Cài SQL Server, bật TCP/IP và xác định cổng lắng nghe (thường1433). Mở công cụ quản trị bằng tài khoản có quyền tạo CSDL.
2. Chạy `database/01_schema.sql` rồi `database/02_seed.sql` để tạo `QuizTcpNhom9` và30 câu mẫu. Không dùng dữ liệu sinh viên thật để thử.
3. Tại thư mục project, tải JDBC từ bản phát hành Microsoft:

   ```powershell
   powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/setup-jdbc.ps1
   ```

4. Mở `CHAY_SERVER.cmd`, chọn chế độ SQL Server và khởi động. Mở `CHAY_CLIENT.cmd`, kết nối tới máy Java Server, sau đó nhập cấu hình SQL của mình.

SQL ở máy khác được truy cập từ **máy Java Server**. Windows Authentication sử dụng tài khoản đang chạy Java Server; SQL Authentication yêu cầu login được SQL Server cấp quyền. Không có mật khẩu dùng chung được cài sẵn.

### Ví dụ cấu hình SQL đã kiểm chứng

1. Mở **CHAY_SERVER.cmd**. Cửa sổ Server tự khởi động ở cổng **5000**, chế độ **SQL Server**.
2. Mở **CHAY_CLIENT.cmd**. Nhập Server **localhost**, cổng **5000**, chọn kết nối.
3. Ở cấu hình SQL, nhập **localhost**, cổng **1433**, database **QuizTcpNhom9**. Máy hiện tại dùng Windows Authentication nên chọn **Đăng nhập Windows**; ứng dụng sẽ dùng tài khoản chạy Java Server. Tùy chọn tin chứng chỉ tự ký chỉ phục vụ môi trường thực hành nội bộ.
4. Nhập họ tên, mã sinh viên và số điện thoại, sau đó bắt đầu thi.
5. Chọn A/B/C/D rồi xác nhận, hoặc bỏ qua. Mỗi câu tối đa **30 giây**. Hết giờ Server tự chuyển câu. Sau 10 câu, xem điểm và chi tiết đáp án.

Nếu Server chưa bật hoặc sai cổng, Client báo lỗi và cho thử lại. Chạy nhiều cửa sổ Client để thử nhiều sinh viên độc lập. Khi chạy trên máy khác hoặc LAN, dùng IP máy Java Server ở màn hình đầu; địa chỉ SQL ở màn hình sau được hiểu từ máy Java Server.

**Giao diện hiện tại:** nút **Tối / Sáng** ở thanh trên mở vòng tròn đổi màu từ tâm nút; **Xem hiệu ứng** phát lại tiêu đề, thẻ nội dung và sidebar theo yêu cầu. Navbar có một nền chọn chung co giãn giữa các mục. Các thông số được đối chiếu từ mã CSS/GSAP của Marlo và chuyển sang Swing/Java2D; font được đóng gói sẵn, có bổ sung glyph tiếng Việt. Xem [thông số và nguồn đối chiếu](docs/MOTION.md). Cửa sổ bản mới có hậu tố **Marlo 1.4.2** để phân biệt với bản cũ còn mở.

Từ bản1.2.2, chữ giữ nguyên cỡ, độ tương phản và cách vẽ khi chuyển động; hiệu ứng trượt theo pixel vật lý thay cho việc thu/phóng hoặc xoay chữ. Hiệu ứng nhấn chỉ co giãn phần nền nút. Ảnh chuyển cảnh và sáng/tối được chụp ở độ phân giải DPI thật của màn hình, tránh ảnh1× bị kéo lớn ở125/150/200%.

Bản1.2.3 sửa lỗi thẻ kết quả bị vẽ lặp lên tiêu đề, phần điều khiển và thống kê khi chuyển menu hoặc phát lại hiệu ứng. Các lớp chuyển động dùng cách vẽ trực tiếp có kiểm soát bộ đệm lồng nhau của Swing; giữ nguyên cách vẽ chữ rõ nét của bản trước.

Bản1.3.0 dùng modal Marlo chung cho hướng dẫn và xác nhận ở cả Client/Server: khung520px, bo26px, nền phủ theo sáng/tối, hiệu ứng mở500ms và đóng200ms. Nút hành động, nút đóng, Escape và bấm nền đều chờ hiệu ứng đóng hoàn tất; hủy xác nhận giữ nguyên bài thi đang chạy. Chọn **Giảm chuyển động** để mở/đóng ngay. Xem [thông số modal](docs/MODALS.md).

Bản1.3.1 sửa chữ của nút đang bị khóa ở giao diện sáng/tối, gồm **Khởi động** và **Xác nhận đáp án**. Màu chữ được chọn theo nền thực tế của nút; trạng thái khóa vẫn chặn thao tác. Bóng đổ modal được dùng lại theo kích thước/theme, và phần rỗng của bóng chỉ tính một lần để giảm công việc mỗi khung hình. Chữ modal tiếp tục được vẽ ở DPI gốc trong cả hiệu ứng mở và đóng.

Bản1.3.2 rà soát luồng kết nối/thi và vận hành: giữ kết quả đã nhận trước khi mạng đóng, đồng bộ quy tắc nhập sinh viên, dừng Server an toàn, dọn tài nguyên, sửa sắp xếp bảng điểm/thời gian và tăng thông tin hỗ trợ truy cập. Đã chạy lại toàn bộ10 bộ kiểm tra ứng dụng và3 nhóm SQL thật; chi tiết ở docs/VERIFICATION.md.

Bản1.3.3 giữ nguyên tiêu đề và trang phòng thi khi chuyển giữa các câu trong cùng lượt: sidebar, khung đồng hồ và bảng tiến độ giữ vị trí; chỉ nội dung thời gian/tiến độ được cập nhật. Thẻ câu hỏi mới trượt nhẹ từ6px về0 trong160ms, không mờ dần, thu/phóng hay xuất hiện lần lượt; **Giảm chuyển động** thay thẻ ngay. Thao tác còn nằm trong hàng đợi của câu cũ không thể chọn hoặc nộp câu mới. Dashboard Server có bảng điểm dễ đọc hơn và bộ chọn nguồn dữ liệu bo góc theo màu sáng/tối; thay đổi này chỉ áp dụng cho các thành phần liên quan, giữ bố cục và font Marlo hiện có.

**CHAY_DEMO.cmd** mở Server DEMO và Client để luyện thử không cần CSDL. DEMO được ghi rõ trên giao diện, dữ liệu chỉ ở bộ nhớ và mất khi tắt Server; đây không phải chế độ lưu SQL. Đóng Server đang giữ cổng5000 trước khi mở Server khác cùng cổng.

## Build và kiểm tra

Cần **JDK17 trở lên**, lệnh java/javac/jar trong PATH. Máy phát triển đã dùng JDK23, mã được biên dịch với --release17. Không bắt buộc cài Maven để chạy các script dưới đây.

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/build.ps1 -Test
```

Build tạo dist/ExamFlow-client-1.4.2.jar và dist/ExamFlow-server-1.4.2.jar. Các kiểm thử TCP và Swing chạy với kho DEMO; mô phỏng lỗi JDBC không phải SQL thật. Kiểm thử SQL độc lập được mô tả trong docs/VERIFICATION.md.

Để xem log console của Server:

```powershell
java '-Dfile.encoding=UTF-8' '-Djava.library.path=lib/native' -cp "dist/ExamFlow-server-1.4.2.jar;lib/*" vn.nhom9.quiz.server.ServerMain --headless --port 5000
```

Để thay cổng cho dashboard Server:

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/run.ps1 -Mode Server -Port 5001
```

Client phải nhập cùng cổng đã chọn. Cấu trúc pom.xml hỗ trợ mở dự án bằng IDE/Maven; các script JDK là đường build đã kiểm tra tại máy này.

## CSDL trên máy khác

- Bật TCP/IP của SQL Server, xác định cổng đang lắng nghe.
- Chạy database/01_schema.sql rồi database/02_seed.sql bằng tài khoản có quyền tạo CSDL. Script không drop/truncate dữ liệu và không nhân đôi câu hỏi khi chạy lại.
- Chạy scripts/setup-jdbc.ps1 nếu thư mục lib chưa có driver. Script tải Microsoft JDBC13.2.0 từ bản phát hành chính thức, kiểm tra SHA256 nếu metadata cung cấp digest; hỗ trợ Windows native authentication x64.
- Với SQL Authentication, dùng username/password SQL hợp lệ và chọn đúng chế độ xác thực. Với Windows Authentication, tài khoản chạy **Java Server** phải được cấp quyền CSDL. Thư viện native cần khớp kiến trúc JVM.
- Các file lib là thư viện bên thứ ba; giữ thông tin giấy phép đi kèm khi phân phối.

Xem [hướng dẫn CSDL](docs/DATABASE.md) và [môi trường đã cấu hình](docs/ENVIRONMENT.md).

## Cấu trúc và tài liệu

| Thư mục | Trách nhiệm |
| --- | --- |
| common | Message, Wire, các record dữ liệu và thành phần Swing dùng chung |
| client | Kết nối TCP, một reader nền, giao diện Client và chuyển động |
| server | accept/ClientHandler, thời hạn câu hỏi, chấm điểm, JDBC, dashboard |
| database | Schema, 30 câu hỏi mẫu và truy vấn kiểm tra |
| tests | Kiểm thử TCP và SQL |
| scripts | Build, tải JDBC và chạy ứng dụng |
| docs | Giao thức, kiểm chứng, sơ đồ thực nghiệm và hướng dẫn bảo vệ |

Đọc [đặc tả giao thức](docs/PROTOCOL.md), [giải thích để bảo vệ](docs/BAO_VE.md), và [kế hoạch](KE_HOACH_DO_AN.md).

## Xem giao diện

Ảnh phòng thi dưới đây là preview có gắn nhãn; ảnh kết quả dashboard lấy từ lượt DEMO qua TCP thực tế.

![Kết nối Client](docs/screenshots/01-ket-noi.png)
![Phòng thi](docs/screenshots/02-phong-thi.png)
![Dashboard và kết quả](docs/screenshots/03-may-chu.png)

Hiệu ứng được ghi từ các khung hình Swing thật:

![Đổi sáng tối bằng vòng tròn](docs/screenshots/04-sang-toi.gif)
![Hiệu ứng xuất hiện](docs/screenshots/05-xuat-hien.gif)

Modal hướng dẫn mở và đóng trên cửa sổ Server thật; ảnh GIF giữ độ phân giải pixel của vùng modal:

![Modal Marlo mở và đóng — bản1.3.1](docs/screenshots/17-modal-1.3.1-light.gif)

Phòng thi bản1.3.3: ảnh UI QA được cắt từ cửa sổ Client của lượt DEMO qua TCP thật, tại câu2; giữ nguyên pixel gốc và bỏ vùng địa chỉ kết nối. Tiêu đề và khung đồng hồ giữ nguyên khi thẻ câu hỏi thay đổi. Ảnh tĩnh kiểm tra bố cục; thời lượng và phạm vi chuyển động được kiểm tra riêng bằng `QuestionTransitionChecks`.

![Câu2 với tiêu đề và khung đồng hồ cố định — bản1.3.3](docs/screenshots/21-question-transition.png)

Hai ảnh dưới là **UI QA**: bảng dùng hai dòng kết quả giả do fixture tạo để kiểm tra trình bày, không phải dữ liệu sinh viên hay bằng chứng lưu SQL. Bộ chọn nguồn dữ liệu cũng được chụp khi Server chưa khởi động; ảnh không xác nhận kết nối SQL.

![Trích bảng kết quả tối với hai dòng dữ liệu UI QA — bản1.3.3](docs/screenshots/19-server-table-dark.png)
![Bộ chọn SQL Server hoặc DEMO ở giao diện sáng — UI QA bản1.3.3](docs/screenshots/20-source-selector-light.png)

Bộ kiểm thử gồm TCP, vòng đời kết nối, Swing, xuất hiện, navbar, sáng/tối, modal mở/đóng, chuyển câu và đối chiếu pixel chữ đang chuyển động với chữ đứng yên ở100/125/150/200% DPI. Kiểm tra chuyển câu còn bao gồm bỏ qua, nộp đáp án, hết30giây do Server chốt, giảm chuyển động và thao tác cũ trong hàng đợi. Ba nhóm SQL thật của bản1.3.2 đã được chạy lại ngày02/12/2026. Chi tiết và giới hạn xác nhận ở [VERIFICATION.md](docs/VERIFICATION.md).

Đóng gói source, thư viện, script, tài liệu và JAR thành release/ExamFlow-Nhom9.zip:

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/package.ps1
```

## Phạm vi và giới hạn

- Đủ luồng kết nối Server → cấu hình SQL → sinh viên → 10câu/30giây → chấm và lưu kết quả.
- Server là bên chốt hạn và điểm; Client không nhận khóa đáp án trước khi kết thúc bài.
- Lưu snapshot đề lúc bắt đầu và cập nhật sau từng câu. Client1.4 bật nối lại trong vòng đời tiến trình: rớt TCP vẫn chạy giờ; thoát có chủ ý hủy phiên theo khả năng của mạng. Không khôi phục sau Server/Client restart. Mất điện/tắt cưỡng bức Server có thể để lại IN_PROGRESS cần đối soát.
- Dashboard hiển thị các phiên và kết quả của tiến trình Server hiện tại; lịch sử lâu dài nằm trong SQL Server, không giả lập lịch sử sau khi khởi động lại.
- Hiệu ứng gồm tiêu đề hiện từng ký tự, thẻ xuất hiện lần lượt khi vào trang, chuyển trang, navbar co giãn, phản hồi nhấn nút và đổi sáng/tối lan tròn450ms. Khi sang câu tiếp theo, chỉ thẻ câu hỏi trượt nhẹ6px/160ms; không phát lại tiêu đề hoặc chuyển cả trang. Có tùy chọn giảm chuyển động; việc phát hiệu ứng không đặt lại câu hỏi hoặc thời hạn thi.
- Kết nối JDBC bật mã hóa. Kênh Socket Client–Java Server ở bản này chưa có TLS; chỉ dùng dữ liệu/tài khoản thực hành trong môi trường tin cậy. TLS/JSSE là mốc mở rộng, không tuyên bố đã triển khai.
- Báo cáo PDF, slide PPTX và video thuyết trình chưa phải các file đã tạo; docs/BAO_VE.md là tài liệu kỹ thuật và kịch bản để chuẩn bị các sản phẩm đó.

Tài liệu buổi học/đề bài gốc, bản build, thư viện tải về và cấu hình riêng không được commit. Thông tin font và thành phần tham khảo nằm trong [NOTICE.md](NOTICE.md).
