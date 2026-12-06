package vn.nhom9.quiz.client;

import vn.nhom9.quiz.common.Models.ExamResult;
import vn.nhom9.quiz.common.Models.Review;
import vn.nhom9.quiz.common.Models.Student;
import vn.nhom9.quiz.ui.Theme;
import vn.nhom9.quiz.ui.ThemeReveal;
import javax.imageio.ImageIO;
import javax.swing.*;
import javax.swing.plaf.basic.BasicHTML;
import javax.swing.text.JTextComponent;
import javax.swing.text.View;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicReference;

/** Result UI fixtures only: no TCP exchange, JDBC connection or real student data. */
public final class ResultReviewChecks {
    private static final Path EVIDENCE=Path.of(".build","result-review-evidence");
    private static final String LITERAL="<html><b>Đây là văn bản nguyên dạng</b> & tiếng Việt";
    private static int passed;
    private ResultReviewChecks() { }

    public static void main(String[] args)throws Exception {
        boolean logicOnly=List.of(args).contains("--logic-only");
        boolean nativeOnly=List.of(args).contains("--native-only");
        edt(()->{Theme.install();Theme.setDark(false);Theme.reducedMotion=true;return null;});
        try {
            if(List.of(args).contains("--long-only")) {
                edt(()->{longContentChecks();return null;});
                System.out.println("RESULT REVIEW LONG CONTENT: "+passed+" passed; headless layout only");return;
            }
            if(!nativeOnly)edt(()->{logicChecks();return null;});
            if(!logicOnly) {
                if(GraphicsEnvironment.isHeadless())throw new IllegalStateException("Native review checks need an interactive desktop; use --logic-only for a headless run.");
                nativeChecks();
            }
        } finally {
            edt(()->{Theme.setDark(false);Theme.reducedMotion=false;return null;});
        }
        System.out.println("RESULT REVIEW CHECKS: "+passed+" passed; "+(logicOnly?"logic-only, native screenshots not run":"native UI fixture evidence="+EVIDENCE.toAbsolutePath())+"; no SQL persistence test");
    }

    private static List<Review> fixtures() {
        List<Review> reviews=new ArrayList<>();
        reviews.add(new Review(1,"Lớp nào dùng để lắng nghe kết nối TCP trong Java?","B","A",false,false,
                List.of("ServerSocket — lắng nghe kết nối tới Server","Socket — đầu cuối của một kết nối","DatagramSocket — truyền UDP","Thread — thực thi công việc đồng thời")));
        reviews.add(new Review(2,"Thành phần nào quyết định điểm bài thi?","D","D",true,false,
                List.of("Giao diện Client","Đồng hồ hiển thị","Tệp cấu hình","Java Server — đối chiếu đáp án và tính điểm")));
        reviews.add(new Review(3,"JDBC được sử dụng để làm gì?","","C",false,false,
                List.of("Vẽ giao diện","Thay đổi cổng TCP","Kết nối và làm việc với cơ sở dữ liệu","Tạo hiệu ứng")));
        reviews.add(new Review(4,"Ai kiểm soát hạn nộp câu hỏi?","","B",false,true,
                List.of("Đồng hồ máy Client","Server với thời hạn của câu hỏi","Người dùng kéo dài tùy ý","Tệp hình ảnh")));
        reviews.add(new Review(5,"Kết quả từ Server cũ chưa có nội dung phương án","C","B",false,false));
        for(int i=6;i<=10;i++)reviews.add(new Review(i,"Câu hỏi QA "+i+": giữ đúng thứ tự A–D khi xem lại?","A","A",true,false,
                List.of(i==6?LITERAL:"Phương án đúng "+i,"Phương án B","Phương án C","Phương án D")));
        return List.copyOf(reviews);
    }

