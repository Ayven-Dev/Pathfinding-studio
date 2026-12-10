package com.pathfinding.algorithms;

import com.pathfinding.core.Vec2;

import java.util.ArrayList;
import java.util.List;

/**
 * Jump Point Search : un A* à 8 directions qui ne met dans le tas que les "points de saut". Sur une grille
 * uniforme, tous les zigzags d'une zone dégagée se valent ; plutôt que de les explorer un à un, on file tout
 * droit jusqu'à une case où le chemin peut avoir intérêt à tourner. Même longueur qu'A* 8 directions, en moins
 * d'expansions.
 *
 * Voisin forcé : un déplacement cardinal qui longe un obstacle doit pouvoir tourner juste après lui : si la
 * case en arrière sur le côté est un obstacle et la case de côté est libre, cette dernière n'est atteignable
 * au plus court qu'en passant par ici. Un déplacement diagonal n'a jamais de voisin forcé, parce qu'on ne coupe
 * pas les coins : les deux cases cardinales qu'il longe sont libres et offrent un contournement aussi court.
 * (Le JPS d'origine, de Harabor et Grastien, autorise à frôler les coins et a donc d'autres règles.)
 */
public final class JumpPointSearch extends GridSearch {

    private static final int[] SIDES = {1, -1};

    @Override
    public String name() { return "Jump Point Search"; }

    @Override
    protected double heuristic(int x, int y) {
        return octile(x, y, goalX, goalY);
    }

    /** Saute dans les seules directions utiles : celle d'où l'on vient, et celles qu'un obstacle voisin impose. */
    @Override
    protected void expand(int cell) {
        int x = cellX(cell), y = cellY(cell);
        if (parent[cell] == NONE) {   // départ : aucune direction d'arrivée, on les essaie toutes
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    if (dx != 0 || dy != 0) jumpAndRelax(cell, dx, dy);
                }
            }
            return;
        }
        int dx = Integer.signum(x - cellX(parent[cell]));
        int dy = Integer.signum(y - cellY(parent[cell]));
        if (dx != 0 && dy != 0) {     // arrivée en diagonale : ses deux axes, puis tout droit
            jumpAndRelax(cell, dx, 0);
            jumpAndRelax(cell, 0, dy);
            jumpAndRelax(cell, dx, dy);
            return;
        }
        // Arrivée cardinale : tout droit, puis de chaque côté où un voisin forcé oblige à tourner.
        jumpAndRelax(cell, dx, dy);
        for (int side : SIDES) {
            if (!hasForcedNeighbor(x, y, dx, dy, side)) continue;
            int sideX = side * Math.abs(dy), sideY = side * Math.abs(dx);
            jumpAndRelax(cell, sideX, sideY);
            jumpAndRelax(cell, dx + sideX, dy + sideY);
        }
    }

    private void jumpAndRelax(int cell, int dx, int dy) {
        int x = cellX(cell), y = cellY(cell);
        int jumpPoint = jump(x, y, dx, dy);
        if (jumpPoint == NONE) return;
        relax(jumpPoint, cell, bestG[cell] + octile(x, y, cellX(jumpPoint), cellY(jumpPoint)));
    }

    /** Avance depuis (x, y) dans la direction (dx, dy) jusqu'au premier point de saut ; NONE si un obstacle arrête. */
    private int jump(int x, int y, int dx, int dy) {
        while (grid.canStep(x, y, dx, dy)) {
            x += dx;
            y += dy;
            explored.add(Vec2.ofCellCenter(x, y));   // case survolée par le saut : visitée sans passer par le tas
            if (isJumpPoint(x, y, dx, dy)) return stateAt(x, y);
        }
        return NONE;
    }

    /**
     * Vrai si (x, y), atteinte dans la direction (dx, dy), mérite d'entrer dans le tas : c'est l'arrivée, elle a
     * un voisin forcé, ou (en diagonale) un saut cardinal depuis elle aboutit à un point de saut.
     */
    private boolean isJumpPoint(int x, int y, int dx, int dy) {
        if (x == goalX && y == goalY) return true;
        if (dx != 0 && dy != 0) return jump(x, y, dx, 0) != NONE || jump(x, y, 0, dy) != NONE;
        return hasForcedNeighbor(x, y, dx, dy, 1) || hasForcedNeighbor(x, y, dx, dy, -1);
    }

    /** Pour un déplacement cardinal (dx, dy) arrivé en (x, y) : voisin forcé du côté {@code side} (+1 ou -1). */
    private boolean hasForcedNeighbor(int x, int y, int dx, int dy, int side) {
        int sideX = side * Math.abs(dy), sideY = side * Math.abs(dx);
        return !grid.isFreeCell(x - dx + sideX, y - dy + sideY) && grid.isFreeCell(x + sideX, y + sideY);
    }

    /** Le chemin ne relie que des points de saut : on remet les cases intermédiaires, toujours alignées. */
    @Override
    protected List<Vec2> finishPath(List<Vec2> jumpPoints) {
        List<Vec2> cells = new ArrayList<>();
        cells.add(jumpPoints.get(0));
        for (int i = 1; i < jumpPoints.size(); i++) {
            Vec2 from = jumpPoints.get(i - 1), to = jumpPoints.get(i);
            int x = (int) from.x(), y = (int) from.y();
            int toX = (int) to.x(), toY = (int) to.y();
            int dx = Integer.signum(toX - x), dy = Integer.signum(toY - y);
            while (x != toX || y != toY) {
                x += dx;
                y += dy;
                cells.add(Vec2.ofCellCenter(x, y));
            }
        }
        return cells;
    }
}
