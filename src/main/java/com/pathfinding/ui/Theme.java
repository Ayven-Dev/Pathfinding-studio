package com.pathfinding.ui;

import javax.swing.BorderFactory;
import javax.swing.UIManager;
import javax.swing.border.Border;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.awt.Rectangle;
import java.util.List;

/** Charte graphique de l'application : couleurs, polices, marges et tailles, en pixels. Rien n'est réglable. */
public final class Theme {

    public static final Color BG_WINDOW   = new Color(0xF2F2F7);
    public static final Color BG_CARD     = new Color(0xFFFFFF);
    public static final Color BG_SUBTLE   = new Color(0xF7F7FA);
    public static final Color BG_HOVER    = new Color(0xE5E5EA);
    public static final Color BORDER      = new Color(0xD1D1D6);
    public static final Color CARD_SHADOW = new Color(0, 0, 0, 18);

    public static final Color TEXT_PRIMARY   = new Color(0x1C1C1E);
    public static final Color TEXT_SECONDARY = new Color(0x6C6C70);
    public static final Color TEXT_ON_ACCENT = new Color(0xFFFFFF);

    public static final Color ACCENT       = new Color(0x007AFF);
    public static final Color ACCENT_HOVER = new Color(0x0064D8);
    public static final Color ACCENT_PRESS = new Color(0x0050B5);

    public static final Color SEGMENT_TRACK   = new Color(120, 120, 128, 40);
    public static final Color SEGMENT_OUTLINE = new Color(0, 0, 0, 12);

    public static final Color CANVAS_BG = new Color(0xFAFAFA);
    public static final Color GRID_LINE = new Color(0xE5E5EA);
    public static final Color OBSTACLE  = new Color(0x3A3A3C);
    public static final Color START     = new Color(0x0A84FF);
    public static final Color GOAL      = new Color(0x34C759);
    public static final Color PATH      = new Color(0x000000);
    public static final Color TRAJECTORY   = START;
    public static final Color CURRENT_CELL = new Color(0xFF3B30);
    /** Translucide : une case explorée plusieurs fois ressort plus foncée. */
    public static final Color EXPLORED  = new Color(255, 59, 48, 110);

    private static final String SANS = firstInstalled("SF Pro Display", "SF Pro Text", "Inter",
            "Segoe UI Variable Display", "Segoe UI", "Helvetica Neue", "Helvetica", "Arial");
    private static final String MONO = firstInstalled("SF Mono", "JetBrains Mono", "Cascadia Mono",
            "Consolas", "Menlo", "Monospaced");

    public static final Font FONT_TITLE        = new Font(SANS, Font.BOLD, 20);
    public static final Font FONT_BODY         = new Font(SANS, Font.PLAIN, 13);
    public static final Font FONT_BODY_BOLD    = new Font(SANS, Font.BOLD, 13);
    public static final Font FONT_CAPTION      = new Font(SANS, Font.PLAIN, 11);
    public static final Font FONT_CAPTION_BOLD = new Font(SANS, Font.BOLD, 11);
    public static final Font FONT_MONO         = new Font(MONO, Font.PLAIN, 12);

    public static final int CARD_RADIUS    = 12;
    public static final int BUTTON_RADIUS  = 8;
    public static final int SEGMENT_RADIUS = 10;
    public static final int PADDING_SM     = 8;
    public static final int PADDING_MD     = 16;
    public static final int ROW_GAP        = 6;

    public static final int CANVAS_MIN_WIDTH  = 240;
    public static final int SIDEBAR_MIN_WIDTH = 280;
    public static final int SIDEBAR_MAX_WIDTH = 340;
    public static final int PANEL_MIN_HEIGHT  = 120;
    public static final int RESULTS_HEIGHT    = 220;

    // La fenêtre s'ouvre sur 90 % de l'écran, sans sortir de ces deux tailles.
    private static final double WINDOW_SCREEN_SHARE = 0.90;
    private static final Dimension WINDOW_SMALLEST = new Dimension(900, 600);
    private static final Dimension WINDOW_LARGEST  = new Dimension(1500, 960);
    // Elle ne se réduit pas en dessous de cette taille, ni ne dépasse l'écran moins cette marge.
    private static final Dimension WINDOW_MINIMUM  = new Dimension(820, 560);
    private static final Dimension SCREEN_MARGIN   = new Dimension(40, 60);

    private Theme() {}

    /** À appeler une fois, avant de créer la fenêtre : les composants Swing standard suivent alors la charte. */
    public static void applyGlobalDefaults() {
        UIManager.put("Panel.background", BG_WINDOW);
        UIManager.put("Slider.background", BG_WINDOW);
        UIManager.put("Label.foreground", TEXT_PRIMARY);
        UIManager.put("Label.font", FONT_BODY);
        UIManager.put("ComboBox.font", FONT_BODY);
        UIManager.put("Spinner.font", FONT_BODY);
        UIManager.put("CheckBox.font", FONT_BODY);
        UIManager.put("Button.font", FONT_BODY);
        UIManager.put("TextArea.font", FONT_MONO);
        UIManager.put("ToolTip.font", FONT_CAPTION);
    }

    public static Border padding(int size) {
        return BorderFactory.createEmptyBorder(size, size, size, size);
    }

    /** Taille initiale de la fenêtre. */
    public static Dimension windowSize() {
        Rectangle screen = usableScreen();
        return new Dimension(
                Math.clamp((int) (screen.width * WINDOW_SCREEN_SHARE), WINDOW_SMALLEST.width, WINDOW_LARGEST.width),
                Math.clamp((int) (screen.height * WINDOW_SCREEN_SHARE), WINDOW_SMALLEST.height, WINDOW_LARGEST.height));
    }

    public static Dimension windowMinimumSize() {
        Rectangle screen = usableScreen();
        return new Dimension(Math.min(WINDOW_MINIMUM.width, screen.width - SCREEN_MARGIN.width),
                             Math.min(WINDOW_MINIMUM.height, screen.height - SCREEN_MARGIN.height));
    }

    /** Un quart de l'écran, entre ses deux bornes. */
    public static int sidebarWidth() {
        return Math.clamp(usableScreen().width / 4, SIDEBAR_MIN_WIDTH, SIDEBAR_MAX_WIDTH);
    }

    /** L'écran sans la barre des tâches. */
    private static Rectangle usableScreen() {
        return GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
    }

    /** Première police installée de la liste ; la dernière sert de repli. */
    private static String firstInstalled(String... families) {
        List<String> installed = List.of(
                GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames());
        for (String family : families) {
            if (installed.contains(family)) return family;
        }
        return families[families.length - 1];
    }
}
