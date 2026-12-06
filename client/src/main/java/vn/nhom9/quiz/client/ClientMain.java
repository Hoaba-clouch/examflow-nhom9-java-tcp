package vn.nhom9.quiz.client;

import vn.nhom9.quiz.ui.Theme;
import javax.swing.*;
import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.file.*;

public final class ClientMain {
    private ClientMain(){}
    public static void main(String[] args) throws Exception {
        String screenshot=null,preview=null,host="localhost";int width=1320,height=880,port=5000;boolean dark=false,sizeSpecified=false;
        for(int i=0;i<args.length;i++){
            if("--screenshot".equals(args[i])&&i+1<args.length)screenshot=args[++i];
            else if("--preview".equals(args[i])&&i+1<args.length)preview=args[++i];
            else if("--host".equals(args[i])&&i+1<args.length)host=args[++i];
            else if("--port".equals(args[i])&&i+1<args.length)port=Integer.parseInt(args[++i]);
            else if("--dark".equals(args[i]))dark=true;
            else if("--size".equals(args[i])&&i+1<args.length){String[] size=args[++i].split("x");width=Integer.parseInt(size[0]);height=Integer.parseInt(size[1]);sizeSpecified=true;}
        }
        final String capturePath=screenshot,previewScreen=preview,serverHost=host;final int captureWidth=width,captureHeight=height,serverPort=port;final boolean darkTheme=dark,resize=sizeSpecified;
        SwingUtilities.invokeAndWait(()->{
            Theme.install();Theme.setDark(darkTheme);ClientWindow window=new ClientWindow();window.configureServer(serverHost,serverPort);
            if(resize)window.setSize(captureWidth,captureHeight);
            if(previewScreen!=null)window.preview(previewScreen);
            if(capturePath==null){window.setVisible(true);return;}
            try{
                window.finishAnimations();window.getContentPane().setSize(window.getSize());
                for(int pass=0;pass<4;pass++){layout(window.getContentPane());window.getContentPane().validate();}
                BufferedImage image=new BufferedImage(window.getWidth(),window.getHeight(),BufferedImage.TYPE_INT_RGB);Graphics2D g=image.createGraphics();window.getContentPane().printAll(g);g.dispose();Path path=Paths.get(capturePath).toAbsolutePath();Files.createDirectories(path.getParent());ImageIO.write(image,"png",path.toFile());System.out.println("Screenshot: "+path);
            }catch(Exception error){throw new RuntimeException(error);}finally{window.dispose();}
        });
    }
    private static void layout(Container component){component.invalidate();component.doLayout();for(Component child:component.getComponents())if(child instanceof Container)layout((Container)child);}
}
