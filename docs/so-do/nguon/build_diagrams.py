"""Reproducible, editable ExamFlow technical diagrams (no network required).

One geometry model produces vector PDF/SVG, high-resolution PNG and native
draw.io elements. The diagrams describe the current implementation, not the
five-table / service-class proposal in the original outline.
"""
from __future__ import annotations

import html
import json
import math
import textwrap
import zipfile
from pathlib import Path
from xml.etree import ElementTree as ET

from PIL import Image, ImageDraw, ImageFont
from reportlab.pdfgen import canvas
from reportlab.pdfbase import pdfmetrics
from reportlab.pdfbase.ttfonts import TTFont

ROOT = Path(__file__).resolve().parents[3]
OUT = ROOT / "output" / "so-do"
PDF = ROOT / "output" / "pdf" / "ExamFlow-Bo-so-do.pdf"
FONT = Path("C:/Windows/Fonts/arial.ttf")
BOLD = Path("C:/Windows/Fonts/arialbd.ttf")
NAVY, PALE, INK, LINE, MUTED = "#17365D", "#EDF3F8", "#17212B", "#334155", "#526170"
WHITE = "#FFFFFF"
_fonts = {}


def font(size, bold=False, scale=1):
    key = (round(size * scale), bold)
    if key not in _fonts:
        _fonts[key] = ImageFont.truetype(str(BOLD if bold else FONT), key[0])
    return _fonts[key]


def measure(text, size, bold=False):
    return font(size, bold, 4).getlength(text) / 4


def wrap(text, width, size=21, bold=False):
    result = []
    for paragraph in text.split("\n"):
        line = ""
        for word in paragraph.split():
            trial = (line + " " + word).strip()
            if line and measure(trial, size, bold) > width:
                result.append(line)
                line = word
            else:
                line = trial
        result.append(line)
    return "\n".join(result)


class Sheet:
    def __init__(self, slug, title, subtitle, w=1900, h=1400):
        self.p = dict(slug=slug, title=title, subtitle=subtitle, w=w, h=h, elements=[])

    def add(self, kind, **kw):
        obj = dict(type=kind, **kw)
        self.p["elements"].append(obj)
        return obj

    def rect(self, x, y, w, h, fill=WHITE, stroke=LINE, width=1.5, radius=0):
        return self.add("rect", x=x, y=y, w=w, h=h, fill=fill, stroke=stroke, width=width, radius=radius)

    def ellipse(self, x, y, w, h, fill=WHITE, stroke=LINE, width=1.5):
        return self.add("ellipse", x=x, y=y, w=w, h=h, fill=fill, stroke=stroke, width=width)

    def line(self, points, arrow=False, dash=False, width=1.6, stroke=LINE):
        return self.add("line", points=points, arrow=arrow, dash=dash, width=width, stroke=stroke)

    def text(self, x, y, text, size=21, bold=False, align="left", color=INK, line_height=None):
        return self.add("text", x=x, y=y, text=text, size=size, bold=bold, align=align,
                        color=color, line_height=line_height or round(size * 1.3, 2))

    def box(self, x, y, w, h, title, body="", size=21, fill=WHITE, header=True):
        self.rect(x, y, w, h, fill=fill)
        if header:
            self.rect(x, y, w, 56, fill=PALE)
            self.text(x + 20, y + 14, title, 25, True, color=NAVY)
            if body:
                self.text(x + 20, y + 78, wrap(body, w - 40, size), size)
        else:
            value = wrap(title + ("\n" + body if body else ""), w - 30, size)
            lines = value.count("\n") + 1
            self.text(x + w / 2, y + (h - lines * size * 1.3) / 2, value, size,
                      align="center")

    def note(self, x, y, w, h, text, size=20):
        self.rect(x, y, w, h, fill=PALE, stroke="#9AAABA", width=1)
        self.text(x + 16, y + 12, wrap(text, w - 32, size), size, color=INK)

    def diamond(self, cx, cy, w, h, text, size=21):
        self.add("polygon", points=[[cx, cy-h/2], [cx+w/2, cy], [cx, cy+h/2], [cx-w/2, cy]],
                 fill=WHITE, stroke=LINE, width=1.6)
        n = text.count("\n") + 1
        self.text(cx, cy - n * size * 1.3 / 2, text, size, align="center")


