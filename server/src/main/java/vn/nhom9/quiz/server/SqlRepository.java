package vn.nhom9.quiz.server;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import vn.nhom9.quiz.common.Models.*;

/** One JDBC connection per ClientHandler; only that handler/timer's lock uses it. */
final class SqlRepository implements ExamRepository {
    private final Connection connection;
    /** Allows deterministic JDBC failure checks without contacting a database. */
    SqlRepository(Connection connection) { this.connection = connection; }
    SqlRepository(String host, int port, String database, String user, String password,
                  boolean trustCertificate, boolean windowsAuthentication) throws SQLException {
        connection = openConnection(host, port, database, user, password, trustCertificate, windowsAuthentication);
        try (PreparedStatement statement = prepare("SELECT TOP (0) MaCau, NoiDung, PhuongAnA, PhuongAnB, PhuongAnC, PhuongAnD, DapAnDung, ChuDe FROM dbo.CauHoi WHERE HoatDong=1")) {
            statement.executeQuery().close();
        } catch (SQLException error) {
            try { connection.close(); } catch (SQLException closeError) { error.addSuppressed(closeError); }
            throw error;
        }
    }
    /** Each call opens a new connection; administration never borrows a candidate's connection. */
    static Connection openConnection(String host, int port, String database, String user, String password,
                                     boolean trustCertificate, boolean windowsAuthentication) throws SQLException {
        if (host == null || host.isBlank() || host.length() > 255 || database == null || database.isBlank()
                || database.length() > 128 || port < 1 || port > 65535)
            throw new IllegalArgumentException("Địa chỉ, cổng hoặc tên database SQL không hợp lệ.");
        if (!windowsAuthentication && (user == null || user.isBlank() || password == null))
            throw new IllegalArgumentException("Vui lòng nhập tài khoản SQL.");
        try { Class.forName("com.microsoft.sqlserver.jdbc.SQLServerDriver"); }
        catch (ClassNotFoundException error) { throw new SQLException("Missing SQL Server JDBC driver", "JDBC_DRIVER", error); }
        Properties properties = new Properties();
        properties.setProperty("serverName", host);
        properties.setProperty("portNumber", Integer.toString(port));
        properties.setProperty("databaseName", database);
        properties.setProperty("encrypt", "true");
        properties.setProperty("trustServerCertificate", Boolean.toString(trustCertificate));
        properties.setProperty("loginTimeout", "5");
        properties.setProperty("socketTimeout", "10000");
        properties.setProperty("applicationName", "ExamFlow Nhom9");
        if (windowsAuthentication) {
            properties.setProperty("integratedSecurity", "true");
            properties.setProperty("authenticationScheme", "NativeAuthentication");
        } else {
            properties.setProperty("user", user);
            properties.setProperty("password", password);
        }
        return DriverManager.getConnection("jdbc:sqlserver://", properties);
    }
    void verifySchema() throws SQLException {
        String[] probes = {
            "SELECT TOP (0) MaCau, NoiDung, PhuongAnA, PhuongAnB, PhuongAnC, PhuongAnD, DapAnDung FROM dbo.CauHoi WHERE HoatDong=1",
            "SELECT TOP (0) MaSV, HoTen, SDT FROM dbo.SinhVien",
            "SELECT TOP (0) MaLuot, MaSV, BatDau, KetThuc, TrangThai, TongCau, SoDung, SoSai, BoTrong, Diem FROM dbo.LuotThi",
            "SELECT TOP (0) MaLuot, ThuTu, MaCau, NoiDung, PhuongAnA, PhuongAnB, PhuongAnC, PhuongAnD, DapAnDung, DapAnChon, Dung, TrangThai, TraLoiLuc FROM dbo.ChiTietLuotThi"
        };
        for (String sql : probes) {
            try (PreparedStatement statement = prepare(sql)) {
                statement.executeQuery().close();
            }
        }
        try (PreparedStatement statement = prepare("SELECT COUNT(*) FROM dbo.CauHoi WHERE HoatDong=1");
             ResultSet rows = statement.executeQuery()) {
            if (!rows.next() || rows.getInt(1) < 10)
                throw new SQLException("Ngân hàng câu hỏi cần có ít nhất 10 câu đang hoạt động.", "QUESTION_COUNT");
        }
    }
    private PreparedStatement prepare(String sql) throws SQLException {
        PreparedStatement statement = connection.prepareStatement(sql);
        try { statement.setQueryTimeout(5); }
        catch (SQLException error) {
            try { statement.close(); } catch (SQLException failure) { error.addSuppressed(failure); }
            throw error;
        }
        return statement;
    }
    public List<QuestionBank.Item> questions() throws SQLException {
        List<QuestionBank.Item> questions = new ArrayList<>();
        try (PreparedStatement statement = prepare("SELECT MaCau, NoiDung, PhuongAnA, PhuongAnB, PhuongAnC, PhuongAnD, DapAnDung, ChuDe FROM dbo.CauHoi WHERE HoatDong=1 ORDER BY MaCau");
             ResultSet rows = statement.executeQuery()) {
            while (rows.next()) {
                try {
                    questions.add(new QuestionBankStore.Entry(rows.getInt(1), rows.getString(8), rows.getString(2),
                            List.of(rows.getString(3), rows.getString(4), rows.getString(5), rows.getString(6)), rows.getString(7), true).item());
                } catch (IllegalArgumentException error) {
                    throw new SQLException("Ngân hàng câu hỏi có dữ liệu không hợp lệ. Vui lòng kiểm tra nội dung và chủ đề.", "BANK_INVALID", error);
                }
            }
        }
        return List.copyOf(questions);
    }
    public void begin(String id, Student student, List<QuestionBank.Item> questions, long started) throws SQLException {
        transaction(() -> {
            try (PreparedStatement s = prepare("MERGE dbo.SinhVien WITH (HOLDLOCK) AS t USING (SELECT ? AS MaSV, ? AS HoTen, ? AS SDT) AS s ON t.MaSV=s.MaSV WHEN MATCHED THEN UPDATE SET HoTen=s.HoTen, SDT=s.SDT WHEN NOT MATCHED THEN INSERT(MaSV,HoTen,SDT) VALUES(s.MaSV,s.HoTen,s.SDT);")) {
                s.setNString(1, student.id()); s.setNString(2, student.fullName()); s.setString(3, student.phone()); s.executeUpdate();
            }
            try (PreparedStatement s = prepare("INSERT INTO dbo.LuotThi(MaLuot,MaSV,BatDau,TrangThai,TongCau) VALUES(?,?,?,'IN_PROGRESS',10)")) {
                s.setString(1,id); s.setNString(2,student.id()); s.setLong(3,started); s.executeUpdate();
            }
            try (PreparedStatement s = prepare("INSERT INTO dbo.ChiTietLuotThi(MaLuot,ThuTu,MaCau,NoiDung,PhuongAnA,PhuongAnB,PhuongAnC,PhuongAnD,DapAnDung,TrangThai) VALUES(?,?,?,?,?,?,?,?,?,'PENDING')")) {
                for (int i=0;i<questions.size();i++) {
                    QuestionBank.Item item=questions.get(i); Question q=item.question();
                    s.setString(1,id); s.setInt(2,i+1); s.setInt(3,q.id()); s.setNString(4,q.text());
                    for(int option=0;option<4;option++) s.setNString(5+option,q.options().get(option));
                    s.setString(9,item.answer()); s.addBatch();
                }
                s.executeBatch();
            }
        });
    }
    public void answer(String id,int number,String selected,boolean correct,boolean timedOut,long at) throws SQLException {
        transaction(() -> {
            try (PreparedStatement s=prepare("UPDATE dbo.ChiTietLuotThi SET DapAnChon=?,Dung=?,TrangThai=?,TraLoiLuc=? WHERE MaLuot=? AND ThuTu=? AND TrangThai='PENDING'")) {
                if(selected.isEmpty()) s.setNull(1,Types.CHAR); else s.setString(1,selected);
                s.setBoolean(2,correct); s.setString(3,timedOut?"TIMED_OUT":selected.isEmpty()?"SKIPPED":"ANSWERED");
                s.setLong(4,at); s.setString(5,id); s.setInt(6,number);
                if(s.executeUpdate()!=1) throw new SQLException("Answer already settled");
            }
            // Keep the summary current while a student is still taking the exam.
            try (PreparedStatement s=prepare("UPDATE dbo.LuotThi SET SoDung=SoDung+?,SoSai=SoSai+?,BoTrong=BoTrong+?,Diem=Diem+? WHERE MaLuot=? AND TrangThai='IN_PROGRESS'")) {
                s.setInt(1,correct?1:0);s.setInt(2,!selected.isEmpty()&&!correct?1:0);s.setInt(3,selected.isEmpty()?1:0);
                s.setInt(4,correct?1:0);s.setString(5,id);
                if(s.executeUpdate()!=1)throw new SQLException("Attempt not active");
            }
        });
    }
    public void finish(ExamResult result) throws SQLException {
        transaction(() -> {
            try(PreparedStatement s=prepare("UPDATE dbo.LuotThi SET KetThuc=?,TrangThai='COMPLETED',SoDung=?,SoSai=?,BoTrong=?,Diem=? WHERE MaLuot=? AND TrangThai='IN_PROGRESS' AND (SELECT COUNT(*) FROM dbo.ChiTietLuotThi WHERE MaLuot=? AND TrangThai<>'PENDING')=10")){
                s.setLong(1,result.finishedAt());s.setInt(2,result.correct());s.setInt(3,result.incorrect());s.setInt(4,result.skipped());
                s.setDouble(5,result.score());s.setString(6,result.attemptId());s.setString(7,result.attemptId());
                if(s.executeUpdate()!=1)throw new SQLException("Attempt incomplete or finalized");
            }
        });
    }
    public void interrupt(String id,long ended)throws SQLException{
        transaction(() -> {
            try(PreparedStatement s=prepare("UPDATE dbo.LuotThi SET TrangThai='INTERRUPTED',KetThuc=? WHERE MaLuot=? AND TrangThai='IN_PROGRESS'")){
                s.setLong(1,ended);s.setString(2,id);s.executeUpdate();
            }
        });
    }
    @FunctionalInterface private interface SqlWork { void run() throws SQLException; }
    private void transaction(SqlWork work) throws SQLException {
        connection.setAutoCommit(false);
        Throwable failure = null;
        boolean restoreAutoCommit = true;
        try {
            work.run();
            connection.commit();
        } catch (SQLException | RuntimeException | Error error) {
            failure = error;
            try { connection.rollback(); }
            catch (SQLException rollbackError) {
                error.addSuppressed(rollbackError);
                restoreAutoCommit = false;
                // Enabling auto-commit after a failed rollback can commit partial work.
                closeAfterFailure(error);
            }
            throw error;
        } finally {
            if (restoreAutoCommit) {
                try { connection.setAutoCommit(true); }
                catch (SQLException resetError) {
                    if (failure != null) {
                        closeAfterFailure(resetError);
                        if (failure != resetError) failure.addSuppressed(resetError);
                    } else {
                        // The commit already succeeded. Keep the connection available so
                        // the caller can reconcile a committed attempt before closing it.
                        throw resetError;
                    }
                }
            }
        }
    }
    private void closeAfterFailure(Throwable original) {
        try { connection.close(); } catch (SQLException closeError) { original.addSuppressed(closeError); }
    }
    public String mode(){return "SQL_SERVER";}
    public void close()throws SQLException{connection.close();}
}
