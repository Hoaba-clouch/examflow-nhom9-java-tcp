# Báo cáo rà soát ExamFlow — lỗi cần sửa theo mức độ ưu tiên

**Ngày rà soát:** 04/12/2026  
**Phạm vi:** mã nguồn Client/Server/common, giao thức TCP, SQL, launcher/build, tài liệu, test và giao diện Swing đang chạy.  
**Mục tiêu:** liệt kê lỗi có bằng chứng, nguyên nhân, ảnh hưởng và thứ tự nên xử lý. Báo cáo này chỉ thêm tài liệu; không sửa mã ứng dụng.

## Kết luận nhanh

Luồng thi DEMO khởi động được và các kiểm tra chức năng chính không cho thấy lỗi chấm điểm hay sai hợp đồng 10 câu/30 giây: deadline và điểm do Server quyết định. Tuy vậy, có ba rủi ro cần xử lý trước khi dùng thật: giao diện bị cắt trên màn hình 1280×720 ở 150% DPI, kênh Client–Server truyền thông tin không mã hóa, và danh tính thí sinh do Client tự khai nên không đủ tin cậy cho điểm số chính thức.

Lệnh build tạo được JAR và chạy gần hết bộ kiểm tra. Lượt full suite kết thúc với mã lỗi vì một phép so ảnh modal; chạy riêng lại ModalChecks thì cả 114 kiểm tra đều pass. Chi tiết nằm ở cuối báo cáo.

## Danh sách ưu tiên

| Ưu tiên | Lỗi | Ảnh hưởng chính |
| --- | --- | --- |
| **P1** | Bố cục tràn màn hình ở 1280×720, 150% DPI | Một phần form, nút và cột nội dung bị khuất; không thể dùng đầy đủ Client/Server trên cấu hình này. |
| **P1** | TCP Client–Server không có TLS; mật khẩu SQL đi qua kênh này | Người quan sát được lưu lượng LAN có thể đọc mật khẩu SQL, PII, câu trả lời và kết quả. |
| **P1 nếu chấm thi thật** | Không xác thực danh tính thí sinh hoặc quyền dự thi | Có thể giả mạo mã sinh viên, sửa thông tin và tạo lượt thi/điểm không được phép. |
| **P2** | Socket nhàn rỗi không hết hạn, trong khi Server giới hạn 100 kết nối | Kết nối bỏ không có thể giữ chỗ và làm Client hợp lệ bị từ chối. |
| **P2** | Client có thể chờ vô hạn khi TCP vẫn mở nhưng Server không trả lời | Nút thao tác bị khóa hoặc bài thi đứng ở 0 giây mà không có lối thoát rõ ràng. |
| **P2** | Hướng dẫn nhanh gọi launcher không tồn tại trong working tree | Người tải repo làm theo README không chạy được lệnh DEMO/SQL được ghi trong hướng dẫn. |
| **P2** | Thông báo lỗi dài có thể bị cắt | Người dùng có thể không đọc hết hướng dẫn khắc phục lỗi kết nối/CSDL. |
| **P2** | README có liên kết kế hoạch bị hỏng | Người đọc không mở được tài liệu kế hoạch từ README. |
| **P3 / kiểm thử** | Một kiểm tra ảnh modal nhạy với trạng thái hover | Full suite có thể fail giả dù giao diện modal hoạt động bình thường. |
| **P3 / hiếm** | Lỗi sau COMMIT có thể để lại lượt SQL IN_PROGRESS | Nếu JDBC báo lỗi lúc phục hồi auto-commit sau khi commit thành công, bộ nhớ Server và trạng thái DB có thể lệch. |

## P1 — Bố cục không thích ứng với màn hình và DPI

**Bằng chứng:** mở DEMO thật ở màn hình 1280×720, DPI cửa sổ 144 (Windows 150%). Cả hai cửa sổ có kích thước native 1297×737, lớn hơn vùng desktop. Ảnh chụp cho thấy form Client bị cắt ở cột phải; trên Server, hàng điều khiển và các khối nội dung cũng chạy ra ngoài mép phải. Ảnh được lưu tại .build/audit-demo/16532.png (Client) và .build/audit-demo/17260.png (Server); .build được Git bỏ qua.

**Nguyên nhân:** Client và Server đặt kích thước ban đầu 1320×880 và kích thước tối thiểu 1040×720 logical px (ClientWindow.java:56, ServerWindow.java:79). Trên màn hình 1280×720 ở 150%, vùng làm việc tương đương chỉ khoảng 853×480 logical px. Cấu trúc hai cột và các thành phần có kích thước cố định vẫn giữ nguyên; Client còn tắt cuộn ngang (ClientWindow.java:62). Cửa sổ bị hệ điều hành ép vừa desktop nhưng bố cục con không tự xếp lại, nên phần bên phải và dưới màn hình mất khỏi vùng nhìn thấy.