def architecture():
    d = Sheet("01-kien-truc-he-thong", "01. Kiến trúc hệ thống", "Java 17 Swing → Java Server qua TCP → SQL Server qua JDBC", h=1240)
    for x, title, body in [
        (65, "JAVA CLIENT", "Giao diện Swing của thí sinh\n\n• Nhập địa chỉ / cổng Server\n• Gửi cấu hình SQL và thông tin SV\n• Hiển thị câu hỏi, lựa chọn A–D\n• Hiển thị đồng hồ và tiến độ\n• Gửi đáp án hoặc bỏ qua\n• Xem kết quả và xem lại đáp án"),
        (710, "JAVA SERVER", "Điều phối và xử lý nghiệp vụ\n\n• ServerSocket nhận nhiều Client\n• ClientHandler đọc / ghi thông điệp\n• Attempt giữ bộ đề và tiến độ\n• Scheduler thực thi thời hạn\n• Chấm điểm, ghi từng câu trả lời\n• Quản trị ngân hàng, gửi thông báo"),
        (1355, "SQL SERVER", "Lưu trữ dữ liệu ở chế độ SQL\n\nSinhVien — thông tin người thi\nCauHoi — ngân hàng + A–D + khóa\nLuotThi — tiến độ, điểm, trạng thái\nChiTietLuotThi — snapshot từng câu\n\nGiao dịch JDBC: begin / answer / finish\nCOMMIT thành công trước xác nhận")
    ]:
        d.box(x, 260, 480, 475, title, body, size=21)
    d.line([[545, 390], [710, 390]], "triangle", stroke=NAVY, width=2)
    d.line([[710, 590], [545, 590]], "triangle", stroke=NAVY, width=2)
    d.text(627, 315, "TCP\n5000*", 22, True, "center", NAVY)
    d.text(627, 425, "Yêu cầu", 18, align="center")
    d.text(627, 625, "Câu hỏi / ACK\nkết quả / notice", 18, align="center")
    d.line([[1190, 390], [1355, 390]], "triangle", stroke=NAVY, width=2)
    d.line([[1355, 590], [1190, 590]], "triangle", stroke=NAVY, width=2)
    d.text(1272, 315, "JDBC\n1433*", 22, True, "center", NAVY)
    d.text(1272, 425, "Truy vấn / ghi", 18, align="center")
    d.text(1272, 625, "Dữ liệu / COMMIT", 18, align="center")
    d.note(65, 795, 1770, 94, "Hợp đồng bài thi: đúng 10 câu, 30 giây/câu. Server đặt hạn trước khi xếp câu hỏi vào hàng gửi; đồng hồ Client chỉ hỗ trợ hiển thị. Server quyết định chấp nhận đáp án và tính điểm.", 23)
    d.box(65, 940, 850, 155, "Nguồn dữ liệu thay thế: DEMO", "DemoRepository dùng ngân hàng và kết quả trong RAM; không kết nối SQL. Không tự chuyển sang DEMO khi SQL gặp lỗi.", size=21)
    d.box(985, 940, 850, 155, "Ranh giới kỹ thuật", "Client không truy cập SQL trực tiếp. Quản trị ngân hàng SQL dùng kết nối riêng trên máy chạy Server.", size=21)
    d.text(65, 1135, "* Cổng có thể cấu hình; 5000 là giá trị mặc định ứng dụng, 1433 là ví dụ SQL Server.", 19, color=MUTED)
    return d.p


