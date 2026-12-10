package com.pathfinding.algorithms;

/** A* classique : 4 directions avec la distance de Manhattan, ou 8 directions avec la distance octile. */
public final class AStar extends GridSearch {

    private final int directions;

    private AStar(int directions) {
        this.directions = directions;
    }

    public static AStar fourDir()  { return new AStar(4); }
    public static AStar eightDir() { return new AStar(8); }

    @Override
    public String name() {
        return "A* (" + directions + " directions)";
    }

    @Override
    protected double heuristic(int x, int y) {
        return directions == 4 ? Math.abs(x - goalX) + Math.abs(y - goalY) : octile(x, y, goalX, goalY);
    }

    @Override
    protected void expand(int cell) {
        int x = cellX(cell), y = cellY(cell);
        for (int i = 0; i < directions; i++) {
            if (!grid.canStep(x, y, DX[i], DY[i])) continue;
            relax(stateAt(x + DX[i], y + DY[i]), cell, bestG[cell] + stepLength(DX[i], DY[i]));
        }
    }
}