    private static void logicChecks()throws Exception {
        ResultReviewPanel panel=new ResultReviewPanel(fixtures());layoutAt(panel,810);
        check(questionRows(panel).size()==10,"All ten result questions are available without losing unanswered rows");
        String[] states={"incorrect","correct","skipped","timed-out"};
        String[] labels={"Sai","Đúng","Bỏ trống","Hết giờ"};
        for(int i=0;i<states.length;i++) {
            JComponent row=component(panel,"review-question-"+(i+1),JComponent.class);
            check(states[i].equals(row.getClientProperty("review.status"))&&text(row).contains(labels[i]),
                    "Question "+(i+1)+" explicitly distinguishes "+states[i]+" with a readable label");
        }
        for(String option:List.of("A","B","C","D"))check(find(panel,"review-option-1-"+option)!=null,
                "Wrong answer retains full original option "+option);
        JComponent wrong=component(panel,"review-option-1-B",JComponent.class);
        JComponent correct=component(panel,"review-option-1-A",JComponent.class);
        check(text(wrong).contains("Bạn chọn")&&text(wrong).contains("Socket — đầu cuối"),"The wrong selected option identifies both its letter/text and the candidate choice");
        check(text(correct).contains("Đáp án đúng")&&text(correct).contains("ServerSocket"),"The correct alternative has its full text and explicit answer-key label");
        check(text(component(panel,"review-option-2-D",JComponent.class)).contains("Bạn chọn"),"A correct selected option still identifies the candidate choice");
        check(text(component(panel,"review-question-5",JComponent.class)).contains("chưa")&&find(panel,"review-option-5-A")==null,
                "A legacy result reports unavailable option text rather than inventing four choices");
        check(text(component(panel,"review-option-6-A",JComponent.class)).contains(LITERAL),"Markup-like Vietnamese option text is rendered literally, not interpreted as HTML");
        check(component(panel,"review-visible-count",JLabel.class).getText().contains("10"),"The review count matches the initial ten visible questions");

        component(panel,"filter-review",JButton.class).doClick(0);layoutAt(panel,810);
        check(questionNumbers(panel).equals(List.of(1,3,4,5)),"Needs-review filter preserves wrong, skipped and timed-out questions in exam order");
        component(panel,"filter-correct",JButton.class).doClick(0);layoutAt(panel,810);
        check(questionNumbers(panel).equals(List.of(2,6,7,8,9,10)),"Correct filter excludes wrong and unanswered questions");
        component(panel,"filter-all",JButton.class).doClick(0);layoutAt(panel,810);
        check(questionRows(panel).size()==10,"Returning to all restores every question and its stored option texts");
        correct=component(panel,"review-option-1-A",JComponent.class);
        wrong=component(panel,"review-option-1-B",JComponent.class);

        for(boolean dark:List.of(false,true)) {
            Theme.setDark(dark);Theme.applyTo(panel);layoutAt(panel,810);
            check(hasForeground(correct,Theme.GOOD)&&hasForeground(wrong,Theme.BAD),
                    (dark?"Dark":"Light")+" result distinguishes correct and selected-wrong text with the current semantic colors");
            check(text(component(panel,"review-option-6-A",JComponent.class)).contains(LITERAL),
                    (dark?"Dark":"Light")+" theme refresh preserves literal option content");
        }

        ResultReviewPanel allCorrect=new ResultReviewPanel(List.of(new Review(1,"Câu đúng duy nhất","A","A",true,false,List.of("Đúng","B","C","D"))));
        component(allCorrect,"filter-review",JButton.class).doClick(0);layoutAt(allCorrect,580);
        Component empty=find(allCorrect,"review-empty-state");
        check(questionRows(allCorrect).isEmpty()&&empty!=null&&empty.isVisible()&&!text(empty).isBlank(),"An all-correct result has a readable empty state when needs-review is selected");
        component(allCorrect,"filter-all",JButton.class).doClick(0);layoutAt(allCorrect,580);
        check(questionRows(allCorrect).size()==1,"An empty filter does not remove the original review data");

        ResultReviewPanel noReviews=new ResultReviewPanel(List.of());layoutAt(noReviews,580);
        check(questionRows(noReviews).isEmpty()&&find(noReviews,"review-empty-state")!=null,"An empty legacy review list has an explicit empty state");

        longContentChecks();Theme.setDark(false);
    }

