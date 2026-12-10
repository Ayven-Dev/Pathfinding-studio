package com.pathfinding.algorithms;

import com.pathfinding.algorithms.Dubins.Pose;
import com.pathfinding.core.GridWorld;
import com.pathfinding.core.PathRequest;
import com.pathfinding.core.PathResult;
import com.pathfinding.core.PathResult.TrajectoryState;
import com.pathfinding.core.Vec2;

import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static com.pathfinding.TestSupport.EPS;
import static com.pathfinding.TestSupport.assertEquals;
import static com.pathfinding.TestSupport.assertFalse;
import static com.pathfinding.TestSupport.assertTrue;
import static com.pathfinding.TestSupport.randomGrid;

/** Tout ce qui sort d'Hybrid A* doit être volable avec le rayon de virage demandé. */
public class HybridAStarTest {

    /** Le rayon de virage de référence, en cases. */
    private static final double RADIUS = 2.0;

    // Les limites d'Hybrid A*, recopiées ici : son rayon plancher, et ses tolérances d'arrivée sans raccord.
    private static final double MIN_TURNING_RADIUS = 0.4;
    private static final double GOAL_TOLERANCE = 0.3;
    private static final double GOAL_HEADING_TOLERANCE = Math.toRadians(10);

    public void testStraightFlight() {
        GridWorld grid = openField();
        PathResult result = fly(request(grid, null, null), "ligne droite");
        assertEquals(35.0, result.pathLength(), 1e-6, "longueur = distance");
        assertEquals(0.0, result.totalTurnDegrees(), 1e-6, "aucun virage");
        assertEquals(0.0, lastState(result).position().distance(grid.goal()), 1e-6, "arrivée exacte");
    }

    /** Arriver dans le sens opposé au trajet impose une boucle. */
    public void testGoalHeadingForcesLoop() {
        PathResult result = fly(request(openField(), 0.0, 180.0), "boucle à l'arrivée");
        assertTrue(result.totalTurnDegrees() >= 180 - 1e-6, "au moins un demi-tour : " + result.totalTurnDegrees());
        assertTrue(result.pathLength() > 35 + 2 * RADIUS, "la boucle allonge le trajet : " + result.pathLength());
        // En terrain dégagé, rien ne bat la courbe de Dubins tirée dès le départ.
        Pose start = new Pose(2.5, 12.5, 0), goal = new Pose(37.5, 12.5, Math.PI);
        assertEquals(Dubins.shortest(start, goal, RADIUS).totalLength(), result.pathLength(), 0.1, "vol de Dubins");
    }

    public void testStartHeadingAwayFromGoalForcesUTurn() {
        PathResult result = fly(request(grid(30, 30, 15, 15, 25, 15), 180.0, null), "départ dos à l'arrivée");
        assertTrue(result.totalTurnDegrees() >= 170, "doit faire demi-tour : " + result.totalTurnDegrees());
    }

    /** Le même demi-tour coûte plus de distance à un Asset qui tourne large. */
    public void testWiderRadiusFliesLonger() {
        GridWorld grid = grid(40, 40, 15, 20, 30, 20);
        PathResult tight = fly(new PathRequest(grid, null, 1.0, 180.0, null), "demi-tour, rayon 1");
        PathResult wide = fly(new PathRequest(grid, null, 4.0, 180.0, null), "demi-tour, rayon 4");
        assertTrue(wide.pathLength() > tight.pathLength() + 4,
                "rayon 4 : " + wide.pathLength() + ", rayon 1 : " + tight.pathLength());
    }

    public void testAvoidsObstacles() {
        GridWorld grid = obstacleCourse();
        fly(request(grid, null, null), "obstacles");
        fly(request(grid, null, -90.0), "obstacles, arrivée heading au nord");
    }

    /** Un rayon de virage bien plus petit qu'un mouvement (0,1 case) ne doit pas faire tourner l'Asset en rond. */
    public void testVeryTightTurningRadius() {
        PathResult result = fly(new PathRequest(obstacleCourse(), null, 0.1, 180.0, null), "rayon de 0,1 case");
        assertTrue(result.totalTurnDegrees() < 720, "virages cumulés : " + result.totalTurnDegrees());
    }

    public void testGoesAroundWall() {
        GridWorld grid = openField();
        block(grid, 20, 3, 20, 21);
        PathResult result = fly(request(grid, null, null), "mur");
        assertTrue(result.pathLength() > 40, "détour : " + result.pathLength());
    }

