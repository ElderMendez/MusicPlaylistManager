package gui;

import javax.swing.BorderFactory;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JScrollBar;
import javax.swing.JScrollPane;
import javax.swing.UIManager;
import javax.swing.plaf.basic.BasicScrollBarUI;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.util.Arrays;

/** Colors, fonts, and small custom-drawn widgets for the dark theme. */
final class Theme {

    private Theme() {}

    static final Color BG = new Color(0x181A20);
    static final Color SIDEBAR = new Color(0x111318);
    static final Color PANEL = new Color(0x1F222A);
    static final Color ROW_ALT = new Color(0x1C1F26);
    static final Color SELECT = new Color(0x343A5C);
    static final Color HOVER = new Color(0x2A2E3A);
    static final Color BORDER = new Color(0x2A2E38);
    static final Color TEXT = new Color(0xE6E8EE);
    static final Color MUTED = new Color(0x9AA0AE);
    static final Color ACCENT = new Color(0x8B7BFF);
    static final Color ACCENT_HOVER = new Color(0xA294FF);
    static final Color SPOTIFY = new Color(0x1DB954);
    static final Color DANGER = new Color(0xE5484D);

    static Font font(int style, float size) {
        return new Font(Font.SANS_SERIF, style, 1).deriveFont(style, size);
    }

