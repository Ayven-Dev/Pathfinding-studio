package com.pathfinding.ui;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSplitPane;
import javax.swing.Scrollable;
import javax.swing.plaf.basic.BasicSplitPaneDivider;
import javax.swing.plaf.basic.BasicSplitPaneUI;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.List;
import java.util.function.IntConsumer;

/** Les composants peints à la main qui donnent son allure à l'interface. */
final class Widgets {

    private Widgets() {}

    /** Panneau blanc aux coins arrondis, posé sur une ombre légère. */
    static class Card extends JPanel implements Scrollable {

        private static final int SHADOW_OFFSET = 2;
        private static final int SCROLL_STEP = 16;   // pixels par cran de molette
        private static final int SCROLL_PAGE = 64;

        Card() {
            setOpaque(false);
            setBorder(Theme.padding(Theme.PADDING_MD));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = antialiased(g);
            int w = getWidth(), h = getHeight() - SHADOW_OFFSET, r = Theme.CARD_RADIUS;
            g2.setColor(Theme.CARD_SHADOW);
            g2.fillRoundRect(0, SHADOW_OFFSET, w, h, r, r);
            g2.setColor(Theme.BG_CARD);
            g2.fillRoundRect(0, 0, w, h, r, r);
            g2.dispose();
        }

        // Dans un JScrollPane, la carte garde la largeur visible et ne défile que verticalement.
        @Override public boolean getScrollableTracksViewportWidth()  { return true; }
        @Override public boolean getScrollableTracksViewportHeight() { return false; }
        @Override public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
        @Override public int getScrollableUnitIncrement(Rectangle view, int axis, int dir)  { return SCROLL_STEP; }
        @Override public int getScrollableBlockIncrement(Rectangle view, int axis, int dir) { return SCROLL_PAGE; }
    }

    /** Bouton arrondi : PRIMARY en bleu plein pour l'action principale, SECONDARY clair avec un liseré. */
    static final class PillButton extends JButton {

        enum Style { PRIMARY, SECONDARY }

        private static final int MIN_WIDTH = 90;
        private static final int MIN_HEIGHT = 34;

        private final Style style;
        private boolean hovered;
        private boolean pressed;

        PillButton(String text, Style style, Runnable onClick) {
            super(text);
            this.style = style;
            setFont(Theme.FONT_BODY_BOLD);
            setForeground(style == Style.PRIMARY ? Theme.TEXT_ON_ACCENT : Theme.TEXT_PRIMARY);
            setBorder(BorderFactory.createEmptyBorder(
                    Theme.PADDING_SM, Theme.PADDING_MD, Theme.PADDING_SM, Theme.PADDING_MD));
            setContentAreaFilled(false);
            setFocusPainted(false);
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addActionListener(e -> onClick.run());
            addMouseListener(new MouseAdapter() {
                @Override public void mouseEntered(MouseEvent e)  { hovered = true; repaint(); }
                @Override public void mouseExited(MouseEvent e)   { hovered = false; pressed = false; repaint(); }
                @Override public void mousePressed(MouseEvent e)  { pressed = true; repaint(); }
                @Override public void mouseReleased(MouseEvent e) { pressed = false; repaint(); }
            });
        }

        @Override
        public Dimension getPreferredSize() {
            Dimension size = super.getPreferredSize();
            return new Dimension(Math.max(size.width, MIN_WIDTH), Math.max(size.height, MIN_HEIGHT));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = antialiased(g);
            int w = getWidth(), h = getHeight(), r = 2 * Theme.BUTTON_RADIUS;
            g2.setColor(background());
            g2.fillRoundRect(0, 0, w, h, r, r);
            if (style == Style.SECONDARY) {
                g2.setColor(Theme.BORDER);
                g2.drawRoundRect(0, 0, w - 1, h - 1, r, r);
            }
            g2.dispose();
            super.paintComponent(g);   // le libellé, par-dessus le fond
        }

        private Color background() {
            if (!isEnabled()) return Theme.BG_HOVER;
            if (style == Style.SECONDARY) return hovered ? Theme.BG_HOVER : Theme.BG_SUBTLE;
            return pressed ? Theme.ACCENT_PRESS : hovered ? Theme.ACCENT_HOVER : Theme.ACCENT;
        }
    }

    /** Rangée de libellés dont un seul est actif, marqué par une pastille blanche. */
    static final class SegmentedControl extends JComponent {

        private static final int THUMB_INSET = 2;   // marge entre la pastille et le bord de la rangée

        private final List<String> labels;
        private final IntConsumer onSelect;
        private int selected;

        SegmentedControl(List<String> labels, int selected, IntConsumer onSelect) {
            this.labels = labels;
            this.selected = selected;
            this.onSelect = onSelect;
            setFont(Theme.FONT_BODY_BOLD);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addMouseListener(new MouseAdapter() {
                @Override public void mouseClicked(MouseEvent e) { select(e.getX() * labels.size() / getWidth()); }
            });
        }

