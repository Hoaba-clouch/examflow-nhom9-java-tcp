package vn.nhom9.quiz.tests;

import java.io.*;
import java.net.*;
import java.sql.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import vn.nhom9.quiz.common.*;
import vn.nhom9.quiz.common.Models.*;
import vn.nhom9.quiz.server.ExamServer;

/** Opt-in real SQL Server recovery verification. Creates unique QA rows; never deletes existing data. */
public final class SqlResumeChecks {
    private static final String HOST=System.getProperty("quiz.sql.host","localhost");
    private static final String PORT=System.getProperty("quiz.sql.port","1433");
    private static final String DATABASE=System.getProperty("quiz.sql.database","QuizTcpNhom9");
    private static final String STUDENT="QA_RESUME_"+Long.toString(System.currentTimeMillis(),36).toUpperCase(Locale.ROOT);
    private SqlResumeChecks(){}
    public static void main(String[] args)throws Exception{
        Class.forName("com.microsoft.sqlserver.jdbc.SQLServerDriver");
        Properties properties=new Properties();
        properties.setProperty("serverName",HOST);properties.setProperty("portNumber",PORT);properties.setProperty("databaseName",DATABASE);
        properties.setProperty("integratedSecurity","true");properties.setProperty("authenticationScheme","NativeAuthentication");
        properties.setProperty("encrypt","true");properties.setProperty("trustServerCertificate","true");
        properties.setProperty("loginTimeout","5");properties.setProperty("socketTimeout","10000");properties.setProperty("applicationName","ExamFlow SQL Recovery Inspector");
        try(Connection inspector=DriverManager.getConnection("jdbc:sqlserver://",properties);ExamServer server=new ExamServer(0,false,2,ignored->{})){
            server.start();String attempt,token;QuestionEvent first;
            try(Peer peer=new Peer(server.port())){
                peer.hello();check(peer.request("CMD_SQL_CONFIG",HOST,PORT,DATABASE,"","","true","WINDOWS").type().equals("OK"),"Windows SQL configuration failed");
                check(peer.request("CMD_STUDENT_INFO",STUDENT,"Sinh viên kiểm thử khôi phục","0901234567").type().equals("OK"),"Student registration failed");
                Message session=peer.requestEventStart();attempt=session.field(0);token=session.field(1);first=Wire.question(peer.next());
                check(first.number()==1,"Initial question number changed");
                check(count(inspector,"SELECT COUNT(*) FROM dbo.ChiTietLuotThi WHERE MaLuot=? AND TrangThai='PENDING'",attempt)==10,"Initial snapshots were not committed");
            }
            await(()->server.connectedCount()==0,2000,"Original transport failed to detach");
            check(count(inspector,"SELECT COUNT(*) FROM dbo.LuotThi WHERE MaLuot=? AND TrangThai='IN_PROGRESS' AND KetThuc IS NULL",attempt)==1,"Opt-in disconnect interrupted SQL attempt");
            try(Peer peer=new Peer(server.port())){
                peer.hello();Message resumed=peer.request("CMD_RESUME",attempt,token);
                check(resumed.type().equals("CMD_RESUMED")&&resumed.field(1).equals(STUDENT)&&resumed.field(4).equals("SQL_SERVER"),"Credential-free SQL resume failed");
                QuestionEvent replay=Wire.question(peer.next());
                check(replay.question().equals(first.question())&&replay.deadlineEpochMillis()==first.deadlineEpochMillis(),"SQL recovery changed question/deadline");
                // Deliberately let question one expire, then verify committed timeout before responding to question two.
                QuestionEvent current=Wire.question(peer.next());check(current.number()==2,"Timeout did not advance exactly once after resume");
                check(count(inspector,"SELECT COUNT(*) FROM dbo.ChiTietLuotThi WHERE MaLuot=? AND ThuTu=1 AND TrangThai='TIMED_OUT' AND DapAnChon IS NULL",attempt)==1,"Recovered timeout was not committed");
                check(count(inspector,"SELECT COUNT(*) FROM dbo.LuotThi WHERE MaLuot=? AND TrangThai='IN_PROGRESS' AND BoTrong=1",attempt)==1,"Live summary did not retain recovered timeout");
                ExamResult result;
                while(true){
                    String correct=correct(inspector,current);Message event=peer.answer(current,correct);
                    if(event.type().equals("CMD_RESULT")){result=Wire.result(event);break;}current=Wire.question(event);
                }
                check(result.correct()==9&&result.skipped()==1&&result.incorrect()==0&&result.score()==9.0,"Recovered result score/timeout counts changed");
                check(result.storageMode().equals("SQL_SERVER")&&result.reviews().size()==10,"Recovered result is incomplete/mislabelled");
            }
            await(()->server.connectedCount()==0,2000,"Completed transport failed to detach");
            try(Peer peer=new Peer(server.port())){
                peer.hello();check(peer.request("CMD_RESUME",attempt,token).type().equals("CMD_RESUMED"),"Completed SQL recovery failed");
                check(Wire.result(peer.next()).correct()==9,"Completed replay changed persisted result");
                check(peer.request("CMD_RESUME",attempt,token).type().equals("CMD_RESUMED"),"Repeated completed SQL recovery failed");Wire.result(peer.next());
            }
            check(server.completedCount()==1,"Recovery counted SQL completion multiple times");
            check(count(inspector,"SELECT COUNT(*) FROM dbo.LuotThi WHERE MaLuot=? AND TrangThai='COMPLETED' AND SoDung=9 AND SoSai=0 AND BoTrong=1 AND Diem=9 AND KetThuc IS NOT NULL",attempt)==1,"Persisted SQL result differs from TCP result");
            check(count(inspector,"SELECT COUNT(*) FROM dbo.ChiTietLuotThi WHERE MaLuot=?",attempt)==10,"Resume duplicated detail snapshots");
            check(count(inspector,"SELECT COUNT(*) FROM dbo.ChiTietLuotThi WHERE MaLuot=? AND TrangThai='ANSWERED' AND Dung=1",attempt)==9,"SQL recovery lost or duplicated answers");
            try(PreparedStatement query=prepare(inspector,"SELECT COUNT(*) FROM dbo.LuotThi WHERE MaSV=?")){query.setNString(1,STUDENT);try(ResultSet rows=query.executeQuery()){check(rows.next()&&rows.getInt(1)==1,"Recovery created a second SQL attempt");}}
            System.out.println("PASS REAL SQL RESUME: same attempt/deadline, no reconnect SQL credentials, timeout committed, score 9/10, ten detail rows, result replay counted once");
            System.out.println("SQL TEST RECORDS RETAINED: student="+STUDENT+" attempt="+attempt+"; no existing rows deleted");
        }
    }
    private static PreparedStatement prepare(Connection connection,String sql)throws SQLException{PreparedStatement query=connection.prepareStatement(sql);try{query.setQueryTimeout(5);return query;}catch(SQLException error){query.close();throw error;}}
    private static int count(Connection connection,String sql,String attempt)throws SQLException{try(PreparedStatement query=prepare(connection,sql)){query.setString(1,attempt);try(ResultSet rows=query.executeQuery()){check(rows.next(),"Missing count row");return rows.getInt(1);}}}
    private static String correct(Connection connection,QuestionEvent question)throws SQLException{try(PreparedStatement query=prepare(connection,"SELECT MaCau,DapAnDung FROM dbo.ChiTietLuotThi WHERE MaLuot=? AND ThuTu=? AND TrangThai='PENDING'")){query.setString(1,question.attemptId());query.setInt(2,question.number());try(ResultSet rows=query.executeQuery()){check(rows.next()&&rows.getInt(1)==question.question().id(),"SQL snapshot differs from emitted question");return rows.getString(2);}}}
    private static void await(BooleanSupplier condition,long milliseconds,String failure)throws Exception{long deadline=System.nanoTime()+TimeUnit.MILLISECONDS.toNanos(milliseconds);while(!condition.getAsBoolean()){if(System.nanoTime()>=deadline)throw new AssertionError(failure);Thread.sleep(15);}}
    private static void check(boolean condition,String failure){if(!condition)throw new AssertionError(failure);}
    private static final class Peer implements AutoCloseable{
        final Socket socket=new Socket();final DataInputStream input;final DataOutputStream output;long sequence;
        Peer(int port)throws IOException{socket.connect(new InetSocketAddress("127.0.0.1",port),2000);socket.setSoTimeout(15000);socket.setTcpNoDelay(true);input=new DataInputStream(new BufferedInputStream(socket.getInputStream()));output=new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()));}
        Message next()throws IOException{return Wire.read(input);}
        Message request(String type,String... fields)throws IOException{long id=++sequence;Wire.write(output,Message.of(type,id,fields));Message response=next();check(response.requestId()==id,"Unexpected event while awaiting "+type+": "+response.type());return response;}
        void hello()throws IOException{Message response=request("CMD_HELLO","RESUME");check(response.type().equals("OK")&&response.field(3).equals("SQL_SERVER"),"Server is not explicitly SQL_SERVER");}
        Message requestEventStart()throws IOException{Wire.write(output,Message.of("CMD_START_EXAM",++sequence));Message response=next();check(response.type().equals("CMD_SESSION")&&response.requestId()==0&&response.fields().size()==2,"Missing resume secret event");return response;}
        Message answer(QuestionEvent question,String selected)throws IOException{Message ack=request("CMD_SUBMIT_ANSWER",question.attemptId(),Integer.toString(question.question().id()),selected);check(ack.type().equals("CMD_ANSWER_ACK")&&ack.field(0).equals("true"),"SQL answer rejected");return next();}
        @Override public void close()throws IOException{socket.close();}
    }
}