    /**
     * Au fond d'une impasse ouverte vers l'ouest, face à une arrivée située à l'est : partir vers l'arrivée est
     * impossible. Le heading de départ étant libre, l'Asset doit sortir par l'ouest puis faire demi-tour.
     */
    public void testFreeStartHeadingEscapesDeadEnd() {
        GridWorld grid = grid(30, 21, 14, 10, 25, 10);
        block(grid, 8, 9, 15, 9);
        block(grid, 8, 11, 15, 11);
        block(grid, 15, 10, 15, 10);
        PathResult result = fly(request(grid, null, null), "impasse");
        assertEquals(0.0, headingError(result.trajectory().get(0), 180), EPS, "départ vers l'ouest");

        PathResult facingGoal = new HybridAStar().find(request(grid, 0.0, null));
        assertFalse(facingGoal.success(), "heading imposé face au mur : aucun vol possible");
        assertEquals("Aucune trajectoire faisable", facingGoal.failureReason(), "raison");
        assertTrue(facingGoal.nodesExpanded() > 0, "échec constaté en cherchant, pas d'emblée");
    }

    /** Sur des grilles aléatoires, un Asset agile trouve un vol exactement là où A* 8-dir trouve un chemin. */
    public void testRandomGridsAgreeWithAStarOnReachability() {
        Random rng = new Random(9);
        int solved = 0;
        for (int i = 0; i < 15; i++) {
            GridWorld grid = randomGrid(rng, 25, 18, 0.18);
            PathRequest request = new PathRequest(grid, null, MIN_TURNING_RADIUS, null, null);
            if (AStar.eightDir().find(request).success()) {
                fly(request, "grille aléatoire " + i);
                solved++;
            } else {
                assertFalse(new HybridAStar().find(request).success(), "injoignable (grille " + i + ")");
            }
        }
        assertTrue(solved >= 8, "assez de grilles résolues : " + solved);
    }

    /** Une arrivée murée est reconnue avant de chercher : aucune expansion. */
    public void testFailsCleanly() {
        GridWorld walled = grid(20, 20, 2, 10, 18, 10);
        block(walled, 10, 0, 10, 19);
        PathResult result = new HybridAStar().find(request(walled, null, null));
        assertFalse(result.success(), "mur infranchissable");
        assertEquals("Aucune trajectoire faisable", result.failureReason(), "raison");
        assertEquals(0, result.nodesExpanded(), "échec immédiat");

        PathResult unset = new HybridAStar().find(new PathRequest(new GridWorld(5, 5)));
        assertEquals("Départ ou arrivée non défini", unset.failureReason(), "sans départ ni arrivée");
    }

    /** Un mur barre tout raccord direct, et 10 expansions ne suffisent pas à le contourner : la limite arrête. */
    public void testExpansionCap() {
        GridWorld grid = openField();
        block(grid, 20, 3, 20, 21);
        PathResult result = new HybridAStar(10).find(request(grid, null, null));
        assertFalse(result.success(), "limite atteinte");
        assertTrue(result.failureReason().contains("expansions"), "raison : " + result.failureReason());
        assertEquals(10, result.nodesExpanded(), "arrêt à la limite");
        assertTrue(result.explored().size() >= 10, "chaque expansion survole au moins une case");
        for (Vec2 p : result.explored()) assertTrue(grid.isFree(p), "position explorée dans un obstacle : " + p);
    }

    public void testCapabilities() {
        HybridAStar planner = new HybridAStar();
        assertTrue(planner.usesTurningRadius() && !planner.usesTurnLimit(), "capacités");
    }

    /** Planifie le vol demandé et vérifie qu'il est volable. */
    private static PathResult fly(PathRequest request, String what) {
        PathResult result = new HybridAStar().find(request);
        assertFeasible(request, result, what);
        return result;
    }

