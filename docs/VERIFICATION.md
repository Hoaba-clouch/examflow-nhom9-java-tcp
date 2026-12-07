# Kết quả kiểm chứng — cập nhật 06/12/2026

## Giao diện kết quả và ngân hàng câu hỏi — bản 1.4.2

Phần xem lại hiển thị đủ bốn phương án từ snapshot của Server, nhãn Đúng/Sai/Bỏ trống/Hết giờ và bộ lọc Tất cả/Cần xem lại/Đúng. Không thay thời hạn, cách chấm hoặc schema SQL. Các kiểm tra phạm vi hẹp dưới đây đã thực chạy:

- `ReviewProtocolChecks`: 8/8 đạt. Codec legacy/rich, dữ liệu lỗi, snapshot bất biến, Unicode/kích thước tối đa, TCP DEMO thật hoàn tất/khôi phục kết quả. Ngân hàng bị sửa giữa bài nhưng nội dung phương án/đáp án của lượt cũ giữ nguyên; câu hỏi chưa hoàn thành không chứa khóa đáp án. Kết quả rich 114 trường, legacy 73 trường; không chấm lại khi gửi lại kết quả.
- `ReviewHandshakeChecks`: 25/25 đạt. Peer TCP mới nhận capability; peer cũ từ chối rồi nhận HELLO RESUME; peer từ chối cả hai không gây vòng lặp. Fallback giữ đúng Timer 8000ms ban đầu; nhánh thất bại tăng tốc chính Timer đó để kiểm tra dọn Socket/trạng thái. Chỉ tạo JFrame ẩn của kiểm thử.
- `ResultReviewChecks`: 25 kiểm tra logic đạt, sau đó hai kiểm tra nội dung dài đạt theo phạm vi riêng. Kiểm tra đủ bốn trạng thái, thứ tự câu, các bộ lọc, dữ liệu giống HTML được hiển thị nguyên văn, theme và trạng thái rỗng. Harness offscreen được sửa để invalidate BoxLayout khi đổi chiều rộng; so văn bản HTML bỏ khoảng trắng cuối chỉ khi accessibility vẫn giữ đúng toàn bộ 500 ký tự. Không đổi mã ứng dụng hoặc bỏ kiểm tra hình học để xử lý lỗi harness.
- `ResultReviewChecks --native-only`: 22/22 đạt. Ảnh Swing thật sáng/tối ở 1320×880, 1040×720 và bộ lọc Cần xem lại tại kích thước tối thiểu. Đã mở xem cả năm ảnh ở DPI vật lý, không co giãn. Các ảnh là fixture giao diện QA, không phải bằng chứng TCP hoặc SQL.

Nội dung dài được kiểm tra với câu 2000 ký tự và bốn phương án 500 ký tự: khi chiều rộng panel giảm từ 940 xuống 580px, chiều cao thẻ tăng từ 791 lên 1299px; cả bốn phương án vẫn nằm trong thẻ và có thể đọc qua cuộn dọc. Không thu nhỏ font, không đoán nội dung từ ngân hàng hiện tại khi nhận kết quả cũ thiếu phương án.

Log: `.build/verification-1.4.2-review-protocol.txt`, `verification-1.4.2-review-handshake.txt`, `.build/review-ui-checks/{logic,long-final,native}.txt`. Ảnh: `.build/result-review-evidence`. Các cửa sổ thử đã được dọn, giữ nguyên tiến trình 1.4.1 của người dùng. Các lượt này không chạy SQL thật; bằng chứng lưu SQL của 1.4.1 phía dưới vẫn được phân biệt riêng.

### Modal ngân hàng câu hỏi

Ngân hàng, cấu hình SQL con và xác nhận bỏ bản nháp dùng shell Marlo chung: bo góc 26px, nền phủ/bóng, mở 500ms và đóng 200ms; nội dung chữ giữ kích thước native theo DPI. Cửa sổ owner bị chặn trong lúc sửa và được phục hồi khi đóng; các tác vụ quản trị SQL vẫn thuộc worker tuần tự, đóng kết nối ở luồng nền sau công việc đang chạy.

- `BankModalChecks`: 26/26 đạt ở cửa sổ native riêng. Quan sát trạng thái trung gian mở/đóng, nạp 30 câu DEMO, owner blocking, native DPI 125%, số yêu cầu bộ đệm thẻ lồng nhau bằng 0, SQL child/Windows auth chỉ cấu hình và hủy, Esc, giảm chuyển động và dispose trực tiếp. Không gọi CSDL SQL thật.
- Phạm vi cuối ban đầu: 4/4 đạt cho thuộc tính viền splitter sáng/tối và owner bị dispose lúc mở/đóng; animation và worker đều được dọn. Ảnh native sau đó vẫn bộc lộ một đường viền mảnh, nên việc kiểm tra thuộc tính border đơn thuần chưa được xem là bằng chứng hình ảnh đã hết viền.
- Hồi quy alpha: giữ log trước sửa khi snapshot opacity 0,5 bị vẽ hai lần (RGB186 thay vì124); sau sửa chỉ vẽ một lần được RGB124 đúng tham chiếu, 1/1 đạt. Test lưu trong `BankModalChecks --alpha-only`.
- Cửa sổ tối thiểu 1040×720: 3 kiểm tra sáng đạt trước lỗi timing riêng của hàm chụp ảnh sau khi hộp đã đóng. Harness sửa bằng cách giữ tọa độ chụp trước khi đóng; 7 kiểm tra còn lại đạt, gồm cả sáng/tối, click chuột thật để focus, gõ ký tự thật và bấm Lưu thật thêm đúng một câu QA vào kho DEMO riêng. Không ghi SQL hoặc thay dữ liệu của người dùng. Các đường đã đạt không được chạy lại chỉ để cộng thành một lượt mới.

Logs: `.build/verification-1.4.2-bank-modal.txt`, `verification-1.4.2-bank-modal-finish.txt`, `verification-1.4.2-bank-alpha-{before,after}.txt`, `verification-1.4.2-bank-minimum.txt`, `verification-1.4.2-bank-minimum-finish.txt`. Ảnh native ở `.build/bank-modal-evidence`; các cửa sổ và worker QA đã được dọn sau từng lượt.