def activity():
    d = Sheet("03-quy-trinh-thi", "03. Lưu đồ quy trình thi", "Có nhánh nhập lại khi kết nối lỗi; Server chốt đúng một lần cho mỗi câu", w=1950, h=1710)
    d.rect(65, 155, 865, 1380, stroke="#BAC4CE", width=1)
    d.rect(1020, 155, 865, 1380, stroke="#BAC4CE", width=1)
    d.text(95, 176, "A. Kết nối và khởi tạo", 25, True, color=NAVY)
    d.text(1050, 176, "B. Thực hiện bài thi", 25, True, color=NAVY)
    c, r = 500, 1450
    d.ellipse(c-11, 240, 22, 22, fill=INK)
    d.line([[c, 262], [c, 295]], "triangle")
    d.box(260, 295, 480, 70, "Client: nhập địa chỉ, cổng Server", header=False)
    d.line([[c, 365], [c, 400]], "triangle")
    d.box(260, 400, 480, 65, "Client: mở kết nối TCP + HELLO", header=False)
    d.line([[c, 465], [c, 505]], "triangle")
    d.diamond(c, 560, 300, 110, "Kết nối\nthành công?")
    d.line([[350, 560], [150, 560], [150, 330], [260, 330]], "triangle")
    d.text(178, 490, "Không: báo lỗi,\nnhập lại", 19)
    d.line([[c, 615], [c, 665]], "triangle")
    d.text(515, 626, "Có", 19)
    d.box(260, 665, 480, 80, "Client: nhập và gửi cấu hình CSDL\n(CMD_SQL_CONFIG)", header=False)
    d.line([[c, 745], [c, 780]], "triangle")
    d.box(260, 780, 480, 65, "Server: thử kết nối JDBC / nguồn DEMO", header=False)
    d.line([[c, 845], [c, 880]], "triangle")
    d.diamond(c, 935, 300, 110, "Cấu hình\nhợp lệ?")
    d.line([[650, 935], [835, 935], [835, 705], [740, 705]], "triangle")
    d.text(688, 880, "Không: sửa\ncấu hình", 19)
    d.line([[c, 990], [c, 1045]], "triangle")
    d.text(515, 1003, "Có", 19)
    d.box(260, 1045, 480, 90, "Client gửi thông tin sinh viên\nServer kiểm tra, giữ trong RAM", header=False)
    d.line([[c, 1135], [c, 1170]], "triangle")
    d.box(235, 1170, 530, 115, "Client chọn chủ đề / bắt đầu\nServer chọn 10 câu, tạo snapshot\nSQL: ghi SV + lượt + 10 chi tiết; COMMIT", size=20, header=False)
    d.line([[c, 1285], [c, 1320]], "triangle")
    d.ellipse(c-22, 1320, 44, 44)
    d.text(c, 1328, "A", 23, True, "center", NAVY)
    d.note(115, 1400, 765, 94, "Dữ liệu không hợp lệ, thiếu 10 câu hoặc ghi SQL lỗi: báo lỗi, không mở bài thi. DEMO thực hiện lưu trong bộ nhớ.", 20)
    d.ellipse(r-22, 240, 44, 44)
    d.text(r, 248, "A", 23, True, "center", NAVY)
    d.line([[r, 284], [r, 325]], "triangle")
    d.box(1200, 325, 500, 90, "Server đặt deadline 30 giây, hẹn timer\nGửi câu hỏi; Client hiển thị", header=False)
    d.line([[r, 415], [r, 460]], "triangle")
    d.diamond(r, 520, 310, 120, "Sự kiện\nchốt câu?", 23)
    d.line([[1295, 520], [1210, 520], [1210, 640]], "triangle")
    d.text(1190, 565, "Đáp án hợp lệ\ntrước hạn", 19, align="right")
    d.line([[1605, 520], [1690, 520], [1690, 640]], "triangle")
    d.text(1660, 565, "Hết hạn", 19)
    d.box(1055, 640, 350, 95, "Server đối chiếu khóa đáp án\nGhi ANSWERED / SKIPPED", size=20, header=False)
    d.box(1495, 640, 350, 95, "Timer chốt bỏ trống\nGhi TIMED_OUT", size=20, header=False)
    d.line([[1230, 735], [1230, 790], [r, 790]])
    d.line([[1670, 735], [1670, 790], [r, 790]])
    d.line([[r, 790], [r, 835]], "triangle")
    d.box(1200, 835, 500, 100, "Cùng khóa Attempt: chỉ chốt một lần\nLưu chi tiết + số đếm; COMMIT\nACK cho đáp án sau khi lưu thành công", size=20, header=False)
    d.line([[r, 935], [r, 985]], "triangle")
    d.diamond(r, 1045, 300, 120, "Đã xử lý\nđủ 10 câu?", 22)
    d.line([[1300, 1045], [1042, 1045], [1042, 370], [1200, 370]], "triangle")
    d.text(1080, 1070, "Chưa: câu tiếp", 19)
    d.line([[r, 1105], [r, 1170]], "triangle")
    d.text(1468, 1126, "Đủ", 19)
    d.box(1200, 1170, 500, 100, "Server tổng kết: điểm = số câu đúng\nLưu COMPLETED và kết quả\nCOMMIT thành công mới gửi CMD_RESULT", size=20, header=False)
    d.line([[r, 1270], [r, 1310]], "triangle")
    d.box(1200, 1310, 500, 70, "Client hiển thị kết quả và xem lại đáp án", size=20, header=False)
    d.line([[r, 1380], [r, 1430]], "triangle")
    d.ellipse(r-16, 1430, 32, 32)
    d.ellipse(r-10, 1436, 20, 20, fill=INK)
    d.text(65, 1570, "Đáp án đến muộn hoặc trùng không được sửa câu đã chốt. Lỗi ghi SQL kết thúc lượt bằng lỗi, không báo hoàn thành giả.", 21, color=MUTED)
    return d.p


def seq_base(slug, title, subtitle, actors, w=1900, h=1600):
    d = Sheet(slug, title, subtitle, w, h)
    for x, name in actors:
        d.line([[x, 225], [x, h-175]], dash=True, width=1, stroke="#9AA6B2")
        d.box(x-132, 155, 264, 70, name, size=23, fill=PALE, header=False)
    return d


def msg(d, a, b, y, label, reply=False, size=21):
    d.line([[a, y], [b, y]], "open" if reply else "triangle", dash=reply)
    d.text((a+b)/2, y-(label.count("\n")+1)*size*1.3-9, label, size, align="center")


def selfmsg(d, x, y, label, width=65, size=20):
    d.line([[x, y], [x+width, y], [x+width, y+34], [x, y+34]], "triangle")
    d.text(x+width+18, y-8, label, size)


def frame(d, x, y, w, h, kind, condition):
    d.rect(x, y, w, h, fill="none", stroke="#64748B", width=1.3)
    d.rect(x, y, 70, 34, fill=PALE, stroke="#64748B", width=1.2)
    d.text(x+35, y+6, kind, 20, True, "center", NAVY)
    d.text(x+88, y+7, condition, 20, True, color=NAVY)


