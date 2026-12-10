package com.pathfinding.ui;

import com.pathfinding.core.GridWorld;
import com.pathfinding.core.PathResult;
import com.pathfinding.core.Vec2;

import javax.swing.JPanel;
import javax.swing.event.MouseInputAdapter;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.MouseEvent;
import java.util.List;
import java.util.function.Consumer;

/**
 * Le canevas : dessine la grille, le dernier résultat de recherche et les headings imposés à l'Asset,
 * et modifie la grille à la souris selon le mode d'édition choisi.
 */
final class GridCanvas extends JPanel {

    enum EditMode { START, GOAL, OBSTACLE, ERASE }

    // Côté d'une case, en pixels : les bornes du zoom.
    static final int MIN_CELL_SIZE = 10;
    static final int MAX_CELL_SIZE = 50;
    private static final int DEFAULT_CELL_SIZE = 24;

    // Flèche d'un heading imposé.
    private static final int ARROW_LENGTH_CELLS = 2;
    private static final double ARROW_TIP_ANGLE = 0.5;   // demi-ouverture de la pointe, en radians
    private static final float ARROW_STROKE = 2.5f;

    /** Les cases à peindre : de x0 à x1 et de y0 à y1, bornes hautes exclues. */
    private record CellRange(int x0, int y0, int x1, int y1) {
        boolean contains(Point cell) {
            return cell.x >= x0 && cell.x < x1 && cell.y >= y0 && cell.y < y1;
        }
    }

    private final Consumer<String> status;
    private GridWorld world;
    private int cellSize = DEFAULT_CELL_SIZE;
    private EditMode editMode = EditMode.OBSTACLE;
    private boolean showExplored;
    private PathResult result;            // dernier résultat affiché, null s'il n'y en a pas
    private int shownSteps;               // pas à pas : nombre de cases explorées montrées
    private Double startHeading, goalHeading;   // headings imposés, en degrés ; null quand le heading est libre

    GridCanvas(GridWorld world, Consumer<String> status) {
        this.world = world;
        this.status = status;
        setBackground(Theme.CANVAS_BG);
        fitToGrid();
        MouseInputAdapter mouse = new MouseInputAdapter() {
            @Override public void mousePressed(MouseEvent e) {
                edit(e, e.getButton() == MouseEvent.BUTTON1);
            }
            @Override public void mouseDragged(MouseEvent e) {
                edit(e, (e.getModifiersEx() & MouseEvent.BUTTON1_DOWN_MASK) != 0);
            }
            @Override public void mouseMoved(MouseEvent e) {
                Point cell = cellAt(e);
                if (cell != null) status.accept(describe(cell));
            }
        };
        addMouseListener(mouse);
        addMouseMotionListener(mouse);
    }

    void setWorld(GridWorld world) {
        this.world = world;
        this.result = null;
        fitToGrid();
    }

    void setEditMode(EditMode mode) { editMode = mode; }

    void setShowExplored(boolean show) { showExplored = show; repaint(); }

    void showResult(PathResult result) { this.result = result; repaint(); }

    /**
     * Pas à pas : ne montre que les {@code steps} premières cases explorées, dans l'ordre où l'algorithme les a
     * visitées. Le trajet n'apparaît qu'une fois la dernière atteinte.
     */
    void showSteps(int steps) { shownSteps = steps; repaint(); }

    private boolean replaying() { return result != null && shownSteps < result.explored().size(); }

    /** Headings de départ et d'arrivée à signaler par une flèche, en degrés ; {@code null} s'il est libre. */
    void setHeadings(Double startDegrees, Double goalDegrees) {
        startHeading = startDegrees;
        goalHeading = goalDegrees;
        repaint();
    }

    int cellSize() { return cellSize; }

    void setCellSize(int cellSize) {
        this.cellSize = cellSize;
        fitToGrid();
    }

    private void fitToGrid() {
        setPreferredSize(new Dimension(world.gridWidth() * cellSize + 1, world.gridHeight() * cellSize + 1));
        revalidate();
        repaint();
    }

    /** Le bouton gauche applique le mode d'édition ; en mode Obstacle, les autres boutons effacent. */
    private void edit(MouseEvent e, boolean leftButton) {
        Point cell = cellAt(e);
        if (cell == null) return;
        switch (editMode) {
            case START    -> { if (leftButton) world.setStart(cell.x, cell.y); }
            case GOAL     -> { if (leftButton) world.setGoal(cell.x, cell.y); }
            case OBSTACLE -> world.setObstacle(cell.x, cell.y, leftButton);
            case ERASE    -> world.setObstacle(cell.x, cell.y, false);
        }
        status.accept(describe(cell));
        repaint();
    }

    /** La case sous la souris, ou {@code null} en dehors de la grille. */
    private Point cellAt(MouseEvent e) {
        Point cell = new Point(Math.floorDiv(e.getX(), cellSize), Math.floorDiv(e.getY(), cellSize));
        return world.inBounds(cell.x, cell.y) ? cell : null;
    }

    private static String describe(Point cell) {
        return "Case (" + cell.x + "," + cell.y + ")";
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        CellRange visible = visibleCells();
        paintExplored(g2, visible);
        paintCells(g2, visible);
        paintGridLines(g2, visible);
        paintPath(g2);
        paintHeadingArrows(g2);
        g2.dispose();
    }