Đã xác định ảnh còn viền dùng lớp `QuestionBankDialog.class` trong thư mục kiểm thử cô lập biên dịch lúc 10:54:32, trước sửa border trong nguồn lúc 10:57:13; hash khác lớp hiện tại. Đối chiếu native bằng lớp hiện tại ở theme tối, cả sau mở và sau lưu DEMO, cho 0/7092 pixel viền sáng bất thường. Không áp dụng thử nghiệm thay painting origin vì bản hiện tại đã đúng. Kiểm tra mới `BankSurfaceChecks --light-only` chạy trực tiếp với **JAR Server 1.4.2**, không dùng lớp ứng dụng cô lập, đạt 1/1 sau lưu DEMO và cũng được 0/7092 pixel viền bất thường. Ảnh thực tế cuối ở `.build/bank-surface/packaged-light.png`; log `.build/verification-1.4.2-bank-packaged-surface.txt`.

Bản sửa alpha cục bộ của shell ngân hàng thực hiện sau lượt 17 nhóm bên dưới, được kiểm tra bằng hồi quy alpha và các lượt native phạm vi hẹp thay vì chạy lại nhóm đã đạt. Build cuối sau sửa thành công: `ExamFlow-client-1.4.2.jar` 528818 byte, `ExamFlow-server-1.4.2.jar` 596659 byte; log `.build/verification-1.4.2-final-build.txt`. Đã đối chiếu 7 lớp quan trọng trong JAR với đầu ra biên dịch, bao gồm lớp Backdrop chứa sửa alpha. Không thay đổi mã ứng dụng sau build đó; các thay đổi cuối chỉ là kiểm thử và tài liệu.

### Lượt kiểm thử chung 1.4.2

Đã chạy `powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/build.ps1 -Test` một lượt liên tiếp, exit code 0. Build tạo cả hai JAR 1.4.2, toàn bộ nguồn kiểm thử biên dịch được. Đủ 17 nhóm mặc định đạt:

| Nhóm | Kết quả |
| --- | --- |
| IntegrationTest / BankCatalogChecks | 14/14; catalog đạt |
| UpgradeNetworkChecks / TransportAdmissionChecks / UpgradeUiChecks | 10; 2; 32 đạt |
| ClientConnectionChecks / ClientFlowChecks / ClientUpgradeChecks | 14; 25; 18 đạt |
| MotionChecks / QuestionTransitionChecks / NavRailChecks | 11; 132; 7 đạt |
| ThemeRevealChecks / RenderQualityChecks / ButtonContrastChecks | 18; 20; 278 đạt |
| ServerMotionPaintChecks / ServerControlStyleChecks / ModalChecks | 85; 50; 114 đạt |

Log đầy đủ: `.build/verification-1.4.2-full.txt`. Câu hết giờ trong bộ chuyển câu thực sự chờ 30 giây (quan sát 30010ms). Các kiểm tra JDBC trong lượt mặc định là mô phỏng, không phải SQL Server thật; các bài thi dùng TCP DEMO. Những bộ kiểm tra tập trung mới ở phần trên chạy riêng, không nằm trong 17 nhóm mặc định này. Không thay đổi hay đóng tiến trình 1.4.1 của người dùng.

## Nâng cấp nghiệp vụ 1.4 — bản chạy 1.4.1

Giữ Java17 Swing → TCP Server → SQL Server, 10câu/30giây trong launcher thông thường. Các phép kiểm tra có thời lượng2giây được gắn nhãn là cấu hình kiểm thử, không phải thay quy định bài thi. Kết quả dưới đây thu qua các lượt có phạm vi riêng, không cộng thành một lượt `build.ps1 -Test` duy nhất.

### Chức năng và nhánh lỗi đã kiểm tra

| Nhóm | Kết quả | Phạm vi thực chạy |
| --- | --- | --- |
| IntegrationTest | 14/14 đạt | TCP DEMO và mô phỏng lỗi JDBC, không phải SQL thật |
| BankCatalogChecks | Đạt | Ngân hàng DEMO dùng chung, snapshot bất biến, chủ đề, dữ liệu sai, ID đồng thời, JDBC doubles |
| UpgradeNetworkChecks | 10/10 đạt | TCP DEMO: token sai/đúng, không chiếm phiên đang nối, deadline cũ, offline vẫn chốt giờ, kết quả gửi lại không chấm lặp, chủ đề/snapshot, hai Client nhận thông báo, writer chậm, QUIT/ABANDON, hết hạn/giới hạn kho, lỗi repository có kiểm soát và unchecked |
| TransportAdmissionChecks | 2/2 đạt | Đủ100Socket đã bắt tay, từ chối Socket101, giải phóng chỗ khi đóng, dọn hàng đợi writer đầy. Đây không phải benchmark100người thi/SQL đồng thời |
| UpgradeUiChecks | Logic32/32, native sau chỉnh28/28 đạt | Tìm không dấu/hoa thường, lọc điểm, snapshot hàng đã lọc/sắp xếp, CSV BOM/CRLF/escape/chống công thức, ghi tạm/thay thế/dọn lỗi; native sáng/tối, tạo/sửa/ngừng câu DEMO, cấu hình Windows auth, hai hàng kết quả đầy đủ ở1200×840 và1040×720 |
| ClientConnectionChecks | 14/14 đạt | Vòng đời Socket/reader/writer/EDT và quy tắc sinh viên |
| ClientFlowChecks | 25/25 đạt | Luồng Swing/TCP, timeout/kết quả/thi lại, lỗi DB, lỗi phiên terminal, giữ phòng thi khi nối lại, đóng cửa sổ/Server |
| ClientUpgradeChecks | Luồng12/12 và handshake6/6 đạt | TCP qua relay có rớt mạng: chủ đề, thông báo không đổi lựa chọn/đồng hồ, nối lại giữ thẻ và deadline, thao tác đáp án sau nối lại, offline qua hạn, giới hạn20tin; peer im lặng dùng Timer tăng tốc để xác minh timeout bắt tay8giây và dọn Socket |

Lượt script đầu dừng vì tham số Java `-Djava.awt.headless=true` chưa được quote trong Windows PowerShell; đã sửa cú pháp, không phải lỗi CSV. Lượt sau dừng ở phép kiểm tra cũ yêu cầu mất mạng quay về màn kết nối; bản1.4 giữ bài để nối lại, nên test cập nhật theo hợp đồng mới, vẫn kiểm tra khóa nút và dọn trạng thái khi lỗi terminal. Không nhận các lượt script dừng này là một lượt kiểm thử đầy đủ thành công.

