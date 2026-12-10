package com.pathfinding.algorithms;

import com.pathfinding.core.GridWorld;
import com.pathfinding.core.PathRequest;
import com.pathfinding.core.PathResult;
import com.pathfinding.core.Pathfinder;
import com.pathfinding.core.TurnLimit;
import com.pathfinding.core.Vec2;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.PriorityQueue;
import java.util.Random;
import java.util.Set;
import java.util.function.DoubleBinaryOperator;

import static com.pathfinding.TestSupport.EPS;
import static com.pathfinding.TestSupport.assertEquals;
import static com.pathfinding.TestSupport.assertFalse;
import static com.pathfinding.TestSupport.assertPathGeometricallyFree;
import static com.pathfinding.TestSupport.assertTrue;
import static com.pathfinding.TestSupport.assertValidGridPath;
import static com.pathfinding.TestSupport.polylineLength;
import static com.pathfinding.TestSupport.randomGrid;

/** La famille A* sur grilles aléatoires, comparée à des oracles naïfs qui ne partagent rien avec le code testé. */
public class GridAlgorithmsTest {

    private static final double SQRT2 = Math.sqrt(2);

    private static List<Pathfinder> allPlanners() {
        return List.of(AStar.fourDir(), AStar.eightDir(), new ThetaStar(), new JumpPointSearch(), new AStarKinetic());
    }

    private static PathResult run(Pathfinder planner, GridWorld grid) {
        return planner.find(new PathRequest(grid));
    }

    private static PathResult runKinetic(GridWorld grid, TurnLimit limit) {
        return new AStarKinetic().find(new PathRequest(grid, limit, PathRequest.DEFAULT_TURNING_RADIUS, null, null));
    }

    /** Oracle : pour chaque case, nombre de pas depuis le départ à 4 directions (parcours en largeur). */
    static double[] bfs4(GridWorld g) {
        int h = g.gridHeight();
        double[] dist = new double[g.gridWidth() * h];
        Arrays.fill(dist, Double.POSITIVE_INFINITY);
        Deque<Integer> queue = new ArrayDeque<>();
        int start = g.startCellX() * h + g.startCellY();
        dist[start] = 0;
        queue.add(start);
        int[] dx = {1, -1, 0, 0}, dy = {0, 0, 1, -1};
        while (!queue.isEmpty()) {
            int cur = queue.poll();
            for (int i = 0; i < 4; i++) {
                int nx = cur / h + dx[i], ny = cur % h + dy[i];
                if (!g.isFreeCell(nx, ny) || dist[nx * h + ny] < Double.POSITIVE_INFINITY) continue;
                dist[nx * h + ny] = dist[cur] + 1;
                queue.add(nx * h + ny);
            }
        }
        return dist;
    }