def seq_connect():
    u,c,s,q=190,660,1160,1690
    d=seq_base("04-sequence-ket-noi", "04. Trình tự thiết lập kết nối", "Hai bước độc lập: kết nối TCP tới Java Server, sau đó Server kết nối SQL", [(u,"Người sử dụng"),(c,"Java Client"),(s,"Java Server"),(q,"SQL Server")], h=1620)
    frame(d,50,245,1800,580,"loop","")
    d.text(900,253,"[lặp đến khi TCP và HELLO thành công]",20,True,color=NAVY)
    msg(d,u,c,295,"Nhập địa chỉ, cổng Server")
    msg(d,c,s,370,"Socket.connect(host, port)")
    frame(d,70,410,1760,390,"alt","[kết quả kết nối TCP]")
    d.text(95,465,"[TCP thành công]",20,True)
    msg(d,c,s,530,"CMD_HELLO(RESUME, REVIEW_OPTIONS)",size=19)
    msg(d,s,c,595,"OK(SERVER, phiên bản, chế độ)",True)
    d.line([[70,630],[1830,630]],dash=True,width=1)
    d.text(95,650,"[TCP lỗi / timeout]",20,True)
    msg(d,c,u,735,"Thông báo lỗi; nhập lại địa chỉ / cổng",True,size=19)
    d.note(865,675,850,77,"Khi Socket không kết nối được, Client nhận exception cục bộ; không có thông điệp lỗi TCP do Server gửi.",19)
    frame(d,50,835,1800,585,"loop","")
    d.text(900,843,"[lặp đến khi cấu hình CSDL hợp lệ]",20,True,color=NAVY)
    msg(d,u,c,875,"Nhập cấu hình SQL")
    msg(d,c,s,940,"CMD_SQL_CONFIG(host, port, database, user, password, …)",size=18)
    msg(d,s,q,1010,"JDBC: mở kết nối, kiểm tra truy vấn")
    frame(d,70,1050,1760,350,"alt","[kết quả kết nối CSDL]")
    d.text(95,1105,"[SQL hợp lệ]",20,True)
    msg(d,q,s,1165,"Kết nối / truy vấn thành công",True)
    msg(d,s,c,1220,"OK(DATABASE, mô tả, SQL_SERVER)",True,size=19)
    d.line([[70,1250],[1830,1250]],dash=True,width=1)
    d.text(95,1270,"[SQL lỗi]",20,True)
    msg(d,s,c,1350,"ERROR(DATABASE_ERROR, thông báo an toàn)",True,size=19)
    d.note(80,1440,1740,82,"SQL lỗi: Client cho sửa và thử lại cấu hình. Chế độ DEMO tạo DemoRepository trong RAM, bỏ qua JDBC. Username / password là tài khoản SQL, không phải tài khoản đăng nhập sinh viên.",21)
    return d.p


def seq_begin():
    c,s,q=300,925,1585
    d=seq_base("05-sequence-khoi-tao-luot-thi", "05. Trình tự khởi tạo lượt thi", "Thông tin sinh viên chỉ được ghi SQL cùng giao dịch tạo lượt thi", [(c,"Java Client"),(s,"Java Server / Attempt"),(q,"SQL Server")], h=1680)
    msg(d,c,s,295,"CMD_STUDENT_INFO(mã SV, họ tên, SĐT)",size=20)
    selfmsg(d,s,350,"Kiểm tra, chuẩn hóa; giữ Student trong RAM",size=19)
    msg(d,s,c,450,"OK(STUDENT, mã SV)",True)
    msg(d,c,s,520,"CMD_TOPICS()")
    msg(d,s,q,590,"Đọc số câu đang hoạt động theo chủ đề",size=20)
    msg(d,q,s,660,"Danh sách chủ đề / số câu",True)
    msg(d,s,c,730,"CMD_TOPICS(chủ đề, số câu, …)",True)
    msg(d,c,s,810,"CMD_START_EXAM(chủ đề)")
    selfmsg(d,s,865,"Kiểm tra đủ câu, không trùng lượt đang thi;\nxáo trộn, chọn 10 câu, giữ snapshot",size=19)
    frame(d,810,965,995,270,"critical","SqlRepository.begin() — một transaction")
    msg(d,s,q,1055,"MERGE SinhVien; INSERT LuotThi(IN_PROGRESS)",size=19)
    msg(d,s,q,1130,"INSERT 10 ChiTietLuotThi(PENDING) + snapshot",size=19)
    msg(d,q,s,1200,"COMMIT thành công",True)
    msg(d,s,c,1305,"CMD_SESSION(attemptId, token)*",size=20)
    selfmsg(d,s,1360,"Đặt deadline đơn điệu + hẹn timer 30 giây",size=19)
    msg(d,s,c,1460,"CMD_QUESTION(câu 1/10, A–D, deadline)",size=20)
    d.note(80,1525,1740,74,"* Chỉ gửi CMD_SESSION nếu Client thương lượng RESUME. Nếu tạo lượt thất bại: rollback và ERROR; không phát câu đầu. DEMO thực hiện các thao tác tương ứng trong RAM.",20)
    return d.p