Log nghiệp vụ: `.build/verification-1.4.0-full.txt`, `verification-1.4.0-client-flow.txt`, `verification-1.4.0-client-upgrade.txt`, `verification-1.4-handshake.txt`. Ảnh Client được chụp riêng qua đúng nút đổi theme thực tế, ở `.build/upgrade-client-evidence`. Ảnh quản trị ở `.build/upgrade-ui`, log `verification-1.4.1-native-upgrade.txt`. Bảng điểm trong fixture UI là dữ liệu QA giả lập; màn cấu hình SQL trong fixture không thực hiện kết nối CSDL.

### Giao diện, chuyển động và bản chạy cuối

| Nhóm | Kết quả | Phạm vi thực chạy |
| --- | --- | --- |
| MotionChecks / NavRailChecks | 11 và 7 đạt | Chuyển trang, phát lại, giảm chuyển động, navbar và dọn timeline |
| RenderQualityChecks | 20 đạt | Glyph khớp 1.0000 giữa trạng thái chuyển động và đứng yên ở 100/125/150/200% DPI; giữ bảo vệ bộ đệm lồng nhau |
| QuestionTransitionChecks | Layout/stale 62 đạt; TCP 50 đạt | Đủ 30 câu mẫu ở hai chế độ chuyển động, câu 2000 ký tự và bốn lựa chọn 500 ký tự, cửa sổ 1240×850 và 1040×720; TCP DEMO thật chờ hết hạn 30 giây, giữ hạn giờ và bỏ sự kiện câu cũ |
| ThemeRevealChecks / ButtonContrastChecks | 18 và 278 đạt | Chuyển sáng/tối, chữ nút bị khóa, dữ liệu nhập và lựa chọn bài thi |
| ServerControlStyleChecks | 50 đạt | Bảng điểm và bộ chọn thật ở sáng/tối, kiểu số/thời gian, bàn phím và ảnh native |
| ServerMotionPaintChecks | Lượt đầu 69 đạt, 1 lỗi đối chiếu; phạm vi lỗi và hiệu chuẩn sau đó 11 đạt, 0 lỗi | Hiệu chuẩn đúng hình học của thẻ điều khiển thu gọn trước khi so khung phát lại; không chạy lại 69 trường hợp đã đạt |
| ModalChecks | Core 87, integration 24, record 5 đạt | Các chế độ chạy ở JVM riêng: focus/bàn phím/lifecycle; hủy thao tác giữ bài thi TCP; 34 khung hình mở/đóng cho mỗi theme và nền trở lại đúng sau khi đóng |

Thanh thông báo làm giảm diện tích phòng thi. Đã sửa một lỗi thật khiến chiều dài câu hỏi làm xuất hiện thanh cuộn ngoài và xê dịch tiêu đề/đồng hồ. Bản cuối giữ nguyên khung trang, tiêu đề, sidebar, đồng hồ và tiến độ giữa các câu; phần nội dung câu hỏi cuộn bên trong thẻ, nút xác nhận/bỏ qua luôn nhìn thấy ở kích thước tối thiểu. Chỉ thẻ câu hỏi trượt 6px trong 160ms, không fade/scale/stagger. Đã mở xem ảnh native câu ngắn/câu dài và bảng điểm sáng/tối sau sửa.

Đối chiếu Server ban đầu lấy nhầm nền của thẻ cao 122px cho bố cục kết quả có thẻ cao 110px: sai khác nền đứng yên là 0.0622, khung phát lại là 0.0621. Test được sửa để khóa nền theo đúng các hình chữ nhật đang đo; giữ ngưỡng cơ sở 5,5%, trần 6,5%, khoảng bù 0,2 điểm phần trăm và yêu cầu số lần tạo bộ đệm lồng nhau bằng 0. Không đổi mã sản phẩm để xử lý sai khác này; log lỗi ban đầu vẫn giữ lại. Không gọi các lượt này là một lần chạy đầy đủ 70/70.

Modal có một lỗi đồng bộ trong harness: `Robot.waitForIdle` không bảo đảm Windows đã cập nhật focus sau phím Tab. Test hiện chờ tối đa 1 giây cho focus owner khác null, không tự chuyển focus hay bấm lại Tab; nếu focus ra ngoài modal thì vẫn thất bại. Không thay mã modal. Ba chế độ sau đó đạt theo phạm vi ở bảng trên, không gộp thành một lượt 114 phép kiểm tra trong cùng JVM.

Log cuối: `.build/question-layout-pinned-stale.txt`, `question-layout-fixed-tcp.txt`, `verification-1.4.1-ServerMotionPaintChecks-replay-only.txt` và `verification-1.4.1-ModalChecks-{core,integration,record}.txt`. Ảnh ở `.build/question-transition-evidence`, `.build/server-motion-paint` và `.build/modal-evidence`; đây là cửa sổ kiểm thử riêng. Các tiến trình Client/Server 1.4.0 người dùng đang mở được giữ chạy.

Build cuối thành công với Java target 17, tạo `dist/ExamFlow-client-1.4.1.jar` (502930 byte) và `dist/ExamFlow-server-1.4.1.jar` (577632 byte); log `.build/verification-1.4.1-final-build.txt`. Sau build chỉ điều chỉnh tài liệu và harness Modal/ServerMotion, không đổi mã ứng dụng. Chưa tạo gói ZIP nộp bài mới và chưa commit/push các thay đổi của đợt nâng cấp này.

### SQL Server thật của nâng cấp

Thực chạy trên localhost:1433, database `QuizTcpNhom9`, Windows Authentication của máy Java Server, driver JDBC trong `lib`. Migration `04_upgrade.sql` chạy hai lần thành công. Đối chiếu chỉ đọc sau thử nghiệm xác nhận hai chủ đề vẫn có15câu hoạt động mỗi chủ đề.

