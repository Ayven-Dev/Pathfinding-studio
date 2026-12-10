package com.pathfinding.algorithms;

import com.pathfinding.algorithms.Dubins.Pose;
import com.pathfinding.core.GridWorld;
import com.pathfinding.core.PathRequest;
import com.pathfinding.core.PathResult;
import com.pathfinding.core.PathResult.TrajectoryState;
import com.pathfinding.core.Pathfinder;
import com.pathfinding.core.Vec2;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;

/**
 * Hybrid A* : un A* qui ne cherche pas une suite de cases, mais une trajectoire qu'un Asset peut voler.
 *
 * Un état est continu : position (x, y) et heading. L'Asset avance toujours et ne tourne jamais plus serré que
 * son rayon de virage : on passe d'un état au suivant par un court arc de cercle, plus ou moins braqué à gauche
 * ou à droite. Le coût d'un mouvement est sa longueur.
 *
 * Les états ne sont discrétisés (case, tranche de heading) que pour reconnaître ceux déjà visités : la
 * trajectoire rendue reste continue. La recherche se termine par un raccord de Dubins, une courbe calculée
 * directement qui pose l'Asset exactement sur l'arrivée, au heading demandé.
 */
public final class HybridAStar implements Pathfinder {

    // Mouvements. Longueurs en cases, angles en radians.
    private static final double STEP_LENGTH = 1.25;                      // longueur d'un mouvement
    private static final double STEERING_SPACING = Math.toRadians(20);   // écart de heading entre deux braquages
    private static final int MIN_STEERING_LEVELS = 2;                    // braquages de chaque côté, au minimum
    private static final double SAMPLE_STEP = 0.25;                      // écart entre deux points d'un arc
    private static final double MIN_TURNING_RADIUS = 0.4;                // plus serré, un arc ferait demi-tour

    // Départ à heading libre : les headings essayés tour à tour, en degrés d'écart avec la direction de
    // l'arrivée.
    private static final int[] START_HEADING_OFFSETS = {0, 45, -45, 90, -90, 135, -135, 180};

    // États déjà visités : même case, même tranche de heading.
    private static final int HEADING_BINS = 36;
    private static final int CELL_BITS = 20;                   // bits d'une coordonnée de case dans la clé d'un état
    private static final int HEADING_BITS = 6;                 // bits de la tranche de heading
    private static final double SAME_COST = 1e-12;             // en dessous de cet écart, deux coûts sont égaux

    // Coût et heuristique.
    private static final double STEERING_PENALTY = 0.05;       // un virage à fond coûte 5 % de plus
    private static final double HEURISTIC_WEIGHT = 1.3;        // > 1 : va plus droit au but, sans garantir l'optimum
    private static final double OCTILE_BIAS = 1.0 / Math.cos(Math.PI / 8);   // 1,082 : pire détour à 8 directions

    // Arrivée et arrêt.
    private static final double DUBINS_SHOT_RADIUS = 10.0;     // raccord tenté à moins de 10 cases de l'arrivée...
    private static final int DUBINS_SHOT_PERIOD = 50;          // ... et, plus loin, une expansion sur 50
    private static final double GOAL_TOLERANCE = 0.3;          // sans raccord, on accepte d'arriver à 0,3 case...
    private static final double GOAL_HEADING_TOLERANCE = Math.toRadians(10);   // ... et à 10° du heading demandé
    private static final double NEGLIGIBLE = 1e-9;             // en dessous, une longueur vaut zéro
    private static final int DEFAULT_MAX_EXPANSIONS = 300_000;
    private static final String NO_TRAJECTORY = "Aucune trajectoire faisable";

    private final int maxExpansions;

    public HybridAStar() {
        this(DEFAULT_MAX_EXPANSIONS);
    }

    public HybridAStar(int maxExpansions) {
        this.maxExpansions = maxExpansions;
    }

    @Override
    public String name() { return "Hybrid A*"; }

    @Override
    public boolean usesTurningRadius() { return true; }

    @Override
    public PathResult find(PathRequest request) {
        long startNanos = System.nanoTime();
        GridWorld grid = request.grid();
        if (grid.start() == null || grid.goal() == null) {
            return PathResult.failed(name(), "Départ ou arrivée non défini", startNanos);
        }
        return new Search(request, startNanos).run();
    }

