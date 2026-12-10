package com.pathfinding.algorithms;

/**
 * Theta* : un A* à 8 directions dont le chemin peut prendre n'importe quel angle. Quand le parent de la case
 * développée voit une voisine, celle-ci s'y rattache directement : l'escalier devient un segment droit.
 */
public final class ThetaStar extends GridSearch {

    @Override
    public String name() { return "Theta*"; }

    @Override
    protected double heuristic(int x, int y) {
        return distance(x, y, goalX, goalY);
    }

    @Override
    protected void expand(int cell) {
        int x = cellX(cell), y = cellY(cell);
        int cellParent = parent[cell];
        for (int i = 0; i < DX.length; i++) {
            if (!grid.canStep(x, y, DX[i], DY[i])) continue;
            int nx = x + DX[i], ny = y + DY[i];
            int neighbor = stateAt(nx, ny);
            if (cellParent != NONE) {
                double viaParent = bestG[cellParent] + distance(cellX(cellParent), cellY(cellParent), nx, ny);
                // La ligne de vue coûte cher : on ne la teste que si le raccourci améliore la voisine. Sinon le pas
                // direct, plus long que le raccourci, ne l'améliore pas non plus.
                if (!improves(neighbor, viaParent)) continue;
                if (grid.lineOfSight(center(cellParent), center(neighbor))) {
                    relax(neighbor, cellParent, viaParent);
                    continue;
                }
            }
            relax(neighbor, cell, bestG[cell] + stepLength(DX[i], DY[i]));
        }
    }

    private static double distance(int x0, int y0, int x1, int y1) {
        int dx = x1 - x0, dy = y1 - y0;
        return Math.sqrt(dx * dx + dy * dy);
    }
}