- `BankCatalogChecks --sql`: tạo10câu Unicode có tiền tố `QA_BANK_MXATRZOT`, sửa/chuyển chủ đề/ngừng/kích hoạt qua các kết nối độc lập. Snapshot nội dung, lựa chọn và khóa đáp án của lượt đã bắt đầu giữ nguyên. Kết thúc kiểm thử ngừng cả10câu QA và đánh dấu lượt QA gián đoạn; không xóa30câu gốc hoặc dữ liệu khác.
- `SqlResumeChecks`: sinh viên `QA_RESUME_MXAU1XWR`, lượt `e833516f-8eea-44eb-bcd9-cfd58b82bdc8`. Đứt TCP vẫn IN_PROGRESS; nối lại không gửi lại mật khẩu SQL, giữ đúng câu/deadline. Câu đầu TIMED_OUT được commit;9câu sau đúng cho9/10. SQL có10chi tiết (1TIMED_OUT,9ANSWERED), một lượt COMPLETED; gửi lại kết quả không tăng bộ đếm hoàn thành lần nữa.
- `scripts/verify-sql.ps1`: ba nhóm cũ đạt trong2,51giây; tiền tố `QA_SQL_MXAUE483`. Đăng nhập sai bị từ chối rồi thử Windows thành công; hoàn tất10/10, ngắt có chủ ý giữ phần đã làm, timeout lưu trước câu kế. Có3sinh viên/3lượt/30chi tiết QA giữ lại để đối soát.

Log SQL cũ chạy lại: `.build/verification-1.4.0-sql.txt`. Đối chiếu nâng cấp chỉ đọc: `.build/verification-1.4-sql-upgrade-inspection.txt`. Đây là SQL thật, tách khỏi JDBC doubles và TCP DEMO. Chưa benchmark100người thi đồng thời, chưa xác nhận SQL Authentication đăng nhập thành công ở môi trường khác, chưa kiểm thử LAN/WAN qua thiết bị mạng riêng.

Nối lại chỉ trong vòng đời tiến trình, không qua Server/Client restart. Socket ứng dụng chưa TLS; thông báo offline không gửi bù; CSV chỉ xuất kết quả của tiến trình hiện tại.

## Lịch sử kiểm chứng đến02/12/2026

## Build

JDK23.0.2, javac --release17, UTF-8. Build trực tiếp bằng scripts/build.ps1 đã tạo thành công hai JAR phiên bản1.3.3. Các lớp được biên dịch từ nguồn common/server/client; toàn bộ nguồn kiểm thử cũng biên dịch thành công. Script `build.ps1 -Test` gồm12 bộ TCP/JDBC mô phỏng, vòng đời kết nối Client, luồng Client, chuyển động, chuyển câu hỏi, chất lượng chữ, tương phản nút, điều khiển Server và modal. Các lần chạy được phân biệt theo phiên bản và phạm vi ở bên dưới; SQL thật có bằng chứng riêng.

## Các kiểm tra tự động đã đạt

| Bộ kiểm tra | Kết quả | Phạm vi |
| --- | --- | --- |
| IntegrationTest | 14 nhóm đạt, 0 lỗi | TCP DEMO thật, dữ liệu đầu vào, chấm điểm/thi lại/thời hạn/đồng thời, frame lỗi; dọn chi tiết DEMO, gửi câu chậm, socket ghi bị kẹt; các lỗi giao dịch/statement JDBC được mô phỏng riêng, không gọi SQL |
| ClientConnectionChecks | 14 đạt, 0 lỗi | TCP thật + EDT không cần cửa sổ: giữ frame hoàn chỉnh trước EOF/lỗi, thứ tự callback, hủy callback khi đóng/thay kết nối, gửi trên luồng nền và đóng trong lúc kết nối |
| ClientFlowChecks | 23 đạt, 0 lỗi | Nút Swing thật qua TCP DEMO, retry/timeout/retake/disconnect; kiểm tra dữ liệu giống Server, mã sinh viên chuẩn hóa, nhãn hỗ trợ truy cập, tên hiển thị nguyên văn, sắp điểm/sắp thời gian và đóng Server khi đang khởi động |
| SqlIntegrationTest | 3 nhóm đạt, 0 lỗi ngày02/12/2026 | JDBC SQL Server thật cùng kiểm tra bảng độc lập; không dùng kho DEMO |
| MotionChecks | 11 đạt, 0 lỗi | Cửa sổ Swing thật: khởi tạo chậm vẫn chạy hiệu ứng khi hiện, nhiều khung hình thay đổi, chuyển trang liên tiếp, giảm chuyển động, dispose và trạng thái thi TCP |
| QuestionTransitionChecks | Các chế độ engine21, TCP50 và stale8 đều đạt | Chỉ khung câu hỏi chuyển động; trang/tiêu đề/sidebar/đồng hồ được giữ; glyph khớp ở nhiều DPI, TCP DEMO10 câu/30 giây, nộp/bỏ qua/hết giờ, giảm chuyển động, dọn Timer và bỏ qua sự kiện của câu cũ; mỗi JVM tính thêm một bước dọn cửa sổ, tổng mặc định trong một JVM là78 |
| NavRailChecks | 7 đạt, 0 lỗi | Pill chung kéo giãn và di chuyển qua nhiều khung hình, dừng đúng hàng44px/cách2px sau550ms, chọn liên tiếp, giảm chuyển động, phát lại và dừng timer khi đóng |
| ThemeRevealChecks | 18 đạt, 0 lỗi | Font thật và đủ ký tự tiếng Việt; pixel trong/ngoài vòng tròn sáng/tối;450ms; phục hồi glass pane; giữ Document/caret/nội dung nhập; bấm liên tiếp/giảm chuyển động/dispose; bài thi TCP, lựa chọn và thời hạn; tương phản đáp án tối;45 khung hình thật |
| RenderQualityChecks | 20 đạt, 0 lỗi | Đối chiếu pixel glyph khi chuyển động và đứng yên ở100/125/150/200% tỉ lệ dựng hình; thẻ, tiêu đề, nút, LCD/native hints, snapshot và phát lại đúng pixel thiết bị, kể cả kích thước lẻ |
| ButtonContrastChecks | 278 đạt, 0 lỗi | Glyph nút bị khóa ở sáng/tối, ba loại nút,100/125/150/200% DPI, hover, icon/HTML, đổi theme; giữ nguyên72 đối chiếu vẽ native khi bật; khóa chặn thao tác và mở lại hoạt động đúng |
| ServerMotionPaintChecks | 70 đạt, 0 lỗi | Robot chụp màn hình cửa sổ Server thật khi double buffering bật; nền đối chiếu đứng yên cùng kích thước/theme, ba menu, repaint từ thành phần con, paintImmediately, phát lại, đổi kích thước, giao diện tối, chuyển nhanh và kết thúc chuyển động; không yêu cầu lại bộ đệm thẻ lồng nhau |
| ServerControlStyleChecks | Logic42 và native8 đều đạt | Bảng điểm/selector sáng và tối; căn cột, điểm kiểu Double, ngày kiểu Instant, sắp xếp, chọn hàng/bàn phím, literal HTML, popup/disabled và không thay UIManager toàn cục; dữ liệu QA được đưa trực tiếp vào model, không phải bằng chứng TCP hoặc SQL |
| ModalChecks | 114 đạt, 0 lỗi | Cả core/integration/record trong một JVM: native/focus/đóng/hủy/lifecycle/DPI, giữ bài thi TCP và ghi ảnh mở/đóng sáng/tối |

