"""Class diagrams of the implemented exam application, using editable primitives.

Only salient members are shown. A reference to a class on the other page is a
type name, not an invented service layer. The renderer supplies Arial and the
page heading/footer; all text coordinates below are top-edge coordinates.
"""

NAVY = "#17365D"
HEADER = "#EDF3F8"
INK = "#17212B"
LINE = "#334155"
WHITE = "#FFFFFF"


class _Page:
    def __init__(self):
        self.elements = []

    def rect(self, x, y, w, h, fill=WHITE, width=1.4):
        self.elements.append(dict(type="rect", x=x, y=y, w=w, h=h,
                                  fill=fill, stroke=LINE, width=width,
                                  radius=0))

    def line(self, points, dash=False, arrow=False, width=1.6):
        self.elements.append(dict(type="line", points=points, stroke=LINE,
                                  width=width, dash=dash, arrow=arrow))

    def text(self, x, y, value, size=21, bold=False, align="left",
             color=INK, line_height=28):
        self.elements.append(dict(type="text", x=x, y=y, text=value,
                                  size=size, bold=bold, align=align,
                                  color=color, line_height=line_height))

    @staticmethod
    def height(attributes, methods, header=78):
        return header + sum(24 + 28 * len(rows) for rows in
                            (attributes, methods) if rows)

    def cls(self, x, y, w, name, stereotype, attributes=(), methods=()):
        """Draw the conventional name / attributes / operations compartments."""
        h = self.height(attributes, methods)
        self.rect(x, y, w, h)
        self.rect(x, y, w, 78, fill=HEADER)
        self.text(x + w / 2, y + 11, name, size=25, bold=True,
                  align="center", color=NAVY)
        self.text(x + w / 2, y + 45, stereotype, size=18,
                  align="center", line_height=23)
        current = y + 78
        self.line([[x, current], [x + w, current]], width=1.1)
        for rows in (attributes, methods):
            if not rows:
                continue
            for index, row in enumerate(rows):
                self.text(x + 18, current + 12 + 28 * index, row)
            current += 24 + 28 * len(rows)
            if current < y + h:
                self.line([[x, current], [x + w, current]], width=1.1)
        return h

    def note(self, x, y, w, title, rows):
        h = 62 + 30 * len(rows)
        self.rect(x, y, w, h, width=1.1)
        self.text(x + 18, y + 13, title, size=23, bold=True, color=NAVY)
        for index, row in enumerate(rows):
            self.text(x + 18, y + 51 + index * 30, row, size=20,
                      line_height=27)
        return h


