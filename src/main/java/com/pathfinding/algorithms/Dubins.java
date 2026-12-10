package com.pathfinding.algorithms;

import com.pathfinding.core.Vec2;

/**
 * Courbes de Dubins : le plus court chemin entre deux poses (position et heading) pour un mobile qui avance
 * toujours et ne peut pas tourner plus serré qu'un rayon {@code R}. Ce chemin est toujours l'un de six motifs
 * de trois segments, faits d'arcs de rayon {@code R} (L : le heading augmente, R : il diminue) et de droites (S) :
 * LSL, RSR, LSR, RSL, RLR, LRL.
 */
final class Dubins {

    static final double TWO_PI = 2 * Math.PI;
    private static final double NEGLIGIBLE = 1e-12;   // en dessous, une courbure ou une distance vaut zéro
    private static final String[] TYPES = {"LSL", "RSR", "LSR", "RSL", "RLR", "LRL"};

    private Dubins() {}

    /** Position et heading en radians : 0 vers les x croissants, pi/2 vers les y croissants. */
    record Pose(double x, double y, double heading) {

        Vec2 position() { return new Vec2(x, y); }

        /** La pose atteinte après {@code distance} cases sur un arc de courbure signée (0 = tout droit). */
        Pose advance(double curvature, double distance) {
            if (Math.abs(curvature) < NEGLIGIBLE) {
                return new Pose(x + distance * Math.cos(heading), y + distance * Math.sin(heading), heading);
            }
            double newHeading = heading + curvature * distance;
            return new Pose(x + (Math.sin(newHeading) - Math.sin(heading)) / curvature,
                            y - (Math.cos(newHeading) - Math.cos(heading)) / curvature,
                            newHeading);
        }
    }

    /** Trois segments enchaînés depuis {@code start}, chacun avec sa courbure (1/R, -1/R ou 0) et sa longueur. */
    record Path(String type, Pose start, double[] curvatures, double[] lengths) {

        double totalLength() { return lengths[0] + lengths[1] + lengths[2]; }
    }

    /** Le plus court des six motifs. Il en existe toujours au moins un : LSL et RSR relient n'importe quelles poses. */
    static Path shortest(Pose from, Pose to, double radius) {
        // Les formules travaillent dans un repère normalisé : distances divisées par R, headings mesurés par
        // rapport à la direction qui va du départ à l'arrivée.
        double dx = to.x() - from.x(), dy = to.y() - from.y();
        double distance = Math.hypot(dx, dy);
        double d = distance / radius;
        double phi = distance < NEGLIGIBLE ? 0.0 : Math.atan2(dy, dx);
        double alpha = mod2pi(from.heading() - phi);
        double beta  = mod2pi(to.heading() - phi);

        Path best = null;
        for (String type : TYPES) {
            double[] tpq = solve(type, alpha, beta, d);
            if (tpq == null) continue;
            double[] curvatures = {curvature(type.charAt(0), radius), curvature(type.charAt(1), radius),
                                   curvature(type.charAt(2), radius)};
            double[] lengths = {tpq[0] * radius, tpq[1] * radius, tpq[2] * radius};
            Path path = new Path(type, from, curvatures, lengths);
            if (best == null || path.totalLength() < best.totalLength()) best = path;
        }
        return best;
    }

    private static double curvature(char segment, double radius) {
        return segment == 'L' ? 1.0 / radius : (segment == 'R' ? -1.0 / radius : 0.0);
    }

    /**
     * Longueurs normalisées (t, p, q) des trois segments du motif, ou {@code null} s'il n'existe pas pour ces
     * poses. Formules de Shkel et Lumelsky.
     */
    private static double[] solve(String type, double alpha, double beta, double d) {
        double sa = Math.sin(alpha), ca = Math.cos(alpha);
        double sb = Math.sin(beta),  cb = Math.cos(beta);
        double cab = Math.cos(alpha - beta);
        switch (type) {
            case "LSL": {
                double pSq = 2 + d * d - 2 * cab + 2 * d * (sa - sb);
                double tmp = Math.atan2(cb - ca, d + sa - sb);
                return new double[]{mod2pi(-alpha + tmp), Math.sqrt(Math.max(0, pSq)), mod2pi(beta - tmp)};
            }
            case "RSR": {
                double pSq = 2 + d * d - 2 * cab + 2 * d * (sb - sa);
                double tmp = Math.atan2(ca - cb, d - sa + sb);
                return new double[]{mod2pi(alpha - tmp), Math.sqrt(Math.max(0, pSq)), mod2pi(-beta + tmp)};
            }
            case "LSR": {
                double pSq = -2 + d * d + 2 * cab + 2 * d * (sa + sb);
                if (pSq < 0) return null;
                double p = Math.sqrt(pSq);
                double tmp = Math.atan2(-ca - cb, d + sa + sb) - Math.atan2(-2.0, p);
                return new double[]{mod2pi(-alpha + tmp), p, mod2pi(-mod2pi(beta) + tmp)};
            }
            case "RSL": {
                double pSq = d * d - 2 + 2 * cab - 2 * d * (sa + sb);
                if (pSq < 0) return null;
                double p = Math.sqrt(pSq);
                double tmp = Math.atan2(ca + cb, d - sa - sb) - Math.atan2(2.0, p);
                return new double[]{mod2pi(alpha - tmp), p, mod2pi(beta - tmp)};
            }
            case "RLR": {
                double cosP = (6 - d * d + 2 * cab + 2 * d * (sa - sb)) / 8;
                if (Math.abs(cosP) > 1) return null;
                double p = mod2pi(TWO_PI - Math.acos(cosP));
                double t = mod2pi(alpha - Math.atan2(ca - cb, d - sa + sb) + mod2pi(p / 2));
                return new double[]{t, p, mod2pi(alpha - beta - t + mod2pi(p))};
            }
            case "LRL": {
                double cosP = (6 - d * d + 2 * cab + 2 * d * (sb - sa)) / 8;
                if (Math.abs(cosP) > 1) return null;
                double p = mod2pi(TWO_PI - Math.acos(cosP));
                double t = mod2pi(-alpha - Math.atan2(ca - cb, d + sa - sb) + p / 2);
                return new double[]{t, p, mod2pi(mod2pi(beta) - alpha - t + mod2pi(p))};
            }
            default:
                throw new IllegalArgumentException(type);
        }
    }

    /** Ramène un angle entre 0 et 2 pi. Un angle à peine négatif s'arrondit à 2 pi tout rond. */
    static double mod2pi(double a) {
        double r = a % TWO_PI;
        if (r < 0) r += TWO_PI;
        return r;
    }

    /** Ramène un angle entre -pi (inclus) et pi (exclu). */
    static double wrapPi(double a) {
        double r = mod2pi(a);
        return r >= Math.PI ? r - TWO_PI : r;
    }
}