    /**
     * L'oracle : la trajectoire relie le départ à l'arrivée en respectant les headings imposés, ne tourne jamais
     * plus serré que le rayon demandé, et chacun de ses points s'enchaîne au précédent sans saut ni collision.
     * Toutes les cases qu'elle survole figurent parmi les cases explorées.
     */
    static void assertFeasible(PathRequest request, PathResult result, String what) {
        assertTrue(result.success(), what + " : échec (" + result.failureReason() + ")");
        assertTrue(result.hasTrajectory(), what + " : trajectoire absente");
        GridWorld grid = request.grid();
        double sharpestTurn = 1 / Math.max(MIN_TURNING_RADIUS, request.turningRadius());
        List<TrajectoryState> trajectory = result.trajectory();
        assertEquals(result.path().size(), trajectory.size(), what + " : un point de chemin par état");
        assertJoinsStartToGoal(request, trajectory.get(0), lastState(result), what);
        Set<Vec2> exploredCells = new HashSet<>(result.explored());
        for (int i = 0; i < trajectory.size(); i++) {
            String where = what + " (état " + i + ")";
            TrajectoryState state = trajectory.get(i);
            Vec2 p = state.position();
            assertTrue(exploredCells.contains(Vec2.ofCellCenter((int) Math.floor(p.x()), (int) Math.floor(p.y()))),
                    where + " : case du vol absente des cases explorées");
            assertTrue(Math.abs(state.curvature()) <= sharpestTurn + EPS, where + " : virage trop serré");
            assertTrue(grid.isFree(state.position()), where + " : position dans un obstacle");
            if (i > 0) assertFlyableStep(grid, trajectory.get(i - 1), state, where);
        }
    }

    private static void assertJoinsStartToGoal(PathRequest request, TrajectoryState first, TrajectoryState last,
                                               String what) {
        assertEquals(0.0, first.position().distance(request.grid().start()), EPS, what + " : départ");
        double miss = last.position().distance(request.grid().goal());
        assertTrue(miss <= GOAL_TOLERANCE + EPS, what + " : arrivée à " + miss + " du but");
        if (request.startHeadingDegrees() != null) {
            assertEquals(0.0, headingError(first, request.startHeadingDegrees()), EPS, what + " : heading initial");
        }
        if (request.goalHeadingDegrees() != null) {
            double error = headingError(last, request.goalHeadingDegrees());
            assertTrue(error <= GOAL_HEADING_TOLERANCE + EPS, what + " : heading d'arrivée");
        }
    }

    private static void assertFlyableStep(GridWorld grid, TrajectoryState from, TrajectoryState to, String where) {
        double chord = to.position().distance(from.position());
        assertTrue(chord < 0.5, where + " : saut de " + chord);
        assertTrue(grid.lineOfSight(from.position(), to.position()), where + " : collision");
        // Le long d'un arc, le heading tourne de la courbure multipliée par la distance parcourue.
        double curvature = Math.abs(to.curvature());
        double arc = curvature < EPS ? chord : 2 / curvature * Math.asin(Math.min(1, chord * curvature / 2));
        assertEquals(to.curvature() * arc, Dubins.wrapPi(to.heading() - from.heading()), 1e-6,
                where + " : le heading ne suit pas l'arc");
    }

    private static double headingError(TrajectoryState state, double expectedDegrees) {
        return Math.abs(Dubins.wrapPi(state.heading() - Math.toRadians(expectedDegrees)));
    }

    private static TrajectoryState lastState(PathResult result) {
        return result.trajectory().get(result.trajectory().size() - 1);
    }

    /** Le rayon de référence, avec un heading imposé au départ ou à l'arrivée ; {@code null} le laisse libre. */
    private static PathRequest request(GridWorld grid, Double startDegrees, Double goalDegrees) {
        return new PathRequest(grid, null, RADIUS, startDegrees, goalDegrees);
    }

    private static GridWorld obstacleCourse() {
        GridWorld grid = grid(60, 35, 4, 17, 55, 17);
        block(grid, 15, 8, 21, 19);
        block(grid, 28, 5, 35, 15);
        block(grid, 40, 18, 47, 21);
        block(grid, 40, 22, 43, 29);
        block(grid, 18, 24, 25, 31);
        return grid;
    }

    /** Grille vide de 40 x 25 : 35 cases en ligne droite du départ à l'arrivée. */
    private static GridWorld openField() {
        return grid(40, 25, 2, 12, 37, 12);
    }

    private static GridWorld grid(int width, int height, int startX, int startY, int goalX, int goalY) {
        GridWorld grid = new GridWorld(width, height);
        grid.setStart(startX, startY);
        grid.setGoal(goalX, goalY);
        return grid;
    }

    private static void block(GridWorld grid, int x0, int y0, int x1, int y1) {
        for (int x = x0; x <= x1; x++) {
            for (int y = y0; y <= y1; y++) grid.setObstacle(x, y, true);
        }
    }
}
