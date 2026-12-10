package com.pathfinding.core;

import java.util.Arrays;

/**
 * Le monde : un quadrillage de cases libres ou obstacles, avec un départ et une arrivée.
 * En coordonnées réelles, une case vaut une unité et un point appartient à la case (floor(x), floor(y)).
 */
public final class GridWorld {

    public enum CellType { EMPTY, OBSTACLE, START, GOAL }

    private static final int UNSET = -1;   // coordonnée d'un départ ou d'une arrivée qui n'est pas posé
    // En dessous de cet écart, deux franchissements de frontière sont simultanés : le segment passe par un coin.
    private static final double TIE_EPS = 1e-9;

    private final int width;
    private final int height;
    private final CellType[][] cells;
    private int startX = UNSET, startY = UNSET;
    private int goalX = UNSET, goalY = UNSET;

    public GridWorld(int width, int height) {
        if (width <= 0 || height <= 0) throw new IllegalArgumentException("Dimensions positives requises");
        this.width = width;
        this.height = height;
        this.cells = new CellType[width][height];
        for (CellType[] column : cells) Arrays.fill(column, CellType.EMPTY);
    }

    /** Copie indépendante : l'algorithme travaille dessus pendant que l'éditeur continue de modifier l'original. */
    public GridWorld copy() {
        GridWorld c = new GridWorld(width, height);
        for (int x = 0; x < width; x++) System.arraycopy(cells[x], 0, c.cells[x], 0, height);
        c.startX = startX; c.startY = startY;
        c.goalX = goalX;   c.goalY = goalY;
        return c;
    }

    // Une case ne porte qu'une chose : un obstacle efface le marqueur, et un marqueur posé sur l'autre le retire.

    public void setObstacle(int x, int y, boolean obstacle) {
        if (!inBounds(x, y)) return;
        if (obstacle) {
            if (cells[x][y] == CellType.START) startX = startY = UNSET;
            if (cells[x][y] == CellType.GOAL)  goalX = goalY = UNSET;
            cells[x][y] = CellType.OBSTACLE;
        } else if (cells[x][y] == CellType.OBSTACLE) {
            cells[x][y] = CellType.EMPTY;
        }
    }

    public void setStart(int x, int y) {
        if (!inBounds(x, y) || cells[x][y] == CellType.OBSTACLE) return;
        if (startX != UNSET) cells[startX][startY] = CellType.EMPTY;
        if (x == goalX && y == goalY) goalX = goalY = UNSET;
        startX = x; startY = y;
        cells[x][y] = CellType.START;
    }

    public void setGoal(int x, int y) {
        if (!inBounds(x, y) || cells[x][y] == CellType.OBSTACLE) return;
        if (goalX != UNSET) cells[goalX][goalY] = CellType.EMPTY;
        if (x == startX && y == startY) startX = startY = UNSET;
        goalX = x; goalY = y;
        cells[x][y] = CellType.GOAL;
    }

    public void clearAll() {
        for (CellType[] column : cells) Arrays.fill(column, CellType.EMPTY);
        startX = startY = goalX = goalY = UNSET;
    }

    public void clearObstacles() {
        for (int x = 0; x < width; x++) {
            for (int y = 0; y < height; y++) {
                if (cells[x][y] == CellType.OBSTACLE) cells[x][y] = CellType.EMPTY;
            }
        }
    }

    public int gridWidth()  { return width; }
    public int gridHeight() { return height; }

    public CellType cellAt(int x, int y) { return cells[x][y]; }

    public boolean inBounds(int x, int y) {
        return x >= 0 && x < width && y >= 0 && y < height;
    }

    public boolean isFreeCell(int x, int y) {
        return inBounds(x, y) && cells[x][y] != CellType.OBSTACLE;
    }

    /**
     * La règle de déplacement de toute la grille : le pas (dx, dy) depuis (x, y) mène à une case libre et,
     * en diagonale, ne coupe pas le coin d'un obstacle.
     */
    public boolean canStep(int x, int y, int dx, int dy) {
        if (!isFreeCell(x + dx, y + dy)) return false;
        boolean diagonal = dx != 0 && dy != 0;
        return !diagonal || (isFreeCell(x + dx, y) && isFreeCell(x, y + dy));
    }

    /** Coordonnées de case du départ et de l'arrivée ; -1 tant qu'ils ne sont pas posés. */
    public int startCellX() { return startX; }
    public int startCellY() { return startY; }
    public int goalCellX()  { return goalX; }
    public int goalCellY()  { return goalY; }

