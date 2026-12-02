package vn.nhom9.quiz.tests;

import vn.nhom9.quiz.common.Message;
import vn.nhom9.quiz.common.Models.ExamResult;
import vn.nhom9.quiz.common.Models.QuestionEvent;
import vn.nhom9.quiz.common.Wire;
import vn.nhom9.quiz.server.ExamServer;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.HashSet;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/** Real SQL Server persistence checked independently from the TCP application. */
public final class SqlIntegrationTest {
    private static final String HOST = System.getProperty("quiz.sql.host", "localhost");
    private static final String PORT = System.getProperty("quiz.sql.port", "1433");
    private static final String DATABASE = System.getProperty("quiz.sql.database", "QuizTcpNhom9");
    private static final String PREFIX = "QA_SQL_" + Long.toString(System.currentTimeMillis(), 36).toUpperCase();

    private SqlIntegrationTest() {}

    public static void main(String[] args) throws Exception {
        Class.forName("com.microsoft.sqlserver.jdbc.SQLServerDriver");
        long started = System.nanoTime();
        Properties properties = new Properties();
        properties.setProperty("serverName", HOST);
        properties.setProperty("portNumber", PORT);
        properties.setProperty("databaseName", DATABASE);
        properties.setProperty("integratedSecurity", "true");
        properties.setProperty("authenticationScheme", "NativeAuthentication");
        properties.setProperty("encrypt", "true");
        properties.setProperty("trustServerCertificate", "true");
        properties.setProperty("loginTimeout", "5");
        properties.setProperty("socketTimeout", "10000");
        properties.setProperty("applicationName", "ExamFlow SQL Integration Inspector");
        try (Connection inspector = DriverManager.getConnection("jdbc:sqlserver://", properties);
             ExamServer server = new ExamServer(0, false, 30, ignored -> {})) {
            server.start();
            System.out.println("REAL SQL_SERVER tests; database=" + DATABASE + "; test prefix=" + PREFIX);
            complete(server.port(), inspector);
            interrupted(server, inspector);
            timedOut(inspector);
            try (PreparedStatement query = prepare(inspector,
                    "SELECT (SELECT COUNT(*) FROM dbo.SinhVien WHERE MaSV LIKE ?) AS Students, "
                            + "COUNT(*) AS Attempts, "
                            + "(SELECT COUNT(*) FROM dbo.ChiTietLuotThi d JOIN dbo.LuotThi x ON x.MaLuot=d.MaLuot WHERE x.MaSV LIKE ?) AS Details "
                            + "FROM dbo.LuotThi WHERE MaSV LIKE ?")) {
                query.setNString(1, PREFIX + "%");
                query.setNString(2, PREFIX + "%");
                query.setNString(3, PREFIX + "%");
                try (ResultSet rows = query.executeQuery()) {
                    check(rows.next(), "No final row counts returned");
                    int students = rows.getInt(1), attempts = rows.getInt(2), details = rows.getInt(3);
                    check(students == 3 && attempts == 3 && details == 30, "Unexpected persisted test row counts");
                    System.out.printf("PERSISTED TEST ROWS: SinhVien=%d LuotThi=%d ChiTietLuotThi=%d%n", students, attempts, details);
                }
            }
        }
        System.out.printf("RESULT: 3 SQL Server suites PASSED (%.2f s). Test records retained; no existing records deleted.%n",
                (System.nanoTime() - started) / 1_000_000_000.0);
    }

