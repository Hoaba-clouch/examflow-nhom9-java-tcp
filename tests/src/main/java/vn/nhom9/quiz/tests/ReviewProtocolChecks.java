package vn.nhom9.quiz.tests;

import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import vn.nhom9.quiz.common.*;
import vn.nhom9.quiz.common.Models.*;
import vn.nhom9.quiz.server.ExamServer;
import vn.nhom9.quiz.server.QuestionBankStore;

/** Review payload compatibility and real ephemeral TCP DEMO checks. No SQL claim. */
public final class ReviewProtocolChecks {
    private static int passed;
    private ReviewProtocolChecks() {}

    public static void main(String[] args) throws Exception {
        run("Review option snapshots are immutable and absent for legacy fixtures", ReviewProtocolChecks::model);
        run("Legacy result frames preserve their original six-field review format", ReviewProtocolChecks::legacy);
        run("Rich review options round trip through Data Streams without changing the prefix", ReviewProtocolChecks::rich);
        run("Legacy transport and partial snapshots never receive fabricated option text", ReviewProtocolChecks::negotiation);
        run("Malformed option suffixes and review counts are rejected", ReviewProtocolChecks::malformed);
        run("Ten maximum-sized reviews fit the bounded envelope and preserve Unicode", ReviewProtocolChecks::bounded);
        run("A legacy TCP candidate completes with the original result envelope", ReviewProtocolChecks::legacyTcp);
        run("TCP completion and result recovery retain all option snapshots and answer states", ReviewProtocolChecks::richTcp);
        System.out.println("REVIEW PROTOCOL CHECKS: " + passed + " passed (TCP DEMO, not real SQL persistence)");
    }

    private static void model() {
        List<String> mutable = new ArrayList<>(List.of("Một", "Hai", "Ba", "Bốn"));
        Review review = new Review(1, "Nội dung", "B", "A", false, false, mutable);
        mutable.set(0, "Đã đổi");
        check(review.options().get(0).equals("Một"), "Review aliases a mutable options list");
        expect(UnsupportedOperationException.class, () -> review.options().add("Năm"));
        check(new Review(1, "Cũ", "", "A", false, true).options().isEmpty(), "Legacy constructor invented options");
        expect(IllegalArgumentException.class, () -> new Review(1, "Sai", "A", "A", true, false, List.of("A")));
        expect(NullPointerException.class, () -> new Review(1, "Sai", "A", "A", true, false, null));
    }

    private static void legacy() throws Exception {
        ExamResult original = result(List.of(
                new Review(1, "Câu hỏi cũ", "A", "A", true, false),
                new Review(2, "Câu bỏ trống", "", "D", false, false),
                new Review(3, "Câu hết giờ", "", "B", false, true)));
        Message frame = Wire.result(71, original);
        check(frame.requestId() == 71 && frame.fields().size() == 31, "Legacy frame changed size/request id");
        check(Wire.result(roundTrip(frame)).equals(original), "Legacy frame changed in round trip");
        check(legacyParse(frame).equals(original), "Original parser shape no longer accepts a legacy frame");
    }

    private static void rich() throws Exception {
        List<Review> reviews = List.of(
                new Review(1, "Lớp nào lắng nghe TCP?", "B", "A", false, false,
                        List.of("ServerSocket", "Socket", "Thread", "Connection")),
                new Review(2, "Giữ nguyên <html> & tiếng Việt\nDòng mới", "D", "D", true, false,
                        List.of("Dấu phẩy,", "\"Dấu nháy\"", "<html>Nguyên văn</html>", "Đúng\nDòng hai")));
        ExamResult original = result(reviews);
        Message rich = Wire.result(72, original), old = Wire.result(72, original, false);
        check(rich.fields().size() == 34, "Rich result size must be 13 + 6n + 1 + 4n");
        check(rich.fields().subList(0, old.fields().size()).equals(old.fields()), "Option suffix changed legacy field offsets");
        check(rich.field(old.fields().size()).equals("REVIEW_OPTIONS_V1"), "Missing versioned option suffix marker");
        check(Wire.result(roundTrip(rich)).equals(original), "Rich options or answer states changed on wire");
        check(rich.requestId() == 72, "Rich frame changed the result request id");
    }

