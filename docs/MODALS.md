# Modal theo mẫu Marlo — bản1.3.1

Modal dùng chung nằm trong `common/src/main/java/vn/nhom9/quiz/ui/MarloModal.java`. Cả Client và Server dùng thành phần này cho hướng dẫn; các xác nhận ngắt kết nối, thoát Client và dừng/đóng Server cũng dùng cùng khung.

## Đối chiếu nguồn

Nguồn tham khảo chỉ đọc: ứng dụng `marlo-app` do nhóm cung cấp làm mẫu, không nằm trong repository này.

- `src/kit.jsx`, hàm `Fc`, khoảng dòng9815–9887: cấu trúc và chuyển động modal desktop.
- `src/kit.jsx`, khoảng dòng9499–9512: ghi nhận phần tử mở modal, giữ modal trong lúc đóng và trả focus.
- `src/kit.jsx`, khoảng dòng9576–9578: nội dung xác nhận dùng chữ14px, màu muted.
- `src/kit.jsx`, khoảng dòng9973: Escape đóng lớp trên cùng.
- `src/styles/index-DPV1UCmh.css`, dòng2 đã rút gọn: `.scrim`, `.modal-wrap`, `.modal`, `.modal__head`, `.modal__body`, `.modal__foot`, `.ibtn` và các token sáng/tối.

## Kiểu dáng

| Thành phần | Thông số |
| --- | --- |
| Khung | Rộng520px, giới hạn bằng chiều rộng cửa sổ trừ40px; căn giữa; bo26px; nền `Theme.PANEL` |
| Chiều cao | Tối đa bằng vùng nội dung cửa sổ trừ40px; phần nội dung cuộn khi dài |
| Header | Padding trên/phải/dưới/trái22/22/6/24px; tiêu đề Urbanist20px đậm; phụ đề12.5px, cách4px |
| Nội dung | Padding14/24/22/24px; Urbanist14px medium, dòng1.45; hướng dẫn dùng màu ink, xác nhận dùng muted |
| Footer | Căn phải, khoảng cách nút8px; padding14/22/20/22px; không có đường phân cách |
| Nút | Cao40px, bo13px, chữ13.5px semibold, padding ngang16px; xác nhận nguy cơ dùng nút tối, hướng dẫn dùng màu cam |
| Nút đóng | Hình tròn34px, nền trong suốt, hover màu well; icon dấu X được vẽ bằng Java2D |
| Nền phủ sáng | RGB50/24/14, alpha66/255 |
| Nền phủ tối | Đen, alpha128/255 |

Mẫu desktop không dùng backdrop blur; ứng dụng cũng không thêm blur. Hai lớp bóng đổ theo token của mẫu được xấp xỉ Gaussian bằng các lượt lọc tuyến tính; chỉ ảnh bóng đổ được co giãn.

Từ bản1.3.1, tối đa sáu ảnh bóng đổ bất biến được lưu theo chiều rộng, chiều cao và theme; ảnh ít dùng nhất bị loại khi đầy. Bên trong khung bo góc được xóa khỏi ảnh bóng ngay khi tạo, thay cho việc dựng và áp mặt nạ phức tạp ở từng khung hình. Ảnh dùng alpha premultiplied để phục vụ phép ghép ảnh co giãn. Lần chụp nội dung trước khi cửa sổ native sẵn sàng được bỏ qua; ảnh DPI thật vẫn được chụp sau khung đầu tiên và trước lúc bắt đầu đồng hồ500ms. Cache không giữ nội dung, thông tin sinh viên hoặc tham chiếu cửa sổ.

## Mở và đóng

| Hoạt động | Thông số mẫu |
| --- | --- |
| Mở khung | Scale0.86→1, opacity0→1,500ms, `back.out(1.5)` |
| Mở nền phủ | Opacity0→1,300ms, `quad.out` |
| Đóng khung | Scale hiện tại→0.94, opacity hiện tại→0,200ms, `power2.in` |
| Đóng nền phủ | Opacity hiện tại→0,220ms, `quad.out`; gỡ modal khi khung hoàn tất ở200ms như mẫu |
| Tâm chuyển động | Tâm thành phần có focus khi mở; nếu không còn thành phần mở thì dùng tâm modal |

Theo yêu cầu giữ chữ rõ nét, scale chỉ áp dụng cho khung, mặt nạ bo góc và bóng đổ. Nội dung giữ kích thước font gốc; ảnh nội dung trong chuyển động được dựng ở mật độ pixel thật rồi vẽ1:1, không kéo giãn glyph. Sau chuyển động, modal trở lại các thành phần Swing trực tiếp. Đây là điều chỉnh có chủ đích so với việc co giãn cả cây DOM của mẫu web.

Nhấn nút hành động, nút hủy, dấu X, Escape hoặc nền bên ngoài đều chạy đường đóng chung. Kết quả xác nhận chỉ trả về khi chuyển động đóng đã xong. Hủy, Escape, dấu X và nền phủ trả về `false`; chỉ nút xác nhận trả về `true`. Nút hủy nhận focus đầu tiên ở hộp xác nhận. Chế độ giảm chuyển động mở/đóng ngay.

## Vòng đời và phạm vi

Khung dùng `JDialog` không có thanh tiêu đề hệ điều hành, với `DOCUMENT_MODAL` để chặn thao tác vào đúng cửa sổ chủ. Vòng lặp sự kiện của Swing vẫn chạy: Timer bài thi, thời hạn do Server cấp và luồng TCP không bị dừng khi đọc hướng dẫn hoặc cân nhắc xác nhận. Tab ở trong cửa sổ modal; đóng xong trả focus về thành phần đã mở nó.

Chỉ có một modal trên mỗi cửa sổ chủ. Đóng hoặc ẩn cửa sổ chủ sẽ dọn modal và Timer; gọi `dismiss` khi dispose không chờ chuyển động. Màn hình hỗ trợ cửa sổ trong suốt sẽ giữ phần ứng dụng phía sau trực tiếp; nếu không hỗ trợ, phần nền dùng ảnh chụp đúng mật độ pixel để bảo đảm hộp thoại vẫn hiển thị được.

Bản này đối chiếu modal desktop với cửa sổ ExamFlow hiện tại. Cửa sổ nhỏ được giới hạn kích thước và cuộn nội dung; chưa sao chép thao tác kéo bottom sheet dành cho màn hình cảm ứng của mẫu web.

## Kiểm chứng

`ModalChecks` mở các cửa sổ kiểm thử riêng, kiểm tra mở/đóng, focus, Escape, dấu X, nền phủ, nút xác nhận/hủy, bấm đóng trong lúc mở, giảm chuyển động, nội dung dài và dọn Timer. Kiểm tra tích hợp dùng một Server/Client DEMO qua TCP thật để xác nhận hủy ngắt kết nối, thoát Client, dừng và đóng Server giữ nguyên bài thi, thời hạn, đáp án đang chọn và kết nối.

Ảnh chuyển động được chụp từ màn hình bằng Robot; không dùng `printAll` thay cho bằng chứng đường vẽ native. Các ảnh và khung hình nằm trong `.build/modal-evidence`; kết quả lần chạy được ghi tại [VERIFICATION.md](VERIFICATION.md).
