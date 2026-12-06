package vn.nhom9.quiz.server;

import vn.nhom9.quiz.server.QuestionBankStore.Entry;
import vn.nhom9.quiz.ui.*;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableRowSorter;
import javax.swing.table.JTableHeader;
import javax.swing.plaf.basic.BasicTextFieldUI;
import java.awt.*;
import java.awt.event.*;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/** Server-only editor. Its serial worker owns the independent admin connection for its whole lifetime. */
public final class QuestionBankDialog extends JDialog {
    private final boolean demo;
    private final QuestionBankStore store;
    private final ExecutorService io = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "question-bank-admin"); thread.setDaemon(true); return thread;
    });
    private QuestionBankAdmin admin; // Used only on io, except for the ready flag below.
    private MarloDialogShell shell;
    private volatile boolean closed;
    private boolean busy, ready, dirty, loadingEditor, catalogFresh = true;
    private int editingId;
    private List<Entry> rows = List.of();
    private final JTextField search = Theme.field("");
    private final DefaultTableModel model = new DefaultTableModel(new String[]{"Mã", "Chủ đề", "Câu hỏi", "Trạng thái"}, 0) {
        @Override public boolean isCellEditable(int row, int column) { return false; }
        @Override public Class<?> getColumnClass(int column) { return column == 0 ? Integer.class : String.class; }
    };
    private final JTable table = new JTable(model);
    private final TableRowSorter<DefaultTableModel> sorter = new TableRowSorter<>(model);
    private final JComboBox<String> topic = new SourceComboBox(QuestionBankStore.DEFAULT_TOPIC);
    private final JTextArea question = area(3), optionA = area(2), optionB = area(2), optionC = area(2), optionD = area(2);
    private final List<JTextArea> options = List.of(optionA, optionB, optionC, optionD);
    private final JComboBox<String> answer = new SourceComboBox("A", "B", "C", "D");
    private final JCheckBox active = new JCheckBox("Đang hoạt động", true);
    private final JLabel editorTitle = Theme.label("Câu hỏi mới", 18, Theme.INK, true);
    private final JLabel status = Theme.label(" ", 12, Theme.MUTED, false);
    private final JLabel count = Theme.label("0 / 0 câu hỏi", 11, Theme.MUTED, false);
    private final JLabel topicWarning = Theme.label(" ", 11, Theme.MUTED, false);
    private final ActionButton connect = ActionButton.secondary("Cấu hình SQL riêng");
    private final ActionButton reload = ActionButton.secondary("Tải lại");
    private final ActionButton add = ActionButton.secondary("Câu mới");
    private final ActionButton edit = ActionButton.secondary("Sửa câu đã chọn");
    private final ActionButton toggle = ActionButton.secondary("Ngừng hoạt động");
    private final ActionButton save = ActionButton.primary("Lưu câu hỏi");

    public QuestionBankDialog(JFrame owner, boolean demo, QuestionBankStore store) {
        super(owner, "ExamFlow — Ngân hàng câu hỏi", ModalityType.MODELESS);
        this.demo = demo; this.store = java.util.Objects.requireNonNull(store);
        setName("question-bank-dialog"); setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        JPanel root = new JPanel(new BorderLayout(0, 16)); root.setBackground(Theme.PANEL); root.setBorder(new EmptyBorder(22, 24, 20, 24));
        JPanel heading = new JPanel(new BorderLayout(12, 0)); heading.setOpaque(false);
        JPanel titles = Theme.column(); titles.add(Theme.label("Ngân hàng câu hỏi", 20, Theme.INK, true)); titles.add(Box.createVerticalStrut(6));
        titles.add(Theme.label(demo ? "DEMO · Chỉnh sửa chỉ lưu trong RAM của lần chạy Server này." : "SQL Server · Kết nối quản trị độc lập, không dùng cấu hình của Client.", 12, Theme.MUTED, false));
        heading.add(titles); JPanel headingActions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0)); headingActions.setOpaque(false);
        if (!demo) { connect.setName("bank-sql-config"); connect.setPreferredSize(new Dimension(175, 38)); connect.setFont(Theme.semiboldFont(12)); headingActions.add(connect); }
        headingActions.add(MarloDialogShell.closeButton(this::requestClose)); heading.add(headingActions, BorderLayout.EAST); root.add(heading, BorderLayout.NORTH);
        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, browser(), editor()); split.setOpaque(false); split.setBorder(null); split.setDividerSize(12); split.setResizeWeight(.52); split.setContinuousLayout(true);
        split.setUI(new javax.swing.plaf.basic.BasicSplitPaneUI() { @Override public javax.swing.plaf.basic.BasicSplitPaneDivider createDefaultDivider() { return new javax.swing.plaf.basic.BasicSplitPaneDivider(this) { @Override public void paint(Graphics graphics) { graphics.setColor(Theme.PANEL); graphics.fillRect(0, 0, getWidth(), getHeight()); } }; } }); split.setBorder(null); root.add(split);
        JPanel footer = new JPanel(new BorderLayout(12, 0)); footer.setOpaque(false); status.setName("bank-status"); status.putClientProperty("html.disable", Boolean.TRUE); footer.add(status); ActionButton close = ActionButton.accent("Đóng"); close.setName("bank-close"); close.setPreferredSize(new Dimension(84, 40)); close.addActionListener(e -> requestClose()); footer.add(close, BorderLayout.EAST); root.add(footer, BorderLayout.SOUTH);
        shell = new MarloDialogShell(this, owner, root, new Dimension(1120, 790), this::requestClose); shell.focusOnOpen(search);
        connect.addActionListener(e -> configureSql()); reload.addActionListener(e -> { if (discardDraft()) loadEntries(0, "Đã tải lại ngân hàng câu hỏi."); });
        add.addActionListener(e -> { if (discardDraft()) loadEditor(null); });
        edit.addActionListener(e -> { Entry selected = selected(); if (selected != null && discardDraft()) loadEditor(selected); });
        toggle.addActionListener(e -> toggleSelected()); save.addActionListener(e -> saveEntry());
        table.getSelectionModel().addListSelectionListener(e -> { if (!e.getValueIsAdjusting()) updateActions(); });
        search.getDocument().addDocumentListener(listener(this::filter));
        for (JTextArea area : options) area.getDocument().addDocumentListener(listener(this::markDirty));
        question.getDocument().addDocumentListener(listener(this::markDirty));
        ((JTextField) topic.getEditor().getEditorComponent()).getDocument().addDocumentListener(listener(() -> { markDirty(); updateWarning(); }));
        topic.addActionListener(e -> { markDirty(); updateWarning(); }); answer.addActionListener(e -> markDirty()); active.addActionListener(e -> markDirty());
        getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "bank.close");
        getRootPane().getActionMap().put("bank.close", new AbstractAction() { public void actionPerformed(ActionEvent e) { requestClose(); } });
        Theme.applyTo(root); loadEditor(null); updateActions();
        if (demo) work("Đang tải ngân hàng DEMO…", () -> { admin = QuestionBankAdmin.demo(store); return admin.list(); }, entries -> { ready = true; replaceEntries(entries, 0); message("DEMO · Thay đổi chỉ áp dụng cho lượt thi mới, không lưu khi đóng Server.", false); });
        else message("Chọn Cấu hình SQL riêng để kết nối ngân hàng quản trị.", false);
    }

    private JComponent browser() {
        RoundedPanel card = card(); JPanel content = new JPanel(new BorderLayout(0, 12)); content.setOpaque(false);
        JPanel top = Theme.column(); top.add(Theme.label("DUYỆT NGÂN HÀNG", 10, Theme.MUTED, true)); top.add(Box.createVerticalStrut(8));
        search.setName("bank-search"); search.setPreferredSize(new Dimension(260, 40)); search.getAccessibleContext().setAccessibleName("Tìm mã, chủ đề hoặc nội dung câu hỏi"); top.add(search); top.add(Box.createVerticalStrut(10));
        JPanel actions = Theme.row(8); for (ActionButton button : List.of(add, reload)) { button.setFont(Theme.font(11, Font.BOLD)); actions.add(button); } top.add(actions); content.add(top, BorderLayout.NORTH);
        table.setName("bank-table"); table.setRowSorter(sorter); table.setRowHeight(44); table.setFont(Theme.font(12, Font.PLAIN)); table.setForeground(Theme.INK); table.setBackground(Theme.CARD); table.setShowGrid(false); table.setIntercellSpacing(new Dimension()); table.setFillsViewportHeight(true); table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        JTableHeader header = new JTableHeader(table.getColumnModel()) {
            @Override protected void paintComponent(Graphics graphics) {
                Graphics2D g = (Graphics2D) graphics.create(); Theme.quality(g); g.setColor(Theme.WELL); g.fillRoundRect(0, 0, getWidth(), getHeight(), 14, 14); g.setColor(Theme.LINE); g.drawLine(8, getHeight() - 1, getWidth() - 9, getHeight() - 1); g.dispose(); super.paintComponent(graphics);
            }
        };
        header.setOpaque(false); header.setReorderingAllowed(false); header.setFont(Theme.font(11, Font.BOLD)); header.setPreferredSize(new Dimension(400, 36)); header.setBackground(Theme.WELL); header.setForeground(Theme.MUTED);
        header.setDefaultRenderer(new DefaultTableCellRenderer() {
            { putClientProperty("html.disable", Boolean.TRUE); setOpaque(false); }
            @Override public Component getTableCellRendererComponent(JTable t, Object value, boolean selected, boolean focused, int row, int column) {
                super.getTableCellRendererComponent(t, value, false, false, row, column); setOpaque(false); setBorder(new EmptyBorder(0, 9, 0, 9)); setFont(header.getFont()); setForeground(Theme.MUTED); return this;
            }
        }); table.setTableHeader(header);
        DefaultTableCellRenderer literal = new DefaultTableCellRenderer() {
            { putClientProperty("html.disable", Boolean.TRUE); }
            @Override public Component getTableCellRendererComponent(JTable t, Object value, boolean selected, boolean focus, int row, int column) {
                super.getTableCellRendererComponent(t, value, selected, focus, row, column); setBorder(new EmptyBorder(0, 9, 0, 9)); setBackground(selected ? Theme.PEACH : Theme.CARD); setForeground(Theme.INK); return this;
            }
        }; table.setDefaultRenderer(Object.class, literal); table.setDefaultRenderer(Integer.class, literal);
        int[] widths = {45, 115, 230, 125}; for (int i = 0; i < widths.length; i++) table.getColumnModel().getColumn(i).setPreferredWidth(widths[i]);
        JScrollPane scroll = scroll(table); content.add(scroll);
        JPanel bottom = Theme.column(); count.setName("bank-count"); bottom.add(count); bottom.add(Box.createVerticalStrut(10)); JPanel selectedActions = Theme.row(8);
        for (ActionButton button : List.of(edit, toggle)) { button.setFont(Theme.font(11, Font.BOLD)); selectedActions.add(button); } bottom.add(selectedActions); content.add(bottom, BorderLayout.SOUTH); card.add(content); card.setMinimumSize(new Dimension(390, 300)); return card;
    }

    private JComponent editor() {
        RoundedPanel card = card(); JPanel container = new JPanel(new BorderLayout(0, 12)); container.setOpaque(false);
        editorTitle.setName("bank-editor-title"); container.add(editorTitle, BorderLayout.NORTH);
        JPanel form = Theme.column(); topic.setName("bank-topic"); topic.setEditable(true); topic.setPreferredSize(new Dimension(260, 40));
        JTextField topicEditor = (JTextField) topic.getEditor().getEditorComponent(); topicEditor.setOpaque(false); topicEditor.setBorder(new EmptyBorder(0, 0, 0, 0)); topicEditor.setFont(Theme.mediumFont(13)); topicEditor.setForeground(Theme.INK); topicEditor.setCaretColor(Theme.INK);
        topicEditor.setUI(new BasicTextFieldUI() { @Override protected void paintBackground(Graphics graphics) { } });
        form.add(labeled("CHỦ ĐỀ · CÓ THỂ NHẬP MỚI (TỐI ĐA 80 KÝ TỰ)", topic)); gap(form); question.setName("bank-question"); form.add(labeled("NỘI DUNG CÂU HỎI · TỐI ĐA 2000 KÝ TỰ", scroll(question)));
        for (int i = 0; i < 4; i++) { gap(form); options.get(i).setName("bank-option-" + (char) ('A' + i)); form.add(labeled("PHƯƠNG ÁN " + (char) ('A' + i) + " · TỐI ĐA 500 KÝ TỰ", scroll(options.get(i)))); }
        gap(form); JPanel answerRow = new JPanel(new BorderLayout(12, 0)); answerRow.setOpaque(false); answer.setName("bank-answer"); answer.setPreferredSize(new Dimension(100, 38)); answerRow.add(labeled("ĐÁP ÁN ĐÚNG · CHỈ LƯU TẠI SERVER", answer)); active.setName("bank-active"); active.setOpaque(false); active.setFont(Theme.font(12, Font.PLAIN)); answerRow.add(active, BorderLayout.EAST); form.add(answerRow);
        JScrollPane editorScroll = scroll(form); editorScroll.getViewport().setOpaque(false); container.add(editorScroll);
        JPanel bottom = Theme.column(); topicWarning.setName("bank-topic-warning"); topicWarning.putClientProperty("html.disable", Boolean.TRUE); bottom.add(topicWarning); bottom.add(Box.createVerticalStrut(10)); save.setName("bank-save"); bottom.add(save); container.add(bottom, BorderLayout.SOUTH); card.add(container); card.setMinimumSize(new Dimension(400, 300)); return card;
    }

    private void filter() {
        String needle = ResultsFilter.normalize(search.getText()); sorter.setRowFilter(new RowFilter<>() {
            @Override public boolean include(Entry<? extends DefaultTableModel, ? extends Integer> item) {
                return ResultsFilter.normalize(item.getStringValue(0) + " " + item.getStringValue(1) + " " + item.getStringValue(2)).contains(needle);
            }
        }); count.setText(table.getRowCount() + " / " + rows.size() + " câu hỏi"); updateActions();
    }

    private Entry selected() { int row = table.getSelectedRow(); if (row < 0 || row >= table.getRowCount()) return null; int index = table.convertRowIndexToModel(row); return index >= 0 && index < rows.size() ? rows.get(index) : null; }

    private void replaceEntries(List<Entry> entries, int selectedId) {
        catalogFresh = true; rows = List.copyOf(entries); model.setRowCount(0);
        for (Entry row : rows) model.addRow(new Object[]{row.id(), row.topic(), row.text().replace('\n', ' '), row.active() ? "Hoạt động" : "Đã ngừng"});
        filter();
        for (int i = 0; i < rows.size(); i++) if (rows.get(i).id() == selectedId) { int view = table.convertRowIndexToView(i); if (view >= 0) { table.setRowSelectionInterval(view, view); table.scrollRectToVisible(table.getCellRect(view, 0, true)); } break; }
        SwingUtilities.invokeLater(() -> { if (!closed) { Entry selection = selected(); if (selection != null && selection.id() == selectedId) table.scrollRectToVisible(table.getCellRect(table.getSelectedRow(), 0, true)); } });
        Object selectedTopic = topic.getEditor().getItem(); loadingEditor = true;
        topic.removeAllItems(); rows.stream().map(Entry::topic).distinct().sorted().forEach(topic::addItem);
        if (topic.getItemCount() == 0) topic.addItem(QuestionBankStore.DEFAULT_TOPIC);
        topic.getEditor().setItem(selectedTopic); loadingEditor = false; updateWarning(); updateActions();
    }

    private void loadEditor(Entry entry) {
        loadingEditor = true; editingId = entry == null ? 0 : entry.id(); editorTitle.setText(entry == null ? "Câu hỏi mới" : "Sửa câu hỏi #" + entry.id());
        topic.getEditor().setItem(entry == null ? QuestionBankStore.DEFAULT_TOPIC : entry.topic()); question.setText(entry == null ? "" : entry.text());
        for (int i = 0; i < 4; i++) options.get(i).setText(entry == null ? "" : entry.options().get(i));
        answer.setSelectedItem(entry == null ? "A" : entry.answer()); active.setSelected(entry == null || entry.active());
        question.setCaretPosition(0); loadingEditor = false; dirty = false; updateWarning();
    }

    private void markDirty() { if (!loadingEditor) dirty = true; }
    private String topicText() { Object item = topic.getEditor().getItem(); return item == null ? "" : item.toString().strip(); }
    private void updateWarning() {
        String selected = topicText(); if (selected.isBlank()) selected = QuestionBankStore.DEFAULT_TOPIC;
        final String value = selected; long total = rows.stream().filter(row -> row.active() && row.topic().equals(value)).count();
        topicWarning.setText(total < 10 ? "Chủ đề có " + total + "/10 câu hoạt động · Chưa đủ mở đề 10 câu." : "Chủ đề có " + total + " câu hoạt động · Đủ đề 10 câu, 30 giây/câu.");
        topicWarning.setForeground(total < 10 ? Theme.BAD : Theme.GOOD);
    }

    private void saveEntry() {
        if (busy || !ready || !catalogFresh) return; Entry value;
        try { value = new Entry(editingId, topicText(), question.getText(), options.stream().map(JTextArea::getText).toList(), (String) answer.getSelectedItem(), active.isSelected()); }
        catch (IllegalArgumentException error) { message(error.getMessage(), true); return; }
        work("Đang lưu câu hỏi…", () -> { Entry saved; try { saved = admin.save(value); } catch (SQLException failure) { throw new MutationFailure(failure); } try { return new Saved(saved, admin.list()); } catch (SQLException refreshFailure) { return new Saved(saved, null); } }, saved -> {
            if (saved.entries() != null) replaceEntries(saved.entries(), saved.entry().id()); else catalogFresh = false; loadEditor(saved.entry());
            message(saved.entries() == null ? "Đã lưu câu hỏi; chưa tải lại được danh sách. Chọn Tải lại trước khi thao tác tiếp." : demo ? "Đã lưu trong RAM DEMO. Lượt thi đang diễn ra giữ nguyên đề." : "Đã lưu câu hỏi vào SQL Server. Lượt thi đang diễn ra giữ nguyên đề.", saved.entries() == null);
        });
    }
    private record Saved(Entry entry, List<Entry> entries) { }

    private void toggleSelected() {
        Entry value = selected(); if (busy || !ready || !catalogFresh || value == null || !discardDraft()) return;
        work(value.active() ? "Đang ngừng câu hỏi…" : "Đang kích hoạt câu hỏi…", () -> {
            try { admin.setActive(value.id(), !value.active()); } catch (SQLException failure) { throw new MutationFailure(failure); } Entry updated = new Entry(value.id(), value.topic(), value.text(), value.options(), value.answer(), !value.active());
            try { return new Saved(updated, admin.list()); } catch (SQLException refreshFailure) { return new Saved(updated, null); }
        }, saved -> {
            if (saved.entries() != null) replaceEntries(saved.entries(), value.id()); else catalogFresh = false; loadEditor(saved.entry());
            message(saved.entries() == null ? "Đã cập nhật trạng thái; chưa tải lại được danh sách. Chọn Tải lại trước khi thao tác tiếp." : "Đã cập nhật trạng thái. Lượt thi đang diễn ra giữ nguyên đề.", saved.entries() == null);
        });
    }

    private void loadEntries(int selectedId, String success) {
        if (!ready || busy) return; work("Đang tải ngân hàng…", () -> admin.list(), entries -> { replaceEntries(entries, selectedId); loadEditor(null); message(success, false); });
    }

    private void updateActions() {
        boolean available = ready && !busy && catalogFresh; Entry selected = selected(); reload.setEnabled(ready && !busy); add.setEnabled(available); edit.setEnabled(available && selected != null); toggle.setEnabled(available && selected != null); toggle.setText(selected != null && !selected.active() ? "Kích hoạt lại" : "Ngừng hoạt động"); save.setEnabled(available); connect.setEnabled(!busy); search.setEnabled(!busy);
        question.setEditable(available); for (JTextArea option : options) option.setEditable(available); topic.setEnabled(available); answer.setEnabled(available); active.setEnabled(available); table.setEnabled(!busy);
    }

    private boolean discardDraft() {
        if (!dirty) return true;
        JDialog confirmation = new JDialog(this, "Câu hỏi chưa lưu", ModalityType.DOCUMENT_MODAL); confirmation.setName("bank-discard-dialog");
        JPanel content = new JPanel(new BorderLayout(0, 20)); content.setOpaque(false); content.setBorder(new EmptyBorder(22, 24, 22, 24));
        JPanel heading = new JPanel(new BorderLayout(12, 0)); heading.setOpaque(false); heading.add(Theme.label("Câu hỏi chưa lưu", 20, Theme.INK, true)); content.add(heading, BorderLayout.NORTH);
        JTextArea explanation = new JTextArea("Các thay đổi chưa được lưu. Bạn muốn bỏ thay đổi và tiếp tục?"); explanation.setEditable(false); explanation.setFocusable(false); explanation.setOpaque(false); explanation.setLineWrap(true); explanation.setWrapStyleWord(true); explanation.setFont(Theme.mediumFont(14)); explanation.setForeground(Theme.MUTED); explanation.setBorder(null); content.add(explanation);
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0)); actions.setOpaque(false); ActionButton cancel = ActionButton.secondary("Tiếp tục sửa"), accept = ActionButton.primary("Bỏ thay đổi");
        for (ActionButton button : List.of(cancel, accept)) button.setPreferredSize(new Dimension(130, 40)); actions.add(cancel); actions.add(accept); content.add(actions, BorderLayout.SOUTH);
        boolean[] accepted = {false}; MarloDialogShell[] holder = new MarloDialogShell[1]; Runnable dismiss = () -> holder[0].close(confirmation::dispose);
        holder[0] = new MarloDialogShell(confirmation, this, content, new Dimension(520, 230), dismiss); holder[0].focusOnOpen(cancel);
        heading.add(MarloDialogShell.closeButton(dismiss), BorderLayout.EAST); cancel.addActionListener(e -> dismiss.run()); accept.addActionListener(e -> holder[0].close(() -> { accepted[0] = true; confirmation.dispose(); }));
        Theme.applyTo(content); confirmation.setVisible(true); return accepted[0];
    }

    private void configureSql() {
        if (demo || busy || !discardDraft()) return;
        JDialog config = new JDialog(this, "Kết nối SQL quản trị", ModalityType.DOCUMENT_MODAL); config.setName("bank-sql-dialog");
        JPanel root = new JPanel(new BorderLayout(0, 16)); root.setBackground(Theme.PANEL); root.setBorder(new EmptyBorder(22, 24, 22, 24));
        JPanel heading = new JPanel(new BorderLayout(12, 0)); heading.setOpaque(false); JPanel titles = Theme.column(); titles.add(Theme.label("Kết nối SQL riêng cho quản trị", 20, Theme.INK, true)); titles.add(Box.createVerticalStrut(6)); titles.add(Theme.label("Không đọc hay lưu lại thông tin SQL của Client.", 12, Theme.MUTED, false)); heading.add(titles); root.add(heading, BorderLayout.NORTH);
        JPanel form = Theme.column(); JTextField host = Theme.field("localhost"), port = Theme.field("1433"), database = Theme.field("QuizTcpNhom9"), user = Theme.field("");
        host.setName("bank-sql-host"); port.setName("bank-sql-port"); database.setName("bank-sql-database"); user.setName("bank-sql-user");
        JPasswordField password = new JPasswordField(); Theme.decorate(password); password.setName("bank-sql-password");
        JCheckBox windows = new JCheckBox("Windows Authentication", false), trust = new JCheckBox("Tin cậy chứng chỉ máy chủ (môi trường nội bộ)", true); windows.setOpaque(false); trust.setOpaque(false); windows.setFont(Theme.font(12, Font.PLAIN)); trust.setFont(Theme.font(12, Font.PLAIN));
        JPanel serverRow = new JPanel(new GridLayout(1, 2, 12, 0)); serverRow.setOpaque(false); serverRow.add(labeled("MÁY CHỦ SQL", host)); serverRow.add(labeled("CỔNG SQL", port)); form.add(serverRow); gap(form); form.add(labeled("CƠ SỞ DỮ LIỆU", database)); gap(form); form.add(windows); gap(form); form.add(labeled("TÀI KHOẢN SQL", user)); gap(form); form.add(labeled("MẬT KHẨU", password)); gap(form); form.add(trust); root.add(form);
        windows.setName("bank-sql-windows-auth"); trust.setName("bank-sql-trust-certificate");
        windows.addActionListener(e -> { user.setEnabled(!windows.isSelected()); password.setEnabled(!windows.isSelected()); if (windows.isSelected()) password.setText(""); });
        JLabel validation = Theme.label(" ", 11, Theme.BAD, false); validation.putClientProperty("html.disable", Boolean.TRUE); JPanel bottom = Theme.column(); bottom.add(validation); bottom.add(Box.createVerticalStrut(10)); JPanel actions = Theme.row(10); ActionButton accept = ActionButton.primary("Kết nối quản trị"), cancel = ActionButton.secondary("Hủy"); actions.add(accept); actions.add(cancel); bottom.add(actions); root.add(bottom, BorderLayout.SOUTH);
        MarloDialogShell[] configHolder = new MarloDialogShell[1];
        MarloDialogShell configShell = new MarloDialogShell(config, this, root, new Dimension(570, root.getPreferredSize().height), () -> configHolder[0].close(config::dispose)); configHolder[0] = configShell;
        Runnable closeConfig = () -> configShell.close(config::dispose); heading.add(MarloDialogShell.closeButton(closeConfig), BorderLayout.EAST); configShell.focusOnOpen(host);
        config.getRootPane().getActionMap().put("marlo.editor.close", new AbstractAction() { public void actionPerformed(ActionEvent e) { closeConfig.run(); } });
        char[][] pendingSecret = {null};
        cancel.addActionListener(e -> closeConfig.run()); config.addWindowListener(new WindowAdapter() { @Override public void windowClosing(WindowEvent e) { closeConfig.run(); } @Override public void windowClosed(WindowEvent e) { password.setText(""); if (pendingSecret[0] != null) { Arrays.fill(pendingSecret[0], '\0'); pendingSecret[0] = null; } } });
        accept.addActionListener(e -> {
            if (configShell.isClosing()) return;
            int sqlPort; try { sqlPort = Integer.parseInt(port.getText().strip()); if (sqlPort < 1 || sqlPort > 65535) throw new NumberFormatException(); } catch (NumberFormatException invalid) { validation.setText("Cổng SQL phải từ 1 đến 65535."); return; }
            String sqlHost = host.getText().strip(), sqlDatabase = database.getText().strip(), sqlUser = user.getText().strip(); boolean integrated = windows.isSelected(), trusted = trust.isSelected();
            if (sqlHost.isBlank() || sqlDatabase.isBlank() || !integrated && sqlUser.isBlank()) { validation.setText("Nhập máy chủ, cơ sở dữ liệu và tài khoản SQL."); return; }
            char[] secret = password.getPassword(); pendingSecret[0] = secret; password.setText(""); configShell.close(() -> { pendingSecret[0] = null; config.dispose(); if (closed) { Arrays.fill(secret, '\0'); return; } ready = false;
            work("Đang kết nối SQL quản trị…", () -> {
                QuestionBankAdmin candidate = null;
                try {
                    candidate = QuestionBankAdmin.sql(sqlHost, sqlPort, sqlDatabase, sqlUser, new String(secret), trusted, integrated);
                    List<Entry> entries = candidate.list(); QuestionBankAdmin previous = admin; admin = candidate; candidate = null;
                    if (previous != null) try { previous.close(); } catch (SQLException ignored) { }
                    return entries;
                } finally { Arrays.fill(secret, '\0'); if (candidate != null) try { candidate.close(); } catch (SQLException ignored) { } }
            }, entries -> { ready = true; replaceEntries(entries, 0); loadEditor(null); message("Đã kết nối SQL quản trị độc lập. Mật khẩu không được giữ trong biểu mẫu.", false); }); });
        });
        config.getRootPane().setDefaultButton(accept); Theme.applyTo(root); config.setVisible(true);
    }

    @FunctionalInterface private interface Job<T> { T run() throws Exception; }
    private static final class MutationFailure extends Exception {
        MutationFailure(SQLException cause) { super(cause); }
    }
    private <T> void work(String progress, Job<T> job, Consumer<T> success) {
        if (closed || busy) return; busy = true; updateActions(); message(progress, false);
        io.execute(() -> {
            T result = null; Exception failure = null; try { result = job.run(); } catch (Exception error) { failure = error; }
            T completed = result; Exception error = failure;
            SwingUtilities.invokeLater(() -> {
                if (closed) return; busy = false;
                if (error == null) success.accept(completed);
                else if (error instanceof IllegalArgumentException) message(error.getMessage(), true);
                else if (error instanceof MutationFailure) { catalogFresh = false; message("Không xác nhận được kết quả ghi SQL. Thay đổi có thể đã lưu; hãy Tải lại trước khi thao tác tiếp.", true); }
                else if (error instanceof SQLException sql) message("Không thể thao tác SQL (SQLState " + java.util.Objects.toString(sql.getSQLState(), "unknown") + "). Kiểm tra kết nối, quyền và lược đồ CSDL.", true);
                else message("Chưa thực hiện được thao tác. Thử tải lại ngân hàng.", true);
                updateActions();
            });
        });
    }

    private void message(String text, boolean error) { status.setText(text); status.setToolTipText(text); status.setForeground(error ? Theme.BAD : Theme.MUTED); }
    private void requestClose() { if (!closed && (shell == null || !shell.isClosing()) && discardDraft()) { if (shell == null) dispose(); else shell.close(this::dispose); } }
    @Override public void dispose() {
        if (closed) return; closed = true;
        if (shell != null) shell.dispose();
        // Queue closing behind any in-flight SQL operation; never run JDBC close on EDT.
        io.execute(() -> { QuestionBankAdmin current = admin; admin = null; if (current != null) try { current.close(); } catch (SQLException ignored) { } }); io.shutdown(); super.dispose();
    }

    private static DocumentListener listener(Runnable changed) { return new DocumentListener() { public void insertUpdate(DocumentEvent e) { changed.run(); } public void removeUpdate(DocumentEvent e) { changed.run(); } public void changedUpdate(DocumentEvent e) { changed.run(); } }; }
    private static RoundedPanel card() { RoundedPanel card = new RoundedPanel(Theme.CARD, 24); card.setBorder(new EmptyBorder(18, 18, 18, 18)); return card; }
    private static JTextArea area(int rows) { JTextArea field = new JTextArea(rows, 24); field.setFont(Theme.font(13, Font.PLAIN)); field.setForeground(Theme.INK); field.setBackground(Theme.WELL); field.setLineWrap(true); field.setWrapStyleWord(true); field.setBorder(new EmptyBorder(9, 11, 9, 11)); return field; }
    private static JScrollPane scroll(JComponent component) { JScrollPane pane = new JScrollPane(component); pane.setBorder(new EmptyBorder(0, 0, 0, 0)); pane.setViewportBorder(null); pane.setOpaque(false); pane.getViewport().setBackground(Theme.CARD); pane.getVerticalScrollBar().setUnitIncrement(20); return pane; }
    private static JPanel labeled(String label, JComponent field) { JPanel block = new JPanel(new BorderLayout(0, 6)); block.setOpaque(false); JLabel title = Theme.label(label, 9, Theme.MUTED, true); title.setLabelFor(field); block.add(title, BorderLayout.NORTH); block.add(field); block.setAlignmentX(Component.LEFT_ALIGNMENT); block.setMaximumSize(new Dimension(Integer.MAX_VALUE, field instanceof JScrollPane ? field.getPreferredSize().height + 25 : 66)); return block; }
    private static void gap(JPanel form) { form.add(Box.createVerticalStrut(11)); }
}
