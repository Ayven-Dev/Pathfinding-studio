package com.pathfinding;

import com.pathfinding.core.GridWorld;
import com.pathfinding.core.Vec2;

import java.util.List;
import java.util.Random;
import java.util.TreeSet;

/** Assertions, grilles aléatoires et oracles indépendants du code testé. Aucune dépendance externe. */
public final class TestSupport {

    /** Tolérance des comparaisons de longueurs et d'angles : large devant l'erreur d'arrondi. */
    public static final double EPS = 1e-9;

    /** Deux franchissements de frontière plus proches que cela n'en font qu'un. */
    private static final double SAME_CROSSING = 1e-12;

    private TestSupport() {}

    public static void assertTrue(boolean cond, String message) {
        if (!cond) throw new AssertionError(message);
    }

    public static void assertFalse(boolean cond, String message) {
        if (cond) throw new AssertionError(message);
    }

    public static void assertEquals(Object expected, Object actual, String message) {
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError(message + " : attendu <" + expected + "> mais obtenu <" + actual + ">");
        }
    }

    public static void assertEquals(double expected, double actual, double eps, String message) {
        if (Double.isNaN(actual) || Math.abs(expected - actual) > eps) {
            throw new AssertionError(message + " : attendu " + expected + " +/- " + eps + " mais obtenu " + actual);
        }
    }

    public static void assertThrows(Class<? extends Throwable> type, Runnable r, String message) {
        try {
            r.run();
        } catch (Throwable t) {
            if (type.isInstance(t)) return;
            throw new AssertionError(message + " : exception inattendue : " + t, t);
        }
        throw new AssertionError(message + " : aucune exception levée (attendu " + type.getSimpleName() + ")");
    }

    /** Grille aléatoire avec départ en haut à gauche et arrivée en bas à droite, tous deux libres. */
    public static GridWorld randomGrid(Random rng, int w, int h, double obstacleDensity) {
        GridWorld g = new GridWorld(w, h);
        for (int x = 0; x < w; x++) {
            for (int y = 0; y < h; y++) {
                if (rng.nextDouble() < obstacleDensity) g.setObstacle(x, y, true);
            }
        }
        g.setObstacle(0, 0, false);
        g.setObstacle(w - 1, h - 1, false);
        g.setStart(0, 0);
        g.setGoal(w - 1, h - 1);
        return g;
    }

    /**
     * Oracle de visibilité, indépendant de {@code GridWorld.lineOfSight} : on calcule tous les franchissements
     * de frontière du segment, puis on examine la case au milieu de chaque intervalle. Un segment oblique qui
     * passe par un sommet de case exige en plus que les quatre cases autour de ce sommet soient libres.
     */
    public static boolean segmentIsFreeOracle(GridWorld g, Vec2 a, Vec2 b) {
        double dx = b.x() - a.x(), dy = b.y() - a.y();
        TreeSet<Double> ts = new TreeSet<>();
        ts.add(0.0); ts.add(1.0);
        if (dx != 0) {
            for (int i = (int) Math.floor(Math.min(a.x(), b.x())); i <= Math.ceil(Math.max(a.x(), b.x())); i++) {
                double t = (i - a.x()) / dx;
                if (t > 0 && t < 1) ts.add(t);
            }
        }
        if (dy != 0) {
            for (int j = (int) Math.floor(Math.min(a.y(), b.y())); j <= Math.ceil(Math.max(a.y(), b.y())); j++) {
                double t = (j - a.y()) / dy;
                if (t > 0 && t < 1) ts.add(t);
            }
        }
        boolean axial = dx == 0 || dy == 0;
        Double prev = null;
        for (double t : ts) {
            double x = a.x() + dx * t, y = a.y() + dy * t;
            if (!axial && Math.abs(x - Math.rint(x)) < EPS && Math.abs(y - Math.rint(y)) < EPS) {
                int cx = (int) Math.rint(x), cy = (int) Math.rint(y);
                if (!g.isFreeCell(cx - 1, cy - 1) || !g.isFreeCell(cx, cy - 1)
                        || !g.isFreeCell(cx - 1, cy) || !g.isFreeCell(cx, cy)) return false;
            }
            if (prev != null && t - prev > SAME_CROSSING) {
                double m = (prev + t) / 2;
                if (!g.isFreeCell((int) Math.floor(a.x() + dx * m), (int) Math.floor(a.y() + dy * m))) return false;
            }
            prev = t;
        }
        return g.isFreeCell((int) Math.floor(a.x()), (int) Math.floor(a.y()))
            && g.isFreeCell((int) Math.floor(b.x()), (int) Math.floor(b.y()));
    }

    /** Chaque segment d'une polyligne doit être libre au sens de {@link #segmentIsFreeOracle}. */
    public static void assertPathGeometricallyFree(GridWorld g, List<Vec2> path, String what) {
        for (int i = 1; i < path.size(); i++) {
            assertTrue(segmentIsFreeOracle(g, path.get(i - 1), path.get(i)),
                    what + " : segment " + path.get(i - 1) + " -> " + path.get(i) + " traverse un obstacle");
        }
    }

    /** Cases libres, pas d'une case à la fois, et aucune diagonale ne coupe le coin d'un obstacle. */
    public static void assertValidGridPath(GridWorld g, List<Vec2> path, boolean allowDiagonal, String what) {
        assertTrue(!path.isEmpty(), what + " : chemin vide");
        assertEquals(Vec2.ofCellCenter(g.startCellX(), g.startCellY()), path.get(0), what + " : départ");
        assertEquals(Vec2.ofCellCenter(g.goalCellX(), g.goalCellY()), path.get(path.size() - 1), what + " : arrivée");
        for (int i = 0; i < path.size(); i++) {
            int x = (int) Math.floor(path.get(i).x()), y = (int) Math.floor(path.get(i).y());
            assertTrue(g.isFreeCell(x, y), what + " : case bloquée (" + x + "," + y + ")");
            if (i == 0) continue;
            int px = (int) Math.floor(path.get(i - 1).x()), py = (int) Math.floor(path.get(i - 1).y());
            int dx = Math.abs(x - px), dy = Math.abs(y - py);
            assertTrue(dx <= 1 && dy <= 1 && dx + dy > 0, what + " : pas non unitaire en " + i);
            if (dx == 1 && dy == 1) {
                assertTrue(allowDiagonal, what + " : diagonale interdite en " + i);
                assertTrue(g.isFreeCell(x, py) && g.isFreeCell(px, y),
                        what + " : corner cutting en (" + px + "," + py + ") -> (" + x + "," + y + ")");
            }
        }
    }

    public static double polylineLength(List<Vec2> path) {
        double len = 0;
        for (int i = 1; i < path.size(); i++) len += path.get(i - 1).distance(path.get(i));
        return len;
    }
}