    /** Oracle : pour chaque case, coût depuis le départ à 8 directions sans coin coupé (Dijkstra). */
    static double[] dijkstra8(GridWorld g) {
        int h = g.gridHeight();
        double[] dist = new double[g.gridWidth() * h];
        Arrays.fill(dist, Double.POSITIVE_INFINITY);
        PriorityQueue<double[]> queue = new PriorityQueue<>((a, b) -> Double.compare(a[0], b[0]));
        int start = g.startCellX() * h + g.startCellY();
        dist[start] = 0;
        queue.add(new double[]{0, start});
        while (!queue.isEmpty()) {
            double[] entry = queue.poll();
            int cur = (int) entry[1];
            if (entry[0] > dist[cur]) continue;
            int cx = cur / h, cy = cur % h;
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    if (dx == 0 && dy == 0) continue;
                    int nx = cx + dx, ny = cy + dy;
                    boolean diagonal = dx != 0 && dy != 0;
                    if (!g.isFreeCell(nx, ny)) continue;
                    if (diagonal && (!g.isFreeCell(nx, cy) || !g.isFreeCell(cx, ny))) continue;
                    double nd = dist[cur] + (diagonal ? SQRT2 : 1);
                    if (nd < dist[nx * h + ny]) {
                        dist[nx * h + ny] = nd;
                        queue.add(new double[]{nd, nx * h + ny});
                    }
                }
            }
        }
        return dist;
    }

    private static double atGoal(double[] dist, GridWorld g) {
        return dist[g.goalCellX() * g.gridHeight() + g.goalCellY()];
    }

    /** L'interface et le benchmark désignent chaque algorithme par son nom : les six doivent être distincts. */
    public void testCatalog() {
        List<String> names = Catalog.ALL.stream().map(algorithm -> algorithm.get().name()).toList();
        assertEquals(List.of("A* (4 directions)", "A* (8 directions)", "Theta*", "Jump Point Search", "A* kinetic",
                "Hybrid A*"), names, "noms du catalogue");
        assertTrue(Catalog.ALL.get(0).get() != Catalog.ALL.get(0).get(), "une instance neuve à chaque appel");
        assertTrue(new AStarKinetic().usesTurnLimit() && !new AStarKinetic().usesTurningRadius(), "A* kinetic");
    }

    /** Sur une grille vide, le départage des ex aequo mène droit au but : une expansion par case du chemin. */
    public void testTieBreakGoesStraightToTheGoal() {
        GridWorld g = new GridWorld(40, 25);
        g.setStart(2, 3);
        g.setGoal(37, 20);
        for (Pathfinder planner : List.of(AStar.fourDir(), AStar.eightDir())) {
            PathResult r = run(planner, g);
            assertEquals(r.path().size(), r.nodesExpanded(), planner.name() + " : expansions");
        }
    }

    public void testAStarFourDirMatchesBfs() {
        Random rng = new Random(1);
        int solved = 0;
        for (int it = 0; it < 150; it++) {
            GridWorld g = randomGrid(rng, 6 + rng.nextInt(20), 6 + rng.nextInt(20), rng.nextDouble() * 0.4);
            double expected = atGoal(bfs4(g), g);
            PathResult r = run(AStar.fourDir(), g);
            assertEquals(expected < Double.POSITIVE_INFINITY, r.success(),
                    "accessibilité A* 4-dir (itération " + it + ")");
            if (!r.success()) continue;
            solved++;
            assertValidGridPath(g, r.path(), false, "A* 4-dir");
            assertEquals(expected, r.pathLength(), EPS, "longueur A* 4-dir (itération " + it + ")");
            assertTrue(r.nodesExpanded() > 0 && r.maxOpenSize() > 0, "compteurs renseignés");
        }
        assertTrue(solved > 40, "assez de grilles résolubles (" + solved + ")");
    }

    /** A* 8-dir, JPS et A* kinetic sans contrainte ont le même modèle de déplacement, donc la même longueur. */
    public void testEightConnectedFamilyAgreesWithDijkstra() {
        Random rng = new Random(2);
        int solved = 0, expandedByAStar = 0, expandedByJps = 0;
        for (int it = 0; it < 300; it++) {
            GridWorld g = randomGrid(rng, 6 + rng.nextInt(24), 6 + rng.nextInt(24), rng.nextDouble() * 0.45);
            double expected = atGoal(dijkstra8(g), g);
            boolean reachable = expected < Double.POSITIVE_INFINITY;
            PathResult a8 = run(AStar.eightDir(), g);
            PathResult jps = run(new JumpPointSearch(), g);
            PathResult kinetic = run(new AStarKinetic(), g);
            for (PathResult r : List.of(a8, jps, kinetic)) {
                String what = r.algorithmName() + " (itération " + it + ")";
                assertEquals(reachable, r.success(), "accessibilité " + what);
                if (!reachable) continue;
                assertValidGridPath(g, r.path(), true, what);
                assertEquals(expected, r.pathLength(), EPS, "longueur " + what);
            }
            if (!reachable) continue;
            solved++;
            expandedByAStar += a8.nodesExpanded();
            expandedByJps += jps.nodesExpanded();
        }
        assertTrue(solved > 80, "assez de grilles résolubles (" + solved + ")");
        assertTrue(expandedByJps < expandedByAStar,
                "JPS développe moins de nœuds qu'A* 8-dir : " + expandedByJps + " contre " + expandedByAStar);
    }

    public void testThetaStarPathsAreFreeAndNoLongerThanAStarEightDir() {
        Random rng = new Random(3);
        int solved = 0;
        for (int it = 0; it < 200; it++) {
            GridWorld g = randomGrid(rng, 6 + rng.nextInt(24), 6 + rng.nextInt(24), rng.nextDouble() * 0.4);
            double a8 = atGoal(dijkstra8(g), g);
            PathResult theta = run(new ThetaStar(), g);
            assertEquals(a8 < Double.POSITIVE_INFINITY, theta.success(),
                    "accessibilité Theta* (itération " + it + ")");
            if (!theta.success()) continue;
            solved++;
            List<Vec2> path = theta.path();
            assertEquals(g.start(), path.get(0), "départ Theta*");
            assertEquals(g.goal(), path.get(path.size() - 1), "arrivée Theta*");
            assertPathGeometricallyFree(g, path, "Theta*");
            assertTrue(theta.pathLength() <= a8 + EPS,
                    "Theta* <= A* 8-dir (itération " + it + " : " + theta.pathLength() + " vs " + a8 + ")");
            assertEquals(polylineLength(path), theta.pathLength(), EPS, "longueur cohérente avec la polyligne");
        }
        assertTrue(solved > 60, "assez de grilles résolubles (" + solved + ")");
    }

    /** Deux obstacles qui se touchent par le coin : le segment direct du départ à l'arrivée passerait entre eux. */
    public void testThetaStarDoesNotCutThroughPinchedCorner() {
        GridWorld g = new GridWorld(5, 5);
        g.setObstacle(2, 1, true);
        g.setObstacle(1, 2, true);
        g.setStart(0, 0);
        g.setGoal(4, 4);
        PathResult theta = run(new ThetaStar(), g);
        assertTrue(theta.success(), "chemin trouvé");
        assertPathGeometricallyFree(g, theta.path(), "Theta* (coin pincé)");
    }

    public void testKineticRespectsTurnLimit() {
        Random rng = new Random(4);
        int solved = 0;
        for (int it = 0; it < 150; it++) {
            GridWorld g = randomGrid(rng, 8 + rng.nextInt(20), 8 + rng.nextInt(20), rng.nextDouble() * 0.3);
            PathResult r = runKinetic(g, new TurnLimit(45, 0.2));
            if (!r.success()) continue;
            solved++;
            assertValidGridPath(g, r.path(), true, "kinetic 45°");
            List<Vec2> p = r.path();
            for (int i = 2; i < p.size(); i++) {
                double before = p.get(i - 1).sub(p.get(i - 2)).heading();
                double after = p.get(i).sub(p.get(i - 1)).heading();
                double turn = Math.abs(Math.toDegrees(Math.atan2(Math.sin(after - before), Math.cos(after - before))));
                assertTrue(turn <= 45 + EPS, "virage de " + turn + "° au pas " + i + " (itération " + it + ")");
            }
        }
        assertTrue(solved > 40, "assez de grilles résolubles (" + solved + ")");
    }

    public void testKineticWithoutTheRightToTurn() {
        GridWorld g = new GridWorld(10, 5);
        g.setStart(0, 2);
        g.setGoal(9, 2);
        PathResult straight = runKinetic(g, new TurnLimit(0, 0));
        assertTrue(straight.success(), "ligne droite possible");
        assertEquals(9.0, straight.pathLength(), EPS, "longueur ligne droite");
        assertEquals(0, straight.turnCount(), "aucun virage");

        // Une arrivée qui n'est sur aucun des huit axes du départ est hors d'atteinte.
        g.setGoal(9, 3);
        PathResult blocked = runKinetic(g, new TurnLimit(0, 0));
        assertFalse(blocked.success(), "arrivée hors des axes");
        assertEquals("Aucun chemin", blocked.failureReason(), "raison d'échec");
    }

    /**
     * A* explore exactement ce que la théorie annonce. Avec g* la vraie distance depuis le départ, h l'heuristique
     * et C* le coût optimal : toute case où g* + h < C* est explorée, aucune où g* + h > C*, et aucune deux fois.
     * Sans chemin, C* est infini : A* explore toute la zone accessible depuis le départ, et rien d'autre.
     */
    public void testAStarExploresExactlyWhatTheoryPredicts() {
        Random rng = new Random(5);
        for (int it = 0; it < 200; it++) {
            GridWorld g = randomGrid(rng, 6 + rng.nextInt(24), 6 + rng.nextInt(24), rng.nextDouble() * 0.4);
            assertExploredAsPredicted(g, AStar.fourDir(), bfs4(g), (dx, dy) -> dx + dy);
            assertExploredAsPredicted(g, AStar.eightDir(), dijkstra8(g),
                    (dx, dy) -> Math.max(dx, dy) + (SQRT2 - 1) * Math.min(dx, dy));
        }
    }

    private static void assertExploredAsPredicted(GridWorld g, Pathfinder planner, double[] fromStart,
                                                  DoubleBinaryOperator heuristic) {
        Set<Vec2> explored = new HashSet<>();
        for (Vec2 cell : run(planner, g).explored()) {
            assertTrue(explored.add(cell), planner.name() + " explore deux fois " + cell);
        }
        double optimal = atGoal(fromStart, g);
        for (int x = 0; x < g.gridWidth(); x++) {
            for (int y = 0; y < g.gridHeight(); y++) {
                double reach = fromStart[x * g.gridHeight() + y];
                double f = reach + heuristic.applyAsDouble(Math.abs(x - g.goalCellX()), Math.abs(y - g.goalCellY()));
                boolean isExplored = explored.contains(Vec2.ofCellCenter(x, y));
                String where = planner.name() + ", case (" + x + "," + y + ")";
                if (f < optimal - EPS) assertTrue(isExplored, where + " : aurait dû être explorée");
                if (f > optimal + EPS || reach == Double.POSITIVE_INFINITY) {
                    assertFalse(isExplored, where + " : explorée à tort");
                }
            }
        }
    }

    /** Pour toute la famille : la trace part du départ, ne contient que des cases libres, finit sur l'arrivée
     *  quand elle est atteinte, et le chemin rendu ne passe que par des cases explorées. */
    public void testExploredTraceIsFaithful() {
        Random rng = new Random(6);
        for (int it = 0; it < 100; it++) {
            GridWorld g = randomGrid(rng, 6 + rng.nextInt(24), 6 + rng.nextInt(24), rng.nextDouble() * 0.35);
            for (Pathfinder planner : allPlanners()) {
                PathResult r = run(planner, g);
                List<Vec2> explored = r.explored();
                String what = planner.name() + " (itération " + it + ")";
                assertEquals(g.start(), explored.get(0), what + " : première case explorée");
                for (Vec2 cell : explored) assertTrue(g.isFree(cell), what + " : case explorée bloquée " + cell);
                // JPS ajoute à la trace les cases que ses sauts survolent sans les développer.
                boolean sweeps = planner instanceof JumpPointSearch;
                assertTrue(sweeps ? explored.size() >= r.nodesExpanded() : explored.size() == r.nodesExpanded(),
                        what + " : une entrée par expansion");
                if (!r.success()) continue;
                assertEquals(g.goal(), explored.get(explored.size() - 1), what + " : dernière case explorée");
                assertTrue(new HashSet<>(explored).containsAll(r.path()), what + " : chemin hors des cases explorées");
            }
        }
    }

    public void testMissingStartOrGoal() {
        GridWorld startOnly = new GridWorld(5, 5);
        startOnly.setStart(0, 0);
        GridWorld goalOnly = new GridWorld(5, 5);
        goalOnly.setGoal(4, 4);
        for (Pathfinder planner : allPlanners()) {
            assertFalse(run(planner, startOnly).success(), planner.name() + " sans arrivée");
            assertFalse(run(planner, goalOnly).success(), planner.name() + " sans départ");
        }
    }

    public void testAdjacentCells() {
        GridWorld g = new GridWorld(5, 5);
        g.setStart(2, 3);
        g.setGoal(2, 2);
        for (Pathfinder planner : allPlanners()) {
            PathResult r = run(planner, g);
            assertTrue(r.success(), planner.name() + " cases voisines");
            assertEquals(1.0, r.pathLength(), EPS, planner.name() + " longueur 1");
        }
    }
}