def seq_exam():
    c,s,t,q=225,790,1260,1770
    d=seq_base("06-sequence-lam-bai-cham-luu", "06. Trình tự làm bài, chấm và lưu", "Đáp án và timeout cạnh tranh cùng khóa Attempt; COMMIT trước ACK / kết quả", [(c,"Java Client"),(s,"Server / Attempt"),(t,"Scheduler"),(q,"SQL Server")], w=2000,h=1930)
    frame(d,65,260,1870,1140,"loop","[câu 1..10]")
    msg(d,s,t,355,"Hẹn timer theo deadline 30 giây",size=20)
    msg(d,s,c,435,"CMD_QUESTION(không có khóa đáp án)",size=20)
    d.note(92,465,540,63,"Client hiển thị câu và đồng hồ ước tính.",19)
    frame(d,85,570,1830,650,"alt","[nguồn chốt câu]")
    d.text(105,622,"[đáp án hợp lệ trước hạn]",20,True)
    msg(d,c,s,695,"CMD_SUBMIT_ANSWER(lượt, câu, A–D / rỗng)",size=18)
    d.note(875,660,865,65,"Trong khóa Attempt: kiểm tra đúng transport, mã lượt, mã câu và hạn Server.",19)
    msg(d,s,q,780,"answer(): lưu ANSWERED / SKIPPED + cập nhật số đếm",size=20)
    msg(d,q,s,845,"COMMIT thành công",True)
    msg(d,s,c,910,"CMD_ANSWER_ACK(true, thông báo)",True,size=20)
    d.line([[85,950],[1915,950]],dash=True,width=1)
    d.text(105,970,"[hết hạn trước khi có đáp án hợp lệ]",20,True)
    msg(d,t,s,1045,"onTimeout() — cùng khóa Attempt",size=19)
    msg(d,s,q,1125,"answer(): lưu TIMED_OUT, tăng số bỏ trống",size=20)
    msg(d,q,s,1190,"COMMIT thành công",True)
    selfmsg(d,s,1270,"Chuyển chỉ số câu; chưa đủ 10 thì lặp lại",size=19)
    d.text(110,1350,"Câu đã chốt không được sửa lại. Timeout không có lệnh CMD_TIMEOUT riêng.",20,color=MUTED)
    selfmsg(d,s,1465,"Tổng hợp đúng / sai / bỏ trống; điểm = số đúng",size=20)
    msg(d,s,q,1560,"finish(): lưu COMPLETED, điểm và thời gian kết thúc",size=20)
    msg(d,q,s,1635,"COMMIT thành công; đủ 10 chi tiết đã chốt",True,size=20)
    msg(d,s,c,1715,"CMD_RESULT(kết quả + review + đáp án đúng)",size=19)
    d.note(80,1770,1840,78,"Đáp án muộn / trùng nhận ACK(false), không đổi kết quả đã lưu. Lỗi JDBC dẫn đến ERROR và hủy lượt, không phát kết quả hoàn thành. Mất TCP có RESUME: timer vẫn chạy, nối lại không gia hạn câu.",21)
    return d.p


def decorate(page, index, total):
    page = dict(page, elements=list(page["elements"]))
    if not page["title"][:2].isdigit():
        page["title"] = f"{index:02d}. {page['title']}"
    header = Sheet("", "", "", page["w"], page["h"])
    header.text(52, 36, page["title"], 30, True, color=NAVY)
    header.text(52, 82, page["subtitle"], 18, color=MUTED)
    header.line([[52,120],[page["w"]-52,120]], stroke=NAVY, width=2)
    footer = Sheet("", "", "", page["w"], page["h"])
    footer.line([[52,page["h"]-64],[page["w"]-52,page["h"]-64]], stroke="#BCC6CF", width=.8)
    footer.text(52, page["h"]-44, "ExamFlow | Nhóm 09 · Đề tài 02 | Thiết kế theo mã nguồn hiện tại", 16, color=MUTED)
    footer.text(page["w"]-52, page["h"]-44, f"{index:02d} / {total:02d}", 16, align="right", color=MUTED)
    page["elements"] = header.p["elements"] + page["elements"] + footer.p["elements"]
    return page


def arrow_geometry(e):
    if not e.get("arrow") or len(e["points"]) < 2:
        return []
    p, tip = e["points"][-2:]
    a = math.atan2(tip[1]-p[1], tip[0]-p[0])
    n = 13 if e["arrow"] == "hollow" else 10
    b = (tip[0]-n*math.cos(a),tip[1]-n*math.sin(a))
    spread = 6 if e["arrow"] == "hollow" else 4
    return [[b[0]+spread*math.sin(a),b[1]-spread*math.cos(a)],tip,
            [b[0]-spread*math.sin(a),b[1]+spread*math.cos(a)]]