    private static void complete(int port, Connection inspector) throws Exception {
        try (Peer peer = new Peer(port)) {
            peer.hello();
            Message badLogin = peer.request("CMD_SQL_CONFIG", HOST, PORT, DATABASE,
                    "examflow_deliberately_invalid_login", "not-a-valid-password", "true");
            check(badLogin.type().equals("ERROR"), "Wrong SQL credentials were not rejected");
            check(badLogin.fields().size() == 2 && badLogin.field(0).equals("DATABASE_ERROR"), "Wrong credentials did not produce a database error");
            // Success below must come from explicit WINDOWS authentication, never DEMO fallback.
            peer.configure();
            peer.student(PREFIX + "_C");
            QuestionEvent current = peer.start();
            String attempt = current.attemptId();
            check(count(inspector, "SELECT COUNT(*) FROM dbo.ChiTietLuotThi WHERE MaLuot=? AND TrangThai='PENDING'", attempt) == 10,
                    "Question snapshots were not committed at exam start");
            Set<Integer> questionIds = new HashSet<>();
            ExamResult result;
            for (int number = 1; ; number++) {
                check(current.number() == number && current.total() == 10, "Bad question sequence");
                check(questionIds.add(current.question().id()), "Repeated SQL question");
                String correct = correctSnapshot(inspector, current);
                Message event = peer.answer(current, correct);
                if (event.type().equals("CMD_RESULT")) {
                    check(number == 10, "Premature result");
                    result = Wire.result(event);
                    break;
                }
                current = Wire.question(event);
            }
            check(questionIds.size() == 10 && result.total() == 10 && result.correct() == 10,
                    "Complete exam did not score 10 correct questions");
            check(result.incorrect() == 0 && result.skipped() == 0 && result.score() == 10.0,
                    "Complete exam has incorrect totals");
            check(result.storageMode().equals("SQL_SERVER"), "Real SQL result was labelled incorrectly");
            try (PreparedStatement query = prepare(inspector,
                    "SELECT TrangThai,TongCau,SoDung,SoSai,BoTrong,Diem,KetThuc FROM dbo.LuotThi WHERE MaLuot=?")) {
                query.setString(1, attempt);
                try (ResultSet rows = query.executeQuery()) {
                    check(rows.next(), "Completed attempt not persisted");
                    check(rows.getString(1).equals("COMPLETED") && rows.getInt(2) == 10 && rows.getInt(3) == 10
                                    && rows.getInt(4) == 0 && rows.getInt(5) == 0 && rows.getDouble(6) == 10
                                    && rows.getLong(7) > 0, "Persisted summary differs from result sent through TCP");
                }
            }
            int details = count(inspector,
                    "SELECT COUNT(*) FROM dbo.ChiTietLuotThi WHERE MaLuot=? AND TrangThai='ANSWERED' AND Dung=1 AND DapAnChon=DapAnDung AND TraLoiLuc IS NOT NULL", attempt);
            check(details == 10, "Not all ten correct answers were committed");
            System.out.println("PASS SQL 01: invalid SQL login rejected; WINDOWS retry succeeded; COMPLETED=1 score=10/10 ANSWERED=10; attempt=" + attempt);
        }
    }

    private static void interrupted(ExamServer server, Connection inspector) throws Exception {
        String attempt;
        try (Peer peer = new Peer(server.port())) {
            peer.hello(); peer.configure(); peer.student(PREFIX + "_I");
            QuestionEvent first = peer.start();
            attempt = first.attemptId();
            Message second = peer.answer(first, correctSnapshot(inspector, first));
            check(second.type().equals("CMD_QUESTION") && Wire.question(second).number() == 2, "First answer did not advance");
            check(count(inspector, "SELECT COUNT(*) FROM dbo.ChiTietLuotThi WHERE MaLuot=? AND TrangThai='ANSWERED'", attempt) == 1,
                    "Answer was not persisted before disconnect");
        }
        awaitStatus(inspector, attempt, "INTERRUPTED");
        int answered = count(inspector, "SELECT COUNT(*) FROM dbo.ChiTietLuotThi WHERE MaLuot=? AND TrangThai='ANSWERED'", attempt);
        int pending = count(inspector, "SELECT COUNT(*) FROM dbo.ChiTietLuotThi WHERE MaLuot=? AND TrangThai='PENDING'", attempt);
        check(answered == 1 && pending == 9, "Disconnect discarded or invented answers");
        check(count(inspector, "SELECT COUNT(*) FROM dbo.LuotThi WHERE MaLuot=? AND SoDung=1 AND Diem=1 AND KetThuc IS NOT NULL", attempt) == 1,
                "Interrupted attempt lost its live score or end time");
        System.out.println("PASS SQL 02: INTERRUPTED=1 ANSWERED=1 PENDING=9 score=1; attempt=" + attempt);
    }

    private static void timedOut(Connection inspector) throws Exception {
        try (ExamServer server = new ExamServer(0, false, 1, ignored -> {})) {
            server.start();
            String attempt;
            try (Peer peer = new Peer(server.port())) {
                peer.hello(); peer.configure(); peer.student(PREFIX + "_T");
                QuestionEvent first = peer.start();
                attempt = first.attemptId();
                Message next = peer.next();
                check(next.requestId() == 0 && next.type().equals("CMD_QUESTION") && Wire.question(next).number() == 2,
                        "Server did not advance after one second without a submitted answer");
                check(count(inspector,
                        "SELECT COUNT(*) FROM dbo.ChiTietLuotThi WHERE MaLuot=? AND ThuTu=1 AND TrangThai='TIMED_OUT' AND DapAnChon IS NULL AND Dung=0 AND TraLoiLuc IS NOT NULL", attempt) == 1,
                        "TIMED_OUT was not committed before the next question");
                check(count(inspector, "SELECT COUNT(*) FROM dbo.LuotThi WHERE MaLuot=? AND TrangThai='IN_PROGRESS' AND BoTrong>=1", attempt) == 1,
                        "In-progress summary was not updated at timeout");
            }
            awaitStatus(inspector, attempt, "INTERRUPTED");
            int timeoutRows = count(inspector, "SELECT COUNT(*) FROM dbo.ChiTietLuotThi WHERE MaLuot=? AND TrangThai='TIMED_OUT'", attempt);
            check(timeoutRows >= 1, "Timeout disappeared after disconnect");
            System.out.println("PASS SQL 03: TIMED_OUT persisted before next question, BoTrong updated; after disconnect INTERRUPTED=1 TIMED_OUT="
                    + timeoutRows + "; attempt=" + attempt);
        }
    }

