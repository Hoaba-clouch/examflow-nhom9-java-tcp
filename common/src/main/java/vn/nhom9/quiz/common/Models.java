package vn.nhom9.quiz.common;

import java.util.List;

public final class Models {
    private Models() {}
    public record Student(String id, String fullName, String phone) {}
    /** No answer key exists in the question sent to a candidate. */
    public record Question(int id, String text, List<String> options) {
        public Question { options = List.copyOf(options); }
    }
    public record QuestionEvent(String attemptId, int number, int total,
            Question question, long deadlineEpochMillis, int durationSeconds) {}
    public record Review(int number, String questionText, String selected,
            String correctAnswer, boolean correct, boolean timedOut) {}
    public record ExamResult(String attemptId, Student student, int correct,
            int incorrect, int skipped, int total, double score, long startedAt,
            long finishedAt, String storageMode, List<Review> reviews) {
        public ExamResult { reviews = List.copyOf(reviews); }
    }
}
