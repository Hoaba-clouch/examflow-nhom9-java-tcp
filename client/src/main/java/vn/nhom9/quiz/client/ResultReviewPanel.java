package vn.nhom9.quiz.client;

import vn.nhom9.quiz.common.Models.Review;
import vn.nhom9.quiz.ui.ActionButton;
import vn.nhom9.quiz.ui.RoundedPanel;
import vn.nhom9.quiz.ui.Theme;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.plaf.basic.BasicHTML;
import javax.swing.text.View;
import java.awt.*;
import java.util.List;

/** Read-only, server-graded review. No option controls can submit or change an answer. */
final class ResultReviewPanel extends RoundedPanel {
    private enum Filter { ALL, REVIEW, CORRECT }
    private final List<Review> reviews;
    private final JPanel filters=new JPanel(new FlowLayout(FlowLayout.LEFT,8,0));
    private final JPanel rows=Theme.column();
    private final JLabel count=Theme.label("",11,Theme.MUTED,false);
    private Filter filter=Filter.ALL;

    ResultReviewPanel(List<Review> reviews){
        super(Theme.CARD,22);
        this.reviews=List.copyOf(reviews);
        setName("result-review-section");setBorder(new EmptyBorder(23,25,23,25));
        JPanel body=Theme.column();
        body.add(Theme.label("Nhìn lại từng câu hỏi",20,Theme.INK,true));
        body.add(Box.createVerticalStrut(6));
        body.add(text("Đối chiếu lựa chọn của bạn với đáp án đúng. Kết quả và đáp án do Server gửi sau khi bài thi kết thúc.",12,Theme.MUTED));
        body.add(Box.createVerticalStrut(16));
        filters.setOpaque(false);filters.setAlignmentX(LEFT_ALIGNMENT);
        filters.setMaximumSize(new Dimension(Integer.MAX_VALUE,38));
        filters.setPreferredSize(new Dimension(470,38));body.add(filters);
        body.add(Box.createVerticalStrut(10));
        count.setName("review-visible-count");body.add(count);
        body.add(Box.createVerticalStrut(14));body.add(rows);add(body);
        updateFilters(false);updateRows();
    }

    private void updateFilters(boolean restoreFocus){
        filters.removeAll();
        int correct=(int)reviews.stream().filter(Review::correct).count();
        addFilter("Tất cả · "+reviews.size(),"filter-all",Filter.ALL,126,restoreFocus);
        addFilter("Cần xem lại · "+(reviews.size()-correct),"filter-review",Filter.REVIEW,166,restoreFocus);
        addFilter("Đúng · "+correct,"filter-correct",Filter.CORRECT,116,restoreFocus);
        filters.revalidate();filters.repaint();
    }

    private void addFilter(String title,String name,Filter value,int width,boolean restoreFocus){
        ActionButton button=value==filter?ActionButton.primary(title):ActionButton.secondary(title);
        button.setName(name);button.setFont(Theme.semiboldFont(12));
        button.setPreferredSize(new Dimension(width,36));button.setBorder(new EmptyBorder(8,12,8,12));
        button.setSelected(value==filter);button.putClientProperty("review.filter.selected",value==filter);
        button.getAccessibleContext().setAccessibleDescription(title+(value==filter?", đang chọn":""));
        button.addActionListener(event->{
            if(filter==value)return;
            boolean focused=button.isFocusOwner();filter=value;updateRows();updateFilters(focused);
        });
        filters.add(button);
        if(restoreFocus&&value==filter)SwingUtilities.invokeLater(button::requestFocusInWindow);
    }

