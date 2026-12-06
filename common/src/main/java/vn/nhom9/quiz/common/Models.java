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
            String correctAnswer, boolean correct, boolean timedOut, List<String> options) {
        public Review {
            options = List.copyOf(options);
            if (!options.isEmpty() && options.size() != 4)
                throw new IllegalArgumentException("Review options must be absent or contain four values");
        }
        /** Legacy results did not carry option text; never invent it on the Client. */
        public Review(int number, String questionText, String selected,
                String correctAnswer, boolean correct, boolean timedOut) {
            this(number, questionText, selected, correctAnswer, correct, timedOut, List.of());
        }
    }
    public record ExamResult(String attemptId, Student student, int correct,
            int incorrect, int skipped, int total, double score, long startedAt,
            long finishedAt, String storageMode, List<Review> reviews) {
        public ExamResult { reviews = List.copyOf(reviews); }
    }
}