## Chuyển câu hỏi và điều khiển Server — bản1.3.3

Tiêu đề, sidebar, khung tiến độ và đồng hồ không được dựng lại khi nhận câu kế tiếp của cùng lượt thi. Chỉ thẻ câu hỏi trượt xuống vị trí cuối từ khoảng cách6px trong160ms; không fade chữ, scale hoặc cho đáp án xuất hiện lệch nhịp. Lần đầu vào phòng thi và nút phát lại thủ công giữ hiệu ứng riêng hiện có. Sự kiện chọn/nộp/bỏ qua đã xếp hàng từ câu cũ được bỏ qua, không làm thay đổi câu mới.

Kiểm thử riêng đã chạy engine21, TCP50 và stale8 phép kiểm tra, đều đạt. TCP dùng Server DEMO riêng ở cổng tạm, thực sự chờ câu hết30 giây trước khi sang câu tiếp theo và hoàn thành đủ10 câu. Mười hai khung hình native khi chuyển câu có sai khác pixel bằng0 ở vùng tiêu đề, sidebar và nhãn đồng hồ cố định; đối chiếu glyph của thẻ đang chuyển động với thẻ đứng yên khớp1.0000 ở100/125/150/200%. Mô phỏng sự kiện cũ sử dụng cửa sổ chưa hiển thị và không tác động cửa sổ/bài thi của người dùng. Khung hình và số liệu nằm trong `.build/question-transition-evidence`.

Bảng kết quả dùng header nhẹ, bỏ khung trắng và đường chia cột kiểu Metal; các cột số/ngày căn giữa, điểm hiển thị trong pill. Selector nguồn dữ liệu có khung/popup bo góc, dấu chọn và màu sáng/tối cùng hệ thống giao diện. JTable/JComboBox thật cùng model, sắp xếp và bàn phím được giữ. Bộ kiểm thử điều khiển đạt42 kiểm tra logic và8 kiểm tra native; ảnh tại `.build/server-controls` chỉ chứa dữ liệu QA hiển thị giả lập. Không dùng ảnh này để kết luận dữ liệu được ghi SQL.

Lượt `build.ps1 -Test` đầu tiên của1.3.3 đã chạy đạt tám bộ Integration, ClientConnection, ClientFlow, Motion, NavRail, ThemeReveal, RenderQuality và ButtonContrast trước khi dừng ở phép so sánh ảnh Server; log `.build/verification-1.3.3-base.txt`. Các bộ mới được chạy độc lập theo phạm vi ở trên. Không chạy lại SQL cho thay đổi giao diện này; ba nhóm SQL thật của1.3.2 ngày02/12/2026 bên dưới vẫn là bằng chứng backend trước đó.

Năm phép so sánh Server ở cửa sổ1040×720 ban đầu vượt ngưỡng cũ5,5% một chút: vùng điều khiển sai khác5,6022% cả lúc đứng yên lẫn trong các khung chuyển động. Đối chiếu vị trí cho thấy5993/5994 pixel đó nằm trong khoảng2px quanh glyph/đường viền, không có thẻ bị vẽ lặp. Bộ kiểm thử đã thêm ảnh nền đứng yên cùng kích thước/theme và giới hạn so sánh là giá trị lớn hơn giữa5,5% cũ với nền+0,2 điểm phần trăm, luôn chặn ở6,5%. Điều kiện không có yêu cầu bộ đệm lồng nhau được giữ nguyên. Chạy lại riêng bộ Server đạt70/70; cùng bộ kiểm tra với JAR1.2.2 bất biến vẫn phát hiện11 lỗi bộ đệm. Log: `.build/server-motion-paint/after-1.3.3-calibrated.txt` và `legacy-1.2.2-calibrated.txt`. Đây là hiệu chỉnh phép so sánh raster có đối chứng, không thay đổi mã sản phẩm để vượt kiểm thử.

Bộ Modal chưa được gọi trong lượt script dừng trên đã được chạy riêng sau đó, đạt114/114; log `.build/verification-1.3.3-modal.txt`. Mọi bộ kiểm tra cần thiết của1.3.3 vì vậy đã đạt qua các lượt có phạm vi được ghi rõ; không gọi đây là một lượt đầy đủ12 bộ liên tiếp. Chỉ bộ Server bị lỗi được chạy lại sau hiệu chỉnh test, và không đổi mã sản phẩm sau các lượt kiểm tra đã đạt. Các cửa sổ QA đã được dọn, cửa sổ và kết quả DEMO của người dùng vẫn được giữ.

## Rà soát toàn chương trình — bản1.3.2

Ngày02/12/2026, `scripts/build.ps1 -Test` chạy đủ10 bộ của bản1.3.2, tất cả đạt; log tại `.build/verification-1.3.2.txt`. Hai bộ QuestionTransition/ServerControlStyle chưa có ở lượt này, và ServerMotionPaint lúc đó gồm55 phép kiểm tra. Bộ thật SQL chạy sau đó bằng `scripts/verify-sql.ps1`, cả ba nhóm đạt trong1.82s; log `.build/verification-1.3.2-sql.txt`. Tiền tố kiểm thử mới là `QA_SQL_MX5MQXYW`, tạo3 sinh viên/3 lượt/30 chi tiết trong CSDL thực hành và giữ lại để đối soát; không xóa hoặc thay đổi các dòng khác.