    private void updateRows(){
        rows.removeAll();int shown=0;
        for(Review answer:reviews){
            if(filter==Filter.CORRECT&&!answer.correct()||filter==Filter.REVIEW&&answer.correct())continue;
            if(shown++>0)rows.add(Box.createVerticalStrut(12));
            rows.add(question(answer));
        }
        count.setText("Hiển thị "+shown+" / "+reviews.size()+" câu hỏi");
        if(shown==0){
            JLabel empty=text(filter==Filter.REVIEW?"Bạn không có câu nào cần xem lại. Tất cả câu hỏi đều đã trả lời đúng.":
                    filter==Filter.CORRECT?"Chưa có câu trả lời đúng trong bài thi này.":"Server chưa cung cấp phần xem lại cho bài thi này.",13,Theme.MUTED);
            empty.setName("review-empty-state");empty.setBorder(new EmptyBorder(12,0,12,0));rows.add(empty);
        }
        rows.revalidate();rows.repaint();revalidate();
    }

    private JComponent question(Review answer){
        Color tone=answer.correct()?Theme.GOOD:answer.timedOut()?Theme.ACCENT_TEXT:answer.selected().isEmpty()?Theme.MUTED:Theme.BAD;
        String state=answer.correct()?"Đúng":answer.timedOut()?"Hết giờ":answer.selected().isEmpty()?"Bỏ trống":"Sai";
        String status=answer.correct()?"correct":answer.timedOut()?"timed-out":answer.selected().isEmpty()?"skipped":"incorrect";
        RoundedPanel card=new RoundedPanel(Theme.WELL,17){
            @Override public Dimension getMaximumSize(){return new Dimension(Integer.MAX_VALUE,getPreferredSize().height);}
        };
        card.setName("review-question-"+answer.number());card.putClientProperty("review.status",status);
        card.getAccessibleContext().setAccessibleName("Câu "+answer.number()+": "+state);
        card.setBorder(new EmptyBorder(16,17,17,17));JPanel body=Theme.column();
        JPanel header=new JPanel(new BorderLayout(12,0));header.setOpaque(false);
        header.add(Theme.label(String.format("CÂU %02d",answer.number()),10,Theme.MUTED,true),BorderLayout.WEST);
        TonePanel badge=new TonePanel(tone,new FlowLayout(FlowLayout.CENTER,9,4));
        badge.add(Theme.label(state,11,tone,true));header.add(badge,BorderLayout.EAST);
        header.setMaximumSize(new Dimension(Integer.MAX_VALUE,28));body.add(header);body.add(Box.createVerticalStrut(10));
        JLabel wording=text(answer.questionText(),15,Theme.INK);wording.setFont(Theme.semiboldFont(15));body.add(wording);
        body.add(Box.createVerticalStrut(12));
        if(answer.selected().isEmpty()){
            body.add(text(answer.timedOut()?"Server chưa nhận được đáp án trước khi hết giờ. Câu này được tính bỏ trống.":"Bạn đã bỏ qua câu này và không nộp đáp án.",12,tone));
            body.add(Box.createVerticalStrut(10));
        }
        if(answer.options().size()==4){
            for(int index=0;index<4;index++){
                if(index>0)body.add(Box.createVerticalStrut(6));
                body.add(option(answer,index));
            }
        }else{
            // An older Server may only provide letters. Never guess option text from another exam/bank.
            body.add(text("Bạn chọn: "+(answer.selected().isEmpty()?"Chưa chọn":answer.selected())+" · Đáp án đúng: "+answer.correctAnswer(),13,tone));
            body.add(Box.createVerticalStrut(5));
            body.add(text("Server phiên bản cũ chưa gửi nội dung các phương án. Dùng cả Client và Server bản mới để xem đầy đủ A–D.",11,Theme.MUTED));
        }
        card.add(body);return card;
    }