def _session_page():
    p = _Page()

    # Put associations behind the class compartments. All routes are in gutters.
    # Both actual Swing windows extend the same library superclass.
    p.line([[355, 310], [355, 270], [990, 270], [990, 234]],
           arrow="hollow")
    p.line([[1840, 310], [1840, 270], [1210, 270], [1210, 234]],
           arrow="hollow")

    # The window owns an optional connection; that reference is local Java state.
    p.line([[355, 716], [355, 1090]])
    p.text(373, 737, "1", size=20, bold=True, color=NAVY)
    p.text(375, 889, "connection", size=20)
    p.text(373, 1051, "0..1", size=20, bold=True, color=NAVY)

    # ServerWindow.server is nullable. No separate ExamService is present.
    p.line([[1540, 460], [1430, 460]])
    p.text(1439, 424, "0..1", size=19, bold=True, color=NAVY)
    p.text(1486, 474, "server", size=18, align="center")

    # Each private inner instance has exactly one enclosing ExamServer.
    p.line([[1105, 688], [1105, 1090]])
    p.text(1123, 708, "1", size=20, bold=True, color=NAVY)
    p.text(1123, 883, "clients", size=21)
    p.text(1123, 1051, "0..*", size=20, bold=True, color=NAVY)

    p.line([[1430, 665], [1840, 665], [1840, 1090]])
    p.text(1448, 628, "1", size=20, bold=True, color=NAVY)
    p.text(1860, 834, "retained", size=21)
    p.text(1860, 1051, "0..*", size=20, bold=True, color=NAVY)

    # Attachment is optional at both ends. This is deliberately NOT composition.
    p.line([[1290, 1090], [1290, 1004], [1640, 1004], [1640, 1090]])
    p.text(1465, 963, "gắn tạm khi còn kết nối", size=20, align="center")
    p.text(1307, 1047, "0..1", size=19, bold=True, color=NAVY)
    p.text(1656, 1047, "0..1", size=19, bold=True, color=NAVY)

    # Opposing dashed dependencies represent a two-way network channel only.
    p.line([[650, 1280], [780, 1280]], dash=True, arrow="open")
    p.line([[780, 1330], [650, 1330]], dash=True, arrow="open")
    p.text(715, 1204, "TCP", size=21, bold=True, align="center", color=NAVY)
    p.text(715, 1236, "2 chiều", size=18, align="center")
    p.text(715, 1350, "Message", size=18, align="center")
    p.text(715, 1376, "/ Wire", size=18, align="center")

    p.rect(840, 174, 520, 60, fill=HEADER)
    p.text(1100, 188, "javax.swing.JFrame", size=24, bold=True,
           align="center", color=NAVY)

    p.cls(60, 310, 590, "ClientWindow", "«Swing window»", [
        "- connection : ClientConnection",
        "- student : Student",
        "- currentQuestion : QuestionEvent",
        "- lastResult : ExamResult",
    ], [
        "- connect()",
        "- configureDatabase()",
        "- registerStudent()",
        "- startExam()",
        "- submitAnswer(option : String)",
        "- receive(message : Message)",
    ])

    p.cls(60, 1090, 590, "ClientConnection", "implements AutoCloseable", [
        "- socket : Socket",
        "- output : DataOutputStream",
        "- writer : ExecutorService",
    ], [
        "+ connect(host, port, onConnected)",
        "+ send(command, fields) : long",
        "- readLoop(input : DataInputStream)",
        "+ close()",
    ])

    p.cls(1540, 310, 600, "ServerWindow", "«Swing window»", [
        "- server : ExamServer [0..1]",
    ], [
        "+ startServer()",
        "- stopServer(closeWindow : boolean)",
        "- composeNotice()",
        "- openBank()",
        "- exportResults()",
    ])

    p.cls(780, 310, 650, "ExamServer", "implements AutoCloseable", [
        "- listener : ServerSocket",
        "- clients : Map<Integer, ClientHandler>",
        "- retained : Map<String, Attempt>",
        "- questionBank : QuestionBankStore",
        "- timers : ScheduledThreadPoolExecutor",
    ], [
        "+ start()",
        "- acceptLoop()",
        "+ broadcast(text : String) : int",
        "+ close()",
    ])

    p.cls(780, 1090, 650, "ExamServer.ClientHandler",
          "«private inner» · implements Runnable", [
        "~ socket : Socket",
        "- repository : ExamRepository",
        "~ student : Student",
        "- attempt : Attempt [0..1]",
    ], [
        "+ run()",
        "- handle(message : Message)",
        "- configure(message : Message)",
        "- register(message : Message)",
        "- startExam(message : Message)",
        "- resume(message : Message)",
        "- submit(message : Message)",
    ])

    p.cls(1540, 1090, 600, "ExamServer.Attempt", "«private inner»", [
        "~ id : String",
        "~ student : Student",
        "~ exam : List<QuestionBank.Item> {10}",
        "~ reviews : List<Review>",
        "~ transport : ClientHandler [0..1]",
        "- repository : ExamRepository",
        "~ index : int",
        "- deadlineNanos : long",
        "~ state : String",
        "- result : ExamResult",
    ], [
        "~ settle(selected, timedOut)",
        "~ advance()",
        "~ emitQuestion(requestId : long)",
        "- onTimeout(expected : int)",
        "~ abort()",
    ])

    p.note(60, 1600, 1370, "Vòng đời và thẩm quyền xử lý", [
        "ClientHandler theo kết nối; Attempt theo lượt thi và có thể tồn tại sau khi socket mất.",
        "Máy chủ chốt câu, thời hạn và điểm: 10 câu, mỗi câu 30 giây theo hợp đồng bài thi.",
        "Đường TCP là phụ thuộc mạng; ClientConnection không giữ tham chiếu Java tới ClientHandler.",
        "+ public · - private · ~ package-private; chỉ liệt kê các thành viên chính.",
    ])
    p.text(60, 1812, "Nguồn: ClientWindow.java, ClientConnection.java, ServerWindow.java, ExamServer.java.",
           size=18, color=LINE)

    return dict(
        slug="07-class-ket-noi-phien-thi",
        title="Sơ đồ lớp — kết nối và phiên thi",
        subtitle="Cấu trúc Java thực tế: Swing client → TCP server; máy chủ giữ trạng thái, thời hạn và kết quả thi",
        w=2200, h=1940, elements=p.elements,
    )


