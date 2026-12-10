package com.pathfinding.core;

import java.util.Collections;
import java.util.List;

/**
 * Ce que rend un algorithme : le chemin s'il existe, sa géométrie et les compteurs de la recherche.
 * {@code trajectory} n'est remplie que par Hybrid A* ; {@code path} en est alors la polyligne.
 */
public record PathResult(String algorithmName, boolean success, String failureReason,
                         List<Vec2> path, List<TrajectoryState> trajectory, List<Vec2> explored,
                         int nodesExpanded, int nodesGenerated, int maxOpenSize, long elapsedNanos,
                         double pathLength, double totalTurnDegrees, int turnCount) {

    private static final double NANOS_PER_MILLI = 1_000_000.0;

    /** Un point de la trajectoire : heading en radians, courbure signée (1/R, positive quand le heading augmente). */
    public record TrajectoryState(Vec2 position, double heading, double curvature) {}

    public PathResult {
        path = Collections.unmodifiableList(path);
        trajectory = Collections.unmodifiableList(trajectory);
        explored = Collections.unmodifiableList(explored);
    }

    /** {@code startNanos} est le {@link System#nanoTime()} relevé au début de la recherche. */
    public static PathResult found(String algorithmName, List<Vec2> path, List<TrajectoryState> trajectory,
                                   List<Vec2> explored, int expanded, int generated, int maxOpen, long startNanos) {
        long elapsed = System.nanoTime() - startNanos;
        Geometry g = Geometry.of(path);
        return new PathResult(algorithmName, true, null, path, trajectory, explored,
                expanded, generated, maxOpen, elapsed, g.length, g.turnDegrees, g.turns);
    }

    public static PathResult failed(String algorithmName, String reason,
                                    List<Vec2> explored, int expanded, int generated, int maxOpen, long startNanos) {
        return new PathResult(algorithmName, false, reason, List.of(), List.of(), explored,
                expanded, generated, maxOpen, System.nanoTime() - startNanos, 0, 0, 0);
    }

    /** Échec avant même d'avoir cherché (départ ou arrivée manquant, par exemple). */
    public static PathResult failed(String algorithmName, String reason, long startNanos) {
        return failed(algorithmName, reason, List.of(), 0, 0, 0, startNanos);
    }

    public double elapsedMillis()  { return elapsedNanos / NANOS_PER_MILLI; }
    public boolean hasTrajectory() { return !trajectory.isEmpty(); }

    /** Longueur d'une polyligne, somme de ses changements de direction et nombre de virages. */
    private record Geometry(double length, double turnDegrees, int turns) {

        private static final double MIN_STEP = 1e-12;          // plus court, deux points sont confondus
        private static final double MIN_TURN_DEGREES = 1e-6;   // plus petit, ce n'est pas un virage

        static Geometry of(List<Vec2> path) {
            double length = 0, turnDegrees = 0, previousAngle = Double.NaN;
            int turns = 0;
            for (int i = 1; i < path.size(); i++) {
                double dx = path.get(i).x() - path.get(i - 1).x();
                double dy = path.get(i).y() - path.get(i - 1).y();
                double step = Math.sqrt(dx * dx + dy * dy);
                if (step < MIN_STEP) continue;   // point dupliqué : pas de direction, donc pas de virage
                length += step;
                double angle = Math.atan2(dy, dx);
                if (!Double.isNaN(previousAngle)) {
                    double turn = Math.abs(Math.toDegrees(wrapPi(angle - previousAngle)));
                    if (turn > MIN_TURN_DEGREES) {
                        turnDegrees += turn;
                        turns++;
                    }
                }
                previousAngle = angle;
            }
            return new Geometry(length, turnDegrees, turns);
        }

        /** Ramène un angle entre -pi et pi. */
        private static double wrapPi(double a) {
            while (a > Math.PI) a -= 2 * Math.PI;
            while (a < -Math.PI) a += 2 * Math.PI;
            return a;
        }
    }
}