**Ảnh hưởng:** trên cấu hình này, thí sinh có thể không nhìn thấy trọn form hoặc nút; người vận hành không thấy trọn điều khiển Server. Đây là lỗi sử dụng trực tiếp, không chỉ là sai khác thẩm mỹ.

**Cách sửa:** tính kích thước cửa sổ theo vùng làm việc và DPI thật; khi chiều rộng không đủ thì đổi hai cột thành xếp dọc, cho cuộn dọc phù hợp và không để nội dung/nút chính ra ngoài viewport. Kiểm tra native tại 1280×720, 150% DPI, đồng thời thử 100%, 125% và cửa sổ nhỏ hơn. Giữ nguyên phong cách Marlo và chỉ thay đổi bố cục co giãn.

## P1 — Mật khẩu SQL và dữ liệu thi truyền trên TCP không mã hóa

**Bằng chứng mã nguồn:** Client dùng Socket thông thường (client/src/main/java/vn/nhom9/quiz/client/ClientConnection.java:29-36), gửi trường cấu hình bằng Wire.write (common/src/main/java/vn/nhom9/quiz/common/Wire.java:31-46), và đưa mật khẩu vào lệnh CMD_SQL_CONFIG (client/src/main/java/vn/nhom9/quiz/client/ClientWindow.java:253). Server nhận các trường đó làm thông tin kết nối JDBC (server/src/main/java/vn/nhom9/quiz/server/ExamServer.java:148-165). README và tài liệu CSDL cũng đã ghi rõ Socket hiện chưa có TLS.

**Nguyên nhân:** chỉ kết nối JDBC từ Java Server tới SQL Server được cấu hình mã hóa; kênh Client tới Java Server vẫn là frame TCP dạng rõ. Mật khẩu còn được chuyển từ char[] sang String bất biến trước khi gửi.

**Ảnh hưởng:** trên LAN không tin cậy, người có thể nghe lén lưu lượng có khả năng lấy mật khẩu SQL, họ tên/số điện thoại, nội dung trả lời và kết quả. Đây là giới hạn bảo mật đã được tài liệu nhắc tới, nhưng cần được xử lý trước khi dùng thông tin hoặc tài khoản thật qua mạng.

**Cách sửa:** triển khai TLS/JSSE cho Socket với xác thực chứng thư Server và kiểm tra chứng thư đúng cách. Tốt hơn nữa, không chuyển mật khẩu SQL từ máy Client nếu có thể cấu hình thông tin CSDL ở phía Server. Giới hạn quyền SQL, giảm thời gian giữ bí mật trong bộ nhớ, và không xem mạng LAN là an toàn chỉ vì JDBC đã mã hóa.

## P1 nếu dùng để chấm thi thật — Danh tính thí sinh chỉ là dữ liệu tự khai

**Bằng chứng mã nguồn:** sau bắt tay CMD_HELLO, Server chưa xác thực người dùng hay mã dự thi (ExamServer.java:128-132). register() kiểm tra định dạng mã, tên, số điện thoại nhưng không đối chiếu danh sách thí sinh được phép (ExamServer.java:168-181). Khi bắt đầu bài, SQL MERGE cập nhật tên/số điện thoại theo mã do Client gửi (SqlRepository.java:78-84). Server chỉ ngăn hai lượt đồng thời; sau khi hoàn tất thì mã được giải phóng nên có thể tạo lượt khác (ExamServer.java:194-204, 234-236).

**Nguyên nhân:** mã sinh viên được dùng như khóa nhận diện nhưng không có xác minh bằng tài khoản, mã dự thi một lần, danh sách lớp được cấp quyền hay chính sách lượt thi.

**Ảnh hưởng:** bất kỳ Client nào truy cập được cổng Server đều có thể khai mã của người khác, đổi thông tin gắn với mã đó và tạo lượt thi. Điểm/lịch sử không đủ bằng chứng để coi là của đúng thí sinh.

**Cách sửa:** xác thực danh tính hoặc mã dự thi ở Server, xác định chính sách làm lại/thi lại, và không cho Client tự ghi đè dữ liệu sinh viên đã xác minh. DEMO có thể tiếp tục cho phép nhập dữ liệu giả; chế độ thi thật cần ràng buộc rõ.

## P2 — Kết nối TCP nhàn rỗi có thể chiếm hết 100 chỗ

