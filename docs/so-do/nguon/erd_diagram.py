"""ERD of the implemented SQL Server schema, not the earlier five-table proposal."""

NAVY = "#17365D"
HEADER = "#EDF3F8"
INK = "#17212B"
LINE = "#334155"
WHITE = "#FFFFFF"


def pages():
    """Return one renderer-neutral, fully editable ERD page."""
    items = []

    def rect(x, y, w, h, fill=WHITE, stroke=LINE, width=1.4):
        items.append(dict(type="rect", x=x, y=y, w=w, h=h, fill=fill,
                          stroke=stroke, width=width, radius=0))

    def line(points, width=1.4):
        items.append(dict(type="line", points=points, stroke=LINE,
                          width=width, dash=False, arrow=False))

    def text(x, y, value, size=20, bold=False, align="left", color=INK,
             line_height=26):
        items.append(dict(type="text", x=x, y=y, text=value, size=size,
                          bold=bold, align=align, color=color,
                          line_height=line_height))

    def table(x, y, title, rows):
        """Rows: key, field name, SQL type, nullable, optional row height."""
        width = 780
        title_h, column_h = 54, 36
        height = title_h + column_h + sum(row[4] if len(row) > 4 else 42 for row in rows)
        rect(x, y, width, height)
        rect(x, y, width, title_h, fill=HEADER)
        text(x + 18, y + 12, title, size=26, bold=True, color=NAVY)
        line([[x, y + title_h], [x + width, y + title_h]])
        columns_y = y + title_h
        for offset, label in ((16, "KHÓA"), (108, "THUỘC TÍNH"),
                              (410, "KIỂU SQL"), (675, "NULL?")):
            text(x + offset, columns_y + 8, label, size=18, bold=True,
                 color=NAVY, line_height=22)
        current = y + title_h + column_h
        line([[x, current], [x + width, current]], width=1)
        for row in rows:
            key, field, sql_type, nullable = row[:4]
            row_h = row[4] if len(row) > 4 else 42
            row_size = 18.5 if "\n" in field else 20
            text(x + 16, current + 10, key, size=19,
                 bold=bool(key), color=NAVY)
            text(x + 108, current + 9, field, size=row_size,
                 bold=bool(key), line_height=23)
            text(x + 410, current + 9, sql_type,
                 size=18.5 if "\n" in sql_type else 20, line_height=23)
            text(x + 675, current + 9, "Có" if nullable else "Không",
                 size=19)
            current += row_h
            if current < y + height:
                line([[x, current], [x + width, current]], width=0.65)
        return height

    # Relationships are drawn behind tables. Every segment stays in a gutter.
    line([[455, 401], [455, 660]], width=1.7)
    line([[1445, 549], [1445, 785]], width=1.7)
    line([[845, 771], [955, 771], [955, 896], [1055, 896]], width=1.7)

    table(65, 185, "SinhVien", [
        ("PK", "MaSV", "NVARCHAR(32)", False),
        ("", "HoTen", "NVARCHAR(120)", False),
        ("", "SDT", "VARCHAR(20)", False),
    ])

    table(1055, 185, "CauHoi", [
        ("PK", "MaCau", "INT IDENTITY(1,1)", False),
        ("", "NoiDung", "NVARCHAR(2000)", False),
        ("", "PhuongAnA, PhuongAnB\nPhuongAnC, PhuongAnD",
         "NVARCHAR(500)\n(mỗi cột)", False, 64),
        ("", "DapAnDung", "CHAR(1)", False),
        ("", "HoatDong", "BIT", False),
        ("", "ChuDe", "NVARCHAR(80)", False),
    ])

    table(65, 660, "LuotThi", [
        ("PK", "MaLuot", "VARCHAR(36)", False),
        ("FK", "MaSV", "NVARCHAR(32)", False),
        ("", "BatDau", "BIGINT", False),
        ("", "KetThuc", "BIGINT", True),
        ("", "TrangThai", "VARCHAR(20)", False),
        ("", "TongCau (= 10)", "INT", False),
        ("", "SoDung", "INT", False),
        ("", "SoSai", "INT", False),
        ("", "BoTrong", "INT", False),
        ("", "Diem (0..10)", "DECIMAL(4,1)", False),
    ])

    table(1055, 785, "ChiTietLuotThi", [
        ("PK, FK", "MaLuot", "VARCHAR(36)", False),
        ("PK", "ThuTu (1..10)", "INT", False),
        ("FK", "MaCau", "INT", False),
        ("", "NoiDung", "NVARCHAR(2000)", False),
        ("", "PhuongAnA, PhuongAnB\nPhuongAnC, PhuongAnD",
         "NVARCHAR(500)\n(mỗi cột)", False, 64),
        ("", "DapAnDung", "CHAR(1)", False),
        ("", "DapAnChon", "CHAR(1)", True),
        ("", "Dung", "BIT", True),
        ("", "TrangThai", "VARCHAR(16)", False),
        ("", "TraLoiLuc", "BIGINT", True),
    ])

    # Cardinality is expressed explicitly, so the image stays clear in print.
    text(477, 420, "1", size=23, bold=True, color=NAVY)
    text(477, 510, "thực hiện", size=20)
    text(477, 616, "0..*", size=23, bold=True, color=NAVY)

    text(1467, 565, "1", size=23, bold=True, color=NAVY)
    text(1467, 645, "được sử dụng", size=20)
    text(1467, 742, "0..*", size=23, bold=True, color=NAVY)

    text(869, 739, "1", size=23, bold=True, color=NAVY)
    text(981, 861, "0..10", size=23, bold=True, color=NAVY)
    text(955, 686, "chứa\nchi tiết", size=20, align="center",
         line_height=26)

    rect(65, 1370, 1770, 270, width=1.2)
    text(85, 1385, "Ràng buộc và ý nghĩa dữ liệu", size=24,
         bold=True, color=NAVY)
    notes = [
        "PK: khóa chính; FK: khóa ngoại. Khóa chính của ChiTietLuotThi là (MaLuot, ThuTu).",
        "UNIQUE (MaLuot, MaCau): một câu hỏi không lặp lại trong cùng lượt thi. DapAnDung và DapAnChon nhận A, B, C hoặc D.",
        "NoiDung, PhuongAnA–D, DapAnDung trong chi tiết là bản chụp lúc bắt đầu thi, giữ nguyên khi ngân hàng câu hỏi được sửa.",
        "PK và CHECK ThuTu giới hạn tối đa 10 chi tiết/lượt; chương trình tạo đủ 10 dòng và chỉ hoàn thành khi đã chốt đủ.",
        "SoDung, SoSai, BoTrong không âm và tổng không quá 10. BIGINT lưu thời điểm theo mili giây từ epoch của Java.",
        "LuotThi.TrangThai: IN_PROGRESS / COMPLETED / INTERRUPTED.",
        "ChiTietLuotThi.TrangThai: PENDING / ANSWERED / TIMED_OUT / SKIPPED.",
        "Nguồn đối chiếu: database/01_schema.sql và server/.../SqlRepository.java; không có bảng PhuongAn riêng.",
    ]
    for index, note in enumerate(notes):
        text(85, 1426 + index * 25, note, size=19, line_height=25)

    return [dict(
        slug="09-erd-csdl",
        title="Sơ đồ thực thể – quan hệ dữ liệu",
        subtitle="ERD vật lý của ExamFlow — bốn bảng đúng theo cơ sở dữ liệu hiện tại",
        w=1900,
        h=1740,
        elements=items,
    )]
