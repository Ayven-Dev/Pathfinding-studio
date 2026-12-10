package com.pathfinding.core;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Lance chaque algorithme plusieurs fois sur la même requête et résume les temps de calcul. */
public final class Benchmark {

    // Une ligne du tableau : le nom, le succès, quatre temps, trois compteurs, la longueur et les virages.
    private static final String HEADER_FORMAT = "%-18s %4s %8s %8s %8s %8s %8s %8s %8s %8s %8s";
    private static final String ROW_FORMAT = "%-18s %4s %8.3f %8.3f %8.3f %8.3f %8d %8d %8d %8.2f %8.1f";

    /** Temps sur les {@code runs} mesurés, et résultat du dernier d'entre eux (chemin, compteurs). */
    public record Result(String algorithmName, int runs, int warmupRuns,
                         double avgMillis, double minMillis, double maxMillis, double stdDevMillis,
                         PathResult last) {}

    private Benchmark() {}

    /** Le premier run sert d'échauffement à la JVM : il est écarté dès qu'il en reste un autre à mesurer. */
    public static Map<String, Result> run(List<Pathfinder> algorithms, int runs, PathRequest request) {
        if (runs < 1) throw new IllegalArgumentException("runs >= 1");
        int warmup = runs > 1 ? 1 : 0;
        int measured = runs - warmup;
        Map<String, Result> results = new LinkedHashMap<>();
        for (Pathfinder algorithm : algorithms) {
            double sum = 0, sumSq = 0, min = Double.POSITIVE_INFINITY, max = 0;
            PathResult last = null;
            for (int i = 0; i < runs; i++) {
                last = algorithm.find(request);
                if (i < warmup) continue;
                double ms = last.elapsedMillis();
                sum += ms;
                sumSq += ms * ms;
                min = Math.min(min, ms);
                max = Math.max(max, ms);
            }
            double avg = sum / measured;
            double stdDev = Math.sqrt(Math.max(0, sumSq / measured - avg * avg));
            results.put(algorithm.name(),
                    new Result(algorithm.name(), measured, warmup, avg, min, max, stdDev, last));
        }
        return results;
    }

    public static String formatTable(Map<String, Result> results) {
        String header = String.format(HEADER_FORMAT, "Algorithme", "OK", "avg ms", "min ms", "max ms", "σ ms",
                "expand", "gen", "openMx", "long.", "tour°");
        StringBuilder sb = new StringBuilder(header).append('\n');
        sb.append("-".repeat(header.length())).append('\n');
        for (Result r : results.values()) {
            PathResult last = r.last();
            sb.append(String.format(ROW_FORMAT, r.algorithmName(), last.success() ? "oui" : "non",
                    r.avgMillis(), r.minMillis(), r.maxMillis(), r.stdDevMillis(),
                    last.nodesExpanded(), last.nodesGenerated(), last.maxOpenSize(),
                    last.pathLength(), last.totalTurnDegrees())).append('\n');
        }
        return sb.toString();
    }
}