    /** Seules les cases visibles sont peintes : une grande grille serait trop lente à redessiner à chaque geste. */
    private CellRange visibleCells() {
        Rectangle view = getVisibleRect();
        return new CellRange(view.x / cellSize, view.y / cellSize,
                Math.min(world.gridWidth(), (view.x + view.width) / cellSize + 1),
                Math.min(world.gridHeight(), (view.y + view.height) / cellSize + 1));
    }

    /** Peintes en premier, pour que les obstacles, le départ, l'arrivée et le trajet les recouvrent. */
    private void paintExplored(Graphics2D g2, CellRange visible) {
        if (result == null || !(showExplored || replaying())) return;
        List<Vec2> explored = result.explored();
        int steps = Math.min(shownSteps, explored.size());
        g2.setColor(Theme.EXPLORED);
        for (Vec2 p : explored.subList(0, steps)) {
            Point cell = cellOf(p);
            if (visible.contains(cell)) g2.fillRect(cell.x * cellSize, cell.y * cellSize, cellSize, cellSize);
        }
        if (replaying() && steps > 0) {   // la case que la recherche est en train de visiter
            Point current = cellOf(explored.get(steps - 1));
            g2.setColor(Theme.CURRENT_CELL);
            g2.fillRect(current.x * cellSize, current.y * cellSize, cellSize, cellSize);
        }
    }

    private static Point cellOf(Vec2 p) {
        return new Point((int) Math.floor(p.x()), (int) Math.floor(p.y()));
    }

    private void paintCells(Graphics2D g2, CellRange visible) {
        for (int x = visible.x0; x < visible.x1; x++) {
            for (int y = visible.y0; y < visible.y1; y++) {
                switch (world.cellAt(x, y)) {
                    case OBSTACLE -> {
                        g2.setColor(Theme.OBSTACLE);
                        g2.fillRect(x * cellSize, y * cellSize, cellSize, cellSize);
                    }
                    case START -> paintMarker(g2, x, y, Theme.START);
                    case GOAL  -> paintMarker(g2, x, y, Theme.GOAL);
                    case EMPTY -> { }
                }
            }
        }
    }

    private void paintMarker(Graphics2D g2, int x, int y, Color color) {
        int margin = Math.max(2, cellSize / 6);
        g2.setColor(color);
        g2.fillOval(x * cellSize + margin, y * cellSize + margin, cellSize - 2 * margin, cellSize - 2 * margin);
    }

    private void paintGridLines(Graphics2D g2, CellRange visible) {
        int left = visible.x0 * cellSize, right = visible.x1 * cellSize;
        int top = visible.y0 * cellSize, bottom = visible.y1 * cellSize;
        g2.setColor(Theme.GRID_LINE);
        for (int x = left; x <= right; x += cellSize) g2.drawLine(x, top, x, bottom);
        for (int y = top; y <= bottom; y += cellSize) g2.drawLine(left, y, right, y);
    }

    /** Trajet noir avec un point par sommet ; une trajectoire de vol, en bleu, n'en reçoit qu'à ses extrémités. */
    private void paintPath(Graphics2D g2) {
        if (result == null || replaying() || result.path().size() < 2) return;
        List<Vec2> path = result.path();
        // Une trajectoire est échantillonnée serré : un point par sommet la recouvrirait.
        List<Vec2> dots = result.hasTrajectory() ? List.of(path.get(0), path.get(path.size() - 1)) : path;
        int dotSize = Math.max(4, cellSize / 4);

        g2.setStroke(new BasicStroke(Math.max(2f, cellSize / 6f), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g2.setColor(result.hasTrajectory() ? Theme.TRAJECTORY : Theme.PATH);
        for (int i = 1; i < path.size(); i++) drawSegment(g2, path.get(i - 1), path.get(i));
        g2.setColor(Theme.PATH);
        for (Vec2 p : dots) g2.fillOval(px(p.x()) - dotSize / 2, px(p.y()) - dotSize / 2, dotSize, dotSize);
    }

    private void paintHeadingArrows(Graphics2D g2) {
        if (startHeading != null && world.start() != null) paintArrow(g2, world.start(), startHeading, Theme.START);
        if (goalHeading != null && world.goal() != null) paintArrow(g2, world.goal(), goalHeading, Theme.GOAL);
    }

    private void paintArrow(Graphics2D g2, Vec2 from, double headingDegrees, Color color) {
        double heading = Math.toRadians(headingDegrees);
        int length = ARROW_LENGTH_CELLS * cellSize, tip = length / 3;
        int x0 = px(from.x()), y0 = px(from.y());
        int x1 = round(x0 + length * Math.cos(heading)), y1 = round(y0 + length * Math.sin(heading));
        g2.setColor(color);
        g2.setStroke(new BasicStroke(ARROW_STROKE, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g2.drawLine(x0, y0, x1, y1);
        double left = heading - ARROW_TIP_ANGLE, right = heading + ARROW_TIP_ANGLE;
        g2.fillPolygon(
                new int[] {x1, round(x1 - tip * Math.cos(left)), round(x1 - tip * Math.cos(right))},
                new int[] {y1, round(y1 - tip * Math.sin(left)), round(y1 - tip * Math.sin(right))},
                3);
    }

    private void drawSegment(Graphics2D g2, Vec2 a, Vec2 b) {
        g2.drawLine(px(a.x()), px(a.y()), px(b.x()), px(b.y()));
    }

    /** Coordonnée réelle (en cases) vers pixels. */
    private int px(double v) {
        return round(v * cellSize);
    }

    private static int round(double v) {
        return (int) Math.round(v);
    }
}
