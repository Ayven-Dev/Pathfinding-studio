package com.pathfinding.algorithms;

import com.pathfinding.algorithms.Dubins.Path;
import com.pathfinding.algorithms.Dubins.Pose;
import com.pathfinding.core.GridWorld;
import com.pathfinding.core.Vec2;

import java.util.HashSet;
import java.util.NoSuchElementException;
import java.util.PriorityQueue;
import java.util.Random;
import java.util.Set;

import static com.pathfinding.TestSupport.EPS;
import static com.pathfinding.TestSupport.assertEquals;
import static com.pathfinding.TestSupport.assertFalse;
import static com.pathfinding.TestSupport.assertThrows;
import static com.pathfinding.TestSupport.assertTrue;

/** Les briques des algorithmes, une à une : courbes de Dubins, tas indexé, champ de distance. */
public class StructuresTest {

    public void testDubinsStraightLineWhenAligned() {
        Path path = Dubins.shortest(new Pose(0, 0, 0), new Pose(10, 0, 0), 2.0);
        assertEquals(10.0, path.totalLength(), EPS, "longueur = distance");
        assertReaches(new Pose(10, 0, 0), path, EPS, "ligne droite");
    }

    /** Arriver 2R plus haut dans le sens opposé : un demi-cercle de rayon R. */
    public void testDubinsUTurn() {
        double radius = 1.5;
        Pose goal = new Pose(0, 2 * radius, Math.PI);
        Path path = Dubins.shortest(new Pose(0, 0, 0), goal, radius);
        assertEquals(Math.PI * radius, path.totalLength(), EPS, "demi-cercle de rayon R");
        assertReaches(goal, path, EPS, "demi-tour");
    }

    public void testDubinsReachesGoalPoseOnRandomInputs() {
        Random rng = new Random(3);
        Set<String> typesSeen = new HashSet<>();
        for (int i = 0; i < 20000; i++) {
            Pose start = randomPose(rng, -10, 10);
            Pose goal = randomPose(rng, -10, 10);
            double radius = 0.3 + rng.nextDouble() * 5;
            Path path = Dubins.shortest(start, goal, radius);
            String what = path.type() + ", itération " + i;
            typesSeen.add(path.type());
            assertReaches(goal, path, 1e-7, what);
            double straight = Math.hypot(goal.x() - start.x(), goal.y() - start.y());
            assertTrue(path.totalLength() >= straight - EPS, "jamais plus court que la ligne droite (" + what + ")");
            for (int segment = 0; segment < 3; segment++) {
                double curvature = Math.abs(path.curvatures()[segment]);
                assertTrue(curvature < 1e-12 || Math.abs(curvature - 1 / radius) < 1e-12,
                        "courbure nulle ou de rayon R (" + what + ")");
                assertTrue(path.lengths()[segment] >= -1e-12, "longueurs positives (" + what + ")");
            }
        }
        assertEquals(6, typesSeen.size(), "les six motifs apparaissent : " + typesSeen);
    }

    /** Parcourir le chemin à l'envers (poses échangées et retournées) donne la même longueur. */
    public void testDubinsReversalSymmetry() {
        Random rng = new Random(4);
        for (int i = 0; i < 2000; i++) {
            Pose start = randomPose(rng, 0, 10);
            Pose goal = randomPose(rng, 0, 10);
            double radius = 0.5 + rng.nextDouble() * 3;
            double forward = Dubins.shortest(start, goal, radius).totalLength();
            double backward = Dubins.shortest(
                    new Pose(goal.x(), goal.y(), goal.heading() + Math.PI),
                    new Pose(start.x(), start.y(), start.heading() + Math.PI), radius).totalLength();
            assertEquals(forward, backward, 1e-7, "symétrie (itération " + i + ")");
        }
    }

    public void testAngleHelpers() {
        assertEquals(0.0, Dubins.mod2pi(4 * Math.PI), 1e-12, "mod2pi(4 pi)");
        assertEquals(Math.PI / 2, Dubins.mod2pi(-3 * Math.PI / 2), 1e-12, "mod2pi négatif");
        assertEquals(-Math.PI / 2, Dubins.wrapPi(3 * Math.PI / 2), 1e-12, "wrapPi");
    }

    private static Pose randomPose(Random rng, double min, double max) {
        double side = max - min;
        return new Pose(min + rng.nextDouble() * side, min + rng.nextDouble() * side, rng.nextDouble() * 2 * Math.PI);
    }

    /** En enchaînant ses trois segments, le chemin doit aboutir sur la pose visée. */
    private static void assertReaches(Pose goal, Path path, double eps, String what) {
        Pose end = path.start();
        for (int i = 0; i < 3; i++) end = end.advance(path.curvatures()[i], path.lengths()[i]);
        assertEquals(goal.x(), end.x(), eps, "x final (" + what + ")");
        assertEquals(goal.y(), end.y(), eps, "y final (" + what + ")");
        assertEquals(0.0, Math.abs(Dubins.wrapPi(end.heading() - goal.heading())), eps, "heading final (" + what + ")");
    }

