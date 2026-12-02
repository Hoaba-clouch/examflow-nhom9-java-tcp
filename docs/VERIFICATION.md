# Kết quả kiểm chứng — cập nhật 02/12/2026

## Build

JDK23.0.2, javac --release17, UTF-8. Build trực tiếp bằng scripts/build.ps1 đã tạo thành công hai JAR phiên bản1.3.2. Các lớp được biên dịch từ nguồn common/server/client; toàn bộ nguồn kiểm thử cũng biên dịch thành công. Script `build.ps1 -Test` gồm các bộ TCP/JDBC mô phỏng, vòng đời kết nối Client, luồng Client, chuyển động, chất lượng chữ, tương phản nút và modal. Các lần chạy cũ được ghi rõ phiên bản/ngày bên dưới để phân biệt với kết quả1.3.2.

## Các kiểm tra tự động đã đạt

| Bộ kiểm tra | Kết quả | Phạm vi |
| --- | --- | --- |
| IntegrationTest | 14 nhóm đạt, 0 lỗi | TCP DEMO thật, dữ liệu đầu vào, chấm điểm/thi lại/thời hạn/đồng thời, frame lỗi; dọn chi tiết DEMO, gửi câu chậm, socket ghi bị kẹt; các lỗi giao dịch/statement JDBC được mô phỏng riêng, không gọi SQL |
| ClientConnectionChecks | 14 đạt, 0 lỗi | TCP thật + EDT không cần cửa sổ: giữ frame hoàn chỉnh trước EOF/lỗi, thứ tự callback, hủy callback khi đóng/thay kết nối, gửi trên luồng nền và đóng trong lúc kết nối |
| ClientFlowChecks | 23 đạt, 0 lỗi | Nút Swing thật qua TCP DEMO, retry/timeout/retake/disconnect; kiểm tra dữ liệu giống Server, mã sinh viên chuẩn hóa, nhãn hỗ trợ truy cập, tên hiển thị nguyên văn, sắp điểm/sắp thời gian và đóng Server khi đang khởi động |
| SqlIntegrationTest | 3 nhóm đạt, 0 lỗi ngày02/12/2026 | JDBC SQL Server thật cùng kiểm tra bảng độc lập; không dùng kho DEMO |
| MotionChecks | 11 đạt, 0 lỗi | Cửa sổ Swing thật: khởi tạo chậm vẫn chạy hiệu ứng khi hiện, nhiều khung hình thay đổi, chuyển trang liên tiếp, giảm chuyển động, dispose và trạng thái thi TCP |
| NavRailChecks | 7 đạt, 0 lỗi | Pill chung kéo giãn và di chuyển qua nhiều khung hình, dừng đúng hàng44px/cách2px sau550ms, chọn liên tiếp, giảm chuyển động, phát lại và dừng timer khi đóng |
| ThemeRevealChecks | 18 đạt, 0 lỗi | Font thật và đủ ký tự tiếng Việt; pixel trong/ngoài vòng tròn sáng/tối;450ms; phục hồi glass pane; giữ Document/caret/nội dung nhập; bấm liên tiếp/giảm chuyển động/dispose; bài thi TCP, lựa chọn và thời hạn; tương phản đáp án tối;45 khung hình thật |
| RenderQualityChecks | 20 đạt, 0 lỗi | Đối chiếu pixel glyph khi chuyển động và đứng yên ở100/125/150/200% tỉ lệ dựng hình; thẻ, tiêu đề, nút, LCD/native hints, snapshot và phát lại đúng pixel thiết bị, kể cả kích thước lẻ |
| ButtonContrastChecks | 278 đạt, 0 lỗi | Glyph nút bị khóa ở sáng/tối, ba loại nút,100/125/150/200% DPI, hover, icon/HTML, đổi theme; giữ nguyên72 đối chiếu vẽ native khi bật; khóa chặn thao tác và mở lại hoạt động đúng |
| ServerMotionPaintChecks | 55 đạt, 0 lỗi | Robot chụp màn hình cửa sổ Server thật khi double buffering bật; ba menu, repaint từ thành phần con, paintImmediately, phát lại, đổi kích thước, giao diện tối, chuyển nhanh và kết thúc chuyển động; không yêu cầu lại bộ đệm thẻ lồng nhau |
| ModalChecks | 114 đạt, 0 lỗi | Cả core/integration/record trong một JVM: native/focus/đóng/hủy/lifecycle/DPI, giữ bài thi TCP và ghi ảnh mở/đóng sáng/tối |

## Rà soát toàn chương trình — bản1.3.2

Ngày02/12/2026, `scripts/build.ps1 -Test` chạy đủ10 bộ ở bảng trên, tất cả đạt; log tại `.build/verification-1.3.2.txt`. Bộ thật SQL chạy sau đó bằng `scripts/verify-sql.ps1`, cả ba nhóm đạt trong1.82s; log `.build/verification-1.3.2-sql.txt`. Tiền tố kiểm thử mới là `QA_SQL_MX5MQXYW`, tạo3 sinh viên/3 lượt/30 chi tiết trong CSDL thực hành và giữ lại để đối soát; không xóa hoặc thay đổi các dòng khác.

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
