package com.pathfinding.core;

import com.pathfinding.core.GridWorld.CellType;

import java.util.Random;

import static com.pathfinding.TestSupport.assertEquals;
import static com.pathfinding.TestSupport.assertFalse;
import static com.pathfinding.TestSupport.assertThrows;
import static com.pathfinding.TestSupport.assertTrue;
import static com.pathfinding.TestSupport.segmentIsFreeOracle;

/** La grille : pose des marqueurs, copie, et surtout la ligne de vue, comparée à un oracle géométrique. */
public class GridWorldTest {

    public void testRejectsNonPositiveSize() {
        assertThrows(IllegalArgumentException.class, () -> new GridWorld(0, 5), "largeur 0");
        assertThrows(IllegalArgumentException.class, () -> new GridWorld(5, -1), "hauteur négative");
    }

    public void testObstacleOverridesMarkers() {
        GridWorld g = new GridWorld(5, 5);
        g.setStart(1, 1);
        g.setObstacle(1, 1, true);
        assertEquals(-1, g.startCellX(), "le départ disparaît sous un obstacle");
        assertEquals(CellType.OBSTACLE, g.cellAt(1, 1), "case obstacle");
        assertFalse(g.isFreeCell(1, 1), "non libre");
        g.setStart(1, 1);
        assertEquals(-1, g.startCellX(), "on ne pose pas un départ sur un obstacle");
    }

    /** Poser le départ sur l'arrivée (ou l'inverse) retire l'autre marqueur, sans incohérence. */
    public void testStartAndGoalCannotShareACell() {
        GridWorld g = new GridWorld(5, 5);
        g.setGoal(2, 2);
        g.setStart(2, 2);
        assertEquals(-1, g.goalCellX(), "l'arrivée est retirée");
        assertEquals(CellType.START, g.cellAt(2, 2), "la case porte le départ");
        g.setGoal(4, 4);
        assertEquals(2, g.startCellX(), "le départ est conservé");
        assertEquals(CellType.START, g.cellAt(2, 2), "le départ reste visible après déplacement de l'arrivée");
        assertEquals(CellType.GOAL, g.cellAt(4, 4), "nouvelle arrivée");

        g.setStart(4, 4);
        assertEquals(-1, g.goalCellX(), "symétrique : l'arrivée est retirée");
        assertEquals(CellType.EMPTY, g.cellAt(2, 2), "ancienne case de départ libérée");
    }

    public void testClearObstaclesKeepsMarkers() {
        GridWorld g = new GridWorld(4, 4);
        g.setStart(0, 0); g.setGoal(3, 3); g.setObstacle(1, 1, true);
        g.clearObstacles();
        assertTrue(g.isFreeCell(1, 1), "obstacle retiré");
        assertEquals(0, g.startCellX(), "départ conservé");
        g.clearAll();
        assertEquals(-1, g.startCellX(), "tout effacé");
        assertTrue(g.start() == null && g.goal() == null, "start()/goal() null");
    }

    public void testCopyIsIndependent() {
        GridWorld g = new GridWorld(4, 4);
        g.setStart(0, 0); g.setGoal(3, 3); g.setObstacle(1, 2, true);
        GridWorld c = g.copy();
        g.setObstacle(2, 2, true);
        g.setStart(1, 0);
        assertTrue(c.isFreeCell(2, 2), "la copie ne voit pas les modifications ultérieures");
        assertFalse(c.isFreeCell(1, 2), "la copie a bien les obstacles d'origine");
        assertEquals(0, c.startCellX(), "départ copié");
        assertEquals(3, c.goalCellX(), "arrivée copiée");
    }

    public void testIsFreeOutOfBounds() {
        GridWorld g = new GridWorld(3, 3);
        assertFalse(g.isFree(new Vec2(-0.1, 1)), "x négatif");
        assertFalse(g.isFree(new Vec2(1, 3.0)), "y = hauteur");
        assertTrue(g.isFree(new Vec2(2.99, 2.99)), "dernière case");
    }