    private static void negotiation() throws Exception {
        ExamResult rich = result(List.of(new Review(1, "Rich", "B", "A", false, false, List.of("Một", "Hai", "Ba", "Bốn"))));
        Message oldFrame = Wire.result(0, rich, false);
        check(oldFrame.fields().size() == 19, "Legacy transport received rich suffix");
        check(Wire.result(oldFrame).reviews().get(0).options().isEmpty(), "Legacy parsing fabricated texts");
        ExamResult mixed = result(List.of(rich.reviews().get(0), new Review(2, "Thiếu", "", "D", false, true)));
        Message partial = Wire.result(0, mixed, true);
        check(partial.fields().size() == 25, "A partial snapshot was encoded as complete");
        check(Wire.result(partial).reviews().stream().allMatch(r -> r.options().isEmpty()), "Partial suffix silently invented missing text");
        Message empty = Wire.result(0, result(List.of()), true);
        check(empty.fields().size() == 13 && Wire.result(roundTrip(empty)).reviews().isEmpty(), "Empty review result gained an invalid suffix");
    }

    private static void malformed() {
        Message valid = Wire.result(0, result(List.of(new Review(1, "Câu", "A", "B", false, false, List.of("A", "B", "C", "D")))));
        List<String> fields = valid.fields();
        for (int end = 13; end < fields.size(); end++) {
            if (end == 19) continue; // A complete legacy prefix is deliberately supported.
            List<String> truncated = fields.subList(0, end);
            expect(IllegalArgumentException.class, () -> Wire.result(new Message("CMD_RESULT", 0, truncated)));
        }
        List<String> wrong = new ArrayList<>(fields); wrong.set(19, "REVIEW_OPTIONS_V2");
        expect(IllegalArgumentException.class, () -> Wire.result(new Message("CMD_RESULT", 0, wrong)));
        List<String> extra = new ArrayList<>(fields); extra.add("surplus");
        expect(IllegalArgumentException.class, () -> Wire.result(new Message("CMD_RESULT", 0, extra)));
        for (String invalidCount : List.of("-1", "11", "2147483647", "NaN")) {
            List<String> invalid = new ArrayList<>(fields); invalid.set(12, invalidCount);
            expect(IllegalArgumentException.class, () -> Wire.result(new Message("CMD_RESULT", 0, invalid)));
        }
        expect(IllegalArgumentException.class, () -> Wire.result(new Message("CMD_QUESTION", 0, fields)));
        List<String> emptySuffix = new ArrayList<>(Wire.result(0, result(List.of())).fields()); emptySuffix.add("REVIEW_OPTIONS_V1");
        expect(IllegalArgumentException.class, () -> Wire.result(new Message("CMD_RESULT", 0, emptySuffix)));
    }

    private static void bounded() throws Exception {
        String text = "Đề thi mạng • ".repeat(180).substring(0, 2000);
        String option = "Đáp án Việt <&> ".repeat(40).substring(0, 500);
        List<Review> reviews = new ArrayList<>();
        for (int i = 1; i <= 10; i++) reviews.add(new Review(i, text, "B", "A", false, false,
                List.of("A " + option.substring(2), "B " + option.substring(2), "C " + option.substring(2), "D " + option.substring(2))));
        ExamResult original = result(reviews);
        Message frame = Wire.result(0, original);
        check(frame.fields().size() == 114 && frame.fields().size() <= Wire.MAX_FIELDS, "Ten reviews exceed field bound");
        check(Wire.result(roundTrip(frame)).equals(original), "Maximum-sized Unicode content changed");
        QuestionEvent question = new QuestionEvent("authority", 1, 10, new Question(1, text, reviews.get(0).options()), 123, 30);
        check(Wire.question(0, question).fields().size() == 11, "Question payload leaked an answer key/suffix before completion");
    }

    private static void legacyTcp() throws Exception {
        try (ExamServer server = new ExamServer(0, true, 3, ignored -> {})) {
            server.start();
            try (Peer peer = new Peer(server.port())) {
                peer.hello(false, false); peer.configure("REVIEW_LEGACY");
                Message upgrade = peer.request("CMD_HELLO", "RESUME", "REVIEW_OPTIONS");
                check(upgrade.type().equals("ERROR") && upgrade.field(0).equals("INVALID_INPUT"), "Capabilities changed after the first HELLO");
                QuestionEvent question = Wire.question(peer.request("CMD_START_EXAM"));
                Message next;
                do { next = peer.answer(question, "A"); if (next.type().equals("CMD_QUESTION")) question = checkedQuestion(next); }
                while (!next.type().equals("CMD_RESULT"));
                check(next.fields().size() == 73, "Legacy candidate received a new result suffix");
                ExamResult result = legacyParse(next);
                check(result.reviews().size() == 10 && result.reviews().stream().allMatch(r -> r.options().isEmpty()), "Legacy completion no longer parses");
                check(peer.request("CMD_PING").field(0).equals("PONG"), "Legacy framing damaged the reusable socket");
            }
        }
    }

