# Chuyển động theo mẫu Marlo

Các thông số được đối chiếu trực tiếp với mã nguồn marlo-app do người dùng chỉ định. Ứng dụng vẫn dùng Java Swing; chuyển động được triển khai bằng Timer và Java2D theo nhịp và đường cong của mẫu.

Mẫu dùng Urbanist với các trọng lượng400/500/600/700. Font được đóng gói trong `common/src/main/resources/vn/nhom9/quiz/ui/fonts`, kèm giấy phép OFL; ứng dụng không cần tải font khi chạy. Bản Urbanist của mẫu thiếu một số ký tự tiếng Việt, vì vậy font dẫn xuất ExamFlowUrbanist giữ glyph Urbanist có sẵn và bổ sung glyph thiếu từ Noto Sans, kèm giấy phép tương ứng. Cả bốn trọng lượng đã được kiểm tra khả năng hiển thị tiếng Việt. Bảng cỡ chữ gốc trong `src/styles/index-DPV1UCmh.css` gồm11,12,12.5,13.5,14,15,17,20,22,26,34px; bo góc chính10,14,22,26px. Các lớp Java dùng font được đóng gói và các token màu sáng/tối tương ứng, thay cho phỏng đoán bằng Segoe UI.

| Thành phần | Thông số mẫu |
| --- | --- |
| Thẻ nội dung | opacity0 →1, y26 →0, scale0.985 →1; 800ms; expo.out; lần lượt cách60ms |
| Tiêu đề | Từng ký tự từ dưới mặt nạ115%, xoay6° →0°; 850ms; power4.out; cách22ms |
| Sidebar | x-60 →0, hiện dần; 900ms; expo.out |
| Thanh chọn navbar | Một pill chung kéo giãn giữa hai hàng; cạnh đi trước360ms/power3.out, cạnh theo sau550ms/power3.inOut; ngang450ms/power3.inOut |
| Thanh trên | y-10 →0, hiện dần; 550ms; power3.out; trễ100ms |
| Trang rời đi | 180ms; mờ đi, y8, scale0.985; power2.in |
| Trang đi vào | x26 →0; 700ms; expo.out; thẻ hiện lần lượt |
| Phản hồi nút lớn | scale0.97 →1; 400ms; back.out(2) |
| Chuyển sáng/tối | Mặt nạ tròn tăng từ0 tới góc xa nhất, tâm tại giữa nút; 450ms; cubic-bezier(.65,0,.35,1) |

Nguồn đối chiếu trong ứng dụng `marlo-app` do nhóm cung cấp: `src/kit.jsx` các hàm oo/so/co (khoảng dòng7601–7678), phản hồi nút (khoảng7801), navbar So và chuyển trang al (khoảng10306–10412); `src/shell.jsx` phần navbar `_Component5`, timeline khởi tạo (khoảng18587–18656) và hàm bt (khoảng17968–18003). Mã nguồn tham khảo không bị chỉnh sửa và không nằm trong repository này.

Hàm bt trong mẫu lấy tâm phần tử được bấm, tính bán kính bằng `hypot(max(x,w-x),max(y,h-y))`, rồi mở `clipPath: circle(...)` của View Transition. Bản Java dùng cùng công thức và đường cong thời gian, vẽ hai giao diện qua mặt nạ Java2D trên glass pane của JFrame. Đây là phần chuyển hành vi từ trình duyệt sang Swing, không phải nhúng CSS vào Swing. Nội dung nhập, đối tượng bài thi và thời hạn do Server quản lý không được tạo lại khi đổi giao diện.

Nút **Xem hiệu ứng** phát lại chuyển động của giao diện hiện tại, không gửi lệnh thi, không thay đáp án và không đặt lại thời hạn câu hỏi. Chọn **Giảm chuyển động** để hiện nội dung ngay.

Nút **Tối / Sáng** có icon trăng/mặt trời chuyển màu và mở vòng tròn từ vị trí nút. Khi giảm chuyển động, màu đổi ngay. Mặt nạ chỉ tồn tại trong450ms; timer thi và dữ liệu vẫn chạy phía sau, sau đó hiện lại giao diện trực tiếp.