Các lỗi đã sửa: giữ thông điệp hoàn chỉnh trước EOF cho tới khi EDT xử lý; đồng bộ quy tắc sinh viên và dùng mã chuẩn hóa từ Server; dừng Server không bị socket ghi chặn, kể cả đóng cửa sổ trong lúc khởi động; thời hạn tính từ mốc monotonic còn lại sau khi gửi; dọn task hẹn giờ và chi tiết DEMO đã kết thúc; rollback và đóng JDBC khi trạng thái giao dịch không còn an toàn; đóng statement khi thiết lập timeout thất bại. Bảng điểm sắp theo số, thời gian theo Instant; tên thí sinh không bị diễn giải thành HTML, nhãn nhập và đáp án có thông tin hỗ trợ truy cập. Giao thức,30 giây/câu, cách chấm điểm và phong cách giao diện được giữ.

Helper build kiểm tra đủ hai JAR cùng độ mới của mã nguồn/resources/POM trước khi chạy hoặc đóng gói. Năm kiểm tra script riêng đã đạt: thiếu cả hai JAR, thiếu Server JAR, bản build mới, thay source và thay resource. Hướng dẫn công khai bắt đầu bằng DEMO, sau đó thiết lập SQL; các tài liệu riêng, đầu ra build và thư viện tải về được loại khỏi Git. Chưa chỉ định giấy phép mã nguồn mở chung; thông báo nguồn tham khảo/font được giữ trong NOTICE.md.

Rà soát là bằng chứng của các tình huống đã kiểm tra, không chứng minh chương trình không còn mọi lỗi. Giới hạn LAN/TLS/khôi phục bài thi và SQL Authentication thành công ở cuối tài liệu vẫn áp dụng.

Ngày02/12/2026, bản1.3.0 đạt lại136 kiểm tra của bảy bộ nền:10 TCP,15 luồng Client,11 hiệu ứng xuất hiện,7 navbar,18 sáng/tối,20 chất lượng chữ và55 đường vẽ Server. Ba chế độ modal đạt lần lượt87/24/5 phép kiểm tra; mỗi chế độ chạy trong JVM riêng nên bước dọn cửa sổ cuối cùng được kiểm tra lại ở từng chế độ. Các log nằm tại `.build/modal-core.log`, `.build/modal-integration.log`, `.build/modal-record.log`. Ba nhóm SQL đã đạt ngày01/12/2026 được giữ làm bằng chứng riêng; không chạy lại SQL cho thay đổi thuần giao diện. Lượt đầy đủ của bản1.2.3 trước đó vẫn có tại `.build/verification-1.2.3.txt`.

## Bằng chứng SQL độc lập

Đã chạy scripts/verify-sql.ps1 trên localhost:1433, database QuizTcpNhom9, Windows Authentication, với Microsoft JDBC13.2.0 và nativeDLL x64.

- Tài khoản SQL cố ý sai bị từ chối; có thể cấu hình lại bằng Windows Authentication trên cùng kết nối. Không tự rơi sang DEMO.
- Bài thi hoàn tất: COMPLETED, điểm10/10, 10 chi tiết ANSWERED, 10 câu không trùng.
- Bài thi ngắt sau một câu: INTERRUPTED, một câu ANSWERED, chín câu PENDING; điểm đã làm được giữ.
- Câu hết thời hạn: TIMED_OUT được ghi trước khi phát câu mới, BoTrong được cập nhật; ngắt sau đó giữ trạng thái và dữ liệu.
- Lượt kiểm chứng mang tiền tố QA_SQL_MX4V81JI: ba sinh viên, ba lượt và30 chi tiết snapshot được lưu. Không xóa dữ liệu khác.

Ngân hàng có30 câu hỏi hoạt động. Có thể đối chiếu bằng database/03_verify.sql. Các truy vấn verification dùng dữ liệu kiểm thử, không phải dữ liệu sinh viên thật.

## Kiểm tra giao diện

Đã render và mở xem các màn hình kết nối, cấu hình SQL, sinh viên, phòng thi, kết quả và dashboard. Đã kiểm tra cửa sổ1320×880 và1040×720; cửa sổ nhỏ cuộn dọc và nội dung câu hỏi được xuống dòng. Có screenshot từ bài DEMO chạy TCP thật bên cạnh các ảnh preview được gắn nhãn.

Ảnh minh họa được lưu tại docs/screenshots; ảnh phòng thi là preview, ảnh bảng kết quả dashboard từ lượt DEMO thực tế. Không dùng các ảnh này làm bằng chứng SQL; bằng chứng SQL là kiểm tra bảng độc lập ở trên.

### Sửa lỗi vẽ lặp khi chuyển động — bản1.2.3

Kiểm tra ảnh xuất bằng `printAll` trước đây đã bỏ qua đường double buffering của cửa sổ thật, nên không phát hiện lỗi mới khi đổi sang `paint` để giữ nét chữ. Bộ `ServerMotionPaintChecks` bổ sung dùng Robot chụp pixel trên màn hình và theo dõi yêu cầu bộ đệm của RepaintManager. Cửa sổ kiểm thử được tạo riêng, không điều khiển cửa sổ hoặc bài thi của người dùng.

Cùng bộ55 kiểm tra, JAR1.2.2 bất biến đạt44 và lỗi11; bản1.2.3 đạt55 và lỗi0. Ba cảnh chuyển menu theo Timer thật có yêu cầu bộ đệm thẻ lồng nhau từ38/30/21 giảm xuống0/0/0. Các cảnh trung gian cố định thời gian vẫn giữ nguyên MotionPanel sản phẩm; kiểm tra cả repaint từ nút con và paintImmediately. Bộ136 kiểm tra đầy đủ sau khi sửa cũng giữ20 kiểm tra chất lượng chữ đạt với hệ số khớp glyph1.0000.

Ảnh [trước sửa](screenshots/08-truoc-sua-ve-lap.png) và [sau sửa trong chuyển động](screenshots/09-sau-sua-ve-lap.png) được chụp trực tiếp từ cửa sổ thật; một phần nội dung còn đang xuất hiện theo nhịp của hiệu ứng. Ảnh [bố cục sau khi chuyển động kết thúc](screenshots/10-may-chu-sau-sua.png) xác nhận phần điều khiển, ba thống kê và thẻ kết quả ở các vị trí riêng biệt. Toàn bộ khung hình và log đối chứng nằm tại `.build/server-motion-paint` trên máy phát triển.