    private static void richTcp() throws Exception {
        // Two seconds only in this test-owned server, to exercise one real authoritative timeout.
        try (ExamServer server = new ExamServer(0, true, 2, ignored -> {})) {
            server.start();
            Map<Integer, QuestionBankStore.Entry> bank = new HashMap<>();
            for (QuestionBankStore.Entry entry : server.questionBank().list()) bank.put(entry.id(), entry);
            String attemptId, token;
            ExamResult completed;
            Map<Integer, Question> questions = new HashMap<>();
            try (Peer peer = new Peer(server.port())) {
                peer.hello(true, true); peer.configure("REVIEW_RICH");
                long start = ++peer.sequence;
                Wire.write(peer.output, Message.of("CMD_START_EXAM", start));
                Message session = peer.next();
                check(session.type().equals("CMD_SESSION") && session.fields().size() == 2, "Missing private resume identity");
                attemptId = session.field(0); token = session.field(1);
                Message first = peer.next(); check(first.requestId() == start, "First question lost start request id");
                QuestionEvent question = checkedQuestion(first);
                QuestionBankStore.Entry original = bank.get(question.question().id());
                server.questionBank().save(new QuestionBankStore.Entry(original.id(), original.topic(), "Changed after start",
                        List.of("Sửa A", "Sửa B", "Sửa C", "Sửa D"), different(original.answer()), true));
                while (true) {
                    questions.put(question.number(), question.question());
                    int number = question.number();
                    Message next;
                    if (number == 4) next = peer.next(); // No submission: Server advances at the original two-second test deadline.
                    else {
                        String correct = bank.get(question.question().id()).answer();
                        next = peer.answer(question, number == 2 ? different(correct) : number == 3 ? "" : correct);
                    }
                    if (next.type().equals("CMD_RESULT")) {
                        check(next.fields().size() == 114, "Opted-in completion omitted full option snapshots");
                        completed = Wire.result(next); break;
                    }
                    question = checkedQuestion(next);
                }
            }
            check(completed.correct() == 7 && completed.incorrect() == 1 && completed.skipped() == 2, "Review status mix was not scored by Server");
            for (Review review : completed.reviews()) {
                Question shown = questions.get(review.number());
                check(review.questionText().equals(shown.text()) && review.options().equals(shown.options()), "Review differs from the actual in-flight snapshot");
                check(review.correctAnswer().equals(bank.get(shown.id()).answer()), "Editing the bank changed the completed answer key");
            }
            check(completed.reviews().get(0).correct() && !completed.reviews().get(1).correct()
                    && !completed.reviews().get(1).selected().isEmpty()
                    && completed.reviews().get(2).selected().isEmpty() && !completed.reviews().get(2).timedOut()
                    && completed.reviews().get(3).selected().isEmpty() && completed.reviews().get(3).timedOut(), "Correct, wrong, skipped and timeout states are ambiguous");
            await(() -> server.connectedCount() == 0, 2000, "Original TCP transport did not close");
            try (Peer recovered = new Peer(server.port())) {
                recovered.hello(true, true);
                check(recovered.request("CMD_RESUME", attemptId, token).type().equals("CMD_RESUMED"), "Completed review recovery rejected");
                ExamResult replay = Wire.result(recovered.next());
                check(replay.equals(completed), "Completed recovery changed option text or answer states");
                check(server.completedCount() == 1 && server.results().size() == 1, "Recovery regraded/recounted completion");
            }
            await(() -> server.connectedCount() == 0, 2000, "Rich recovery transport did not close");
            try (Peer old = new Peer(server.port())) {
                old.hello(true, false);
                check(old.request("CMD_RESUME", attemptId, token).type().equals("CMD_RESUMED"), "Legacy completed recovery rejected");
                Message replay = old.next(); check(replay.fields().size() == 73, "Recovered payload used the original transport capability");
                check(legacyParse(replay).reviews().size() == 10, "Legacy recovered review no longer parses");
            }
            check(server.results().get(0).reviews().stream().allMatch(r -> r.options().size() == 4), "Legacy replay stripped the authoritative in-memory snapshot");
        }
    }

