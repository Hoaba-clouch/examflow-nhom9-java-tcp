package vn.nhom9.quiz.tests;

import java.io.*;
import java.lang.reflect.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;
import vn.nhom9.quiz.common.*;
import vn.nhom9.quiz.server.ExamServer;

/** Real test-owned TCP transports; admission/backpressure only, no SQL persistence. */
public final class TransportAdmissionChecks {
    private TransportAdmissionChecks(){}
    public static void main(String[] args)throws Exception{
        admission();overflow();System.out.println("TRANSPORT LIMIT RESULT: 2 suites passed (TCP only, no real SQL)");
    }
    private static void admission()throws Exception{
        List<Peer> peers=new ArrayList<>();
        try(ExamServer server=new ExamServer(0,true,30,ignored->{})){
            server.start();
            try{
                for(int i=0;i<100;i++){Peer peer=new Peer(server.port());peers.add(peer);peer.hello();}
                await(()->server.connectedCount()==100,3000,"Did not establish100 test-owned transports");
                try(Peer extra=new Peer(server.port())){
                    try{extra.hello();throw new AssertionError("101st connection was admitted");}
                    catch(EOFException|SocketException expected){}
                }
                check(server.connectedCount()<=100,"Connected transport count exceeded100");
                peers.get(0).close();await(()->server.connectedCount()==99,3000,"Closed transport did not release admission slot");
                try(Peer replacement=new Peer(server.port())){replacement.hello();await(()->server.connectedCount()==100,2000,"Vacated slot could not be reused");}
                System.out.println("PASS TRANSPORT01:100 greeted sockets;101st rejected; closed slot reusable");
            }finally{for(Peer peer:peers)peer.close();}
        }
    }
    private static void overflow()throws Exception{
        try(ExamServer server=new ExamServer(0,true,30,ignored->{})){
            server.start();try(Peer peer=new Peer(server.port())){
                peer.hello();Object handler=((Map<?,?>)value(server,"clients")).values().iterator().next();
                Socket remote=(Socket)value(handler,"socket");CountDownLatch blocked=new CountDownLatch(1);
                set(handler,"output",new DataOutputStream(new OutputStream(){
                    @Override public void write(int value)throws IOException{
                        blocked.countDown();while(!remote.isClosed())try{Thread.sleep(5);}catch(InterruptedException error){Thread.currentThread().interrupt();throw new IOException(error);}
                        throw new SocketException("Test-owned stuck writer released");
                    }
                    @Override public void write(byte[] bytes,int offset,int length)throws IOException{write(0);}
                }));
                check(server.broadcast("Block the test-owned writer")==1,"Initial notice not queued");check(blocked.await(2,TimeUnit.SECONDS),"Did not block the test-owned writer");
                long start=System.nanoTime();
                for(int i=0;i<80;i++)server.broadcast("Overflow notice "+i);
                check(TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-start)<500,"Queue overflow blocked the broadcaster");
                await(()->remote.isClosed()&&server.connectedCount()==0,3000,"Overflow transport was not closed/unregistered");
                check(((BlockingQueue<?>)value(handler,"outgoing")).isEmpty(),"Disconnected overflow queue retained notices");
                System.out.println("PASS TRANSPORT02: bounded notice overflow closes only the slow transport and releases its queue");
            }
        }
    }
    private static Object value(Object target,String name)throws Exception{Field field=target.getClass().getDeclaredField(name);field.setAccessible(true);return field.get(target);}
    private static void set(Object target,String name,Object value)throws Exception{Field field=target.getClass().getDeclaredField(name);field.setAccessible(true);field.set(target,value);}
    private static void await(BooleanSupplier condition,long milliseconds,String failure)throws Exception{long deadline=System.nanoTime()+TimeUnit.MILLISECONDS.toNanos(milliseconds);while(!condition.getAsBoolean()){if(System.nanoTime()>=deadline)throw new AssertionError(failure);Thread.sleep(10);}}
    private static void check(boolean condition,String failure){if(!condition)throw new AssertionError(failure);}
    private static final class Peer implements AutoCloseable{
        final Socket socket=new Socket();final DataInputStream input;final DataOutputStream output;
        Peer(int port)throws IOException{socket.connect(new InetSocketAddress("127.0.0.1",port),2000);socket.setSoTimeout(4000);input=new DataInputStream(new BufferedInputStream(socket.getInputStream()));output=new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()));}
        void hello()throws IOException{Wire.write(output,Message.of("CMD_HELLO",1));Message response=Wire.read(input);check(response.type().equals("OK")&&response.requestId()==1,"HELLO failed");}
        @Override public void close()throws IOException{socket.close();}
    }
}