**Bằng chứng:** Server nhận tối đa 100 handler rồi từ chối kết nối tiếp theo (server/src/main/java/vn/nhom9/quiz/server/ExamServer.java:48-59). Mỗi handler chặn tại Wire.read(input) cho tới khi Client gửi frame hoặc đóng Socket (ExamServer.java:115-122). Không thấy timeout đọc hoặc thời hạn bắt buộc hoàn tất HELLO; Client cũng không gửi heartbeat (ClientConnection.java:47-49).

**Nguyên nhân:** chỗ kết nối chỉ được thu hồi khi đọc lỗi/EOF hoặc Server đóng. Socket mở nhưng không gửi gì vẫn được giữ trong clients.

**Ảnh hưởng:** 100 kết nối bỏ không có thể làm Client thật bị từ chối. Máy Client bị treo mạng nhưng Socket chưa nhận FIN/RST cũng có thể giữ chỗ lâu.

**Cách sửa:** đặt thời hạn bắt tay ngắn cho HELLO, chính sách timeout/heartbeat phù hợp cho phiên nhàn rỗi và giải phóng handler khi hết hạn. Thêm kiểm tra mở nhiều Socket không gửi dữ liệu rồi xác nhận Server thu hồi chỗ; không làm ảnh hưởng lượt thi đang chạy.

## P2 — Client không phát hiện Server treo sau khi kết nối

**Bằng chứng:** Client chỉ đặt timeout 3 giây cho thao tác connect() (ClientConnection.java:29-38). Vòng đọc nền gọi Wire.read(input) lặp lại mà không đặt SO_TIMEOUT hoặc watchdog (ClientConnection.java:47-50). Các yêu cầu được gửi nền; giao diện chuyển sang trạng thái bận để chờ phản hồi (ClientWindow.java:331-333). Khi đồng hồ về 0, nút trả lời bị khóa và giao diện tiếp tục chờ Server (ClientWindow.java:333-334).

**Nguyên nhân:** timeout kết nối chỉ xử lý trường hợp không bắt tay TCP được; nó không xử lý peer còn giữ Socket nhưng ngừng phản hồi.

**Ảnh hưởng:** trạng thái chờ có thể kéo dài vô hạn khi Server treo hoặc mạng bị blackhole. Thí sinh không biết kết quả của câu cuối đã được ghi nhận hay chưa.

**Cách sửa:** thêm watchdog/liveness cho phản hồi và hiển thị trạng thái mất liên lạc, cho phép quay lại kết nối. Khi chưa xác nhận trạng thái từ Server, không tự chuyển câu, tự chấm hoặc tuyên bố đã lưu kết quả; giữ nguyên nguyên tắc Server quyết định deadline và điểm.

## P2 — README hướng dẫn chạy các file không có trong repo

**Bằng chứng:** README gọi CHAY_DEMO.cmd, CHAY_SERVER.cmd, CHAY_CLIENT.cmd ở dòng 12, 15, 29, 35–36 và 57. Working tree hiện có RUN_DEMO.cmd, RUN_SERVER.cmd, RUN_CLIENT.cmd; các file CHAY_* hiện không có.

**Nguyên nhân:** tài liệu chưa được cập nhật cùng lúc với tên launcher. Cả đường chạy nhanh cho DEMO lẫn hướng dẫn SQL đều dùng tên cũ.

**Ảnh hưởng:** người mới clone/tải ZIP làm đúng README sẽ nhận lỗi “file not found” ngay ở bước chạy đầu tiên.

**Cách sửa:** cập nhật mọi launcher trong README sang tên thực tế hoặc khôi phục tên cũ; kiểm tra cả bước tải ZIP và các ví dụ SQL. Thử đúng lệnh từ thư mục repo sạch.

## P2 — Khu vực thông báo cố định chiều cao

**Bằng chứng:** ClientWindow.message() đặt chiều cao ưu tiên 36 px và giới hạn tối đa 46 px (client/src/main/java/vn/nhom9/quiz/client/ClientWindow.java:413). Các thông báo lỗi được bọc HTML để xuống dòng; một số lỗi CSDL còn ghép thêm hướng dẫn và nguyên nhân (ClientWindow.java:309-317, 323-328).

**Nguyên nhân:** nội dung có thể dài theo độ rộng thực tế của cột nhưng chiều cao nhãn không tăng theo số dòng.

**Ảnh hưởng:** ở bố cục hẹp hoặc DPI lớn, thông báo từ ba dòng trở lên có thể bị cắt, khiến người dùng thiếu phần hướng dẫn sửa lỗi.

**Cách sửa:** tính chiều cao từ nội dung/độ rộng hiện tại hoặc dùng vùng trạng thái có thể mở rộng; kiểm tra lỗi kết nối và CSDL dài ở native 125%/150% DPI và chiều rộng nhỏ.