        private void select(int index) {
            if (index == selected) return;
            selected = index;
            onSelect.accept(index);
            repaint();
        }

        @Override
        public Dimension getPreferredSize() {
            FontMetrics fm = getFontMetrics(getFont());
            int widest = labels.stream().mapToInt(fm::stringWidth).max().getAsInt();
            return new Dimension((widest + 2 * Theme.PADDING_MD) * labels.size(),
                    fm.getHeight() + 2 * Theme.PADDING_SM);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = antialiased(g);
            int w = getWidth(), h = getHeight(), r = Theme.SEGMENT_RADIUS, segment = w / labels.size();
            int thumbX = selected * segment + THUMB_INSET;
            int thumbWidth = segment - 2 * THUMB_INSET, thumbHeight = h - 2 * THUMB_INSET;
            g2.setColor(Theme.SEGMENT_TRACK);
            g2.fillRoundRect(0, 0, w, h, r, r);

            g2.setColor(Theme.BG_CARD);
            g2.fillRoundRect(thumbX, THUMB_INSET, thumbWidth, thumbHeight, r, r);
            g2.setColor(Theme.SEGMENT_OUTLINE);
            g2.drawRoundRect(thumbX, THUMB_INSET, thumbWidth, thumbHeight, r, r);

            FontMetrics fm = g2.getFontMetrics();
            int baseline = (h - fm.getHeight()) / 2 + fm.getAscent();
            for (int i = 0; i < labels.size(); i++) {
                String label = labels.get(i);
                g2.setColor(i == selected ? Theme.TEXT_PRIMARY : Theme.TEXT_SECONDARY);
                g2.drawString(label, i * segment + (segment - fm.stringWidth(label)) / 2, baseline);
            }
            g2.dispose();
        }
    }

    /** Section de la barre latérale : un titre en petites capitales grises, puis des lignes empilées. */
    static class SidebarSection extends JPanel {

        SidebarSection(String title) {
            setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
            setOpaque(false);
            setAlignmentX(LEFT_ALIGNMENT);

            JLabel header = new JLabel(title.toUpperCase());
            header.setFont(Theme.FONT_CAPTION_BOLD);
            header.setForeground(Theme.TEXT_SECONDARY);
            header.setBorder(BorderFactory.createEmptyBorder(0, 0, Theme.ROW_GAP, 0));
            add(header);
        }

        /** Ajoute une ligne qui occupe toute la largeur et garde sa hauteur naturelle. */
        SidebarSection row(JComponent line) {
            line.setAlignmentX(LEFT_ALIGNMENT);
            line.setMaximumSize(new Dimension(Integer.MAX_VALUE, line.getPreferredSize().height));
            add(line);
            return gap();
        }

        /** Un espace après la dernière ligne ; row() en met déjà un, celui-ci le double. */
        SidebarSection gap() {
            add(Box.createRigidArea(new Dimension(0, Theme.ROW_GAP)));
            return this;
        }
    }

    /**
     * Deux panneaux séparés par une poignée à faire glisser. Quand la fenêtre change de taille, c'est le premier
     * panneau qui s'étire ou se resserre : le second garde la taille que l'utilisateur lui a donnée.
     */
    static JSplitPane split(int orientation, JComponent first, JComponent second) {
        int gripThickness = 4, gripLength = 40;
        JSplitPane split = new JSplitPane(orientation, true, first, second);
        split.setUI(new BasicSplitPaneUI() {
            @Override public BasicSplitPaneDivider createDefaultDivider() {
                return new BasicSplitPaneDivider(this) {
                    @Override public void paint(Graphics g) {   // rien qu'une courte barre grise, pour la prise
                        boolean sideBySide = orientation == JSplitPane.HORIZONTAL_SPLIT;
                        int w = sideBySide ? gripThickness : gripLength, h = sideBySide ? gripLength : gripThickness;
                        Graphics2D g2 = antialiased(g);
                        g2.setColor(Theme.BORDER);
                        int x = (getWidth() - w) / 2, y = (getHeight() - h) / 2;
                        g2.fillRoundRect(x, y, w, h, gripThickness, gripThickness);
                        g2.dispose();
                    }
                };
            }
        });
        split.setBorder(null);
        split.setOpaque(false);
        split.setDividerSize(Theme.PADDING_MD);
        split.setResizeWeight(1.0);
        first.setPreferredSize(new Dimension(0, 0));   // au départ, le second panneau a sa taille préférée
        return split;
    }

    /** Copie de {@code g} avec lissage des formes et du texte ; l'appelant la libère par {@code dispose()}. */
    private static Graphics2D antialiased(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        return g2;
    }
}
