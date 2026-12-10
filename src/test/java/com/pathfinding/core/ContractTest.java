package com.pathfinding.core;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static com.pathfinding.TestSupport.EPS;
import static com.pathfinding.TestSupport.assertEquals;
import static com.pathfinding.TestSupport.assertFalse;
import static com.pathfinding.TestSupport.assertThrows;
import static com.pathfinding.TestSupport.assertTrue;

/** Le contrat entre l'interface et les algorithmes : requête, résultat, réglages, benchmark. */
public class ContractTest {

    private static PathResult along(Vec2... points) {
        return PathResult.found("test", List.of(points), List.of(), List.of(), 0, 0, 0, System.nanoTime());
    }

    public void testGeometryOfStraightLine() {
        PathResult r = along(new Vec2(0, 0), new Vec2(3, 0), new Vec2(6, 0));
        assertEquals(6.0, r.pathLength(), EPS, "longueur");
        assertEquals(0, r.turnCount(), "aucun virage sur une droite");
        assertEquals(0.0, r.totalTurnDegrees(), EPS, "degrés cumulés");
    }

    public void testGeometryCountsTurns() {
        PathResult r = along(new Vec2(0, 0), new Vec2(1, 0), new Vec2(1, 1), new Vec2(0, 1));
        assertEquals(3.0, r.pathLength(), EPS, "longueur");
        assertEquals(2, r.turnCount(), "deux virages à 90°");
        assertEquals(180.0, r.totalTurnDegrees(), EPS, "degrés cumulés");
    }

    public void testDuplicatedPointIsNotATurn() {
        PathResult r = along(new Vec2(0, 0), new Vec2(0, 2), new Vec2(0, 2), new Vec2(0, 4));
        assertEquals(4.0, r.pathLength(), EPS, "longueur");
        assertEquals(0, r.turnCount(), "pas de virage malgré le point dupliqué");
    }

    public void testSinglePointHasNoLength() {
        assertEquals(0.0, along(new Vec2(1, 1)).pathLength(), 0, "longueur nulle");
    }

    public void testFailedResultIsEmpty() {
        PathResult r = PathResult.failed("test", "raison", System.nanoTime());
        assertFalse(r.success(), "échec");
        assertEquals("raison", r.failureReason(), "raison");
        assertTrue(r.path().isEmpty() && r.explored().isEmpty() && !r.hasTrajectory(), "listes vides");
    }

    public void testRequestDefaults() {
        GridWorld grid = new GridWorld(3, 3);
        PathRequest r = new PathRequest(grid);
        assertEquals(PathRequest.DEFAULT_TURNING_RADIUS, r.turningRadius(), 0, "rayon de virage par défaut");
        assertTrue(r.turnLimit() == TurnLimit.NONE, "virages libres par défaut");
        assertTrue(r.startHeadingDegrees() == null && r.goalHeadingDegrees() == null, "headings libres par défaut");
        assertThrows(IllegalArgumentException.class, () -> new PathRequest(null), "grille requise");
        assertThrows(IllegalArgumentException.class, () -> new PathRequest(grid, null, 2, Double.NaN, null), "NaN");
    }

    public void testTurningRadiusValidation() {
        GridWorld grid = new GridWorld(3, 3);
        new PathRequest(grid, null, 0.1, null, null);
        for (double invalid : new double[] {0, -1, Double.NaN, Double.POSITIVE_INFINITY}) {
            assertThrows(IllegalArgumentException.class,
                    () -> new PathRequest(grid, null, invalid, null, null), "rayon " + invalid);
        }
    }

    public void testTurnLimitValidation() {
        new TurnLimit(0, 0);
        new TurnLimit(180, 0);
        assertThrows(IllegalArgumentException.class, () -> new TurnLimit(-1, 0), "angle < 0");
        assertThrows(IllegalArgumentException.class, () -> new TurnLimit(181, 0), "angle > 180");
        assertThrows(IllegalArgumentException.class, () -> new TurnLimit(45, -0.1), "poids < 0");
        assertThrows(IllegalArgumentException.class, () -> new TurnLimit(Double.NaN, 0), "angle NaN");
        assertThrows(IllegalArgumentException.class, () -> new TurnLimit(45, Double.NaN), "poids NaN");
    }

    /** Faux algorithme : compte ses appels et rend toujours le même trajet. */
    private static Pathfinder fake(String name, AtomicInteger calls) {
        return new Pathfinder() {
            @Override public String name() { return name; }
            @Override public PathResult find(PathRequest request) {
                calls.incrementAndGet();
                return PathResult.found(name, List.of(new Vec2(0, 0), new Vec2(4, 0)), List.of(), List.of(),
                        1, 1, 1, System.nanoTime());
            }
        };
    }

    public void testBenchmarkDiscardsTheWarmupRun() {
        PathRequest request = new PathRequest(new GridWorld(3, 3));
        AtomicInteger calls = new AtomicInteger();
        Benchmark.Result r = Benchmark.run(List.of(fake("compteur", calls)), 5, request).get("compteur");
        assertEquals(5, calls.get(), "5 exécutions");
        assertEquals(4, r.runs(), "4 runs mesurés");
        assertEquals(1, r.warmupRuns(), "1 run d'échauffement");
        assertTrue(r.last().success() && r.last().pathLength() == 4, "résultat du dernier run");
        assertTrue(r.minMillis() <= r.avgMillis() && r.avgMillis() <= r.maxMillis(), "min <= moyenne <= max");

        r = Benchmark.run(List.of(fake("compteur", calls)), 1, request).get("compteur");
        assertEquals(1, r.runs(), "un seul run : rien n'est écarté");
        assertEquals(0, r.warmupRuns(), "pas d'échauffement");

        assertThrows(IllegalArgumentException.class, () -> Benchmark.run(List.of(), 0, request), "runs = 0");
    }

    public void testBenchmarkKeepsOrderAndFormatsATable() {
        AtomicInteger calls = new AtomicInteger();
        Map<String, Benchmark.Result> results = Benchmark.run(
                List.of(fake("second", calls), fake("premier", calls)), 2, new PathRequest(new GridWorld(3, 3)));
        assertEquals("[second, premier]", results.keySet().toString(), "ordre de la liste");
        String table = Benchmark.formatTable(results);
        assertTrue(table.contains("Algorithme") && table.contains("premier"), "tableau formaté");
        assertEquals(4, table.split("\n").length, "en-tête + séparateur + 2 lignes");
    }
}
