package vn.nhom9.quiz.common;

import java.util.List;
import java.util.Objects;

/** A typed stream envelope; field order is defined in docs/PROTOCOL.md. */
public record Message(String type, long requestId, List<String> fields) {
    public Message {
        Objects.requireNonNull(type);
        fields = List.copyOf(fields);
    }
    public static Message of(String type, long requestId, String... fields) {
        return new Message(type, requestId, List.of(fields));
    }
    public String field(int index) { return fields.get(index); }
    public int intField(int index) { return Integer.parseInt(field(index)); }
    public long longField(int index) { return Long.parseLong(field(index)); }
}