    /** Centre de la case de départ ou d'arrivée, ou {@code null} tant qu'il n'est pas posé. */
    public Vec2 start() { return startX == UNSET ? null : Vec2.ofCellCenter(startX, startY); }
    public Vec2 goal()  { return goalX == UNSET ? null : Vec2.ofCellCenter(goalX, goalY); }

    public boolean isFree(Vec2 p) {
        return isFreeCell((int) Math.floor(p.x()), (int) Math.floor(p.y()));
    }

    /**
     * Vrai si le segment [a, b] ne touche aucun obstacle.
     *
     * On avance le long du segment réel, d'une frontière de case à la suivante (algorithme d'Amanatides et Woo),
     * pour contrôler toutes les cases traversées. Un Bresenham entre centres de cases ne suffit pas : il saute
     * en diagonale et laisse passer un segment entre deux obstacles qui se touchent par le coin.
     *
     * Règle du coin : un segment oblique qui passe exactement par un sommet de case exige que les quatre cases
     * autour de ce sommet soient libres. C'est la règle "pas de coin coupé" des déplacements diagonaux,
     * appliquée aux segments.
     */
    public boolean lineOfSight(Vec2 a, Vec2 b) {
        int x = (int) Math.floor(a.x());
        int y = (int) Math.floor(a.y());
        int x1 = (int) Math.floor(b.x());
        int y1 = (int) Math.floor(b.y());
        if (!isFreeCell(x, y) || !isFreeCell(x1, y1)) return false;

        double dx = b.x() - a.x();
        double dy = b.y() - a.y();
        boolean axial = dx == 0 || dy == 0;
        if (!axial && (!cornerClear(a) || !cornerClear(b))) return false;

        int stepX = dx > 0 ? 1 : (dx < 0 ? -1 : 0);
        int stepY = dy > 0 ? 1 : (dy < 0 ? -1 : 0);
        // Le segment est parcouru par t, de 0 en a à 1 en b. tMax : valeur de t au prochain franchissement de
        // frontière sur cet axe. tDelta : écart de t entre deux frontières.
        double tDeltaX = dx == 0 ? Double.POSITIVE_INFINITY : 1.0 / Math.abs(dx);
        double tDeltaY = dy == 0 ? Double.POSITIVE_INFINITY : 1.0 / Math.abs(dy);
        double tMaxX = dx == 0 ? Double.POSITIVE_INFINITY
                : (stepX > 0 ? (x + 1) - a.x() : a.x() - x) * tDeltaX;
        double tMaxY = dy == 0 ? Double.POSITIVE_INFINITY
                : (stepY > 0 ? (y + 1) - a.y() : a.y() - y) * tDeltaY;

        // Jamais plus de franchissements que de cases entre a et b : protège d'une boucle sur une erreur d'arrondi.
        int remaining = Math.abs(x1 - x) + Math.abs(y1 - y) + 2;
        while (remaining-- > 0) {
            // Une fois la case de b atteinte sur un axe, un franchissement restant (t proche de 1) n'est qu'un arrondi.
            if (x == x1) tMaxX = Double.POSITIVE_INFINITY;
            if (y == y1) tMaxY = Double.POSITIVE_INFINITY;
            if (tMaxX > 1 && tMaxY > 1) return true;
            if (Math.abs(tMaxX - tMaxY) < TIE_EPS) {
                // Passage par un coin : les deux cases latérales doivent être libres pour continuer en diagonale.
                if (!isFreeCell(x + stepX, y) || !isFreeCell(x, y + stepY)) return false;
                x += stepX; y += stepY;
                tMaxX += tDeltaX; tMaxY += tDeltaY;
            } else if (tMaxX < tMaxY) {
                x += stepX; tMaxX += tDeltaX;
            } else {
                y += stepY; tMaxY += tDeltaY;
            }
            if (!isFreeCell(x, y)) return false;
        }
        return x == x1 && y == y1;
    }

    /** Faux si {@code p} est un sommet de case dont l'une des quatre cases voisines est un obstacle. */
    private boolean cornerClear(Vec2 p) {
        double rx = Math.rint(p.x()), ry = Math.rint(p.y());
        if (Math.abs(p.x() - rx) >= TIE_EPS || Math.abs(p.y() - ry) >= TIE_EPS) return true;
        int cx = (int) rx, cy = (int) ry;
        return isFreeCell(cx - 1, cy - 1) && isFreeCell(cx, cy - 1)
            && isFreeCell(cx - 1, cy)     && isFreeCell(cx, cy);
    }
}