## P2 — Liên kết kế hoạch trong README bị hỏng

README dòng 105 liên kết KE_HOACH_DO_AN.md, nhưng working tree có PROJECT_PLAN.md và không có file đích trong liên kết. Người đọc không mở được kế hoạch từ README. Sửa target thành file thực tế hoặc giữ lại tên đích cũ.

## P3 — Phép so ảnh modal nhạy với hover ngoài modal

**Kết quả:** lượt scripts/build.ps1 -Test đã build và chạy các bộ kiểm tra trước ModalChecks, nhưng kết thúc mã lỗi ở assertion “native light backdrop returns to its unoccluded app pixels”. Diff ảnh vượt ngưỡng 2.000 mẫu ở vùng nút “Khởi động” trên cửa sổ Server, không nằm ở modal. Chạy riêng ModalChecks ngay sau đó pass đủ 114/114 kiểm tra, bao gồm ảnh nền light/dark.

**Nguyên nhân có khả năng cao:** phép so ảnh toàn cửa sổ dùng ảnh baseline lúc nút đang ở trạng thái hover rồi so với trạng thái không hover sau khi modal đóng. Trạng thái trỏ chuột làm đổi pixel nền dù modal đã đóng đúng. Vì phép so chỉ bỏ qua ít khác biệt pixel, trạng thái hover không liên quan gây fail giả.

**Cách sửa:** đưa con trỏ tới vùng trung tính trước cả hai ảnh baseline, hoặc loại trừ vùng tương tác đang hover/so sánh vùng modal owner ổn định. Chạy lại full suite sau thay đổi để xác nhận tính ổn định, không chỉ chạy modal riêng.

## P3 — Cửa sổ bất định giữa COMMIT và khôi phục auto-commit

**Bằng chứng mã nguồn:** transaction commit trước rồi khôi phục auto-commit trong finally (server/src/main/java/vn/nhom9/quiz/server/SqlRepository.java:128-153). Nếu commit() thành công nhưng setAutoCommit(true) ném lỗi, hàm báo lỗi cho caller dù dữ liệu có thể đã commit. Ở lúc bắt đầu lượt thi, Server gỡ mã khỏi activeStudents khi repository.begin() ném lỗi trước khi đặt trạng thái handler IN_PROGRESS (ExamServer.java:193-204).

**Ảnh hưởng:** trong trường hợp JDBC rất hiếm nhưng có thể xảy ra, DB có thể giữ lượt IN_PROGRESS trong khi Server không nhận lượt đó là đang chạy và không đánh dấu gián đoạn.

**Cách xử lý:** thêm test JDBC mô phỏng lỗi reset auto-commit sau commit thành công; thiết kế nhánh khôi phục bằng cách truy vấn trạng thái/transaction id trước khi kết luận begin thất bại. Chưa tái hiện lỗi này với SQL thật, nên xếp ưu tiên thấp hơn các vấn đề có thể tái hiện thường xuyên.

## Kiểm tra đã thực hiện và giới hạn

- Chạy powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/build.ps1 -Test bằng JDK 21; mã được biên dịch ở target Java 17. Build tạo được dist/ExamFlow-client-1.3.3.jar và dist/ExamFlow-server-1.3.3.jar.
- Integration DEMO 15/15, Client connection 14/14, Client flow 29/29, motion/question-transition/theme/rendering/server-control checks chạy tới trước ModalChecks đều báo pass. Full command vẫn trả mã lỗi vì một assertion ảnh modal như mô tả ở trên.
- Chạy riêng java -Dfile.encoding=UTF-8 -cp ".build\classes;.build\tests" vn.nhom9.quiz.tests.ModalChecks: 114/114 pass.
- Chạy ứng dụng thật bằng scripts/run.ps1 -Mode Demo -Port 5155; Server lắng nghe cổng 5155 và Client/Server Swing mở được. Sau khi chụp ảnh và đo kích thước, đã đóng đúng hai tiến trình do lượt kiểm tra này tạo; cổng 5155 không còn listener.
- Không chạy kiểm tra lưu SQL thật trong lượt rà soát này; các kiểm thử DEMO/JDBC mô phỏng không thay thế kiểm thử persistence với SQL Server.
- Working tree có sẵn nhiều file sửa/xóa và launcher mới chưa được track; không reset, ghi đè hoặc dọn chúng trong quá trình audit. Các kết luận về README và launcher phản ánh trạng thái working tree hiện tại.

Không xác nhận được lỗi trong luật 10 câu/30 giây, chấm điểm phía Server, hoặc việc câu trả lời cũ tác động sang câu kế tiếp; các kiểm tra TCP/Swing hiện có cho những luồng này đều pass trong lần chạy.
