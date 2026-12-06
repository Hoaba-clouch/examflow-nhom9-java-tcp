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
    private final Consumer<Message> onMessage;
    private final Consumer<String> onFailure;
    private final ExecutorService writer=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"client-writer");t.setDaemon(true);return t;});
    private final AtomicLong sequence=new AtomicLong();
    private final AtomicBoolean failed=new AtomicBoolean();
    private volatile Socket socket;
    private volatile DataOutputStream output;
    private volatile boolean closed;
    private volatile boolean callbacksClosed;

    public ClientConnection(Consumer<Message> onMessage,Consumer<String> onFailure){this.onMessage=onMessage;this.onFailure=onFailure;}
    public void connect(String host,int port,Runnable onConnected){
        if(closed)return;
        try{writer.execute(()->{
            try{
                Socket connection=new Socket();socket=connection;
                if(closed){connection.close();return;}
                connection.connect(new InetSocketAddress(host,port),3000);
                if(closed){connection.close();return;}
                connection.setTcpNoDelay(true);
                output=new DataOutputStream(new BufferedOutputStream(connection.getOutputStream()));
                DataInputStream input=new DataInputStream(new BufferedInputStream(connection.getInputStream()));
                Thread reader=new Thread(()->readLoop(input),"client-receiver");reader.setDaemon(true);reader.start();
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
        try{while(!closed){Message message=Wire.read(input);SwingUtilities.invokeLater(()->{if(!callbacksClosed)onMessage.accept(message);});}}
        catch(Exception error){failure(error);}
    }
    private void failure(Exception error){
        if(closed||!failed.compareAndSet(false,true))return;
        String text;
        if(error instanceof UnknownHostException)text="Không tìm thấy địa chỉ Server. Hãy kiểm tra lại IP hoặc tên máy.";
        else if(error instanceof SocketTimeoutException)text="Kết nối quá thời gian chờ. Hãy kiểm tra IP, cổng và tường lửa.";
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
        try{writer.execute(()->{try{if(!closed&&output!=null)Wire.write(output,Message.of("CMD_QUIT",sequence.incrementAndGet()));}catch(IOException ignored){}finally{closeResources();}});}
        catch(RejectedExecutionException ignored){closeResources();}
        CompletableFuture.delayedExecutor(500,TimeUnit.MILLISECONDS).execute(this::closeResources);
    }
    private void closeResources(){closed=true;Socket connection=socket;if(connection!=null)try{connection.close();}catch(IOException ignored){}writer.shutdownNow();}
}