    private static void longContentChecks() {
        String longQuestion="Câu hỏi dài tiếng Việt về kết nối và thời hạn. ".repeat(50).substring(0,2000);
        String longOption="Nội dung phương án tiếng Việt được xuống dòng, không cắt chữ. ".repeat(12).substring(0,500);
        ResultReviewPanel longPanel=new ResultReviewPanel(List.of(new Review(1,longQuestion,"B","A",false,false,List.of(longOption,longOption,longOption,longOption))));
        layoutAt(longPanel,940);int wideHeight=component(longPanel,"review-question-1",JComponent.class).getHeight();
        layoutAt(longPanel,580);int narrowHeight=component(longPanel,"review-question-1",JComponent.class).getHeight();
        check(narrowHeight>wideHeight,"Long question and options grow vertically at narrow width instead of shrinking native text (wide="+wideHeight+", narrow="+narrowHeight+")");
        JComponent longRow=component(longPanel,"review-question-1",JComponent.class);
        boolean allContained=true;
        for(String letter:List.of("A","B","C","D")) {
            JComponent option=component(longPanel,"review-option-1-"+letter,JComponent.class);
            Rectangle rect=SwingUtilities.convertRectangle(option.getParent(),option.getBounds(),longRow);
            System.out.println("LONG REVIEW LAYOUT "+letter+": "+rect+" within "+longRow.getSize());
            allContained&=rect.x>=0&&rect.x+rect.width<=longRow.getWidth()+1&&rect.y+rect.height<=longRow.getHeight()+1;
            // BasicHTML collapses edge whitespace in its rendered Document. The accessible
            // description must still retain the exact original 500-character option.
            allContained&=text(option).contains(longOption.strip());
            allContained&=option.getAccessibleContext().getAccessibleName().contains(longOption);
        }
        check(allContained,"All four maximum-length option texts remain inside the narrow question card and accessible by vertical scrolling");
    }

    private static void nativeChecks()throws Exception {
        Files.createDirectories(EVIDENCE);Robot robot=new Robot();
        ClientWindow window=edt(()->{
            ClientWindow frame=new ClientWindow();frame.setTitle("ResultReviewChecks — QA UI fixture, no TCP/SQL");
            Method show=ClientWindow.class.getDeclaredMethod("showResult",ExamResult.class);show.setAccessible(true);
            show.invoke(frame,new ExamResult("QA-REVIEW-FIXTURE",new Student("QA-REVIEW","Thí sinh kiểm thử giao diện","0900000000"),
                    6,2,2,10,6.0,1_798_000_000_000L,1_798_000_180_000L,"DEMO",fixtures()));
            frame.setAlwaysOnTop(true);frame.setLocation(12,12);frame.setVisible(true);frame.finishAnimations();return frame;
        });
        try {
            for(Dimension size:List.of(new Dimension(1320,880),new Dimension(1040,720))) {
                for(boolean dark:List.of(false,true)) {
                    String mode=(dark?"dark":"light")+"-"+size.width+"x"+size.height;
                    edt(()->{
                        window.setSize(size);window.validate();window.finishAnimations();
                        if(Theme.isDark()!=dark)ThemeReveal.toggle(window,component(window,"theme-toggle",JComponent.class));
                        ThemeReveal.finish(window);window.toFront();return null;
                    });
                    settle(robot,window);
                    edt(()->{scrollToReview(window);return null;});settle(robot,window);
                    check(edt(()->KeyboardFocusManager.getCurrentKeyboardFocusManager().getActiveWindow()==window),mode+" native screenshot owns its QA window");
                    edt(()->{
                        JComponent review=component(window,"result-review-section",JComponent.class);
                        JViewport viewport=(JViewport)SwingUtilities.getAncestorOfClass(JViewport.class,review);
                        Rectangle visible=SwingUtilities.convertRectangle(viewport,new Rectangle(0,0,viewport.getWidth(),viewport.getHeight()),review);
                        check(visible.intersects(new Rectangle(0,0,review.getWidth(),160)),mode+" shows the review heading, filters and first question without horizontal clipping");
                        for(String name:List.of("filter-all","filter-review","filter-correct")) {
                            JComponent filter=component(review,name,JComponent.class);
                            Rectangle bounds=SwingUtilities.convertRectangle(filter.getParent(),filter.getBounds(),review);
                            check(bounds.x>=0&&bounds.x+bounds.width<=review.getWidth(),mode+" keeps "+name+" within the review card");
                        }
                        return null;
                    });
                    capture(window,robot,mode+".png");
                }
            }
            edt(()->{component(window,"filter-review",JButton.class).doClick(0);return null;});settle(robot,window);
            edt(()->{scrollToReview(window);return null;});settle(robot,window);
            check(edt(()->questionNumbers(window).equals(List.of(1,3,4,5))),"Real result screen filter shows only wrong/unanswered QA rows");
            capture(window,robot,"dark-needs-review-1040x720.png");
        } finally {
            edt(()->{window.setAlwaysOnTop(false);window.dispose();return null;});
        }
        check(edt(()->!window.isDisplayable()),"The result QA window is disposed without touching user exam processes");
    }

