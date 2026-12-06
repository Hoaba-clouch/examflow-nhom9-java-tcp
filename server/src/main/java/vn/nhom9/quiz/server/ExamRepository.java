package vn.nhom9.quiz.server;

import java.sql.SQLException;
import java.util.List;
import vn.nhom9.quiz.common.Models.*;

interface ExamRepository extends AutoCloseable {
    List<QuestionBank.Item> questions() throws SQLException;
    default List<QuestionBank.Item> questions(String topic) throws SQLException {
        String selected = topic == null ? "" : topic.strip();
        List<QuestionBank.Item> bank = questions();
        return selected.isEmpty() ? bank : bank.stream().filter(item -> selected.equals(item.topic())).toList();
    }
    void begin(String attemptId, Student student, List<QuestionBank.Item> questions, long started) throws SQLException;
    void answer(String attemptId, int number, String selected, boolean correct, boolean timedOut, long answeredAt) throws SQLException;
    void finish(ExamResult result) throws SQLException;
    void interrupt(String attemptId, long ended) throws SQLException;
    String mode();
    @Override void close() throws SQLException;
}