def svg(page, path):
    ns = "http://www.w3.org/2000/svg"
    ET.register_namespace("", ns)
    root = ET.Element(f"{{{ns}}}svg", width=str(page["w"]),height=str(page["h"]),viewBox=f'0 0 {page["w"]} {page["h"]}')
    ET.SubElement(root, "title").text = page["title"]
    ET.SubElement(root, "desc").text = page["subtitle"]
    ET.SubElement(root,"rect",x="0",y="0",width="100%",height="100%",fill=WHITE)
    def poly(points, fill, stroke, width):
        ET.SubElement(root, "polygon" if fill != "none" else "polyline", points=" ".join(f"{x},{y}" for x,y in points),fill=fill,stroke=stroke,**{"stroke-width":str(width),"stroke-linejoin":"round"})
    for e in page["elements"]:
        typ=e["type"]
        if typ in ("rect","ellipse"):
            a = dict(fill=e.get("fill",WHITE),stroke=e.get("stroke",LINE),**{"stroke-width":str(e.get("width",1.4))})
            if typ=="rect":
                a.update(x=str(e["x"]),y=str(e["y"]),width=str(e["w"]),height=str(e["h"]),rx=str(e.get("radius",0)))
            else:
                a.update(cx=str(e["x"]+e["w"]/2),cy=str(e["y"]+e["h"]/2),rx=str(e["w"]/2),ry=str(e["h"]/2))
            ET.SubElement(root,typ,**a)
        elif typ=="polygon":
            poly(e["points"],e.get("fill",WHITE),e.get("stroke",LINE),e.get("width",1.4))
        elif typ=="line":
            attrs={"points":" ".join(f"{x},{y}" for x,y in e["points"]),"fill":"none","stroke":e.get("stroke",LINE),"stroke-width":str(e.get("width",1.4))}
            if e.get("dash"): attrs["stroke-dasharray"]="7 6"
            ET.SubElement(root,"polyline",**attrs)
            pts=arrow_geometry(e)
            if pts:
                fill="none" if e["arrow"]=="open" else WHITE if e["arrow"]=="hollow" else e.get("stroke",LINE)
                poly(pts,fill,e.get("stroke",LINE),e.get("width",1.4))
        elif typ=="text":
            s=e.get("size",20)
            el=ET.SubElement(root,"text",x=str(e["x"]),y=str(e["y"]+s*.9),fill=e.get("color",INK),**{"font-family":"Arial, Helvetica, sans-serif","font-size":str(s),"font-weight":"700" if e.get("bold") else "400","text-anchor":{"left":"start","center":"middle","right":"end"}.get(e.get("align"),"start")})
            for j,line in enumerate(e["text"].split("\n")):
                ET.SubElement(el,"tspan",x=str(e["x"]),dy="0" if j==0 else str(e.get("line_height",s*1.3))).text=line
    ET.indent(root)
    ET.ElementTree(root).write(path,encoding="utf-8",xml_declaration=True)


def pdf_page(c, page):
    # 0.6 pt per design unit keeps body text around 11–14 pt without rasterizing.
    scale=.6
    c.setPageSize((page["w"]*scale,page["h"]*scale))
    c.saveState(); c.scale(scale,scale)
    H=page["h"]
    def color(value):
        return tuple(int(value[i:i+2],16)/255 for i in (1,3,5))
    def path_points(points, close=False):
        p=c.beginPath(); p.moveTo(points[0][0],H-points[0][1])
        for x,y in points[1:]: p.lineTo(x,H-y)
        if close:p.close()
        return p
    for e in page["elements"]:
        typ=e["type"]
        c.setLineWidth(e.get("width",1.4)); c.setDash([7,6] if e.get("dash") else [])
        c.setStrokeColorRGB(*color(e.get("stroke",LINE)))
        if typ in ("rect","ellipse","polygon"):
            fill=e.get("fill",WHITE)
            if fill!="none":c.setFillColorRGB(*color(fill))
            if typ=="rect":
                c.roundRect(e["x"],H-e["y"]-e["h"],e["w"],e["h"],e.get("radius",0),stroke=1,fill=fill!="none")
            elif typ=="ellipse":
                c.ellipse(e["x"],H-e["y"]-e["h"],e["x"]+e["w"],H-e["y"],stroke=1,fill=fill!="none")
            else:c.drawPath(path_points(e["points"],True),stroke=1,fill=fill!="none")
        elif typ=="line":
            c.drawPath(path_points(e["points"]),stroke=1)
            pts=arrow_geometry(e)
            if pts:
                c.setDash([])
                fill=e["arrow"]!="open"
                c.setFillColorRGB(*color(WHITE if e["arrow"]=="hollow" else e.get("stroke",LINE)))
                c.drawPath(path_points(pts,fill),stroke=1,fill=fill)
        elif typ=="text":
            s=e.get("size",20);c.setFont("ArialBold" if e.get("bold") else "Arial",s)
            c.setFillColorRGB(*color(e.get("color",INK)))
            method={"center":c.drawCentredString,"right":c.drawRightString}.get(e.get("align"),c.drawString)
            for j,line in enumerate(e["text"].split("\n")):
                method(e["x"],H-e["y"]-s*.9-j*e.get("line_height",s*1.3),line)
    c.restoreState();c.showPage()