## Kiểm tra hiệu ứng và sáng/tối

Đã ghi48 khung hình xuất hiện của Client và45 khung hình chuyển sáng→tối→sáng từ cửa sổ Swing thật. Các tệp nguồn ảnh nằm trong `.build/motion-evidence/frames` và `.build/theme-evidence/frames`; GIF và contact sheet trong cùng thư mục giúp xem nhiều thời điểm, không chỉ ảnh cuối. Kiểm tra pixel ở giữa chuyển động xác nhận vùng bên trong mặt nạ đã có màu mới, vùng bên ngoài vẫn giữ màu cũ ở cả hai chiều.

Đã mở xem ảnh phòng thi tối qua TCP DEMO thật. Trong quá trình kiểm tra đã phát hiện và sửa glyph tiếng Việt bị thiếu trong font mẫu, cùng lỗi HTML của nút đáp án giữ màu đen khi chuyển tối. Kiểm tra bổ sung yêu cầu cả bốn trọng lượng font hiển thị tiếng Việt đầy đủ và đếm pixel chữ sáng trong vùng nội dung đáp án tối; ảnh sau sửa được mở kiểm tra lại. Nút sáng/tối dùng icon Java2D nên không phụ thuộc font ký hiệu.

Khi đổi theme, mã lượt, mã câu, thời hạn do Server cấp, đáp án đang chọn và Timer đồng hồ được giữ nguyên. Hai ảnh tạm dùng cho mặt nạ chỉ xuất hiện trong450ms; hết hiệu ứng, cửa sổ tiếp tục vẽ dữ liệu trực tiếp.

## Modal Marlo — bản1.3.0

Đã kiểm tra hộp hướng dẫn thật ở cả Client và Server, cùng xác nhận ngắt kết nối, thoát Client, dừng và đóng Server trong một bài thi DEMO qua TCP. Hủy các thao tác đó giữ nguyên mã lượt, câu hỏi, thời hạn, đáp án đã chọn, Timer và kết nối. Sáu đường đóng hộp xác nhận đều trả kết quả sau hiệu ứng đóng; các đường hủy trả `false`. Tab nằm trong modal và focus được trả lại sau khi đóng.

Kiểm tra lần mở đầu tiên quan sát được opacity trung gian và nhiều khung hình thay đổi trên màn hình. Cache của khung520×282px ở màn hình125% là650×353 pixel, đúng phép làm tròn lên ở cả hai chiều. Đồng hồ hiệu ứng bắt đầu sau khung hình hiển thị đầu tiên, thay vì bị tiêu hao trong lúc tạo cửa sổ native.

Ghi ảnh hướng dẫn Server ở độ phân giải vật lý giữ34 PNG cho mỗi theme. Bản sáng có11 thay đổi trong giai đoạn mở và5 trong giai đoạn đóng; bản tối có12 và4. Sau khi đóng, pixel nền trùng lại với ứng dụng không bị che. Ảnh toàn ứng dụng có kích thước1482×904; GIF dùng vùng modal800×577 pixel, không kéo giãn. Đã mở xem ảnh [sáng](screenshots/11-modal-sang.png), [tối](screenshots/12-modal-toi.png) và các khung hình trung gian.

Xem [mở/đóng sáng](screenshots/13-modal-mo-dong.gif), [mở/đóng tối](screenshots/14-modal-toi.gif) và [thông số đối chiếu nguồn](MODALS.md). Các tệp gốc, thời gian lấy mẫu và kết quả tại `.build/modal-evidence`. Sau khi core/integration đạt, helper chụp ảnh của kiểm thử được đổi sang lấy biến thể MultiResolutionImage lớn nhất để tránh ảnh màn hình125% bị thu xuống1×; phần ghi ảnh đã chạy lại với helper này. Mã ứng dụng không thay đổi sau các lượt core/integration.

## Chữ nút và độ trễ modal — bản1.3.1

Ngày02/12/2026, bản1.3.1 đạt lại136 kiểm tra nền: TCP10, Client15, Motion11, NavRail7, ThemeReveal18, RenderQuality20 và ServerMotionPaint55. `ButtonContrastChecks` đạt278/278. `ModalChecks` chạy toàn bộ trong một JVM đạt114/114; khác tổng87+24+5 của ba JVM ở bản1.3.0 vì bước kiểm tra dọn cửa sổ cuối cùng chỉ tính một lần. Log hiện tại: `.build/verification-1.3.1-{tcp,buttons,glyphs,ui}.txt`.

Metal mặc định bỏ qua `foreground` của nút bị khóa. Bản sửa dùng delegate cục bộ trên ActionButton, chọn màu chữ theo nền thực tế; không đổi UIManager toàn cục, không bật lại model bị khóa và không đổi hình dạng/font. Bộ đối chiếu cho thấy278 đạt/0 lỗi so với184 đạt/94 lỗi ở bản cũ;72 trường hợp nút đang bật vẫn khớp cách vẽ Metal native. Glyph chuyển động tiếp tục khớp1.0000 ở100/125/150/200% DPI.

Fixture riêng còn chạy24 kiểm tra trên ServerWindow/ClientWindow thật qua TCP DEMO: Server đã chạy thì Khởi động bị khóa; Client chưa chọn thì Xác nhận bị khóa; nhấp thật vào đáp án bật nút và nộp chuyển câu bình thường. Ở màn hình125%, ảnh native1500×975 được lấy từ biến thể Robot lớn nhất. Hai nhãn bị khóa đo được5.73:1 trong sáng và4.95:1 trong tối. Đã mở xem cả sáu ảnh toàn cửa sổ, rồi ghép riêng vùng nút, không đổi kích thước, trong ảnh [sáng](screenshots/15-nut-light-da-sua.png) và [tối](screenshots/16-nut-dark-da-sua.png). Chi tiết: `.build/button-contrast/native-report.txt`; các cửa sổ kiểm thử đã được đóng.

