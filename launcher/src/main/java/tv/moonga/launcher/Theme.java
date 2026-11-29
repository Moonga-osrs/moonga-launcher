package tv.moonga.launcher;

import java.awt.*;
import java.awt.geom.*;
import javax.swing.*;
import javax.swing.border.*;
import javax.swing.plaf.basic.*;
import net.runelite.client.ui.FontManager;

/** Component-local styling is also safe to use inside RuneLite's own look and feel. */
final class Theme {
    static final Color BACK = net.runelite.client.ui.ColorScheme.DARK_GRAY_COLOR;
    static final Color PANEL = net.runelite.client.ui.ColorScheme.DARKER_GRAY_COLOR, CARD = PANEL;
    static final Color BORDER = net.runelite.client.ui.ColorScheme.BORDER_COLOR;
    static final Color GOLD = net.runelite.client.ui.ColorScheme.BRAND_ORANGE;
    static final Color TEXT = net.runelite.client.ui.ColorScheme.TEXT_COLOR;
    static final Color MUTED = net.runelite.client.ui.ColorScheme.LIGHT_GRAY_COLOR, GREEN = new Color(40, 190, 40);
    static final Font BODY = FontManager.getRunescapeFont();
    private Theme() {}
    static Font title(float size) { return FontManager.getRunescapeBoldFont().deriveFont(size); }
    static void installLauncherTheme() throws Exception {
        if (!net.runelite.client.ui.laf.RuneLiteLAF.setup()) throw new IllegalStateException("Could not initialize RuneLite theme");
        JFrame.setDefaultLookAndFeelDecorated(true);
    }
    static JPanel panel(LayoutManager layout, Color color) { JPanel p = new JPanel(layout); p.setBackground(color); return p; }
    static JLabel label(String text, Font font, Color color) { JLabel l = new JLabel(text); l.putClientProperty("html.disable", true); l.setFont(font); l.setForeground(color); return l; }
    static JTextArea text(String text, int rows) {
        JTextArea area = new JTextArea(text); area.setEditable(false); area.setFocusable(false); area.setOpaque(false);
        area.setFont(BODY); area.setForeground(MUTED); area.setLineWrap(true); area.setWrapStyleWord(true); area.setRows(rows); return area;
    }
    static Border inset(int pixels) { return BorderFactory.createEmptyBorder(pixels, pixels, pixels, pixels); }
    static Border frame(int padding) { return BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(BORDER), inset(padding)); }
    static void scroll(JScrollPane pane) {
        pane.setBorder(null); pane.setBackground(BACK); pane.getViewport().setBackground(BACK);
        pane.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        JScrollBar bar = pane.getVerticalScrollBar(); bar.setPreferredSize(new Dimension(8, 0)); bar.setUnitIncrement(22);
        bar.setUI(new BasicScrollBarUI() {
            @Override protected void configureScrollBarColors() { thumbColor = net.runelite.client.ui.ColorScheme.MEDIUM_GRAY_COLOR; trackColor = BACK; }
            @Override protected JButton createDecreaseButton(int direction) { return zero(); }
            @Override protected JButton createIncreaseButton(int direction) { return zero(); }
            private JButton zero() { JButton b = new JButton(); b.setPreferredSize(new Dimension()); return b; }
        });
    }
    static void combo(JComboBox<?> combo) {
        combo.setFont(BODY); combo.setBackground(CARD); combo.setForeground(TEXT); combo.setBorder(BorderFactory.createLineBorder(BORDER));
        combo.setUI(new BasicComboBoxUI() {
            @Override protected JButton createArrowButton() {
                JButton b = new Button("v", false); b.setPreferredSize(new Dimension(30, 34)); return b;
            }
        });
        combo.setPreferredSize(new Dimension(220, 37));
    }
    static void checkbox(JCheckBox box) {
        box.setIcon(new Icon() {
            public int getIconWidth() { return 17; }
            public int getIconHeight() { return 17; }
            public void paintIcon(Component c, Graphics graphics, int x, int y) {
                Graphics2D g = (Graphics2D)graphics.create();
                g.setColor(CARD); g.fillRect(x + 1, y + 1, 14, 14); g.setColor(BORDER); g.drawRect(x + 1, y + 1, 14, 14);
                if (((AbstractButton)c).isSelected()) { g.setColor(GOLD); g.setStroke(new BasicStroke(2)); g.drawLine(x + 4, y + 8, x + 7, y + 11); g.drawLine(x + 7, y + 11, x + 13, y + 5); }
                g.dispose();
            }
        });
    }
    static final class Button extends JButton {
        Button(String text, boolean primary) {
            super(text); setFont(BODY); setFocusPainted(false);
            setBackground(primary ? new Color(40, 190, 40) : net.runelite.client.ui.ColorScheme.MEDIUM_GRAY_COLOR);
            setForeground(Color.WHITE); setMargin(new Insets(5, 10, 5, 10));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        }
    }
    static final class StonePanel extends JPanel {
        StonePanel(LayoutManager layout) { super(layout); setBackground(PANEL); }
    }
    static Icon pluginIcon(String id, int size) {
        return new Icon() {
            @Override public int getIconWidth() { return size; }
            @Override public int getIconHeight() { return size; }
            @Override public void paintIcon(Component c, Graphics graphics, int x, int y) {
                Graphics2D g = (Graphics2D)graphics.create(); g.translate(x, y); g.scale(size / 48.0, size / 48.0);
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setColor(new Color(28, 30, 34)); g.fillRoundRect(0, 0, 47, 47, 10, 10);
                g.setColor(BORDER); g.drawRoundRect(0, 0, 47, 47, 10, 10); g.setColor(GOLD); g.setStroke(new BasicStroke(2.5f));
                if (id.equals("sidebar-infoboxes")) {
                    for (int a = 0; a < 3; a++) for (int b = 0; b < 3; b++) g.fillRoundRect(10 + a * 10, 10 + b * 10, 7, 7, 2, 2);
                } else if (id.equals("character-select")) {
                    g.fillOval(18, 8, 12, 12); g.fillRoundRect(12, 23, 24, 16, 8, 8);
                } else if (id.equals("npc-mute")) {
                    g.drawRoundRect(9, 11, 29, 22, 6, 6); g.drawLine(17, 33, 13, 39); g.drawLine(13, 39, 26, 33);
                    g.setColor(TEXT); g.drawLine(10, 39, 39, 9);
                } else if (id.equals("combat-recorder")) {
                    g.drawRoundRect(8, 12, 30, 25, 3, 3);
                    g.drawLine(15, 8, 15, 16); g.drawLine(24, 8, 24, 16); g.drawLine(33, 8, 33, 16);
                    g.fillOval(18, 21, 12, 12);
                } else if (id.equals("ocellus-route")) {
                    g.drawRect(8, 8, 9, 9); g.drawRect(30, 30, 9, 9);
                    g.drawLine(17, 12, 34, 12); g.drawLine(34, 12, 34, 30);
                    g.drawLine(29, 25, 34, 30); g.drawLine(39, 25, 34, 30);
                } else {
                    g.draw(new Path2D.Double() {{ moveTo(11, 36); lineTo(11, 13); lineTo(24, 28); lineTo(37, 13); lineTo(37, 36); }});
                }
                g.dispose();
            }
        };
    }
}
