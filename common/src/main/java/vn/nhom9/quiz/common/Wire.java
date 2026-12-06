package vn.nhom9.quiz.common;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import vn.nhom9.quiz.common.Models.*;

/** Data Streams, as studied in class. Never mix other readers on a socket. */
public final class Wire {
    public static final int VERSION = 1;
    public static final int MAX_FIELDS = 256;
    public static final int MAX_TEXT = 12000;
    private Wire() {}
    public static Message read(DataInputStream in) throws IOException {
        String type = in.readUTF();
        if (!type.matches("[A-Z_]{2,40}")) throw new IOException("Invalid message type");
        long id = in.readLong();
        if (id < 0) throw new IOException("Invalid request id");
        int count = in.readInt();
        if (count < 0 || count > MAX_FIELDS) throw new IOException("Invalid field count");
        List<String> values = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            String value = in.readUTF();
            if (value.length() > MAX_TEXT) throw new IOException("Field too long");
            values.add(value);
        }
        return new Message(type, id, values);
    }
    public static void write(DataOutputStream out, Message message) throws IOException {
        if (!message.type().matches("[A-Z_]{2,40}") || message.requestId() < 0)
            throw new IOException("Invalid message envelope");
        if (message.fields().size() > MAX_FIELDS) throw new IOException("Too many fields");
        for (String value : message.fields()) {
            if (value.length() > MAX_TEXT) throw new IOException("Field too long");
        }
        // Hold the output stream monitor for the entire frame, including flush.
        synchronized (out) {
            out.writeUTF(message.type());
            out.writeLong(message.requestId());
            out.writeInt(message.fields().size());
            for (String value : message.fields()) {
                out.writeUTF(value);
            }
            out.flush();
        }
    }
    public static Student student(Message message) {
        return new Student(message.field(0), message.field(1), message.field(2));
    }
    public static Message question(long requestId, QuestionEvent e) {
        Question q = e.question();
        if (q.options().size() != 4) throw new IllegalArgumentException("Four options required");
        return Message.of("CMD_QUESTION", requestId, e.attemptId(),
                "" + e.number(), "" + e.total(), "" + q.id(), q.text(),
                q.options().get(0), q.options().get(1), q.options().get(2),
                q.options().get(3), "" + e.deadlineEpochMillis(), "" + e.durationSeconds());
    }
    public static QuestionEvent question(Message m) {
        if (!m.type().equals("CMD_QUESTION") || m.fields().size() != 11)
            throw new IllegalArgumentException("Invalid question message");
        return new QuestionEvent(m.field(0), m.intField(1), m.intField(2),
                new Question(m.intField(3), m.field(4), List.of(m.field(5),
                        m.field(6), m.field(7), m.field(8))), m.longField(9), m.intField(10));
    }
    public static Message result(long requestId, ExamResult result) {
        return result(requestId, result, true);
    }
    /** The original six-field review prefix remains intact for legacy transports. */
    public static Message result(long requestId, ExamResult result, boolean includeOptions) {
        List<String> f = new ArrayList<>(List.of(result.attemptId(),
                result.student().id(), result.student().fullName(), result.student().phone(),
                "" + result.correct(), "" + result.incorrect(), "" + result.skipped(),
                "" + result.total(), "" + result.score(), "" + result.startedAt(),
                "" + result.finishedAt(), result.storageMode(), "" + result.reviews().size()));
        for (Review review : result.reviews()) {
            f.add("" + review.number()); f.add(review.questionText());
            f.add(review.selected()); f.add(review.correctAnswer());
            f.add("" + review.correct()); f.add("" + review.timedOut());
        }
        if (includeOptions && !result.reviews().isEmpty()
                && result.reviews().stream().allMatch(review -> review.options().size() == 4)) {
            f.add("REVIEW_OPTIONS_V1");
            for (Review review : result.reviews()) f.addAll(review.options());
        }
        return new Message("CMD_RESULT", requestId, f);
    }
    public static ExamResult result(Message m) {
        if (!m.type().equals("CMD_RESULT") || m.fields().size() < 13)
            throw new IllegalArgumentException("Invalid result message");
        int count = m.intField(12);
        if (count < 0 || count > 10)
            throw new IllegalArgumentException("Invalid review count");
        int baseSize = 13 + count * 6;
        boolean hasOptions = count > 0 && m.fields().size() == baseSize + 1 + count * 4
                && m.field(baseSize).equals("REVIEW_OPTIONS_V1");
        if (m.fields().size() != baseSize && !hasOptions)
            throw new IllegalArgumentException("Invalid review options message");
        List<Review> reviews = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            int at = 13 + i * 6;
            int optionAt = baseSize + 1 + i * 4;
            List<String> options = hasOptions
                    ? List.of(m.field(optionAt), m.field(optionAt + 1),
                            m.field(optionAt + 2), m.field(optionAt + 3))
                    : List.of();
            reviews.add(new Review(m.intField(at), m.field(at + 1), m.field(at + 2),
                    m.field(at + 3), Boolean.parseBoolean(m.field(at + 4)),
                    Boolean.parseBoolean(m.field(at + 5)), options));
        }
        return new ExamResult(m.field(0), new Student(m.field(1), m.field(2), m.field(3)),
                m.intField(4), m.intField(5), m.intField(6), m.intField(7),
                Double.parseDouble(m.field(8)), m.longField(9), m.longField(10), m.field(11), reviews);
    }
}
