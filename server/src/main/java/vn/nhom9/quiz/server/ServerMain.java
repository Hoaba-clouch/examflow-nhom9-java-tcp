package vn.nhom9.quiz.server;

import java.awt.GraphicsEnvironment;
import java.util.Arrays;

public final class ServerMain {
    private ServerMain() {}
    public static void main(String[] args)throws Exception{
        boolean headless=Arrays.asList(args).contains("--headless")||GraphicsEnvironment.isHeadless();
        if(!headless){
            try{Class.forName("vn.nhom9.quiz.server.ServerWindow").getMethod("main",String[].class).invoke(null,(Object)args);return;}
            catch(ClassNotFoundException ignored){headless=true;}
        }
        int port=5000,seconds=30;boolean demo=false;
        for(int i=0;i<args.length;i++){
            switch(args[i]){
                case "--demo" -> demo=true;
                case "--headless" -> {}
                case "--port" -> {if(++i>=args.length)throw new IllegalArgumentException("Thiếu số cổng.");port=Integer.parseInt(args[i]);}
                case "--seconds" -> {if(++i>=args.length)throw new IllegalArgumentException("Thiếu thời gian câu hỏi.");seconds=Integer.parseInt(args[i]);}
                default -> throw new IllegalArgumentException("Tham số không được hỗ trợ: "+args[i]);
            }
        }
        ExamServer server=new ExamServer(port,demo,seconds,System.out::println);
        Runtime.getRuntime().addShutdownHook(new Thread(server::close,"server-cleanup"));
        server.start();
    }
}