    /**
     * Un état atteint et le mouvement qui y mène. {@code key} est l'état discrétisé, {@code cost} le g d'A*
     * (distance volée), {@code priority} le f.
     */
    private record Node(Pose pose, long key, double cost, double priority, Node parent, Move lastMove) {}

    /** Un arc de cercle, ou une ligne droite si la courbure est nulle. */
    private record Move(Pose start, double curvature, double length) {

        Pose poseAt(double distance) { return start.advance(curvature, distance); }

        Pose end() { return poseAt(length); }

        /** Nombre de pas d'au plus {@code SAMPLE_STEP} qui découpent le mouvement. */
        int steps() { return Math.max(1, (int) Math.ceil(length / SAMPLE_STEP)); }
    }

    /** Une fin de vol : l'état d'où l'on rejoint l'arrivée, les segments qui y mènent, la longueur totale. */
    private record Arrival(Node from, List<Move> moves, double cost) {}

    /** Une recherche : la grille, le rayon de virage, les headings imposés, et ce qu'A* retient en chemin. */
    private final class Search {
        private final GridWorld grid;
        private final double radius;                      // le virage le plus serré que l'Asset sait faire
        private final int steeringLevels;                 // nombre de braquages de chaque côté de la ligne droite
        private final Double startHeading, goalHeading;   // en radians ; null quand le heading est libre
        private final long startNanos;
        private final Vec2 goal;
        private final DistanceField distanceField;

        // Les états ne sont pas numérotés de 0 à N : pas de tas indexé ici, mais une file où un état peut
        // figurer plusieurs fois ; isOutdated() écarte les exemplaires périmés à leur sortie.
        private final PriorityQueue<Node> open = new PriorityQueue<>((a, b) -> Double.compare(a.priority, b.priority));
        private final Map<Long, Double> bestCost = new HashMap<>();   // meilleur coût connu par état discrétisé
        private final List<Vec2> explored = new ArrayList<>();        // les cases survolées par la recherche
        private Arrival bestArrival;   // la fin de vol la plus courte trouvée jusqu'ici, null tant qu'il n'y en a pas
        private int expanded, generated, maxOpen;

        Search(PathRequest request, long startNanos) {
            this.grid = request.grid();
            // La recherche ne sait pas représenter un rayon minuscule devant la longueur d'un mouvement.
            this.radius = Math.max(MIN_TURNING_RADIUS, request.turningRadius());
            // Quelques braquages suffisent à un grand rayon. À petit rayon, un mouvement à fond tourne de plus
            // d'un quart de tour : il en faut davantage, sinon l'Asset ne tient un heading qu'en zigzaguant.
            this.steeringLevels = Math.max(MIN_STEERING_LEVELS,
                    (int) Math.ceil(STEP_LENGTH / radius / STEERING_SPACING));
            this.startHeading = radians(request.startHeadingDegrees());
            this.goalHeading = radians(request.goalHeadingDegrees());
            this.startNanos = startNanos;
            this.goal = grid.goal();
            this.distanceField = new DistanceField(grid);
        }

        PathResult run() {
            // Une arrivée murée est hors d'atteinte quel que soit le vol : inutile de chercher.
            if (Double.isInfinite(distanceField.distanceFrom(grid.start()))) return failed(NO_TRAJECTORY);

            // Un départ sans issue finit par vider la file : on repart alors au heading de départ suivant, en
            // gardant les états déjà visités.
            for (double heading : startHeadings()) {
                push(startNode(heading));
                while (!open.isEmpty()) {
                    Node current = open.poll();
                    if (isOutdated(current)) continue;
                    // Plus rien en file ne promet mieux que le meilleur raccord trouvé : c'est lui la réponse.
                    if (bestArrival != null && bestArrival.cost <= current.priority) return found(bestArrival);
                    expanded++;
                    markExplored(current);

                    tryDubinsShot(current);
                    if (isCloseEnoughToGoal(current)) return found(new Arrival(current, List.of(), current.cost));
                    if (expanded >= maxExpansions) break;
                    expand(current);
                }
                if (bestArrival != null) return found(bestArrival);
                if (expanded >= maxExpansions) {
                    return failed("Limite de " + maxExpansions + " expansions atteinte");
                }
            }
            return failed(NO_TRAJECTORY);
        }

