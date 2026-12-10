package com.pathfinding.algorithms;

import com.pathfinding.core.PathRequest;
import com.pathfinding.core.TurnLimit;

/**
 * A* pour un mobile qui ne pivote pas sur place : l'état est une case et un heading parmi 8, et le heading ne tourne
 * que d'un nombre limité de crans de 45° par pas. La recherche porte donc sur 8 fois plus d'états.
 */
public final class AStarKinetic extends GridSearch {

    private static final int HEADINGS = 8;
    private static final int HALF_TURN = HEADINGS / 2;   // en crans
    private static final double STEP_DEGREES = 360.0 / HEADINGS;

    // Le pas de chaque heading, dans l'ordre angulaire : deux headings voisins dans le tableau sont à un cran
    // l'un de l'autre.
    private static final int[] HEADING_DX = {1, 1, 0, -1, -1, -1, 0, 1};
    private static final int[] HEADING_DY = {0, 1, 1, 1, 0, -1, -1, -1};

    private int minTurn, maxTurn;   // virages permis par pas, en crans
    private double turnCostWeight;

    @Override
    public String name() { return "A* kinetic"; }

    @Override
    public boolean usesTurnLimit() { return true; }

    @Override
    protected int statesPerCell() { return HEADINGS; }

    @Override
    protected double heuristic(int x, int y) {
        return octile(x, y, goalX, goalY);
    }

    @Override
    protected void seed(PathRequest request) {
        TurnLimit limit = request.turnLimit();
        // Au-delà d'un demi-tour, tous les headings sont déjà atteignables.
        maxTurn = Math.min(HALF_TURN, (int) (limit.maxDegrees() / STEP_DEGREES));
        // Un demi-tour à gauche et un demi-tour à droite mènent au même heading : on ne le relâche qu'une fois.
        minTurn = maxTurn == HALF_TURN ? -maxTurn + 1 : -maxTurn;
        turnCostWeight = limit.costWeight();

        // Le heading de départ est libre : on part des huit à la fois.
        int start = stateAt(grid.startCellX(), grid.startCellY());
        for (int heading = 0; heading < HEADINGS; heading++) relax(start + heading, NONE, 0);
    }

    @Override
    protected void expand(int state) {
        int x = cellX(state), y = cellY(state), heading = state % HEADINGS;
        for (int turn = minTurn; turn <= maxTurn; turn++) {
            int newHeading = Math.floorMod(heading + turn, HEADINGS);
            int dx = HEADING_DX[newHeading], dy = HEADING_DY[newHeading];
            if (!grid.canStep(x, y, dx, dy)) continue;
            // Le poids est le prix d'un demi-tour : un virage plus petit en paie sa part.
            double turnPenalty = turnCostWeight * Math.abs(turn) * STEP_DEGREES / TurnLimit.MAX_DEGREES;
            relax(stateAt(x + dx, y + dy) + newHeading, state, bestG[state] + stepLength(dx, dy) + turnPenalty);
        }
    }
}
