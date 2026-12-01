import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.border.LineBorder;
import java.awt.*;
import java.awt.datatransfer.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.*;
import java.util.List;

/** Interface Swing. A lógica de geração está em PasswordGenerator. */
public class Main extends JFrame {
    private static final Color BG = new Color(0x070714), PANEL = new Color(0x0f1020),
        LINE = new Color(0x252848), TEXT = new Color(0xf1f0ff), MUTE = new Color(0x8c8aab),
        PURPLE = new Color(0x7c3aed), CYAN = new Color(0x06b6d4), FIELD = new Color(0x1a1b30);
    private static final Color[] LEVEL_COLORS = {
        new Color(0xff5d6c), new Color(0xff9f43), new Color(0xf2d544), new Color(0x3ddc97)
    };

    private final PasswordGenerator generator = new PasswordGenerator();
    private PasswordGenerator.Result current;
    private final LinkedList<String> history = new LinkedList<>();
    private boolean busy = false;
    private javax.swing.Timer clipboardTimer;
    private int clipboardSeconds;
    private String copiedPassword; // o que o app copiou e ainda pode precisar limpar

    private final JTextArea output = new JTextArea();
    private final JLabel strength = label("Força: –"), entropy = label("0 bits"),
        notice = label(" "), clipboardStatus = label(" "), totalLabel = label("Total: 0 caracteres");
    private final JPanel[] bars = new JPanel[4];
    private final JSlider lengthSlider = new JSlider(PasswordGenerator.MIN_LENGTH, PasswordGenerator.MAX_LENGTH, 16);
    private final JSpinner lengthSpinner = spinner(16, PasswordGenerator.MIN_LENGTH, PasswordGenerator.MAX_LENGTH);
    private final JSpinner upperCount = spinner(4, 0, 64), lowerCount = spinner(8, 0, 64),
        numberCount = spinner(2, 0, 64), symbolCount = spinner(2, 0, 64),
        wordCount = spinner(PasswordGenerator.MIN_WORDS, PasswordGenerator.MIN_WORDS, PasswordGenerator.MAX_WORDS);

    private final JCheckBox upper = check("Letras maiúsculas (A-Z)", true),
        lower = check("Letras minúsculas (a-z)", true),
        numbers = check("Números (0-9)", true),
        symbols = check("Símbolos (!@#$%...)", true),
        ambiguous = check("Remover caracteres ambíguos (1 l I 0 O o)", false),
        exactCounts = check("Definir quantidade de cada tipo", false),
        split = check("Dividir e misturar palavras personalizadas", false),
        capitalize = check("Iniciar palavras com maiúscula", false),
        appendNumber = check("Adicionar número no final", true),
        keepHistory = check("Manter histórico desta sessão", false);

    private final JTextField excluded = field(), customWords = field();
    private final JComboBox<String> separator = new JComboBox<>(new String[]{"Hífen (-)", "Espaço"});
    private final JPanel randomOptions = column(), exactBox = column(), lengthRow = rowPanel(),
        typeBox = column(), phraseOptions = column(), historyPanel = column();
    private final JToggleButton randomMode = toggle("Aleatória"), phraseMode = toggle("Frase de senha");
    private boolean phrase = false;

