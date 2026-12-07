"""Editable use-case and illustrative deployment diagrams for ExamFlow."""

NAVY = "#17365D"
PALE = "#EDF3F8"
WHITE = "#FFFFFF"
LINE = "#334155"
INK = "#17212B"


def pages() -> list[dict]:
    """Return two renderer-neutral pages, using only native drawing primitives."""
    result = []
    items = []

    def rect(x, y, w, h, fill=WHITE, stroke=LINE, width=1.4):
        items.append(dict(type="rect", x=x, y=y, w=w, h=h,
                          fill=fill, stroke=stroke, width=width, radius=0))

    def ellipse(x, y, w, h, fill=WHITE, stroke=LINE, width=1.4):
        items.append(dict(type="ellipse", x=x, y=y, w=w, h=h,
                          fill=fill, stroke=stroke, width=width, radius=0))

    def line(points, width=1.4, arrow=False, stroke=LINE, dash=False):
        items.append(dict(type="line", points=points, stroke=stroke,
                          width=width, dash=dash, arrow=arrow))

    def text(x, y, value, size=22, bold=False, align="left", color=INK,
             line_height=28):
        items.append(dict(type="text", x=x, y=y, text=value, size=size,
                          bold=bold, align=align, color=color,
                          line_height=line_height))

    def actor(cx, label):
        # Associations meet the outward arm; the label stays outside their gutter.
        ellipse(cx - 23, 480, 46, 46, width=1.7)
        line([[cx, 526], [cx, 603]], width=1.7)
        line([[cx - 55, 550], [cx + 55, 550]], width=1.7)
        line([[cx, 603], [cx - 36, 655]], width=1.7)
        line([[cx, 603], [cx + 36, 655]], width=1.7)
        text(cx, 682, label, size=22, bold=True, align="center",
             line_height=29)

    # 02 — Two actors, ten independent associations, no invented include chain.
    rect(340, 174, 1320, 788, stroke=NAVY, width=1.8)
    text(1000, 195, "ExamFlow – Hệ thống thi trắc nghiệm", size=28,
         bold=True, align="center", color=NAVY, line_height=34)
    text(655, 247, "Ứng dụng Client", size=20, bold=True,
         align="center", color=NAVY)
    text(1345, 247, "Giao diện Server", size=20, bold=True,
         align="center", color=NAVY)

    rows = [294, 424, 554, 684, 814]
    # Fan-outs occupy only the side gutters, clear of actor and use-case labels.
    for y in rows:
        line([[225, 550], [300, 550], [420, y + 46]])
        line([[1775, 550], [1700, 550], [1580, y + 46]])

    left_cases = [
        "Kết nối Java Server",
        "Cấu hình kết nối CSDL",
        "Nhập thông tin sinh viên",
        "Làm bài trắc nghiệm",
        "Xem kết quả /\nxem lại đáp án",
    ]
    right_cases = [
        "Khởi động / dừng Server",
        "Theo dõi thí sinh\nvà kết quả",
        "Gửi thông báo Client",
        "Quản lý ngân hàng câu hỏi\n(thêm, sửa, bật / tắt)",
        "Tìm kiếm / lọc /\nxuất CSV",
    ]
    for x, cases in ((420, left_cases), (1110, right_cases)):
        for y, label in zip(rows, cases):
            ellipse(x, y, 470, 92, fill=PALE)
            text(x + 235, y + (17 if "\n" in label else 31), label,
                 size=23, align="center", line_height=29)

    actor(170, "Sinh viên /\nThí sinh")
    actor(1830, "Người vận hành\nServer / Giảng viên")

    rect(60, 1005, 1880, 190, width=1.2)
    rect(60, 1005, 1880, 43, fill=PALE, width=1.2)
    text(82, 1015, "Phạm vi và quy tắc", size=24, bold=True, color=NAVY)
    case_notes = [
        "10 câu, tối đa 30 giây / câu; Server quyết định thời hạn trả lời và điểm số.",
        "Tài khoản SQL phục vụ kết nối CSDL, không phải tài khoản đăng nhập sinh viên.",
        "Người vận hành thao tác cục bộ trên Server; chưa có đăng nhập quản trị.",
        "Dashboard chỉ phản ánh thí sinh và kết quả trong RAM của lần chạy hiện tại.",
    ]
    for index, note in enumerate(case_notes):
        text(82, 1060 + 29 * index, note, size=21, line_height=27)

    result.append(dict(
        slug="02-use-case",
        title="Sơ đồ ca sử dụng (Use Case)",
        subtitle="Hai tác nhân và mười chức năng trong phạm vi ứng dụng ExamFlow",
        w=2000,
        h=1300,
        elements=items,
    ))

    # 10 — This is a deployment option, not evidence of an installed LAN system.
    items = []
    text(60, 153, "Luồng kết nối: Client → Java Server → SQL Server",
         size=22, bold=True, color=NAVY)

    def device(x, y, w, h, label):
        rect(x, y, w, h, stroke=NAVY, width=1.7)
        rect(x, y, w, 108, fill=PALE, stroke=NAVY, width=1.7)
        text(x + w / 2, y + 18, "«device»", size=18,
             align="center", color=NAVY, line_height=24)
        text(x + w / 2, y + 52, label, size=25, bold=True,
             align="center", color=NAVY, line_height=31)

    device(60, 255, 450, 560, "Máy thí sinh")
    device(700, 210, 600, 650, "Máy Java Server")
    device(1490, 255, 450, 560, "Máy cơ sở dữ liệu")

    # Artifact boxes retain editable text and intentionally avoid decorative icons.
    rect(90, 410, 390, 285)
    text(285, 427, "«artifact»", size=18, align="center", color=NAVY)
    text(285, 462, "Java 17 · Swing Client", size=25, bold=True,
         align="center", color=NAVY, line_height=31)
    text(285, 522, "Thông tin sinh viên\nGiao diện làm bài\nĐồng hồ và kết quả",
         size=22, align="center", line_height=37)
    text(285, 738, "Một hoặc nhiều Client", size=21, align="center")

    rect(730, 340, 540, 436)
    text(1000, 357, "«artifact»", size=18, align="center", color=NAVY)
    text(1000, 390, "Java 17 · Swing Server", size=27, bold=True,
         align="center", color=NAVY, line_height=33)
    line([[752, 437], [1248, 437]], width=1)
    text(760, 461,
         "ServerSocket — nhận kết nối TCP\n"
         "ClientHandler — xử lý mỗi Client\n"
         "Attempt — trạng thái lượt thi\n"
         "Scheduler — chốt hạn trả lời\n"
         "JDBC — thao tác CSDL",
         size=23, line_height=42)
    text(1000, 705, "Server quyết định thời hạn và điểm", size=22,
         bold=True, align="center", color=NAVY)
    text(1000, 809, "DEMO: chỉ RAM, không kết nối SQL", size=22,
         bold=True, align="center", color=NAVY)

    rect(1520, 410, 390, 285)
    text(1715, 427, "«database»", size=18, align="center", color=NAVY)
    text(1715, 462, "SQL Server", size=27, bold=True,
         align="center", color=NAVY, line_height=33)
    text(1715, 513, "QuizTcpNhom9", size=24, bold=True,
         align="center", color=NAVY)
    text(1715, 563, "SinhVien · CauHoi\nLuotThi · ChiTietLuotThi",
         size=21, align="center", line_height=34)
    text(1715, 738, "Lưu bền vững ở chế độ SQL", size=21, align="center")

    # Communication labels sit in the gutters, outside device/artifact text boxes.
    line([[510, 510], [700, 510]], width=1.8, arrow="open")
    text(605, 391, "TCP thuần\nCổng cấu hình\nMặc định: 5000", size=19,
         bold=True, align="center", color=NAVY, line_height=26)
    text(605, 537, "Yêu cầu /\nphản hồi", size=18,
         align="center", line_height=25)

    line([[1300, 510], [1490, 510]], width=1.8, arrow="open")
    text(1395, 391, "JDBC (chế độ SQL)\nCổng cấu hình\nVí dụ: 1433", size=18,
         bold=True, align="center", color=NAVY, line_height=26)

    rect(60, 910, 1880, 275, width=1.2)
    rect(60, 910, 1880, 45, fill=PALE, width=1.2)
    text(82, 921, "Điều kiện và giới hạn của sơ đồ", size=24,
         bold=True, color=NAVY)
    deployment_notes = [
        "Client chỉ kết nối Java Server qua TCP; Client không kết nối trực tiếp SQL Server.",
        "Địa chỉ và cổng đều cấu hình được: TCP mặc định 5000; cổng SQL 1433 chỉ là ví dụ.",
        "SQL Server có thể cùng máy với Java Server hoặc nằm ở máy khác; localhost cũng được hỗ trợ.",
        "Sơ đồ minh họa topology LAN, không khẳng định đây là cấu hình triển khai thực tế đã được kiểm chứng.",
        "DEMO chỉ dùng RAM; dữ liệu mất khi tắt Server và không được lưu vào SQL Server.",
    ]
    for index, note in enumerate(deployment_notes):
        text(82, 979 + 36 * index, note, size=21, line_height=28)

    result.append(dict(
        slug="10-trien-khai",
        title="Sơ đồ triển khai (Deployment)",
        subtitle="Topology LAN minh họa; có thể triển khai cùng máy bằng localhost",
        w=2000,
        h=1300,
        elements=items,
    ))
    return result
