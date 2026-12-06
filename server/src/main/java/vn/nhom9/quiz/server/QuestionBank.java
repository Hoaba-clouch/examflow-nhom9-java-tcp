package vn.nhom9.quiz.server;

import java.util.ArrayList;
import java.util.List;
import vn.nhom9.quiz.common.Models.Question;

/** Server-only bank; the answer is deliberately not part of the wire Question. */
final class QuestionBank {
    record Item(Question question, String answer, String topic) {
        Item(Question question, String answer) { this(question, answer, QuestionBankStore.DEFAULT_TOPIC); }
    }
    static List<Item> seed() {
        String[][] rows = {
            {"Lớp nào dùng để lắng nghe kết nối TCP trong Java?","ServerSocket","DatagramPacket","FileReader","JFrame","A"},
            {"Phương thức accept() trả về đối tượng nào?","Thread","Socket","ServerSocket","InetAddress","B"},
            {"Phương thức nào khởi chạy một luồng Java mới?","run()","sleep()","start()","wait()","C"},
            {"Giao thức nào cung cấp một dòng byte tin cậy, có thứ tự?","UDP","ICMP","ARP","TCP","D"},
            {"Cặp luồng nào phù hợp để gửi và nhận số nguyên có kiểu?","DataOutputStream / DataInputStream","FileWriter / FileReader","PrintStream / Scanner","Object / Class","A"},
            {"Bên gửi gọi writeInt(), bên nhận cần gọi gì tiếp theo?","readUTF()","readInt()","readLine()","readBoolean()","B"},
            {"Địa chỉ IPv4 loopback thường dùng khi thử trên một máy là gì?","192.168.0.255","0.0.0.0","127.0.0.1","255.255.255.255","C"},
            {"Lớp InetAddress thuộc gói nào?","java.io","javax.swing","java.sql","java.net","D"},
            {"Phương thức nào lấy địa chỉ IP dạng chuỗi từ InetAddress?","getHostAddress()","getPort()","getInputStream()","getLocalPort()","A"},
            {"Trong mô hình ba tầng của đồ án, thành phần nào truy cập JDBC?","Client Swing","Java Server","Chỉ trình duyệt","Cả hai Client trực tiếp","B"},
            {"Lệnh flush() có tác dụng gì với luồng xuất có bộ đệm?","Xóa CSDL","Đóng Socket","Đẩy dữ liệu đang đệm ra luồng dưới","Mở thêm một cổng","C"},
            {"Để giao diện Swing không đứng khi chờ mạng, nên làm gì?","Gọi readUTF() trên EDT","Dùng vòng lặp vô hạn trên EDT","Tắt repaint()","Đọc mạng trên luồng nền","D"},
            {"Phương thức nào lấy luồng nhận từ Socket?","getInputStream()","getOutputStream()","accept()","bind()","A"},
            {"Đơn vị xác định dịch vụ trên một máy chủ mạng là gì?","Tên bảng SQL","Số cổng (port)","Tên biến Java","Màu của cửa sổ","B"},
            {"Cổng mặc định thường dùng cho SQL Server là gì?","80","3306","1433","53","C"},
            {"JDBC là giao diện dùng chủ yếu cho công việc nào?","Vẽ giao diện","Mã hóa ảnh","Phân giải DNS","Kết nối và thao tác cơ sở dữ liệu","D"},
            {"PreparedStatement hỗ trợ điều gì?","Truyền tham số truy vấn tách khỏi câu SQL","Tự mở mọi cổng Firewall","Tự tạo Thread giao diện","Thay thế TCP","A"},
            {"Khi mở ServerSocket vào một cổng đang được dùng, thường gặp lỗi nào?","NullPointerException","BindException","ClassCastException","ArithmeticException","B"},
            {"DNS phục vụ mục đích nào?","Lưu điểm bài thi","Đồng bộ giao diện","Phân giải tên miền thành địa chỉ IP","Thay đổi đáp án đúng","C"},
            {"Client nên làm gì khi kết nối Server thất bại?","Tự cho điểm tối đa","Giả lập đã kết nối","Đóng ứng dụng ngay","Thông báo lỗi và cho nhập lại","D"},
            {"Runnable khai báo phương thức nào để mô tả công việc của luồng?","run()","accept()","paint()","executeQuery()","A"},
            {"Server đa luồng giúp thực hiện điều gì?","Mỗi người dùng có một ServerSocket bắt buộc","Phục vụ nhiều Client đồng thời","Bỏ hoàn toàn Socket","Chấm điểm ngay trên Client","B"},
            {"Đối tượng Socket do accept() trả về dùng để làm gì?","Thay cho ngân hàng câu hỏi","Tạo giao diện Swing","Trao đổi dữ liệu với Client vừa kết nối","Chỉ lấy IP của máy chủ","C"},
            {"Khi dùng readLine(), bên gửi cần đánh dấu kết thúc dòng bằng gì?","Một dấu cách","Một byte bất kỳ","Tên máy chủ","Ký tự xuống dòng","D"},
            {"SSL/TLS được dùng nhằm mục đích nào?","Bảo vệ dữ liệu trên kênh truyền","Thay thế mọi kiểm tra đầu vào","Tăng số câu hỏi tự động","Tắt xác thực chứng chỉ","A"},
            {"Truststore lưu thông tin nào phục vụ TLS?","Mật khẩu SQL của mọi sinh viên","Các chứng chỉ được tin cậy","Danh sách câu trả lời","Các cửa sổ đang mở","B"},
            {"Khi triển khai qua LAN, Client cần nhập địa chỉ nào?","Luôn là localhost của Client","Địa chỉ MAC của Switch","IP hoặc tên máy chạy Java Server","Tên database thay IP","C"},
            {"Tầng nào nên quyết định điểm bài thi trong đồ án này?","Client của sinh viên","Giao diện đồng hồ","File cấu hình người dùng","Java Server","D"},
            {"Một kết nối TCP đang đọc bằng DataInputStream nên được tổ chức thế nào?","Một nơi đọc, phân phối các thông điệp nhận được","Mọi nút bấm tự tạo một reader trên cùng Socket","Dùng đồng thời ba Scanner","Không cần thống nhất thứ tự kiểu","A"},
            {"Trong bài thi 10 câu, mỗi câu đúng 1 điểm, đúng 7 câu được bao nhiêu điểm?","3","7","10","70","B"}
        };
        List<Item> result = new ArrayList<>();
        for (int i = 0; i < rows.length; i++) {
            String[] r = rows[i];
            String topic = switch (i + 1) {
                case 1, 2, 4, 7, 8, 9, 13, 14, 15, 18, 19, 23, 25, 26, 27 -> "Mạng TCP";
                default -> "Java và dữ liệu";
            };
            result.add(new Item(new Question(i + 1, r[0], List.of(r[1], r[2], r[3], r[4])), r[5], topic));
        }
        return List.copyOf(result);
    }
    private QuestionBank() {}
}