    private static QuestionEvent checkedQuestion(Message frame) {
        check(frame.type().equals("CMD_QUESTION") && frame.fields().size() == 11, "Answer key escaped in a pre-completion event: " + frame.type());
        return Wire.question(frame);
    }
    private static String different(String answer) { return answer.equals("A") ? "B" : "A"; }
    private static ExamResult result(List<Review> reviews) {
        int correct = (int) reviews.stream().filter(Review::correct).count();
        int skipped = (int) reviews.stream().filter(r -> r.selected().isEmpty()).count();
        return new ExamResult("REVIEW-TEST", new Student("QA_REVIEW", "Sinh viên kiểm thử", "0900000000"),
                correct, reviews.size() - correct - skipped, skipped, reviews.size(), correct,
                1000, 2000, "DEMO", reviews);
    }
    /** Frozen pre-extension parser shape demonstrates unchanged legacy wire compatibility. */
    private static ExamResult legacyParse(Message m) {
        int count = m.intField(12);
        check(m.fields().size() == 13 + count * 6, "Not an original-format result");
        List<Review> reviews = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            int at = 13 + i * 6;
            reviews.add(new Review(m.intField(at), m.field(at + 1), m.field(at + 2), m.field(at + 3),
                    Boolean.parseBoolean(m.field(at + 4)), Boolean.parseBoolean(m.field(at + 5))));
        }
        return new ExamResult(m.field(0), new Student(m.field(1), m.field(2), m.field(3)),
                m.intField(4), m.intField(5), m.intField(6), m.intField(7), Double.parseDouble(m.field(8)),
                m.longField(9), m.longField(10), m.field(11), reviews);
    }
    private static Message roundTrip(Message frame) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        Wire.write(new DataOutputStream(bytes), frame);
        return Wire.read(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray())));
    }
    private static void expect(Class<? extends Throwable> type, Runnable action) {
        try { action.run(); } catch (Throwable error) { if (type.isInstance(error)) return; throw error; }
        throw new AssertionError("Expected " + type.getSimpleName());
    }
    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
    private static void await(BooleanSupplier condition, long milliseconds, String message) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(milliseconds);
        while (!condition.getAsBoolean()) { if (System.nanoTime() >= deadline) throw new AssertionError(message); Thread.sleep(10); }
    }
    private interface Check { void run() throws Exception; }
    private static void run(String name, Check action) throws Exception { action.run(); System.out.println("PASS REVIEW " + (++passed) + ": " + name); }
    private static final class Peer implements AutoCloseable {
        final Socket socket = new Socket(); final DataInputStream input; final DataOutputStream output; long sequence;
        Peer(int port) throws IOException {
            socket.connect(new InetSocketAddress("127.0.0.1", port), 2000); socket.setSoTimeout(5000); socket.setTcpNoDelay(true);
            input = new DataInputStream(new BufferedInputStream(socket.getInputStream()));
            output = new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()));
        }
        Message next() throws IOException { return Wire.read(input); }
        Message request(String type, String... values) throws IOException {
            long id = ++sequence; Wire.write(output, Message.of(type, id, values)); Message response = next();
            check(response.requestId() == id, "Unexpected event while waiting for " + type + ": " + response.type()); return response;
        }
        void hello(boolean resume, boolean options) throws IOException {
            Message response = options ? request("CMD_HELLO", "RESUME", "REVIEW_OPTIONS")
                    : resume ? request("CMD_HELLO", "RESUME") : request("CMD_HELLO");
            check(response.type().equals("OK") && response.fields().equals(List.of("SERVER", "1", "ExamFlow", "DEMO")), "HELLO compatibility changed");
        }
        void configure(String id) throws IOException {
            check(request("CMD_SQL_CONFIG", "localhost", "1433", "QuizTcpNhom9", "", "", "true").type().equals("OK"), "DEMO configure failed");
            check(request("CMD_STUDENT_INFO", id, "Sinh viên kiểm thử", "0900000000").type().equals("OK"), "Student register failed");
        }
        Message answer(QuestionEvent question, String selected) throws IOException {
            Message ack = request("CMD_SUBMIT_ANSWER", question.attemptId(), Integer.toString(question.question().id()), selected);
            check(ack.type().equals("CMD_ANSWER_ACK") && ack.field(0).equals("true"), "Server rejected a test answer: " + ack.type()); return next();
        }
        @Override public void close() throws IOException { socket.close(); }
    }
}