Đo modal dùng Java agent chỉ trong JVM kiểm thử, không chụp Robot trong lúc đo. Bản1.3.0 dựng lại Gaussian ở mỗi lần mở: trung vị chuẩn bị của bảy lần mở lại là38.33ms. Bước cache/cutout giảm xuống2.25ms và không gọi lại tạo bóng khi kích thước/theme giữ nguyên. Ở phép so sánh luân phiên cùng JVM giữa JAR1.3.0 bất biến và bản sửa cuối, hai lượt ấm mỗi bản cho trung vị vẽ bóng12.74→9.42ms, vẽ backdrop22.45→15.62ms; lượt sửa có17–18 lần vẽ trong500ms, bản gốc13–15. Đây là mẫu nhỏ trên máy đang chạy các ứng dụng khác, không phải cam kết tốc độ khung hình cố định hoặc tác dụng riêng của alpha premultiplied. Dữ liệu/thủ tục gốc nằm tại `.build/modal-perf/BASELINE-NOTES.md`, `candidate1-summary.txt`, `alternating-PRE.csv` và `alternating-PRE-summary.txt`.

Ảnh/card/text vẫn dùng DPI thật, chỉ shell và bóng đổ được scale. JDialog trong suốt vẫn có chi phí cập nhật cửa sổ native, và lần mở đầu vẫn có chi phí khởi tạo font/peer; không tuyên bố luôn đạt60fps. Thử chặn repaint đồng bộ không có lợi đo được nên đã bỏ. Cache bóng có giới hạn sáu ảnh, không giữ cửa sổ hoặc nội dung bài thi.

Lượt modal cuối kiểm tra lại focus, sáu đường đóng, thời gian đóng, nội dung dài, reduced motion, dọn Timer và các đường hủy thao tác trên bài thi TCP. Ghi34 PNG mỗi theme; cả sáng và tối đều có8 thay đổi khi mở,4 khi đóng trong mẫu Robot. GIF giữ nguyên vùng native800×577px: [sáng1.3.1](screenshots/17-modal-1.3.1-light.gif), [tối1.3.1](screenshots/18-modal-1.3.1-dark.gif). Chụp ảnh có chi phí riêng nên không dùng số khung Robot để kết luận hiệu năng. Manifest hiện tại: `.build/modal-evidence/evidence-manifest-1.3.1.json`. Không chạy lại SQL cho thay đổi giao diện này; ba nhóm SQL thật ngày01/12/2026 ở trên vẫn là bằng chứng riêng.

## Lệnh tái hiện

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/build.ps1 -Test
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/verify-sql.ps1
```

Lệnh thứ hai cần CSDL/thư viện đúng cấu hình và quyền Windows của máy Java Server; sẽ tạo ba sinh viên kiểm thử mới mỗi lần. Để nguyên các bản ghi nhằm đối soát.

## Những gì chưa xác nhận

Chưa chạy giữa nhiều máy vật lý/LAN hoặc máy ảo, chưa thử SQL Authentication thành công trên một SQL Server bật Mixed Mode, chưa triển khai TLS cho Socket ứng dụng. Phiên bản này đã kiểm chứng SQL thật bằng Windows Authentication và TCP trên cùng máy.
## Rà soát sau khi pull ngày 06/12/2026

Đã fast-forward `main` từ `648aa6b` tới `e322e66` sau khi xác nhận working tree sạch. Bản sửa bổ sung trong working tree khắc phục: phản hồi PONG bị lớp transport giữ lại khiến watchdog giao diện báo mất kết nối nhầm; kiểm tra trùng sinh viên bỏ sót lượt thi resumable đã tách TCP; phòng thi hẹp che đồng hồ/tiến độ; chiều cao thẻ điều khiển/thống kê Server chưa theo bố cục xếp dọc. Hướng dẫn nâng cấp đã đổi sang các launcher `RUN_*.cmd`. Chưa commit/push các sửa bổ sung này.

`scripts/build.ps1 -Test` đã biên dịch và đóng gói hai JAR 1.4.2. Các bộ Integration (16), BankCatalog, UpgradeNetwork (11), TransportAdmission (2), UpgradeUi (32), ClientConnection (21) đạt. Lượt tổng hợp dừng ở fixture ClientFlow: fixture tự đưa DATABASE_ERROR vào Client nhưng không hủy lượt DEMO thật đang được giữ để nối lại. Đã sửa fixture gửi CMD_ABANDON trước lỗi giả lập; chạy riêng ClientFlow đạt 42/42. Không nới kiểm tra trùng sinh viên để làm test qua.

Các bộ còn lại chạy nối tiếp trên lớp ứng dụng vừa biên dịch: ClientUpgrade 23, Motion 11, QuestionTransition 139 (có thời hạn TCP thật 30 giây), NavRail 7, ThemeReveal 18, RenderQuality 20, ButtonContrast 278, ServerControlStyle 50 và Modal 114 đều đạt. ServerResponsive chạy riêng trên nguồn cuối đạt 151/151, có ảnh native sáng/tối ở 760×500, 1040×720 và 1320×880; ảnh lớn ghi rõ phần nằm ngoài desktop. Đã xem ảnh Client 1040×720 và phần tiến độ cuộn tới được ở 760×500, cùng ảnh Server sáng hẹp/tối 1040×720. Kiểm tra artifact xác nhận JAR khớp nguồn ứng dụng hiện tại. Log nằm trong `.build/verification-incoming-*` và `.build/incoming-*-green.txt`, không đưa vào Git.

**Giới hạn còn lại:** ServerMotionPaintChecks vẫn đạt 81 và trượt 4 assertion: hai trạng thái timeline của trang kết quả khi đóng băng đồng hồ kiểm thử và hai sai khác raster 0,0552/0,0553 so với ngưỡng 0,0550. Không sửa ngưỡng, không coi đây là toàn bộ suite xanh, và chưa kết luận bốn assertion này chỉ là lỗi kiểm thử. Hàm mới `SqlRepository.verifySchema()` chưa được constructor sản phẩm gọi; các kiểm tra hiện tại gọi trực tiếp bằng reflection nên chưa chứng minh preflight đầy đủ trên luồng kết nối thật. Lượt này chỉ có TCP DEMO, JDBC mô phỏng và GUI test-owned; không chạy lại persistence SQL Server thật. Các cửa sổ ứng dụng của người dùng được giữ nguyên.
