package vn.nhom9.quiz.server;

import java.sql.SQLException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import vn.nhom9.quiz.common.Models.*;

/** Explicit memory-only training repository. Never used as an SQL error fallback. */
final class DemoRepository implements ExamRepository {
    private final QuestionBankStore bank;
    private final Map<String, Map<Integer, String>> answers = new HashMap<>();
    DemoRepository() { this(new QuestionBankStore()); }
    DemoRepository(QuestionBankStore bank) { this.bank = java.util.Objects.requireNonNull(bank); }
    public List<QuestionBank.Item> questions() { return bank.activeItems(); }
    public void begin(String id, Student student, List<QuestionBank.Item> questions, long started) throws SQLException {
        if (answers.putIfAbsent(id, new HashMap<>()) != null) throw new SQLException("Duplicate attempt");
    }
    public void answer(String id, int number, String selected, boolean correct, boolean timedOut, long at) throws SQLException {
        Map<Integer,String> attempt = answers.get(id);
        if (attempt == null || attempt.putIfAbsent(number, selected) != null) throw new SQLException("Invalid answer state");
    }
    public void finish(ExamResult result) throws SQLException {
        Map<Integer,String> saved = answers.get(result.attemptId());
        if (saved == null || saved.size() != 10) throw new SQLException("Incomplete attempt");
        answers.remove(result.attemptId());
    }
    public void interrupt(String id, long ended) { answers.remove(id); }
    public String mode() { return "DEMO"; }
    public void close() { answers.clear(); }
}