Kiểm chứng chuyển động dùng cửa sổ Swing thật và ảnh nhiều khung hình: `MotionChecks` kiểm tra hiệu ứng xuất hiện, lifecycle và bài thi TCP đang chạy; `ThemeRevealChecks` kiểm tra vùng trong/ngoài vòng tròn ở cả hai chiều sáng/tối, vòng đời overlay, dữ liệu nhập và trạng thái thi. Các ảnh tĩnh cuối cùng chỉ dùng kiểm tra bố cục, không thay thế bằng chứng chuyển động.

Khác biệt đã sửa so với phiên bản đầu: bản đầu chỉ fade cả trang trong380ms và có thể chạy xong trước khi cửa sổ xuất hiện. Bản cập nhật chờ cửa sổ thật sự hiển thị và áp dụng chuyển động riêng cho từng thành phần.

## Chuyển câu trong cùng lượt thi — bản1.3.3

Khi vào phòng thi lần đầu, trang vẫn dùng hiệu ứng xuất hiện hiện có. Khi Server gửi câu tiếp theo trong cùng lượt, Client giữ nguyên đối tượng trang, tiêu đề phía trên, sidebar, đồng hồ và khung tiến độ; không phát lại chữ tiêu đề, hiệu ứng sidebar hay chuyển cả trang. Số giây và trạng thái tiến độ vẫn cập nhật trực tiếp theo câu đang thi; việc giữ khung không làm dừng hoặc đặt lại thời hạn do Server cấp.

`QuestionTransition` chỉ dịch thẻ câu hỏi mới từ6px về0 trong160ms theo đường cong cubic-out. Thẻ dùng chữ ở cỡ và độ đậm gốc; không fade, scale hoặc stagger. Phần dịch chuyển được làm tròn theo pixel thiết bị qua `MotionRendering.translate`, còn nội dung được vẽ bằng `MotionRendering.paintLive` để giữ bảo vệ bộ đệm lồng nhau. Khi bật **Giảm chuyển động**, câu mới hiện ngay. Timer chuyển thẻ dừng khi hoàn tất, bị thay thế, bị ẩn hoặc cửa sổ đóng.

Các nút chọn đáp án, bỏ qua và xác nhận chỉ xử lý khi vẫn thuộc đúng câu đang hiển thị. Nhờ đó, một ActionEvent đã nằm trong hàng đợi của thẻ cũ không thể tác động tới câu mới sau khi Server chuyển câu hoặc hết giờ. Hiệu ứng của nút **Xem hiệu ứng** vẫn là thao tác phát lại chủ động của người dùng, không phải hành vi tự chạy giữa hai câu.

`QuestionTransitionChecks` kiểm tra riêng lớp chuyển thẻ, pixel chữ tiếng Việt ở100/125/150/200% DPI và luồng DEMO TCP thật đủ10câu/30giây, gồm bỏ qua, nộp, hết giờ, giảm chuyển động, chuyển nhanh và đóng cửa sổ. Nhóm `--stale` mô phỏng các listener cũ đã xếp hàng bằng cửa sổ Swing chưa hiển thị; nhóm này không tạo Robot, kết nối TCP hoặc kết quả SQL. Việc đối chiếu nhiều DPI là dựng hình ở các tỉ lệ thiết bị, không phải đổi cấu hình bốn màn hình Windows vật lý.

Trong chuỗi12 ảnh native qua câu2, pixel của tiêu đề, sidebar và nhãn đồng hồ giữ nguyên; khung đồng hồ/tiến độ giữ cùng vị trí và đối tượng. Ảnh dưới cắt từ lượt UI QA DEMO TCP thật, giữ pixel gốc và loại vùng địa chỉ kết nối. Đây là ảnh kiểm tra bố cục; các kiểm tra thời gian và chuỗi khung hình nằm trong `.build/question-transition-evidence`.

![Phòng thi ở câu2, tiêu đề và khung đồng hồ giữ nguyên — bản1.3.3](screenshots/21-question-transition.png)

## Phạm vi chỉnh bảng và bộ chọn nguồn — bản1.3.3

