package vn.nhom9.quiz.client;

import vn.nhom9.quiz.common.Message;
import vn.nhom9.quiz.common.Wire;
import javax.swing.SwingUtilities;
import java.io.*;
import java.net.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.function.Consumer;

/** One TCP reader and a serialized background writer. This class has no JDBC access. */
public final class ClientConnection implements AutoCloseable {
    private static final int DEFAULT_HEARTBEAT_INTERVAL_MILLIS=10_000;
    private static final int DEFAULT_READ_TIMEOUT_MILLIS=45_000;
    private final Consumer<Message> onMessage;
    private final Consumer<String> onFailure;
    private final ExecutorService writer=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"client-writer");t.setDaemon(true);return t;});
    private final ScheduledExecutorService heartbeat=Executors.newSingleThreadScheduledExecutor(r->{Thread t=new Thread(r,"client-heartbeat");t.setDaemon(true);return t;});
    private final int heartbeatIntervalMillis,readTimeoutMillis;
    private final AtomicLong sequence=new AtomicLong();
    private final AtomicBoolean failed=new AtomicBoolean();
    private final AtomicBoolean heartbeatOutstanding=new AtomicBoolean();
    private volatile Socket socket;
    private volatile DataOutputStream output;
    private volatile boolean closed;
    private volatile boolean callbacksClosed;
    private volatile long lastReadNanos;
    private volatile ScheduledFuture<?> heartbeatTask;

    public ClientConnection(Consumer<Message> onMessage,Consumer<String> onFailure){
        this(onMessage,onFailure,DEFAULT_HEARTBEAT_INTERVAL_MILLIS,DEFAULT_READ_TIMEOUT_MILLIS);
    }
    ClientConnection(Consumer<Message> onMessage,Consumer<String> onFailure,int heartbeatIntervalMillis,int readTimeoutMillis){
        if(heartbeatIntervalMillis<1||readTimeoutMillis<=heartbeatIntervalMillis)
            throw new IllegalArgumentException("TCP liveness durations are invalid.");
        this.onMessage=onMessage;this.onFailure=onFailure;
        this.heartbeatIntervalMillis=heartbeatIntervalMillis;this.readTimeoutMillis=readTimeoutMillis;
    }
    public void connect(String host,int port,Runnable onConnected){
        if(closed)return;
        try{writer.execute(()->{
            try{
                Socket connection=new Socket();socket=connection;
                if(closed){connection.close();return;}
                connection.connect(new InetSocketAddress(host,port),3000);
                if(closed){connection.close();return;}
                connection.setTcpNoDelay(true);connection.setSoTimeout(readTimeoutMillis);
                output=new DataOutputStream(new BufferedOutputStream(connection.getOutputStream()));
                DataInputStream input=new DataInputStream(new BufferedInputStream(connection.getInputStream()));
                lastReadNanos=System.nanoTime();
                Thread reader=new Thread(()->readLoop(input),"client-receiver");reader.setDaemon(true);reader.start();
                heartbeatTask=heartbeat.scheduleWithFixedDelay(this::heartbeatTick,heartbeatIntervalMillis,
                        heartbeatIntervalMillis,TimeUnit.MILLISECONDS);
                SwingUtilities.invokeLater(()->{if(!closed)onConnected.run();});
            }catch(Exception error){failure(error);}
        });}catch(RejectedExecutionException ignored){/* A concurrent close cancelled this connection. */}
    }
    public long send(String command,String...fields){
        long id=sequence.incrementAndGet();
        try{writer.execute(()->{try{if(closed||output==null)throw new IOException("Chưa kết nối Server.");synchronized(this){Wire.write(output,Message.of(command,id,fields));output.flush();}}catch(Exception error){failure(error);}});}
        catch(RejectedExecutionException error){failure(new IOException("Kết nối đã đóng."));}
        return id;
    }
    private void readLoop(DataInputStream input){
        try{while(!closed){
            Message message=Wire.read(input);lastReadNanos=System.nanoTime();heartbeatOutstanding.set(false);
            // Keep connection-health traffic inside the transport layer.
            if(message.type().equals("OK")&&message.fields().size()==1&&message.field(0).equals("PONG"))continue;
            SwingUtilities.invokeLater(()->{if(!callbacksClosed)onMessage.accept(message);});
        }}
        catch(Exception error){failure(error);}
    }
    private void heartbeatTick(){
        if(closed||socket==null||!socket.isConnected())return;
        long idle=System.nanoTime()-lastReadNanos;
        if(idle>=TimeUnit.MILLISECONDS.toNanos(heartbeatIntervalMillis)&&heartbeatOutstanding.compareAndSet(false,true))
            send("CMD_PING");
    }
    private void failure(Exception error){
        if(closed||!failed.compareAndSet(false,true))return;
        String text;
        if(error instanceof UnknownHostException)text="Không tìm thấy địa chỉ Server. Hãy kiểm tra lại IP hoặc tên máy.";
        else if(error instanceof SocketTimeoutException)text=(socket==null||!socket.isConnected())
                ?"Kết nối quá thời gian chờ. Hãy kiểm tra IP, cổng và tường lửa."
                :"Server không phản hồi trong thời hạn. Hãy kiểm tra Server và trạng thái lượt thi trước khi kết nối lại.";
        else if(error instanceof ConnectException)text="Chưa kết nối được Server. Kiểm tra Server đã bật và đúng cổng chưa.";
        else if(error instanceof EOFException)text="Server đã ngắt kết nối. Phần thi đã gửi được giữ theo trạng thái trên Server.";
        else text="Kết nối bị gián đoạn. Hãy kiểm tra Server và thử lại.";
        // Keep complete frames queued before EOF ahead of the failure callback on the EDT.
        // Explicit close still cancels every queued callback for a replaced/disposed window.
        closeResources();SwingUtilities.invokeLater(()->{if(!callbacksClosed)onFailure.accept(text);});
    }
    public void close(){callbacksClosed=true;closeResources();}
    /** Best-effort explicit abandonment, bounded even if the transport is no longer writable. */
    public void quit(){
        callbacksClosed=true;
        try{writer.execute(()->{try{if(!closed&&output!=null)synchronized(this){Wire.write(output,Message.of("CMD_QUIT",sequence.incrementAndGet()));output.flush();}}catch(IOException ignored){}finally{closeResources();}});}
        catch(RejectedExecutionException ignored){closeResources();}
        CompletableFuture.delayedExecutor(500,TimeUnit.MILLISECONDS).execute(this::closeResources);
    }
    private void closeResources(){
        closed=true;ScheduledFuture<?> task=heartbeatTask;if(task!=null)task.cancel(false);heartbeat.shutdownNow();
        Socket connection=socket;if(connection!=null)try{connection.close();}catch(IOException ignored){}writer.shutdownNow();
    }
}
