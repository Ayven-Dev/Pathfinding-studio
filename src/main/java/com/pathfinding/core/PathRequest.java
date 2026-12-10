package com.pathfinding.core;

/**
 * Ce qu'on demande à un algorithme ; chacun ne lit que ce qui le concerne. Le rayon de virage (en cases) et
 * les headings de départ et d'arrivée ne valent que pour Hybrid A*. Les headings sont en degrés, 0° vers les x
 * croissants et 90° vers les y croissants ; {@code null} laisse le heading libre.
 */
public record PathRequest(GridWorld grid, TurnLimit turnLimit, double turningRadius,
                          Double startHeadingDegrees, Double goalHeadingDegrees) {

    public static final double DEFAULT_TURNING_RADIUS = 2.0;

    public PathRequest {
        if (grid == null) throw new IllegalArgumentException("grille requise");
        if (turnLimit == null) turnLimit = TurnLimit.NONE;
        // Comparaison écrite "à l'envers" pour rejeter aussi NaN.
        if (!(turningRadius > 0) || Double.isInfinite(turningRadius)) {
            throw new IllegalArgumentException("rayon de virage > 0 (fini)");
        }
        for (Double heading : new Double[] {startHeadingDegrees, goalHeadingDegrees}) {
            if (heading != null && !Double.isFinite(heading)) throw new IllegalArgumentException("heading fini requis");
        }
    }

    /** Une requête aux réglages par défaut : aucun virage limité, rayon de virage standard, headings libres. */
    public PathRequest(GridWorld grid) {
        this(grid, null, DEFAULT_TURNING_RADIUS, null, null);
    }
}