    public Main() {
        super("Gerador de senhas");
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        // Os ouvintes de janela rodam antes de o EXIT_ON_CLOSE encerrar o programa.
        addWindowListener(new WindowAdapter() {
            @Override public void windowClosing(WindowEvent e) {
                if (clipboardTimer != null) clipboardTimer.stop();
                clearClipboardIfUnchanged();
            }
        });

        JPanel root = column();
        root.setOpaque(true);
        root.setBackground(BG);
        root.setBorder(new EmptyBorder(20, 20, 20, 20));

        JLabel heading = new JLabel("<html>Gerador de <font color='#8b5cf6'>senhas</font></html>");
        heading.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 28));
        heading.setForeground(TEXT);
        root.add(heading);
        root.add(label("Geração local. As senhas não são enviadas a servidores."));
        root.add(Box.createVerticalStrut(14));

        JPanel resultCard = card();
        output.setEditable(false);
        output.setLineWrap(true);
        output.setWrapStyleWord(false);
        output.setOpaque(false);
        output.setRows(3);
        output.setBorder(null);
        output.setFont(new Font(Font.MONOSPACED, Font.BOLD, 22));
        resultCard.add(output);
        resultCard.add(Box.createVerticalStrut(12));

        JPanel barPanel = panel(new GridLayout(1, 4, 6, 0));
        barPanel.setPreferredSize(new Dimension(100, 6));
        for (int i = 0; i < bars.length; i++) {
            bars[i] = new JPanel();
            bars[i].setBackground(LINE);
            barPanel.add(bars[i]);
        }
        resultCard.add(barPanel);

        JPanel strengthRow = panel(new BorderLayout());
        strengthRow.add(strength, BorderLayout.WEST);
        strengthRow.add(entropy, BorderLayout.EAST);
        strengthRow.setBorder(new EmptyBorder(8, 0, 10, 0));
        resultCard.add(strengthRow);

        JButton regenerate = button("Regerar", false), copy = button("Copiar", true);
        regenerate.addActionListener(e -> generate(true));
        copy.addActionListener(e -> copyCurrent());
        JPanel actions = panel(new GridLayout(1, 2, 10, 0));
        actions.add(regenerate);
        actions.add(copy);
        resultCard.add(actions);
        resultCard.add(Box.createVerticalStrut(6));
        resultCard.add(notice);
        resultCard.add(clipboardStatus);
        root.add(resultCard);
        root.add(Box.createVerticalStrut(14));

        JPanel optionsCard = card();
        ButtonGroup modes = new ButtonGroup();
        modes.add(randomMode);
        modes.add(phraseMode);
        randomMode.setSelected(true);
        randomMode.addActionListener(e -> { phrase = false; applyVisibility(); generate(true); });
        phraseMode.addActionListener(e -> { phrase = true; applyVisibility(); generate(true); });
        JPanel modeRow = panel(new GridLayout(1, 2, 6, 0));
        modeRow.add(randomMode);
        modeRow.add(phraseMode);
        optionsCard.add(modeRow);
        optionsCard.add(Box.createVerticalStrut(12));
        optionsCard.add(label("Palavras personalizadas (opcional; separe por espaço ou vírgula)"));
        optionsCard.add(Box.createVerticalStrut(4));
        optionsCard.add(customWords);
        optionsCard.add(split);

        randomOptions.add(Box.createVerticalStrut(6));
        randomOptions.add(exactCounts);
        exactBox.add(row("Maiúsculas", upperCount));
        exactBox.add(row("Minúsculas", lowerCount));
        exactBox.add(row("Números", numberCount));
        exactBox.add(row("Símbolos", symbolCount));
        exactBox.add(totalLabel);
        randomOptions.add(exactBox);

        lengthSlider.setOpaque(false);
        lengthRow.setLayout(new BorderLayout(10, 0));
        lengthRow.add(label("Comprimento"), BorderLayout.WEST);
        lengthRow.add(lengthSlider, BorderLayout.CENTER);
        lengthRow.add(lengthSpinner, BorderLayout.EAST);
        randomOptions.add(lengthRow);

        typeBox.add(upper);
        typeBox.add(lower);
        typeBox.add(numbers);
        typeBox.add(symbols);
        randomOptions.add(typeBox);
        randomOptions.add(ambiguous);
        randomOptions.add(Box.createVerticalStrut(6));
        randomOptions.add(label("Caracteres a excluir"));
        randomOptions.add(excluded);
        optionsCard.add(randomOptions);

        separator.setBackground(FIELD);
        separator.setForeground(TEXT);
        phraseOptions.add(Box.createVerticalStrut(6));
        phraseOptions.add(row("Quantidade de palavras (EFF: "
            + PasswordGenerator.MIN_WORDS + " a " + PasswordGenerator.MAX_WORDS + ")", wordCount));
        phraseOptions.add(label("Lista EFF em inglês: 7.776 palavras únicas (~12,9 bits por palavra)."));
        phraseOptions.add(row("Separador", separator));
        phraseOptions.add(capitalize);
        phraseOptions.add(appendNumber);
        optionsCard.add(phraseOptions);
        root.add(optionsCard);
        root.add(Box.createVerticalStrut(14));

        JPanel historyCard = card();
        JLabel historyHeading = new JLabel("Histórico da sessão");
        historyHeading.setForeground(TEXT);
        historyHeading.setFont(UI().deriveFont(Font.BOLD, 14f));
        historyCard.add(historyHeading);
        historyCard.add(keepHistory);
        historyCard.add(historyPanel);
        JButton clearHistory = button("Limpar histórico", false);
        clearHistory.addActionListener(e -> { history.clear(); renderHistory(); });
        historyCard.add(clearHistory);
        historyCard.add(label("O histórico fica apenas na memória enquanto o programa está aberto."));
        root.add(historyCard);
        root.add(Box.createVerticalGlue());

        lengthSlider.addChangeListener(e -> {
            if (busy) return;
            busy = true;
            lengthSpinner.setValue(lengthSlider.getValue());
            busy = false;
            generate(false);
        });
        lengthSpinner.addChangeListener(e -> {
            if (busy) return;
            busy = true;
            lengthSlider.setValue((int) lengthSpinner.getValue());
            busy = false;
            generate(false);
        });
        for (JSpinner spinner : new JSpinner[]{upperCount, lowerCount, numberCount, symbolCount, wordCount}) {
            spinner.addChangeListener(e -> generate(false));
        }
        separator.addActionListener(e -> generate(false));

        JScrollPane scroll = new JScrollPane(root,
            ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED,
            ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setBorder(null);
        scroll.getViewport().setBackground(BG);
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        add(scroll);

        // Não passa da área útil da tela (notebooks 1366x768 têm menos de 860 px de altura livre).
        Rectangle screen = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        setSize(Math.min(600, screen.width), Math.min(860, screen.height));
        setLocationRelativeTo(null);
        applyVisibility();
        generate(true);
    }

    private void generate(boolean addHistory) {
        PasswordGenerator.Options options = collectOptions();
        try {
            current = generator.generate(options);
            output.setForeground(TEXT);
            output.setFont(new Font(Font.MONOSPACED, Font.BOLD, 22));
            output.setText(current.getPassword());
            int level = PasswordStrength.level(current.getEstimatedBits());
            for (int i = 0; i < bars.length; i++) bars[i].setBackground(i < level ? LEVEL_COLORS[level - 1] : LINE);
            strength.setText("Força estimada: " + PasswordStrength.label(current.getEstimatedBits()));
            entropy.setText(String.format(Locale.ROOT, "%.1f bits*", current.getEstimatedBits()));

            if (keepHistory.isSelected() && !current.getPassword().isEmpty()) {
                if (addHistory || history.isEmpty()) history.addFirst(current.getPassword());
                else history.set(0, current.getPassword());
                while (history.size() > 5) history.removeLast();
            } else if (!keepHistory.isSelected()) {
                history.clear();
            }
            notice.setText("*Estimativa do processo aleatório; conteúdo personalizado pode ser previsível.");
        } catch (PasswordGenerator.GenerationException ex) {
            current = null;
            output.setForeground(LEVEL_COLORS[0]);
            output.setFont(UI());
            output.setText(ex.getMessage());
            strength.setText("Força: –");
            entropy.setText("0 bits");
            for (JPanel bar : bars) bar.setBackground(LINE);
            notice.setText("Revise as opções selecionadas.");
        }
        updateTotal();
        renderHistory();
    }

    private PasswordGenerator.Options collectOptions() {
        PasswordGenerator.Options o = new PasswordGenerator.Options();
        o.length = lengthSlider.getValue();
        o.uppercase = upper.isSelected();
        o.lowercase = lower.isSelected();
        o.numbers = numbers.isSelected();
        o.symbols = symbols.isSelected();
        o.removeAmbiguous = ambiguous.isSelected();
        o.excludedCharacters = excluded.getText();
        o.customTokens = parseCustomTokens();
        o.splitCustomTokens = split.isSelected();
        o.exactCounts = exactCounts.isSelected();
        o.uppercaseCount = (int) upperCount.getValue();
        o.lowercaseCount = (int) lowerCount.getValue();
        o.numberCount = (int) numberCount.getValue();
        o.symbolCount = (int) symbolCount.getValue();
        o.passphrase = phrase;
        o.wordCount = (int) wordCount.getValue();
        o.capitalizeWords = capitalize.isSelected();
        o.appendTwoDigitNumber = appendNumber.isSelected();
        o.separator = separator.getSelectedIndex() == 0 ? "-" : " ";
        return o;
    }

    /** Só interpreta o texto digitado; dividir as palavras é responsabilidade do gerador. */
    private List<String> parseCustomTokens() {
        String text = customWords.getText().trim();
        if (text.isEmpty()) return Collections.emptyList();
        List<String> tokens = new ArrayList<>();
        for (String token : text.split("[\\s,;]+")) {
            if (!token.isEmpty()) tokens.add(token);
        }
        return tokens;
    }

    private void updateTotal() {
        int total = (int) upperCount.getValue() + (int) lowerCount.getValue()
            + (int) numberCount.getValue() + (int) symbolCount.getValue();
        for (String token : parseCustomTokens()) total += token.length();
        totalLabel.setText("Total configurado: " + total + " caracteres ("
            + PasswordGenerator.MIN_LENGTH + " a " + PasswordGenerator.MAX_LENGTH + ")");
    }

    private void applyVisibility() {
        randomOptions.setVisible(!phrase);
        phraseOptions.setVisible(phrase);
        boolean exact = exactCounts.isSelected();
        exactBox.setVisible(!phrase && exact);
        lengthRow.setVisible(!phrase && !exact);
        typeBox.setVisible(!phrase && !exact);
        revalidate();
        repaint();
    }

    private void copyCurrent() {
        if (current == null || current.getPassword().isEmpty()) return;
        copyPassword(current.getPassword());
    }

    private void copyPassword(String password) {
        if (password == null || password.isEmpty()) return;
        try {
            // getSystemClipboard() também pode lançar exceção, por isso fica dentro do try.
            Clipboard clipboard = Toolkit.getDefaultToolkit().getSystemClipboard();
            clipboard.setContents(new StringSelection(password), null);
        } catch (IllegalStateException | SecurityException | HeadlessException ex) {
            clipboardStatus.setText("O sistema não permitiu acessar a área de transferência.");
            return;
        }
        copiedPassword = password;
        if (clipboardTimer != null) clipboardTimer.stop();
        clipboardSeconds = 30;
        clipboardStatus.setText("Copiado. O app tentará limpar a área de transferência em 30s.");
        clipboardTimer = new javax.swing.Timer(1000, e -> {
            clipboardSeconds--;
            if (clipboardSeconds > 0) {
                clipboardStatus.setText("Copiado. Tentativa de limpeza em " + clipboardSeconds + "s.");
                return;
            }
            ((javax.swing.Timer) e.getSource()).stop();
            clipboardStatus.setText(clearClipboardIfUnchanged());
        });
        clipboardTimer.start();
    }

    /**
     * Limpa a área de transferência só se ela ainda contiver o que o app copiou.
     * Na dúvida (conteúdo ilegível ou de outro tipo), não mexe em nada.
     * Devolve a mensagem de status, ou null se não havia nada a limpar.
     */
    private String clearClipboardIfUnchanged() {
        String password = copiedPassword;
        copiedPassword = null;
        if (password == null) return null;
        try {
            Clipboard clipboard = Toolkit.getDefaultToolkit().getSystemClipboard();
            if (password.equals(clipboard.getData(DataFlavor.stringFlavor))) {
                clipboard.setContents(new StringSelection(""), null);
                return "Tentativa de limpeza concluída; outros apps podem manter cópias.";
            }
            return "A área de transferência mudou; não foi alterada.";
        } catch (Exception ex) {
            return "Não foi possível limpar a área de transferência.";
        }
    }

    private void renderHistory() {
        historyPanel.removeAll();
        for (String password : history) {
            JPanel row = panel(new BorderLayout(8, 0));
            JLabel text = new JLabel(password);
            text.setForeground(TEXT);
            text.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
            JButton copy = button("Copiar", false);
            copy.setPreferredSize(new Dimension(80, 30));
            copy.addActionListener(e -> copyPassword(password));
            row.add(text, BorderLayout.CENTER);
            row.add(copy, BorderLayout.EAST);
            row.setBorder(new EmptyBorder(4, 0, 4, 0));
            historyPanel.add(row);
        }
        historyPanel.revalidate();
        historyPanel.repaint();
    }

    // ---------- componentes estilizados ----------

    /**
     * Painel transparente para uso dentro de BoxLayout: alinha os filhos à esquerda
     * (alinhamentos diferentes embolam o BoxLayout) e não deixa o painel esticar na vertical.
     */
    private static class StackPanel extends JPanel {
        StackPanel(LayoutManager layout) {
            super(layout);
            setOpaque(false);
        }

        StackPanel() {
            super();
            setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
            setOpaque(false);
        }

        @Override public Dimension getMaximumSize() {
            // Ocupa toda a largura disponível (como os outros cartões), mas nunca estica na altura.
            return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
        }

        @Override public Component add(Component c) {
            if (c instanceof JComponent) ((JComponent) c).setAlignmentX(Component.LEFT_ALIGNMENT);
            return super.add(c);
        }
    }

    private JCheckBox check(String text, boolean selected) {
        JCheckBox box = new JCheckBox(text, selected);
        box.setOpaque(false);
        box.setForeground(TEXT);
        box.setFont(UI());
        box.setFocusPainted(false);
        box.addActionListener(e -> { applyVisibility(); generate(false); });
        return box;
    }

    private JSpinner spinner(int value, int min, int max) {
        JSpinner spinner = new JSpinner(new SpinnerNumberModel(value, min, max, 1));
        JTextField field = ((JSpinner.DefaultEditor) spinner.getEditor()).getTextField();
        field.setBackground(FIELD);
        field.setForeground(TEXT);
        field.setCaretColor(TEXT);
        field.setColumns(3);
        spinner.setBorder(new LineBorder(LINE));
        return spinner;
    }

    private JTextField field() {
        JTextField field = new JTextField();
        field.setBackground(FIELD);
        field.setForeground(TEXT);
        field.setCaretColor(TEXT);
        field.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 14));
        field.setBorder(BorderFactory.createCompoundBorder(
            new LineBorder(LINE), new EmptyBorder(6, 8, 6, 8)));
        field.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
            public void insertUpdate(javax.swing.event.DocumentEvent e) { generate(false); }
            public void removeUpdate(javax.swing.event.DocumentEvent e) { generate(false); }
            public void changedUpdate(javax.swing.event.DocumentEvent e) { generate(false); }
        });
        return field;
    }

    private JLabel label(String text) {
        JLabel label = new JLabel(text);
        label.setForeground(MUTE);
        label.setFont(UI().deriveFont(12.5f));
        return label;
    }

    private Font UI() { return new Font(Font.SANS_SERIF, Font.PLAIN, 14); }

    private JButton button(String text, boolean gradient) {
        JButton button = new JButton(text) {
            protected void paintComponent(Graphics graphics) {
                Graphics2D g = (Graphics2D) graphics.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                if (gradient) g.setPaint(new GradientPaint(0, 0, PURPLE, getWidth(), 0, CYAN));
                else g.setColor(new Color(0x12121f));
                g.fillRoundRect(0, 0, getWidth(), getHeight(), 16, 16);
                if (!gradient) {
                    g.setColor(LINE);
                    g.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 16, 16);
                }
                g.dispose();
                super.paintComponent(graphics);
            }
        };
        button.setContentAreaFilled(false);
        button.setBorderPainted(false);
        button.setFocusPainted(false);
        button.setForeground(Color.WHITE);
        button.setFont(UI().deriveFont(Font.BOLD, 14f));
        button.setPreferredSize(new Dimension(120, 44));
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        return button;
    }

    private JToggleButton toggle(String text) {
        JToggleButton button = new JToggleButton(text);
        button.setContentAreaFilled(true);
        button.setBackground(FIELD);
        button.setForeground(Color.WHITE);
        button.setFocusPainted(false);
        return button;
    }

    private JPanel panel(LayoutManager layout) { return new StackPanel(layout); }

    private JPanel rowPanel() { return panel(new BorderLayout()); }

    private JPanel column() { return new StackPanel(); }

    private JPanel card() {
        StackPanel card = new StackPanel() {
            @Override protected void paintComponent(Graphics graphics) {
                Graphics2D g = (Graphics2D) graphics.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setColor(PANEL);
                g.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 24, 24);
                g.setColor(LINE);
                g.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 24, 24);
                g.dispose();
            }
        };
        card.setBorder(new EmptyBorder(16, 16, 16, 16));
        return card;
    }

    private JPanel row(String title, JComponent component) {
        JPanel row = panel(new BorderLayout(10, 0));
        row.add(label(title), BorderLayout.WEST);
        row.add(component, BorderLayout.EAST);
        row.setBorder(new EmptyBorder(3, 0, 3, 0));
        return row;
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new Main().setVisible(true));
    }
}