    private static void scrollToReview(ClientWindow window) {
        JComponent review=component(window,"result-review-section",JComponent.class);
        JViewport viewport=(JViewport)SwingUtilities.getAncestorOfClass(JViewport.class,review);
        if(viewport==null)throw new AssertionError("Review must remain in the result page scroll viewport");
        Point point=SwingUtilities.convertPoint(review,0,0,viewport.getView());
        viewport.setViewPosition(new Point(0,Math.max(0,point.y)));
    }
    private static void settle(Robot robot,ClientWindow window)throws Exception {
        for(int i=0;i<4;i++){edt(()->{window.validate();return null;});robot.waitForIdle();robot.delay(55);}
    }
    private static void capture(ClientWindow window,Robot robot,String name)throws Exception {
        Rectangle bounds=edt(window::getBounds);
        java.awt.image.MultiResolutionImage multi=robot.createMultiResolutionScreenCapture(bounds);
        Image largest=multi.getResolutionVariants().stream().max(java.util.Comparator.comparingLong(i->(long)i.getWidth(null)*i.getHeight(null))).orElseThrow();
        BufferedImage result;
        if(largest instanceof BufferedImage image)result=image;
        else{result=new BufferedImage(largest.getWidth(null),largest.getHeight(null),BufferedImage.TYPE_INT_RGB);Graphics2D g=result.createGraphics();g.drawImage(largest,0,0,null);g.dispose();}
        ImageIO.write(result,"png",EVIDENCE.resolve(name).toFile());
        System.out.println("NATIVE REVIEW IMAGE: "+EVIDENCE.resolve(name).toAbsolutePath()+" ("+result.getWidth()+"x"+result.getHeight()+", no rescaling)");
    }
    private static void layoutAt(JComponent panel,int width) {
        for(int pass=0;pass<6;pass++){panel.setSize(width,Math.max(1,panel.getPreferredSize().height));layout(panel);}
    }
    private static void layout(Container parent){parent.invalidate();parent.doLayout();for(Component child:parent.getComponents())if(child instanceof Container container)layout(container);}
    private static List<JComponent> questionRows(Component parent) {
        List<JComponent> rows=new ArrayList<>();collectRows(parent,rows);return rows;
    }
    private static void collectRows(Component c,List<JComponent> rows) {
        if(c instanceof JComponent component&&c.getName()!=null&&c.getName().matches("review-question-\\d+")&&c.isVisible())rows.add(component);
        if(c instanceof Container parent)for(Component child:parent.getComponents())collectRows(child,rows);
    }
    private static List<Integer> questionNumbers(Component parent){return questionRows(parent).stream().map(c->Integer.parseInt(c.getName().substring("review-question-".length()))).toList();}
    private static Component find(Component c,String name){if(name.equals(c.getName()))return c;if(c instanceof Container parent)for(Component child:parent.getComponents()){Component result=find(child,name);if(result!=null)return result;}return null;}
    private static <T>T component(Component parent,String name,Class<T> type){Component found=find(parent,name);if(found==null)throw new AssertionError("Missing review component: "+name);return type.cast(found);}
    private static String text(Component c) {
        StringBuilder text=new StringBuilder();
        if(c instanceof JLabel label){View view=(View)label.getClientProperty(BasicHTML.propertyKey);try{text.append(view==null?label.getText():view.getDocument().getText(0,view.getDocument().getLength()));}catch(javax.swing.text.BadLocationException error){throw new AssertionError(error);}}
        else if(c instanceof AbstractButton button)text.append(button.getText());
        else if(c instanceof JTextComponent field)text.append(field.getText());
        if(c instanceof Container parent)for(Component child:parent.getComponents())text.append(' ').append(text(child));
        return text.toString();
    }
    private static boolean hasForeground(Component c,Color expected){if(c instanceof JLabel&&c.getForeground()!=null&&c.getForeground().getRGB()==expected.getRGB())return true;if(c instanceof Container parent)for(Component child:parent.getComponents())if(hasForeground(child,expected))return true;return false;}
    private static <T>T edt(Callable<T> task)throws Exception{if(SwingUtilities.isEventDispatchThread())return task.call();AtomicReference<T> value=new AtomicReference<>();AtomicReference<Throwable> error=new AtomicReference<>();SwingUtilities.invokeAndWait(()->{try{value.set(task.call());}catch(Throwable ex){error.set(ex);}});if(error.get()!=null)throw new Exception(error.get());return value.get();}
    private static void check(boolean condition,String message){if(!condition)throw new AssertionError(message);System.out.println("PASS REVIEW "+(++passed)+": "+message);}
}