def png(page,path,scale=2):
    im=Image.new("RGB",(round(page["w"]*scale),round(page["h"]*scale)),WHITE)
    dr=ImageDraw.Draw(im)
    def coords(points):return [(round(x*scale),round(y*scale)) for x,y in points]
    for e in page["elements"]:
        typ=e["type"];stroke=e.get("stroke",LINE);sw=max(1,round(e.get("width",1.4)*scale))
        if typ in ("rect","ellipse"):
            xy=(round(e["x"]*scale),round(e["y"]*scale),round((e["x"]+e["w"])*scale),round((e["y"]+e["h"])*scale))
            fill=None if e.get("fill")=="none" else e.get("fill",WHITE)
            if typ=="rect":dr.rounded_rectangle(xy,radius=round(e.get("radius",0)*scale),fill=fill,outline=stroke,width=sw)
            else:dr.ellipse(xy,fill=fill,outline=stroke,width=sw)
        elif typ=="polygon":
            points=coords(e["points"])
            dr.polygon(points,fill=None if e.get("fill")=="none" else e.get("fill",WHITE))
            dr.line(points+[points[0]],fill=stroke,width=sw,joint="curve")
        elif typ=="line":
            points=coords(e["points"])
            if e.get("dash"):
                for (x1,y1),(x2,y2) in zip(points,points[1:]):
                    length=math.hypot(x2-x1,y2-y1)
                    if length:
                        for a in range(0,int(length),13*scale):
                            b=min(a+7*scale,length)
                            dr.line([(x1+(x2-x1)*a/length,y1+(y2-y1)*a/length),(x1+(x2-x1)*b/length,y1+(y2-y1)*b/length)],fill=stroke,width=sw)
            else:dr.line(points,fill=stroke,width=sw,joint="curve")
            pts=arrow_geometry(e)
            if pts:
                ap=coords(pts)
                if e["arrow"]!="open":dr.polygon(ap,fill=WHITE if e["arrow"]=="hollow" else stroke)
                dr.line(ap+([ap[0]] if e["arrow"]!="open" else []),fill=stroke,width=sw,joint="curve")
        elif typ=="text":
            size=e.get("size",20);f=font(size,e.get("bold",False),scale)
            anchor={"center":"ms","right":"rs"}.get(e.get("align"),"ls")
            for j,line in enumerate(e["text"].split("\n")):
                dr.text((e["x"]*scale,(e["y"]+size*.9+j*e.get("line_height",size*1.3))*scale),line,font=f,fill=e.get("color",INK),anchor=anchor)
    im.save(path,dpi=(240,240),optimize=True)


def drawio(pages,path):
    root=ET.Element("mxfile",host="app.diagrams.net",version="24.7.17",type="device")
    for p in pages:
        diagram=ET.SubElement(root,"diagram",id=p["slug"],name=p["title"])
        model=ET.SubElement(diagram,"mxGraphModel",dx="0",dy="0",grid="1",gridSize="10",guides="1",tooltips="1",connect="1",arrows="1",fold="1",page="1",pageScale="1",pageWidth=str(p["w"]),pageHeight=str(p["h"]),math="0",shadow="0")
        r=ET.SubElement(model,"root");ET.SubElement(r,"mxCell",id="0");ET.SubElement(r,"mxCell",id="1",parent="0")
        for i,e in enumerate(p["elements"],2):
            typ=e["type"];style=f'strokeColor={e.get("stroke",LINE)};strokeWidth={e.get("width",1.4)};'
            attrs=dict(id=str(i),parent="1")
            if typ=="line":
                arrow=e.get("arrow");ends={"open":"open","triangle":"block","hollow":"block"}
                style+=f'endArrow={ends.get(arrow,"none")};endFill={0 if arrow=="hollow" else 1};rounded=0;'
                if e.get("dash"):style+="dashed=1;dashPattern=7 6;"
                attrs.update(edge="1",style=style)
                cell=ET.SubElement(r,"mxCell",**attrs)
                g=ET.SubElement(cell,"mxGeometry",relative="1",**{"as":"geometry"})
                for point,name in [(e["points"][0],"sourcePoint"),(e["points"][-1],"targetPoint")]:
                    ET.SubElement(g,"mxPoint",x=str(point[0]),y=str(point[1]),**{"as":name})
                if len(e["points"])>2:
                    arr=ET.SubElement(g,"Array",**{"as":"points"})
                    for x,y in e["points"][1:-1]:ET.SubElement(arr,"mxPoint",x=str(x),y=str(y))
            else:
                if typ=="text":
                    size=e.get("size",20);align=e.get("align","left");lines=e["text"].split("\n")
                    w=max(measure(s,size,e.get("bold",False)) for s in lines)+12
                    h=len(lines)*e.get("line_height",size*1.3)+5
                    x=e["x"]-(w/2 if align=="center" else w if align=="right" else 0)
                    y=e["y"]
                    style=f'text;html=0;strokeColor=none;fillColor=none;align={align};verticalAlign=top;whiteSpace=wrap;spacing=0;fontFamily=Arial;fontSize={size};fontColor={e.get("color",INK)};fontStyle={1 if e.get("bold") else 0};'
                    attrs["value"]=e["text"]
                elif typ=="polygon":
                    # All polygons here are UML decision diamonds. Arrowheads are native edges.
                    xs,ys=zip(*e["points"]);x,y=min(xs),min(ys);w,h=max(xs)-x,max(ys)-y
                    style+="rhombus;fillColor="+e.get("fill",WHITE)+";"
                else:
                    x,y,w,h=e["x"],e["y"],e["w"],e["h"]
                    style+=("ellipse;" if typ=="ellipse" else "rounded=0;")+f'fillColor={e.get("fill",WHITE)};'
                attrs.update(vertex="1",style=style)
                cell=ET.SubElement(r,"mxCell",**attrs)
                ET.SubElement(cell,"mxGeometry",x=str(x),y=str(y),width=str(w),height=str(h),**{"as":"geometry"})
    ET.indent(root)
    ET.ElementTree(root).write(path,encoding="utf-8",xml_declaration=True)


