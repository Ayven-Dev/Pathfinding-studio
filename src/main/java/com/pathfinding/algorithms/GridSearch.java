package com.pathfinding.algorithms;

import com.pathfinding.core.GridWorld;
import com.pathfinding.core.PathRequest;
import com.pathfinding.core.PathResult;
import com.pathfinding.core.Pathfinder;
import com.pathfinding.core.Vec2;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * La boucle A*, commune à toutes les recherches sur grille : on développe l'état de plus petit {@code f = g + h}
 * jusqu'à sortir l'arrivée. Une variante ne fournit que sa différence : son heuristique et ses successeurs.
 * Un état est un entier ; par défaut c'est une case, numérotée {@code x * height + y}.
 */
abstract class GridSearch implements Pathfinder {

    protected static final int NONE = -1;   // aucun état
    protected static final double SQRT2 = Math.sqrt(2);
    private static final double SAME_COST = 1e-9;   // en dessous de cet écart, deux coûts sont égaux
    // À coût égal, on développe d'abord l'état le plus proche de l'arrivée : l'heuristique est gonflée d'un
    // rien, assez pour départager les ex aequo, trop peu pour allonger le chemin trouvé.
    private static final double TIE_BREAK = 1 + 1e-7;

    // Les huit pas possibles, cardinaux d'abord. L'ordre compte : il décide lequel sort du tas parmi les états
    // de même priorité, donc quel chemin est retenu parmi les ex aequo.
    protected static final int[] DX = {1, -1, 0, 0, 1, 1, -1, -1};
    protected static final int[] DY = {0, 0, 1, -1, 1, -1, 1, -1};

    // Contexte de la recherche en cours : une instance ne mène qu'une recherche à la fois.
    protected GridWorld grid;
    protected int height, goalX, goalY;
    protected double[] bestG;   // meilleur coût connu depuis le départ, par état
    protected int[] parent;     // état précédent sur ce meilleur chemin, NONE pour un état de départ
    protected List<Vec2> explored;   // cases visitées, dans l'ordre : c'est ce que rejoue le pas à pas
    private IndexedMinHeap open;
    private int generated;

    @Override
    public final PathResult find(PathRequest request) {
        long startNanos = System.nanoTime();
        grid = request.grid();
        if (grid.start() == null || grid.goal() == null) {
            return PathResult.failed(name(), "Départ ou arrivée non défini", startNanos);
        }
        height = grid.gridHeight();
        goalX = grid.goalCellX();
        goalY = grid.goalCellY();
        int stateCount = grid.gridWidth() * height * statesPerCell();
        bestG = new double[stateCount];
        parent = new int[stateCount];
        Arrays.fill(bestG, Double.POSITIVE_INFINITY);
        Arrays.fill(parent, NONE);
        open = new IndexedMinHeap(stateCount);
        generated = 0;
        explored = new ArrayList<>();
        int expanded = 0, maxOpen = 0;

        seed(request);
        while (!open.isEmpty()) {
            maxOpen = Math.max(maxOpen, open.size());
            int state = open.extractMin();
            expanded++;
            explored.add(center(state));
            if (cellX(state) == goalX && cellY(state) == goalY) {
                return PathResult.found(name(), finishPath(pathTo(state)), List.of(),
                        explored, expanded, generated, maxOpen, startNanos);
            }
            expand(state);
        }
        return PathResult.failed(name(), "Aucun chemin", explored, expanded, generated, maxOpen, startNanos);
    }

    /** Estimation du coût restant depuis la case (x, y) ; elle ne doit jamais le surestimer. */
    protected abstract double heuristic(int x, int y);

    /** Les voisines à essayer depuis cet état : appelle relax() pour chacune, avec son coût. */
    protected abstract void expand(int state);

    protected int statesPerCell() { return 1; }

    /** Relâche les états de départ. */
    protected void seed(PathRequest request) {
        relax(stateAt(grid.startCellX(), grid.startCellY()), NONE, 0);
    }

    /** Reçoit le chemin tel que les parents le donnent, du départ à l'arrivée ; une variante peut le compléter. */
    protected List<Vec2> finishPath(List<Vec2> path) { return path; }

    /** Un gain plus petit que l'erreur d'arrondi n'en est pas un. */
    protected final boolean improves(int state, double g) {
        return g < bestG[state] - SAME_COST;
    }

    /** Retient {@code from} comme parent de {@code state} si le coût {@code g} améliore le meilleur connu. */
    protected final void relax(int state, int from, double g) {
        if (!improves(state, g)) return;
        bestG[state] = g;
        parent[state] = from;
        double f = g + TIE_BREAK * heuristic(cellX(state), cellY(state));
        if (open.contains(state)) {
            open.decreaseKey(state, f);
        } else {
            open.insert(state, f);
            generated++;
        }
    }

    protected static double stepLength(int dx, int dy) {
        return dx != 0 && dy != 0 ? SQRT2 : 1.0;
    }

    /** Longueur du plus court trajet à 8 directions sur une grille vide : des diagonales, puis tout droit. */
    protected static double octile(int x0, int y0, int x1, int y1) {
        int dx = Math.abs(x0 - x1);
        int dy = Math.abs(y0 - y1);
        return (dx + dy) + (SQRT2 - 2) * Math.min(dx, dy);
    }

    /** Premier état de la case (x, y) ; les {@link #statesPerCell()} états d'une case se suivent. */
    protected final int stateAt(int x, int y) { return (x * height + y) * statesPerCell(); }
    protected final int cellX(int state)      { return state / statesPerCell() / height; }
    protected final int cellY(int state)      { return state / statesPerCell() % height; }
    protected final Vec2 center(int state)    { return Vec2.ofCellCenter(cellX(state), cellY(state)); }

    private List<Vec2> pathTo(int state) {
        List<Vec2> path = new ArrayList<>();
        for (int s = state; s != NONE; s = parent[s]) path.add(center(s));
        Collections.reverse(path);
        return path;
    }
}