    public void testHeapExtractsInKeyOrder() {
        IndexedMinHeap h = new IndexedMinHeap(10);
        h.insert(3, 5.0); h.insert(7, 1.0); h.insert(1, 3.0); h.insert(9, 0.5);
        assertEquals(4, h.size(), "taille");
        assertEquals(9, h.extractMin(), "min 1");
        assertEquals(7, h.extractMin(), "min 2");
        assertEquals(1, h.extractMin(), "min 3");
        assertEquals(3, h.extractMin(), "min 4");
        assertTrue(h.isEmpty(), "vide");
    }

    public void testHeapDecreaseKeyReorders() {
        IndexedMinHeap h = new IndexedMinHeap(5);
        h.insert(0, 10); h.insert(1, 20); h.insert(2, 30);
        h.decreaseKey(2, 5);
        assertEquals(2, h.extractMin(), "le nœud remonté sort en premier");
        assertFalse(h.contains(2), "plus présent après extraction");
    }

    public void testHeapGuards() {
        IndexedMinHeap h = new IndexedMinHeap(3);
        assertThrows(NoSuchElementException.class, h::extractMin, "extractMin sur tas vide");
        h.insert(1, 1.0);
        assertThrows(IllegalStateException.class, () -> h.insert(1, 0.5), "double insertion");
        assertThrows(IllegalArgumentException.class, () -> new IndexedMinHeap(0), "capacité nulle");
    }

    /** Comparaison avec java.util.PriorityQueue sur une séquence aléatoire d'opérations. */
    public void testHeapMatchesReferenceQueue() {
        Random rng = new Random(7);
        int n = 500;
        IndexedMinHeap h = new IndexedMinHeap(n);
        double[] key = new double[n];
        PriorityQueue<Integer> ref = new PriorityQueue<>((a, b) -> Double.compare(key[a], key[b]));
        for (int op = 0; op < 20000; op++) {
            int node = rng.nextInt(n);
            int kind = rng.nextInt(3);
            if (kind == 0 && !h.contains(node)) {
                key[node] = rng.nextDouble() * 100;
                h.insert(node, key[node]);
                ref.add(node);
            } else if (kind == 1 && h.contains(node)) {
                double nk = key[node] - rng.nextDouble() * 10;
                ref.remove(node);
                key[node] = nk;
                h.decreaseKey(node, nk);
                ref.add(node);
            } else if (kind == 2 && !h.isEmpty()) {
                int got = h.extractMin();
                int exp = ref.poll();
                assertEquals(key[exp], key[got], 0, "clef minimale (op " + op + ")");
                if (got != exp) {   // égalité de clefs : les deux sont acceptables
                    ref.remove(got);
                    ref.add(exp);
                }
            }
            assertEquals(ref.size(), h.size(), "tailles identiques (op " + op + ")");
        }
    }

    public void testDistanceFieldGoesAroundWalls() {
        GridWorld grid = new GridWorld(10, 5);
        for (int y = 0; y < 4; y++) grid.setObstacle(5, y, true);   // mur, passage en y = 4
        grid.setGoal(9, 0);
        DistanceField field = new DistanceField(grid);
        assertEquals(0.0, field.distanceFrom(Vec2.ofCellCenter(9, 0)), 1e-12, "arrivée");
        assertEquals(1.0, field.distanceFrom(Vec2.ofCellCenter(8, 0)), 1e-12, "voisin");
        assertEquals(Math.sqrt(2), field.distanceFrom(Vec2.ofCellCenter(8, 1)), 1e-12, "diagonale");
        double aroundWall = field.distanceFrom(Vec2.ofCellCenter(0, 0));
        assertTrue(aroundWall > 9 && aroundWall < 20, "contournement du mur : " + aroundWall);
        assertTrue(Double.isInfinite(field.distanceFrom(Vec2.ofCellCenter(5, 0))), "obstacle inaccessible");
    }

    /** La distance du champ dépasse le plus court chemin réel d'au plus 8,2 % plus une diagonale de case. */
    public void testDistanceFieldOctileBiasIsBounded() {
        GridWorld grid = new GridWorld(20, 10);
        for (int y = 0; y < 8; y++) { grid.setObstacle(9, y, true); grid.setObstacle(10, y, true); }
        grid.setGoal(18, 5);
        Vec2 goal = grid.goal(), from = Vec2.ofCellCenter(2, 5), overTheWall = new Vec2(10, 9);
        double around = new DistanceField(grid).distanceFrom(from);
        assertTrue(around > 16, "le mur oblige un détour : " + around);
        double geometric = from.distance(overTheWall) + overTheWall.distance(goal);
        double octileBias = 1 / Math.cos(Math.PI / 8);
        assertTrue(around <= geometric * octileBias + Math.sqrt(2) + EPS,
                "biais octile borné (" + around + " vs " + geometric + ")");
        assertTrue(around / octileBias - Math.sqrt(2) <= geometric + EPS, "borne inférieure après correction");
    }
}
