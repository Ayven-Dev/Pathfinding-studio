package com.pathfinding.core;

/**
 * Réglages d'A* kinetic : le heading ne tourne que de {@code maxDegrees} par pas, et {@code costWeight}
 * pénalise chaque virage pour préférer les trajets lisses.
 */
public record TurnLimit(double maxDegrees, double costWeight) {

    /** Un demi-tour : à cette valeur, le virage n'est plus limité. */
    public static final double MAX_DEGREES = 180;

    public static final TurnLimit NONE = new TurnLimit(MAX_DEGREES, 0);

    public TurnLimit {
        // Comparaisons écrites "à l'envers" pour rejeter aussi NaN.
        if (!(maxDegrees >= 0 && maxDegrees <= MAX_DEGREES)) {
            throw new IllegalArgumentException("maxDegrees entre 0 et 180");
        }
        if (!(costWeight >= 0) || Double.isInfinite(costWeight)) {
            throw new IllegalArgumentException("costWeight >= 0 (fini)");
        }
    }
}
