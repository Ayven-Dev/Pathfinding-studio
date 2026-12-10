package com.pathfinding.ui;

import com.pathfinding.core.Benchmark;
import com.pathfinding.core.PathResult;
import com.pathfinding.ui.Widgets.Card;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.ToDoubleFunction;

/** La carte Résultats : le détail d'une exécution ou le tableau d'un benchmark, en texte à chasse fixe. */
final class ResultsCard extends Card {

    private static final String RULE = "─".repeat(36) + '\n';   // la largeur de la carte, sans défilement

    private final JTextArea text = new JTextArea();

    ResultsCard() {
        setLayout(new BorderLayout(0, Theme.PADDING_SM));

        JLabel title = new JLabel("Résultats");
        title.setFont(Theme.FONT_TITLE);
        add(title, BorderLayout.NORTH);

        text.setFont(Theme.FONT_MONO);
        text.setEditable(false);
        text.setBackground(Theme.BG_SUBTLE);
        text.setForeground(Theme.TEXT_PRIMARY);
        text.setBorder(Theme.padding(Theme.PADDING_SM));

        JScrollPane scroll = new JScrollPane(text);
        scroll.setBorder(BorderFactory.createLineBorder(Theme.BORDER));
        scroll.setPreferredSize(new Dimension(0, Theme.RESULTS_HEIGHT));
        add(scroll, BorderLayout.CENTER);
    }

    void clear() { text.setText(""); }

    void showRun(PathResult r) {
        StringBuilder sb = new StringBuilder("Run : " + r.algorithmName() + '\n' + RULE);
        if (r.success()) {
            sb.append(String.format("  temps          : %8.3f ms\n", r.elapsedMillis()));
            sb.append(String.format("  expansions     : %8d\n", r.nodesExpanded()));
            sb.append(String.format("  nœuds générés  : %8d\n", r.nodesGenerated()));
            sb.append(String.format("  open max       : %8d\n", r.maxOpenSize()));
            sb.append(String.format("  longueur       : %8.2f\n", r.pathLength()));
            // Une trajectoire tourne en continu : compter ses virages compterait ses points d'échantillonnage.
            String turns = r.hasTrajectory() ? "" : " / " + r.turnCount() + " virages";
            sb.append(String.format("  virages totaux : %7.1f°%s\n", r.totalTurnDegrees(), turns));
            sb.append(String.format("  points         : %8d\n", r.path().size()));
            if (r.hasTrajectory()) sb.append(String.format("  rayon min volé : %8s\n", tightestRadius(r)));
        } else {
            sb.append("Échec : ").append(r.failureReason()).append('\n');
        }
        show(sb);
    }

    /** Le rayon du virage le plus serré de la trajectoire, en cases ; infini pour un vol en ligne droite. */
    private static String tightestRadius(PathResult r) {
        double sharpest = r.trajectory().stream().mapToDouble(s -> Math.abs(s.curvature())).max().orElse(0);
        return sharpest == 0 ? "∞" : String.format("%.2f", 1 / sharpest);
    }

    void showBenchmark(Map<String, Benchmark.Result> results) {
        Benchmark.Result any = results.values().iterator().next();
        StringBuilder sb = new StringBuilder("Benchmark : " + any.runs() + " runs mesurés / algorithme");
        if (any.warmupRuns() > 0) sb.append(" (+ ").append(any.warmupRuns()).append(" run d'échauffement écarté)");
        sb.append('\n').append(Benchmark.formatTable(results)).append('\n');

        List<Benchmark.Result> successes = results.values().stream().filter(r -> r.last().success()).toList();
        appendBest(sb, "Le + rapide          : ", successes, Benchmark.Result::avgMillis);
        appendBest(sb, "Le - d'expansions    : ", successes, r -> r.last().nodesExpanded());
        appendBest(sb, "Le chemin + court    : ", successes, r -> r.last().pathLength());
        appendBest(sb, "Le chemin + lisse    : ", successes, r -> r.last().totalTurnDegrees());
        show(sb);
    }

    /** Nomme l'algorithme dont le critère est le plus bas ; n'écrit rien si aucun n'a trouvé de chemin. */
    private static void appendBest(StringBuilder sb, String label, List<Benchmark.Result> successes,
                                   ToDoubleFunction<Benchmark.Result> criterion) {
        successes.stream().min(Comparator.comparingDouble(criterion))
                .ifPresent(best -> sb.append(label).append(best.algorithmName()).append('\n'));
    }

    private void show(StringBuilder sb) {
        text.setText(sb.toString());
        text.setCaretPosition(0);
    }
}
