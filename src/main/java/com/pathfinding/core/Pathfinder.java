package com.pathfinding.core;

/** Un algorithme de planification : une requête en entrée, un résultat en sortie (jamais {@code null}). */
public interface Pathfinder {

    String name();

    PathResult find(PathRequest request);

    /** Vrai si l'algorithme tient compte de {@link PathRequest#turnLimit()}. */
    default boolean usesTurnLimit() { return false; }

    /** Vrai si l'algorithme lit le rayon de virage et les headings imposés, et rend une trajectoire. */
    default boolean usesTurningRadius() { return false; }
}