    private static PreparedStatement prepare(Connection connection, String sql) throws Exception {
        PreparedStatement statement = connection.prepareStatement(sql);
        statement.setQueryTimeout(5);
        return statement;
    }

    private static int count(Connection connection, String sql, String attempt) throws Exception {
        try (PreparedStatement query = prepare(connection, sql)) {
            query.setString(1, attempt);
            try (ResultSet rows = query.executeQuery()) {
                check(rows.next(), "Missing count result");
                return rows.getInt(1);
            }
        }
    }

    private static String correctSnapshot(Connection connection, QuestionEvent question) throws Exception {
        try (PreparedStatement query = prepare(connection,
                "SELECT MaCau,DapAnDung FROM dbo.ChiTietLuotThi WHERE MaLuot=? AND ThuTu=? AND TrangThai='PENDING'")) {
            query.setString(1, question.attemptId());
            query.setInt(2, question.number());
            try (ResultSet rows = query.executeQuery()) {
                check(rows.next() && rows.getInt(1) == question.question().id(), "Persisted snapshot differs from transmitted question");
                return rows.getString(2);
            }
        }
    }

    private static void awaitStatus(Connection connection, String attempt, String status) throws Exception {
        long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (count(connection, "SELECT COUNT(*) FROM dbo.LuotThi WHERE MaLuot=? AND TrangThai='" + status + "'", attempt) == 0) {
            if (System.nanoTime() >= until) throw new AssertionError("Attempt did not reach " + status);
            Thread.sleep(25);
        }
    }

    private static void check(boolean condition, String error) {
        if (!condition) throw new AssertionError(error);
    }

    private static final class Peer implements AutoCloseable {
        private final Socket socket = new Socket();
        private final DataInputStream input;
        private final DataOutputStream output;
        private long sequence;
        private Peer(int port) throws IOException {
            socket.connect(new InetSocketAddress("127.0.0.1", port), 2000);
            socket.setSoTimeout(12000);
            socket.setTcpNoDelay(true);
            input = new DataInputStream(new BufferedInputStream(socket.getInputStream()));
            output = new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()));
        }
        private Message request(String type, String... fields) throws IOException {
            long id = ++sequence;
            Wire.write(output, Message.of(type, id, fields));
            Message response = next();
            check(response.requestId() == id, "Wrong response request id for " + type);
            return response;
        }
        private Message next() throws IOException { return Wire.read(input); }
        private void hello() throws IOException {
            Message response = request("CMD_HELLO");
            check(response.type().equals("OK") && response.field(0).equals("SERVER") && response.field(3).equals("SQL_SERVER"),
                    "Server is not explicitly in SQL_SERVER mode");
        }
        private void configure() throws IOException {
            Message response = request("CMD_SQL_CONFIG", HOST, PORT, DATABASE, "", "", "true", "WINDOWS");
            check(response.type().equals("OK") && response.field(0).equals("DATABASE") && response.field(2).equals("SQL_SERVER"),
                    "Real SQL configuration failed: " + response.type() + " " + response.fields());
        }
        private void student(String id) throws IOException {
            Message response = request("CMD_STUDENT_INFO", id, "KIỂM THỬ SQL — " + id, "0901234567");
            check(response.type().equals("OK") && response.field(0).equals("STUDENT"), "Test student registration failed");
        }
        private QuestionEvent start() throws IOException {
            Message response = request("CMD_START_EXAM");
            check(response.type().equals("CMD_QUESTION"), "SQL exam did not start: " + response.type() + " " + response.fields());
            return Wire.question(response);
        }
        private Message answer(QuestionEvent question, String selected) throws IOException {
            Message ack = request("CMD_SUBMIT_ANSWER", question.attemptId(), "" + question.question().id(), selected);
            check(ack.type().equals("CMD_ANSWER_ACK") && ack.field(0).equals("true"), "SQL answer was rejected: " + ack.type());
            return next();
        }
        @Override public void close() throws IOException { socket.close(); }
    }
}