def _data_page():
    p = _Page()

    # Repository implementations realize one contract; use a hollow triangle.
    p.line([[410, 650], [410, 624], [795, 624], [795, 550],
            [1000, 550], [1000, 512]],
           dash=True, arrow="hollow")
    p.line([[1200, 650], [1200, 512]], dash=True, arrow="hollow")

    # A SQL repository owns one JDBC connection. DEMO uses the server's bank.
    p.line([[410, 888], [410, 1000]])
    p.text(429, 917, "connection", size=20)
    p.text(429, 963, "1", size=20, bold=True, color=NAVY)
    p.line([[1550, 770], [1650, 770]])
    p.text(1600, 735, "bank", size=18, align="center")
    p.text(1621, 786, "1", size=19, bold=True, color=NAVY)
    p.line([[1995, 650], [1995, 386]], dash=True, arrow="open")
    p.text(2015, 490, "activeItems()", size=20)
    p.text(2015, 520, "tạo bản chụp", size=19)

    # Wire uses the envelope; there is no wire-level answer key in Question.
    p.line([[410, 450], [410, 386]], dash=True, arrow="open")
    p.text(430, 402, "đọc / ghi", size=18)

    # Only local record references are linked in the shared-model band.
    p.line([[1650, 1312], [1550, 1312]])
    p.text(1600, 1275, "question", size=18, align="center")
    p.text(1567, 1326, "1", size=19, bold=True, color=NAVY)
    p.line([[410, 1408], [410, 1512], [1100, 1512], [1100, 1590]])
    p.text(429, 1433, "1", size=20, bold=True, color=NAVY)
    p.text(755, 1477, "student", size=20, align="center")
    p.line([[850, 1784], [760, 1784]])
    p.text(805, 1749, "reviews", size=18, align="center")
    p.text(805, 1800, "0..10", size=19, bold=True, align="center", color=NAVY)

    p.cls(850, 186, 700, "ExamRepository",
          "«interface» · extends AutoCloseable", (), [
        "+ questions() : List<QuestionBank.Item>",
        "+ questions(topic) : List<QuestionBank.Item>",
        "+ begin(attemptId, student, questions, started)",
        "+ answer(attemptId, number, selected, ...)",
        "+ finish(result : ExamResult)",
        "+ interrupt(attemptId, ended)",
        "+ mode() : String",
        "+ close()",
    ])

    p.cls(60, 650, 700, "SqlRepository", "implements ExamRepository", [
        "- connection : java.sql.Connection [1]",
    ], [
        "+ questions() : List<QuestionBank.Item>",
        "+ begin(...), answer(...), finish(...)",
        "+ interrupt(...), mode(), close()",
    ])

    p.rect(60, 1000, 700, 68, fill=HEADER)
    p.text(410, 1018, "java.sql.Connection", size=24, bold=True,
           align="center", color=NAVY)

    p.cls(850, 650, 700, "DemoRepository", "implements ExamRepository", [
        "- bank : QuestionBankStore {shared}",
        "- answers : Map<String, Map<Integer, String>>",
    ], [
        "+ questions() : List<QuestionBank.Item>",
        "+ begin(...), answer(...), finish(...)",
        "+ interrupt(...), mode(), close()",
    ])

    p.cls(1650, 650, 690, "QuestionBankStore", "«server · in-memory bank»", [
        "- entries : Map<Integer, Entry>",
    ], [
        "+ list() : List<Entry>",
        "+ save(entry : Entry) : Entry",
        "+ setActive(id : int, active : boolean)",
        "~ activeItems() : List<QuestionBank.Item>",
    ])

    p.cls(1650, 200, 690, "QuestionBank.Item", "«record · server only»", [
        "+ question : Question",
        "+ answer : String",
        "+ topic : String",
    ])

    p.cls(60, 200, 700, "Message", "«record · common»", [
        "+ type : String",
        "+ requestId : long",
        "+ fields : List<String>",
    ])
    p.cls(60, 450, 700, "Wire", "«common · static helper»", (), [
        "+ {static} read(in) : Message",
        "+ {static} write(out, message : Message)",
    ])

    p.note(850, 950, 1490, "Hai chế độ lưu trữ tách biệt", [
        "DEMO dùng QuestionBankStore chung do ExamServer cấp; dữ liệu chỉ nằm trong bộ nhớ.",
        "SQL dùng JDBC tới SQL Server. Lỗi SQL không tự chuyển bài thi sang chế độ DEMO.",
    ])

    p.text(60, 1144, "Models — các record dữ liệu dùng chung", size=25,
           bold=True, color=NAVY)
    p.line([[60, 1180], [2340, 1180]], width=1.0)

    p.cls(60, 1222, 700, "Models.Student", "«record · common»", [
        "+ id : String",
        "+ fullName : String",
        "+ phone : String",
    ])

    p.cls(850, 1222, 700, "Models.Question", "«record · common · không có đáp án»", [
        "+ id : int",
        "+ text : String",
        "+ options : List<String>",
    ])

    p.cls(1650, 1222, 690, "Models.QuestionEvent", "«record · common»", [
        "+ attemptId : String",
        "+ number : int",
        "+ total : int",
        "+ question : Question",
        "+ deadlineEpochMillis : long",
        "+ durationSeconds : int",
    ])

    p.cls(60, 1590, 700, "Models.Review", "«record · common»", [
        "+ number : int",
        "+ questionText : String",
        "+ selected : String",
        "+ correctAnswer : String",
        "+ correct : boolean",
        "+ timedOut : boolean",
        "+ options : List<String>",
    ])

    p.cls(850, 1590, 700, "Models.ExamResult", "«record · common»", [
        "+ attemptId : String",
        "+ student : Student",
        "+ correct : int",
        "+ incorrect : int",
        "+ skipped : int",
        "+ total : int",
        "+ score : double",
        "+ startedAt : long",
        "+ finishedAt : long",
        "+ storageMode : String",
        "+ reviews : List<Review>",
    ])

    p.note(1650, 1610, 690, "Ranh giới dữ liệu và ký hiệu", [
        "Question chỉ có nội dung và các phương án.",
        "Đáp án khi ra đề nằm trong Item phía server.",
        "Review có đáp án để xem lại kết quả bài thi.",
        "Tên Models.* là các record lồng trong Models.",
        "Thành phần record được viết như thuộc tính;",
        "Java cung cấp accessor cùng tên.",
        "Tam giác rỗng, nét đứt: hiện thực interface.",
        "Chỉ thể hiện các thành viên và liên kết chính.",
    ])
    p.text(60, 2060, "Nguồn: ExamRepository.java, SqlRepository.java, DemoRepository.java, QuestionBankStore.java, QuestionBank.java, Models.java, Message.java, Wire.java.",
           size=18, color=LINE)

    return dict(
        slug="08-class-du-lieu-luu-tru",
        title="Sơ đồ lớp — dữ liệu và lưu trữ",
        subtitle="ExamRepository và hai hiện thực SQL / DEMO; record trao đổi không làm lộ đáp án trong câu hỏi đang thi",
        w=2400, h=2190, elements=p.elements,
    )


def pages():
    """Return the two class pages in their reading order."""
    return [_session_page(), _data_page()]