Bảng phiên/kết quả trên Server giữ mô hình JTable và cách sắp xếp điểm/thời gian theo dữ liệu có kiểu; chỉ chỉnh phần hiển thị: hàng46px, header bo góc, khoảng đệm ô, màu hàng xen kẽ nhẹ và nhãn điểm. `SourceComboBox` giữ hành vi bàn phím, focus và popup của JComboBox, bổ sung khung bo góc, chevron và dấu chọn theo token màu sáng/tối. Các thay đổi áp dụng cục bộ cho bảng và bộ chọn nguồn, không đổi họ font Marlo, bố cục trang hoặc thời hạn bài thi.

Ảnh UI QA của bảng dùng dữ liệu giả trong fixture; ảnh popup không có kết nối SQL. Không dùng các ảnh này làm bằng chứng lưu bền. Xem ảnh trích và chú thích trong [README](../README.md#xem-giao-diện).

## Giữ độ nét của chữ khi chuyển động

Bảng trên ghi thông số gốc của Marlo. Theo yêu cầu ưu tiên chữ rõ nét, bản Java đã điều chỉnh cách dựng hình: giữ nguyên kích thước chữ và độ đậm trong lúc thẻ, sidebar và thanh trên trượt vào; không thu/phóng hoặc làm mờ cả cây thành phần chứa chữ. Nút nhấn chỉ co giãn phần nền, nhãn và icon vẫn được vẽ ở kích thước gốc. Tiêu đề vẫn hiện từng ký tự theo mặt nạ và nhịp850ms/cách22ms, nhưng bỏ phép xoay chữ và vẽ bằng glyph font thay vì tô đường viền hình học của glyph.

`MotionRendering.translate` làm tròn phần dịch chuyển bổ sung theo pixel thiết bị, giữ pha raster hóa ban đầu của font. Ảnh dùng cho chuyển trang và vòng lan sáng/tối được chụp theo mật độ pixel của màn hình, rồi ánh xạ trở lại đúng tỉ lệ; không phóng ảnh chụp1x lên màn hình125% hoặc150%.

`RenderQualityChecks` so sánh trực tiếp pixel của chữ đang chuyển động với cùng thành phần lúc đứng yên, sau khi căn lại vị trí. Kiểm tra gồm thẻ có nhãn tiếng Việt, glyph tiêu đề, nhãn nút, ảnh chụp theme và ảnh được phát lại. Bộ kiểm tra dùng tỉ lệ dựng hình mô phỏng100%,125%,150%,200%, đồng thời thử cấu hình LCD với fractional metrics tắt để phát hiện việc hiệu ứng tự đổi cách khử răng cưa. Đây là kiểm tra raster ở các tỉ lệ thiết bị; không tuyên bố đã thay đổi cấu hình Windows trên bốn màn hình vật lý.

Ảnh đối chiếu trước/sau và bản phóng đại nằm ở `.build/render-quality`. Các file `before-*` được ghi từ bản đã biên dịch trước sửa; `after-*` được ghi từ nguồn mới. Ảnh phóng đại chỉ để quan sát glyph, không dùng làm giao diện ứng dụng.

## Bộ đệm khi vẽ lớp chuyển động

Bản1.2.2 chuyển từ `printAll` sang `paint` để chữ dùng cùng đường vẽ như lúc đứng yên. Tuy nhiên, việc gọi trực tiếp một thẻ nằm sâu trong cây thành phần đã bỏ qua cờ bộ đệm mà `paintChildren` thường truyền xuống. Khi RepaintManager đang vẽ cửa sổ, thẻ có thể yêu cầu lại bộ đệm đang dùng của thành phần cha và ghi vào sai vị trí; biểu hiện là thẻ kết quả xuất hiện lặp trên các vùng khác của dashboard.

Bản1.2.3 dùng `MotionRendering.paintLive` cho các thành phần được vẽ thủ công trong MotionPanel và NavRail. Chỉ trong lời gọi vẽ lồng nhau này, double buffering của RepaintManager được tạm ngừng, rồi phục hồi bằng `finally`. Việc chụp ảnh chuyển cảnh cũng dùng cùng cơ chế bảo vệ. Cửa sổ vẫn dùng double buffering bình thường bên ngoài lời gọi đó; không chuyển lại chế độ in và không thay đổi cỡ chữ hoặc phép dịch chuyển theo pixel thiết bị.
