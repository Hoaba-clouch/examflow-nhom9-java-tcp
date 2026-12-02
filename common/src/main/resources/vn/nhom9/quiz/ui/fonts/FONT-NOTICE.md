# Font giao diện ExamFlow

Marlo dùng Urbanist 400/500/600/700. Bốn font `ExamFlowUrbanist-*.ttf`
giữ nguyên các glyph có sẵn của Urbanist và bổ sung glyph còn thiếu từ Noto Sans,
bao gồm tiếng Việt. Đây là font dẫn xuất có tên riêng; cách bổ sung tương đương
vai trò font dự phòng của trình duyệt, giúp Java Swing hiển thị tiếng Việt đầy đủ.

Urbanist: Copyright 2021 The Urbanist Project Authors.
Noto Sans: Copyright 2015–2021 Google LLC; The Noto Project Authors.
Cả hai nguồn được phân phối theo SIL Open Font License 1.1.
Giữ kèm `OFL.txt` và `NotoSans-OFL.txt` khi phân phối font dẫn xuất.

Mã tái tạo: `scripts/build-fonts.py`. Các file TTF đã đóng gói sẵn nên ứng dụng
và quy trình build Java thông thường không cần mạng, Python hoặc fontTools.