    /** Makes the standard Swing pieces (dialogs, menus, text fields) match the dark theme. */
    static void install() {
        try {
            UIManager.setLookAndFeel("javax.swing.plaf.metal.MetalLookAndFeel");
        } catch (Exception ignored) {
            // keep the default
        }
        UIManager.put("swing.boldMetal", Boolean.FALSE);
        Font f = font(Font.PLAIN, 13f);
        for (String k : new String[]{"Label", "Button", "TextField", "TextArea", "List", "Table", "TableHeader",
                "Menu", "MenuItem", "CheckBoxMenuItem", "PopupMenu", "MenuBar", "ComboBox", "OptionPane", "ToolTip",
                "CheckBox", "ToggleButton"}) {
            UIManager.put(k + ".font", f);
        }
        put(BG, "Panel.background", "OptionPane.background", "Viewport.background", "ScrollPane.background",
                "RootPane.background", "CheckBox.background");
        put(TEXT, "Label.foreground", "OptionPane.messageForeground", "CheckBox.foreground", "TitledBorder.titleColor");
        put(PANEL, "TextField.background", "TextArea.background", "List.background", "ComboBox.background",
                "PasswordField.background", "FormattedTextField.background");
        put(TEXT, "TextField.foreground", "TextArea.foreground", "List.foreground", "ComboBox.foreground",
                "TextField.caretForeground", "TextArea.caretForeground", "TextField.selectionForeground",
                "List.selectionForeground", "ComboBox.selectionForeground");
        put(SELECT, "TextField.selectionBackground", "TextArea.selectionBackground", "List.selectionBackground",
                "ComboBox.selectionBackground");
        put(PANEL, "Menu.background", "MenuItem.background", "CheckBoxMenuItem.background", "PopupMenu.background",
                "MenuBar.background", "Separator.background");
        put(TEXT, "Menu.foreground", "MenuItem.foreground", "CheckBoxMenuItem.foreground",
                "Menu.selectionForeground", "MenuItem.selectionForeground", "CheckBoxMenuItem.selectionForeground");
        put(SELECT, "Menu.selectionBackground", "MenuItem.selectionBackground", "CheckBoxMenuItem.selectionBackground");
        put(MUTED, "MenuItem.acceleratorForeground", "CheckBoxMenuItem.acceleratorForeground");
        put(BORDER, "Separator.foreground", "PopupMenu.border");
        UIManager.put("PopupMenu.border", BorderFactory.createLineBorder(BORDER));
        UIManager.put("MenuBar.border", BorderFactory.createEmptyBorder());
        UIManager.put("TextField.border", BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER), BorderFactory.createEmptyBorder(5, 8, 5, 8)));
        UIManager.put("TextField.inactiveForeground", MUTED);
        put(PANEL, "Button.background", "ToggleButton.background");
        put(TEXT, "Button.foreground", "ToggleButton.foreground");
        put(HOVER, "Button.select", "ToggleButton.select");
        put(BORDER, "Button.focus");
        UIManager.put("Button.gradient", Arrays.asList(0.3f, 0f, PANEL, PANEL, PANEL));
        UIManager.put("Button.border", BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER), BorderFactory.createEmptyBorder(5, 14, 5, 14)));
        UIManager.put("ToolTip.background", PANEL);
        UIManager.put("ToolTip.foreground", TEXT);
        UIManager.put("ToolTip.border", BorderFactory.createLineBorder(BORDER));
        UIManager.put("ComboBox.buttonBackground", PANEL);
        UIManager.put("ScrollBar.width", 10);
        Insets menuPad = new Insets(6, 10, 6, 14);
        UIManager.put("MenuItem.margin", menuPad);
        UIManager.put("Menu.margin", menuPad);
        UIManager.put("CheckBoxMenuItem.margin", menuPad);
        UIManager.put("OptionPane.buttonPadding", 10);
    }

    private static void put(Object value, String... keys) {
        for (String k : keys) UIManager.put(k, value);
    }

    /** Dark, thin scroll bars for a scroll pane. */
    static JScrollPane scroll(Component view) {
        JScrollPane sp = new JScrollPane(view);
        sp.setBorder(BorderFactory.createEmptyBorder());
        sp.getViewport().setBackground(BG);
        sp.getVerticalScrollBar().setUI(new ThinScrollBarUI());
        sp.getHorizontalScrollBar().setUI(new ThinScrollBarUI());
        sp.getVerticalScrollBar().setUnitIncrement(16);
        return sp;
    }

    static final class ThinScrollBarUI extends BasicScrollBarUI {
        @Override
        protected void configureScrollBarColors() {
            thumbColor = new Color(0x3A3F4C);
            trackColor = BG;
        }

        @Override
        protected JButton createDecreaseButton(int o) { return zero(); }

        @Override
        protected JButton createIncreaseButton(int o) { return zero(); }

        private JButton zero() {
            JButton b = new JButton();
            b.setPreferredSize(new Dimension(0, 0));
            return b;
        }

        @Override
        protected void paintTrack(Graphics g, JComponent c, Rectangle r) {
            g.setColor(trackColor);
            g.fillRect(r.x, r.y, r.width, r.height);
        }

        @Override
        protected void paintThumb(Graphics g, JComponent c, Rectangle r) {
            if (r.isEmpty()) return;
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(isThumbRollover() ? new Color(0x4A5060) : thumbColor);
            g2.fillRoundRect(r.x + 2, r.y + 2, r.width - 4, r.height - 4, 8, 8);
            g2.dispose();
        }

        @Override
        public Dimension getPreferredSize(JComponent c) {
            return ((JScrollBar) c).getOrientation() == JScrollBar.VERTICAL ? new Dimension(10, 0) : new Dimension(0, 10);
        }
    }

    /** A flat rounded button that changes color on hover. */
    static class FlatButton extends JButton {
        private Color bg;
        private Color hover;
        private boolean round; // fully round (circle/pill)

        FlatButton(String text, Color bg, Color hover, Color fg) {
            super(text);
            this.bg = bg;
            this.hover = hover;
            setForeground(fg);
            setFont(font(Font.BOLD, 13f));
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setFocusable(false); // keeps the Space key working as Play/Pause
            setOpaque(false);
            setRolloverEnabled(true);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setBorder(BorderFactory.createEmptyBorder(7, 14, 7, 14));
        }

        static FlatButton primary(String text) {
            return new FlatButton(text, ACCENT, ACCENT_HOVER, Color.WHITE);
        }

        static FlatButton secondary(String text) {
            return new FlatButton(text, PANEL, HOVER, TEXT);
        }

        static FlatButton icon(Icon icon, String tooltip, boolean round) {
            FlatButton b = round ? new FlatButton("", TEXT, Color.WHITE, BG) : new FlatButton("", new Color(0, 0, 0, 0), HOVER, TEXT);
            b.setIcon(icon);
            b.round = round;
            b.setToolTipText(tooltip);
            b.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
            return b;
        }

        void setColors(Color bg, Color hover, Color fg) {
            this.bg = bg;
            this.hover = hover;
            setForeground(fg);
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            Color c = !isEnabled() ? new Color(bg.getRed(), bg.getGreen(), bg.getBlue(), bg.getAlpha() / 3)
                    : getModel().isPressed() ? bg.darker()
                    : getModel().isRollover() ? hover : bg;
            g2.setColor(c);
            int arc = round ? Math.min(getWidth(), getHeight()) : 10;
            g2.fillRoundRect(0, 0, getWidth(), getHeight(), arc, arc);
            g2.dispose();
            super.paintComponent(g);
        }

        @Override
        public Insets getInsets() {
            return getBorder() != null ? getBorder().getBorderInsets(this) : new Insets(0, 0, 0, 0);
        }
    }

    /** Media control icons drawn with shapes, so they look the same on every computer. */
    static final class MediaIcon implements Icon {
        enum Type { PLAY, PAUSE, NEXT, PREV, DOT }

        private final Type type;
        private final int size;
        private Color color;

        MediaIcon(Type type, int size, Color color) {
            this.type = type;
            this.size = size;
            this.color = color;
        }

        void setColor(Color c) {
            color = c;
        }

        @Override
        public int getIconWidth() { return size; }

        @Override
        public int getIconHeight() { return size; }

        @Override
        public void paintIcon(Component c, Graphics g, int x, int y) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(color);
            g2.translate(x, y);
            double s = size;
            switch (type) {
                case PLAY: {
                    Path2D p = new Path2D.Double();
                    p.moveTo(s * 0.25, s * 0.15);
                    p.lineTo(s * 0.85, s * 0.5);
                    p.lineTo(s * 0.25, s * 0.85);
                    p.closePath();
                    g2.fill(p);
                    break;
                }
                case PAUSE:
                    g2.fillRoundRect((int) (s * 0.22), (int) (s * 0.15), (int) (s * 0.2), (int) (s * 0.7), 3, 3);
                    g2.fillRoundRect((int) (s * 0.58), (int) (s * 0.15), (int) (s * 0.2), (int) (s * 0.7), 3, 3);
                    break;
                case NEXT:
                case PREV: {
                    if (type == Type.PREV) {
                        g2.translate(s, 0);
                        g2.scale(-1, 1);
                    }
                    Path2D p = new Path2D.Double();
                    p.moveTo(s * 0.18, s * 0.18);
                    p.lineTo(s * 0.68, s * 0.5);
                    p.lineTo(s * 0.18, s * 0.82);
                    p.closePath();
                    g2.fill(p);
                    g2.setStroke(new BasicStroke((float) (s * 0.12), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                    g2.drawLine((int) (s * 0.78), (int) (s * 0.2), (int) (s * 0.78), (int) (s * 0.8));
                    break;
                }
                case DOT:
                    g2.fillOval((int) (s * 0.3), (int) (s * 0.3), (int) (s * 0.4), (int) (s * 0.4));
                    break;
            }
            g2.dispose();
        }
    }
}
