package com.pathfinding.algorithms;

import com.pathfinding.core.Pathfinder;

import java.util.List;
import java.util.function.Supplier;

/** Les algorithmes proposés par l'interface. Pour en ajouter un : écrire sa classe, puis une ligne ici. */
public final class Catalog {

    /** Des fabriques plutôt que des instances : un algorithme ne mène qu'une recherche à la fois. */
    public static final List<Supplier<Pathfinder>> ALL = List.of(
            AStar::fourDir,
            AStar::eightDir,
            ThetaStar::new,
            JumpPointSearch::new,
            AStarKinetic::new,
            HybridAStar::new);

    private Catalog() {}
}