def validate(pages):
    warnings=[]
    for p in pages:
        for i,e in enumerate(p["elements"]):
            if e["type"]=="text":
                s=e.get("size",20);w=max(measure(t,s,e.get("bold",False)) for t in e["text"].split("\n"))
                left=e["x"]-(w/2 if e.get("align")=="center" else w if e.get("align")=="right" else 0)
                right=left+w;bottom=e["y"]+s+(e["text"].count("\n"))*e.get("line_height",s*1.3)
                if left<0 or right>p["w"] or bottom>p["h"] or e["y"]<0:
                    warnings.append(dict(page=p["slug"],element=i,text=e["text"],bounds=[left,right,bottom]))
    if warnings:raise ValueError(json.dumps(warnings,ensure_ascii=False,indent=2))


def build():
    from class_diagrams import pages as class_pages
    from erd_diagram import pages as erd_pages
    from usecase_deployment import pages as other_pages
    pages=[architecture(),activity(),seq_connect(),seq_begin(),seq_exam()]+class_pages()+erd_pages()+other_pages()
    pages=sorted(pages,key=lambda p:p["slug"])
    assert len(pages)==10 and len({p["slug"] for p in pages})==10
    pages=[decorate(p,i+1,len(pages)) for i,p in enumerate(pages)]
    validate(pages)
    for sub in ("png","svg","nguon"):(OUT/sub).mkdir(parents=True,exist_ok=True)
    PDF.parent.mkdir(parents=True,exist_ok=True)
    pdfmetrics.registerFont(TTFont("Arial",str(FONT)))
    pdfmetrics.registerFont(TTFont("ArialBold",str(BOLD)))
    c=canvas.Canvas(str(PDF),pageCompression=1)
    c.setTitle("ExamFlow — Bộ sơ đồ thiết kế hệ thống — Nhóm 09")
    c.setAuthor("Nhóm 09")
    for p in pages:
        c.bookmarkPage(p["slug"]);c.addOutlineEntry(p["title"],p["slug"],level=0)
        pdf_page(c,p)
        svg(p,OUT/"svg"/(p["slug"]+".svg"))
        png(p,OUT/"png"/(p["slug"]+".png"))
    c.save()
    drawio(pages,OUT/"ExamFlow-Bo-so-do.drawio")
    (OUT/"nguon"/"diagrams.json").write_text(json.dumps(pages,ensure_ascii=False,indent=2),encoding="utf-8")
    import shutil
    for source in Path(__file__).parent.glob("*.py"):
        shutil.copy2(source,OUT/"nguon"/source.name)
    readme=Path(__file__).parents[1]/"README.md"
    if readme.exists():shutil.copy2(readme,OUT/"HUONG-DAN.md")
    archive=OUT/"ExamFlow-So-do-Nhom09.zip"
    with zipfile.ZipFile(archive,"w",zipfile.ZIP_DEFLATED) as z:
        for f in sorted(OUT.rglob("*")):
            if f.is_file() and f.suffix!=".zip" and "__pycache__" not in f.parts:
                z.write(f,"ExamFlow-So-do-Nhom09/"+f.relative_to(OUT).as_posix())
        z.write(PDF,"ExamFlow-So-do-Nhom09/ExamFlow-Bo-so-do.pdf")
    print(json.dumps(dict(pages=len(pages),pdf=str(PDF),drawio=str(OUT/"ExamFlow-Bo-so-do.drawio"),zip=str(archive),png=10,svg=10),ensure_ascii=False,indent=2))


if __name__=="__main__":
    build()
