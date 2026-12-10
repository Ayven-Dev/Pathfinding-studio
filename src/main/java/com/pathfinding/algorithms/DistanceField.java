package com.pathfinding.algorithms;

import com.pathfinding.core.GridWorld;
import com.pathfinding.core.Vec2;

import java.util.Arrays;
import java.util.PriorityQueue;

/**
 * Distance de chaque case à l'arrivée en contournant les obstacles : un Dijkstra parti de l'arrivée, qui se
 * propage de case en case dans les 8 directions, avec les mêmes pas et la même règle de coin que les A* sur
 * grille. Une case d'où l'arrivée est inaccessible garde une distance infinie.
 */
final class DistanceField {

    private record Entry(double distance, int x, int y) {}

    private final double[][] distance;

    DistanceField(GridWorld grid) {
        distance = new double[grid.gridWidth()][grid.gridHeight()];
        for (double[] column : distance) Arrays.fill(column, Double.POSITIVE_INFINITY);

        PriorityQueue<Entry> queue = new PriorityQueue<>((a, b) -> Double.compare(a.distance, b.distance));
        distance[grid.goalCellX()][grid.goalCellY()] = 0;
        queue.add(new Entry(0, grid.goalCellX(), grid.goalCellY()));
        while (!queue.isEmpty()) {
            Entry cell = queue.poll();
            if (cell.distance > distance[cell.x][cell.y]) continue;   // un chemin plus court est déjà passé par là
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    int x = cell.x + dx, y = cell.y + dy;
                    if ((dx == 0 && dy == 0) || !grid.canStep(cell.x, cell.y, dx, dy)) continue;
                    double d = cell.distance + GridSearch.stepLength(dx, dy);
                    if (d < distance[x][y]) {
                        distance[x][y] = d;
                        queue.add(new Entry(d, x, y));
                    }
                }
            }
        }
    }

    /** Distance à l'arrivée depuis la case qui contient {@code p}, mesurée de centre de case à centre de case. */
    double distanceFrom(Vec2 p) {
        return distance[(int) Math.floor(p.x())][(int) Math.floor(p.y())];
    }
}