        /**
         * Le heading de départ imposé ; sinon face à l'arrivée d'abord, puis en s'en écartant peu à peu.
         * Le premier heading qui aboutit est gardé.
         */
        private List<Double> startHeadings() {
            if (startHeading != null) return List.of(startHeading);
            double towardGoal = goal.sub(grid.start()).heading();
            List<Double> headings = new ArrayList<>();
            for (int offset : START_HEADING_OFFSETS) headings.add(towardGoal + Math.toRadians(offset));
            return headings;
        }

        /** Les mouvements depuis un état : un par braquage, du plus serré à gauche au plus serré à droite. */
        private void expand(Node from) {
            for (int level = -steeringLevels; level <= steeringLevels; level++) {
                double steering = (double) level / steeringLevels;   // fraction du virage le plus serré
                Move move = new Move(from.pose, steering / radius, STEP_LENGTH);
                Pose pose = move.end();
                // La distance volée, à peine majorée : à longueur presque égale, le vol le plus lisse gagne.
                double cost = from.cost + STEP_LENGTH * (1 + STEERING_PENALTY * Math.abs(steering));
                long key = key(pose);
                Double best = bestCost.get(key);
                if (best != null && cost >= best - SAME_COST) continue;   // état déjà atteint pour moins cher
                if (!isFree(move)) continue;
                push(new Node(pose, key, cost, cost + heuristic(pose), from, move));
            }
        }

        /** Note les cases survolées pour atteindre un état : celles du mouvement qui y mène. */
        private void markExplored(Node node) {
            if (node.lastMove == null) markCell(node.pose.position());   // l'état de départ
            else markCells(node.lastMove);
        }

        /** Les cases survolées par un mouvement, relevées à chacun de ses points. */
        private void markCells(Move move) {
            for (int i = 1; i <= move.steps(); i++) markCell(move.poseAt(move.length * i / move.steps()).position());
        }

        private void markCell(Vec2 point) {
            Vec2 cell = Vec2.ofCellCenter((int) Math.floor(point.x()), (int) Math.floor(point.y()));
            if (explored.isEmpty() || !cell.equals(explored.get(explored.size() - 1))) explored.add(cell);
        }

        /** Un arc est libre si les cordes qui relient ses points ne touchent aucun obstacle. */
        private boolean isFree(Move move) {
            int steps = move.steps();
            Vec2 previous = move.start.position();
            for (int i = 1; i <= steps; i++) {
                Vec2 point = move.poseAt(move.length * i / steps).position();
                if (!grid.lineOfSight(previous, point)) return false;
                previous = point;
            }
            return true;
        }

        /**
         * Distance restante, estimée par la plus longue de trois : le vol d'oiseau, le contournement des obstacles
         * et, si le heading d'arrivée est imposé, la courbe de Dubins.
         */
        private double heuristic(Pose pose) {
            Vec2 position = pose.position();
            // Compté en pas de grille entre centres de cases, le contournement dépasse la distance réelle : au
            // pire du facteur OCTILE_BIAS, plus une diagonale de case. On retire ce biais, car une heuristique
            // qui surestime écarte de bons chemins.
            double aroundObstacles = distanceField.distanceFrom(position) / OCTILE_BIAS - GridSearch.SQRT2;
            double distance = Math.max(position.distance(goal), aroundObstacles);
            if (goalHeading != null) {
                Pose goalPose = new Pose(goal.x(), goal.y(), goalHeading);
                distance = Math.max(distance, Dubins.shortest(pose, goalPose, radius).totalLength());
            }
            return HEURISTIC_WEIGHT * distance;
        }

        /**
         * Raccord de Dubins : finir le vol d'un trait, par la plus courte courbe qui mène à l'arrivée. Il est
         * tenté près de l'arrivée et, plus loin, de temps en temps. Un raccord libre n'arrête pas la recherche :
         * on retient le plus court, qu'un état encore en file peut battre.
         */
        private void tryDubinsShot(Node from) {
            boolean nearGoal = from.pose.position().distance(goal) <= DUBINS_SHOT_RADIUS;
            boolean periodicTry = expanded % DUBINS_SHOT_PERIOD == 1;   // dès la première expansion
            if (!nearGoal && !periodicTry) return;

            for (double heading : arrivalHeadings(from)) {
                Pose goalPose = new Pose(goal.x(), goal.y(), heading);
                Dubins.Path path = Dubins.shortest(from.pose, goalPose, radius);
                double cost = from.cost + path.totalLength();
                if (bestArrival != null && cost >= bestArrival.cost) continue;
                List<Move> moves = flyAlong(path);
                if (moves != null) bestArrival = new Arrival(from, moves, cost);
            }
        }