    public void testLineOfSightOpenAndBlocked() {
        GridWorld g = new GridWorld(10, 10);
        assertTrue(g.lineOfSight(new Vec2(0.5, 0.5), new Vec2(9.5, 9.5)), "diagonale libre");
        assertTrue(g.lineOfSight(new Vec2(0.5, 3.5), new Vec2(9.5, 3.5)), "ligne libre");
        assertTrue(g.lineOfSight(new Vec2(2.5, 2.5), new Vec2(2.5, 2.5)), "point sur lui-même");
        for (int y = 0; y < 10; y++) g.setObstacle(5, y, true);
        assertFalse(g.lineOfSight(new Vec2(0.5, 3.5), new Vec2(9.5, 3.5)), "mur vertical");
        assertFalse(g.lineOfSight(new Vec2(0.5, 0.5), new Vec2(9.5, 9.5)), "mur sur la diagonale");
        assertFalse(g.lineOfSight(new Vec2(-1, 3.5), new Vec2(2.5, 3.5)), "extrémité hors limites");
    }

    /**
     * Le cas qui échappe à un Bresenham : la droite de (0.5, 0.5) à (4.5, 1.5) traverse la case (2, 1), qu'un
     * parcours de centre à centre saute.
     */
    public void testLineOfSightChecksEveryCrossedCell() {
        GridWorld g = new GridWorld(5, 5);
        g.setObstacle(2, 1, true);
        assertFalse(g.lineOfSight(new Vec2(0.5, 0.5), new Vec2(4.5, 1.5)), "segment traversant (2,1)");
        assertFalse(g.lineOfSight(new Vec2(4.5, 1.5), new Vec2(0.5, 0.5)), "sens inverse");
    }

    /** Passage exact par un coin pincé entre deux obstacles diagonaux : interdit. */
    public void testLineOfSightRefusesPinchedCorner() {
        GridWorld g = new GridWorld(5, 5);
        g.setObstacle(2, 1, true);
        g.setObstacle(1, 2, true);
        assertFalse(g.lineOfSight(new Vec2(0.5, 0.5), new Vec2(4.5, 4.5)), "coin pincé en (2,2)");
        assertFalse(g.lineOfSight(new Vec2(1.5, 1.5), new Vec2(2.5, 2.5)), "pas diagonal pincé");
        // Un seul des deux côtés bloqué suffit à interdire, comme pour un pas diagonal d'A*.
        g.setObstacle(1, 2, false);
        assertFalse(g.lineOfSight(new Vec2(1.5, 1.5), new Vec2(2.5, 2.5)), "un seul côté bloqué");
        g.setObstacle(2, 1, false);
        assertTrue(g.lineOfSight(new Vec2(1.5, 1.5), new Vec2(2.5, 2.5)), "coin libre");
    }

    /** Sur des grilles aléatoires, lineOfSight doit coïncider avec l'oracle géométrique et être symétrique. */
    public void testLineOfSightAgreesWithGeometricOracle() {
        Random rng = new Random(2024);
        int w = 12, h = 9;
        int checked = 0, free = 0;
        for (int it = 0; it < 6000; it++) {
            GridWorld g = new GridWorld(w, h);
            for (int x = 0; x < w; x++) {
                for (int y = 0; y < h; y++) {
                    if (rng.nextDouble() < 0.25) g.setObstacle(x, y, true);
                }
            }
            Vec2 a, b;
            switch (rng.nextInt(3)) {
                case 0 -> {   // coordonnées entières : passages par des coins
                    a = new Vec2(rng.nextInt(w), rng.nextInt(h));
                    b = new Vec2(rng.nextInt(w), rng.nextInt(h));
                }
                case 1 -> {   // centres de cases : le cas Theta*
                    a = Vec2.ofCellCenter(rng.nextInt(w), rng.nextInt(h));
                    b = Vec2.ofCellCenter(rng.nextInt(w), rng.nextInt(h));
                }
                default -> {  // points quelconques : le cas Hybrid A*
                    a = new Vec2(rng.nextDouble() * w, rng.nextDouble() * h);
                    b = new Vec2(rng.nextDouble() * w, rng.nextDouble() * h);
                }
            }
            boolean expected = segmentIsFreeOracle(g, a, b);
            boolean actual = g.lineOfSight(a, b);
            assertEquals(expected, actual, "lineOfSight " + a + " -> " + b + " (itération " + it + ")");
            assertEquals(actual, g.lineOfSight(b, a), "symétrie " + a + " <-> " + b + " (itération " + it + ")");
            checked++;
            if (actual) free++;
        }
        assertTrue(free > 100 && free < checked - 100,
                "l'échantillon couvre les deux issues (" + free + "/" + checked + ")");
    }
}