    private JComponent option(Review answer,int index){
        String key=String.valueOf((char)('A'+index));boolean chosen=key.equals(answer.selected()),correct=key.equals(answer.correctAnswer());
        Color tone=correct?Theme.GOOD:chosen?Theme.BAD:null;
        TonePanel row=new TonePanel(tone,new BorderLayout(10,0));
        row.setName("review-option-"+answer.number()+"-"+key);
        row.putClientProperty("review.selected",chosen);row.putClientProperty("review.correct",correct);
        row.setBorder(new EmptyBorder(9,11,9,12));
        JLabel letter=Theme.label(key,12,tone==null?Theme.MUTED:tone,true);letter.setPreferredSize(new Dimension(21,22));
        letter.setVerticalAlignment(SwingConstants.TOP);row.add(letter,BorderLayout.WEST);
        JLabel words=text(answer.options().get(index),13,Theme.INK2);row.add(words,BorderLayout.CENTER);
        String tag=correct?(chosen?"Bạn chọn · Đúng":"Đáp án đúng"):chosen?"Bạn chọn · Sai":"";
        if(!tag.isEmpty()){
            JLabel note=Theme.label(tag,10,tone,true);note.setVerticalAlignment(SwingConstants.TOP);row.add(note,BorderLayout.EAST);
        }
        row.getAccessibleContext().setAccessibleName("Phương án "+key+": "+answer.options().get(index)+(correct?". Đáp án đúng":"")+(chosen?". Bạn chọn":""));
        return row;
    }

    /** Colors are resolved at paint time, so live theme changes retain semantic contrast. */
    private static final class TonePanel extends JPanel {
        private final Color tone;
        TonePanel(Color tone,LayoutManager layout){super(layout);this.tone=tone;setOpaque(false);setAlignmentX(LEFT_ALIGNMENT);}
        @Override protected void paintComponent(Graphics graphics){
            Graphics2D g=(Graphics2D)graphics.create();Theme.quality(g);
            g.setColor(tone==null?Theme.CARD:Theme.blend(Theme.CARD,tone,.11f));
            g.fillRoundRect(0,0,getWidth(),getHeight(),18,18);g.dispose();super.paintComponent(graphics);
        }
        @Override public Dimension getMaximumSize(){return new Dimension(Integer.MAX_VALUE,getPreferredSize().height);}
    }

    private static JLabel text(String value,int size,Color color){
        JLabel label=new ReviewText("<html>"+Theme.html(value)+"</html>");label.setFont(Theme.mediumFont(size));
        label.setForeground(Theme.resolve(color));label.setAlignmentX(LEFT_ALIGNMENT);label.setVerticalAlignment(SwingConstants.TOP);return label;
    }

    /** Measure literal HTML-escaped text at its real allocated width, with no raster scaling. */
    private static final class ReviewText extends JLabel {
        ReviewText(String html){super(html);}
        @Override public void setBounds(int x,int y,int width,int height){
            boolean changed=width!=getWidth();super.setBounds(x,y,width,height);
            if(changed&&getParent()!=null)SwingUtilities.invokeLater(()->{if(getParent()!=null)getParent().revalidate();});
        }
        @Override public Dimension getPreferredSize(){
            int width=getWidth();Container parent=getParent();
            if(parent!=null){
                Insets insets=parent.getInsets();int allocated=parent.getWidth()-insets.left-insets.right;
                if(parent.getLayout() instanceof BorderLayout layout){
                    Component west=layout.getLayoutComponent(BorderLayout.WEST),east=layout.getLayoutComponent(BorderLayout.EAST);
                    if(west!=null&&west!=this)allocated-=west.getPreferredSize().width+layout.getHgap();
                    if(east!=null&&east!=this)allocated-=east.getPreferredSize().width+layout.getHgap();
                }
                if(allocated>0)width=allocated;
            }
            if(width<=0)width=500;
            View view=(View)getClientProperty(BasicHTML.propertyKey);if(view==null)return super.getPreferredSize();
            view.setSize(Math.max(1,width),0);return new Dimension(width,(int)Math.ceil(view.getPreferredSpan(View.Y_AXIS)));
        }
        @Override public Dimension getMinimumSize(){return new Dimension(0,getPreferredSize().height);}
        @Override public Dimension getMaximumSize(){return new Dimension(Integer.MAX_VALUE,getPreferredSize().height);}
    }
}