        /** Sans heading imposé, on vise l'arrivée dans la direction où on la voit, ou au heading actuel. */
        private List<Double> arrivalHeadings(Node from) {
            if (goalHeading != null) return List.of(goalHeading);
            List<Double> headings = new ArrayList<>();
            Vec2 position = from.pose.position();
            if (position.distance(goal) > NEGLIGIBLE) headings.add(goal.sub(position).heading());   // sinon on y est
            headings.add(from.pose.heading());
            return headings;
        }

        /** Les segments du chemin, ou {@code null} si l'un d'eux touche un obstacle. */
        private List<Move> flyAlong(Dubins.Path path) {
            List<Move> moves = new ArrayList<>();
            Pose pose = path.start();
            for (int i = 0; i < path.lengths().length; i++) {
                Move segment = new Move(pose, path.curvatures()[i], path.lengths()[i]);
                pose = segment.end();
                if (segment.length <= NEGLIGIBLE) continue;   // segment absent de ce chemin
                if (!isFree(segment)) return null;
                moves.add(segment);
            }
            return moves;
        }

        /** L'arrivée sans raccord, quand les obstacles l'empêchent : assez près, et presque au heading demandé. */
        private boolean isCloseEnoughToGoal(Node node) {
            boolean headingOk = goalHeading == null
                    || Math.abs(Dubins.wrapPi(node.pose.heading() - goalHeading)) <= GOAL_HEADING_TOLERANCE;
            return node.pose.position().distance(goal) <= GOAL_TOLERANCE && headingOk;
        }

        private Node startNode(double heading) {
            Pose pose = new Pose(grid.start().x(), grid.start().y(), heading);
            return new Node(pose, key(pose), 0, heuristic(pose), null, null);
        }

        private void push(Node node) {
            bestCost.put(node.key, node.cost);
            open.add(node);
            generated++;
            maxOpen = Math.max(maxOpen, open.size());
        }

        /** Vrai si, depuis son entrée dans la file, le même état a été atteint pour moins cher. */
        private boolean isOutdated(Node node) {
            return node.cost > bestCost.get(node.key) + SAME_COST;
        }

        /** L'état discrétisé dans un seul entier : la case en x, la case en y, puis la tranche de heading. */
        private long key(Pose pose) {
            long cellMask = (1L << CELL_BITS) - 1;
            long cellX = (long) Math.floor(pose.x()) & cellMask;
            long cellY = (long) Math.floor(pose.y()) & cellMask;
            long headingBin = (long) Math.floor(Dubins.mod2pi(pose.heading()) / Dubins.TWO_PI * HEADING_BINS)
                    % HEADING_BINS;   // mod2pi peut rendre 2 pi tout rond
            return ((cellX << CELL_BITS) | cellY) << HEADING_BITS | headingBin;
        }

        private PathResult found(Arrival arrival) {
            arrival.moves.forEach(this::markCells);   // le raccord retenu fait partie de ce que la recherche a survolé
            Deque<Move> moves = new ArrayDeque<>(arrival.moves);
            for (Node node = arrival.from; node.parent != null; node = node.parent) moves.addFirst(node.lastMove);
            List<TrajectoryState> trajectory = toTrajectory(moves);
            List<Vec2> path = trajectory.stream().map(TrajectoryState::position).toList();
            return PathResult.found(name(), path, trajectory, explored, expanded, generated, maxOpen, startNanos);
        }

        private PathResult failed(String reason) {
            return PathResult.failed(name(), reason, explored, expanded, generated, maxOpen, startNanos);
        }
    }

    private static Double radians(Double degrees) {
        return degrees == null ? null : Math.toRadians(degrees);
    }

    /** Passe des mouvements à la trajectoire : un point tous les {@code SAMPLE_STEP} le long de chaque arc. */
    private static List<TrajectoryState> toTrajectory(Iterable<Move> moves) {
        List<TrajectoryState> trajectory = new ArrayList<>();
        for (Move move : moves) {
            int steps = move.steps();
            // Le premier point d'un mouvement est le dernier du précédent : on ne le répète pas.
            for (int i = trajectory.isEmpty() ? 0 : 1; i <= steps; i++) {
                Pose pose = move.poseAt(move.length * i / steps);
                trajectory.add(new TrajectoryState(pose.position(), pose.heading(), move.curvature));
            }
        }
        return trajectory;
    }
}
