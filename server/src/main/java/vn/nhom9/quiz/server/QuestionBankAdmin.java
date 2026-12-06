package vn.nhom9.quiz.server;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import vn.nhom9.quiz.server.QuestionBankStore.Entry;

/** Server-local catalog administration. Run SQL calls on a worker, never the Swing EDT. */
public final class QuestionBankAdmin implements AutoCloseable {
    private static final String COLUMNS = "MaCau, ChuDe, NoiDung, PhuongAnA, PhuongAnB, PhuongAnC, PhuongAnD, DapAnDung, HoatDong";
    private final QuestionBankStore bank;
    private final Connection connection;
    private boolean closed;

    private QuestionBankAdmin(QuestionBankStore bank) { this.bank = Objects.requireNonNull(bank); connection = null; }
    /** Package-private seam for deterministic JDBC checks, without a real SQL claim. */
    QuestionBankAdmin(Connection connection) { this.connection = Objects.requireNonNull(connection); bank = null; }

    public static QuestionBankAdmin demo(QuestionBankStore bank) { return new QuestionBankAdmin(bank); }

    public static QuestionBankAdmin sql(String host, int port, String database, String user, String password,
                                        boolean trustCertificate, boolean windowsAuthentication) throws SQLException {
        QuestionBankAdmin admin = new QuestionBankAdmin(SqlRepository.openConnection(host, port, database, user,
                password, trustCertificate, windowsAuthentication));
        try (PreparedStatement statement = admin.prepare("SELECT TOP (0) " + COLUMNS + " FROM dbo.CauHoi")) {
            statement.executeQuery().close();
            return admin;
        } catch (SQLException error) {
            try { admin.close(); } catch (SQLException closeError) { error.addSuppressed(closeError); }
            throw error;
        }
    }

    public synchronized List<Entry> list() throws SQLException {
        ensureOpen();
        if (bank != null) return bank.list();
        List<Entry> entries = new ArrayList<>();
        try (PreparedStatement statement = prepare("SELECT " + COLUMNS + " FROM dbo.CauHoi ORDER BY MaCau");
             ResultSet rows = statement.executeQuery()) {
            while (rows.next()) entries.add(new Entry(rows.getInt(1), rows.getString(2), rows.getString(3),
                    List.of(rows.getString(4), rows.getString(5), rows.getString(6), rows.getString(7)),
                    rows.getString(8), rows.getBoolean(9)));
        }
        return List.copyOf(entries);
    }

    public synchronized Entry save(Entry entry) throws SQLException {
        ensureOpen();
        if (entry == null) throw new IllegalArgumentException("Thiếu câu hỏi.");
        if (bank != null) return bank.save(entry);
        if (entry.id() == 0) {
            try (PreparedStatement statement = prepare("INSERT INTO dbo.CauHoi(ChuDe,NoiDung,PhuongAnA,PhuongAnB,PhuongAnC,PhuongAnD,DapAnDung,HoatDong) OUTPUT INSERTED.MaCau VALUES(?,?,?,?,?,?,?,?)")) {
                bindEntry(statement, entry);
                try (ResultSet rows = statement.executeQuery()) {
                    if (!rows.next()) throw new SQLException("Không lấy được mã câu hỏi mới.");
                    int id = rows.getInt(1);
                    if (id <= 0) throw new SQLException("Mã câu hỏi mới không hợp lệ.");
                    return entry.withId(id);
                }
            }
        }
        try (PreparedStatement statement = prepare("UPDATE dbo.CauHoi SET ChuDe=?,NoiDung=?,PhuongAnA=?,PhuongAnB=?,PhuongAnC=?,PhuongAnD=?,DapAnDung=?,HoatDong=? WHERE MaCau=?")) {
            bindEntry(statement, entry);
            statement.setInt(9, entry.id());
            if (statement.executeUpdate() != 1) throw new SQLException("Không tìm thấy câu hỏi cần cập nhật.");
            return entry;
        }
    }

    public synchronized void setActive(int id, boolean active) throws SQLException {
        ensureOpen();
        if (id <= 0) throw new IllegalArgumentException("Mã câu hỏi không hợp lệ.");
        if (bank != null) { bank.setActive(id, active); return; }
        try (PreparedStatement statement = prepare("UPDATE dbo.CauHoi SET HoatDong=? WHERE MaCau=?")) {
            statement.setBoolean(1, active);
            statement.setInt(2, id);
            if (statement.executeUpdate() != 1) throw new SQLException("Không tìm thấy câu hỏi cần cập nhật.");
        }
    }

    private static void bindEntry(PreparedStatement statement, Entry entry) throws SQLException {
        statement.setNString(1, entry.topic());
        statement.setNString(2, entry.text());
        for (int i = 0; i < 4; i++) statement.setNString(3 + i, entry.options().get(i));
        statement.setString(7, entry.answer());
        statement.setBoolean(8, entry.active());
    }

    private PreparedStatement prepare(String sql) throws SQLException {
        PreparedStatement statement = connection.prepareStatement(sql);
        try { statement.setQueryTimeout(5); }
        catch (SQLException error) {
            try { statement.close(); } catch (SQLException closeError) { error.addSuppressed(closeError); }
            throw error;
        }
        return statement;
    }

    private void ensureOpen() throws SQLException {
        if (closed) throw new SQLException("Phiên quản lý ngân hàng câu hỏi đã đóng.");
    }

    @Override public synchronized void close() throws SQLException {
        if (closed) return;
        closed = true;
        // The server owns the shared DEMO bank. Closing its editor must not clear it.
        if (connection != null) connection.close();
    }
}
