package com.pathfinding.ui;

import com.pathfinding.algorithms.Catalog;
import com.pathfinding.core.Benchmark;
import com.pathfinding.core.GridWorld;
import com.pathfinding.core.PathRequest;
import com.pathfinding.core.PathResult;
import com.pathfinding.core.Pathfinder;
import com.pathfinding.core.TurnLimit;
import com.pathfinding.ui.GridCanvas.EditMode;
import com.pathfinding.ui.Widgets.Card;
import com.pathfinding.ui.Widgets.PillButton;
import com.pathfinding.ui.Widgets.SegmentedControl;
import com.pathfinding.ui.Widgets.SidebarSection;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSlider;
import javax.swing.JSpinner;
import javax.swing.JSplitPane;
import javax.swing.ScrollPaneConstants;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingConstants;
import javax.swing.SwingWorker;
import javax.swing.Timer;
import javax.swing.WindowConstants;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * La fenêtre de l'application : le canevas de la grille à gauche, la barre latérale de réglages à droite
 * et la carte de résultats en dessous. C'est elle qui lance les algorithmes, en arrière-plan.
 */
public final class EditorFrame extends JFrame {

    private static final int DEFAULT_GRID_WIDTH = 40;
    private static final int DEFAULT_GRID_HEIGHT = 25;
    private static final int MIN_GRID_SIZE = 5;
    private static final int MAX_GRID_SIZE = 500;
    private static final int MARKER_INSET = 20;   // départ et arrivée à un vingtième de la largeur de leur bord

    private static final int TURN_TICK_DEGREES = 45;     // A* kinetic ne tourne que par crans de 45°
    private static final int TURN_COST_STEPS = 100;      // le curseur du coût de virage compte en centièmes
    private static final int DEFAULT_TURN_COST = 5;

    private static final int DEFAULT_BENCHMARK_RUNS = 5;
    private static final int MAX_BENCHMARK_RUNS = 1000;

    // Rejeu pas à pas : durées en millisecondes.
    private static final int REPLAY_DURATION = 6000;
    private static final int REPLAY_MIN_DELAY = 20;
    private static final int REPLAY_MAX_DELAY = 150;
    private static final int REPLAY_FRAMES = REPLAY_DURATION / REPLAY_MIN_DELAY;

    private GridWorld world = newWorld(DEFAULT_GRID_WIDTH, DEFAULT_GRID_HEIGHT);
    private final JLabel status = new JLabel(" ");
    private final GridCanvas canvas = new GridCanvas(world, this::showStatus);
    private final ResultsCard results = new ResultsCard();

    private final JComboBox<String> algorithmChoice =
            new JComboBox<>(Catalog.ALL.stream().map(algorithm -> algorithm.get().name()).toArray(String[]::new));
    private final JSlider maxTurn = new JSlider(0, (int) TurnLimit.MAX_DEGREES, (int) TurnLimit.MAX_DEGREES);
    private final JSlider turnCost = new JSlider(0, TURN_COST_STEPS, DEFAULT_TURN_COST);
    private final SidebarSection turnSection = buildTurnSection();
    private final TurningRadiusPanel flightSection = new TurningRadiusPanel(this::updateHeadingArrows);
    private final JSpinner benchmarkRuns =
            new JSpinner(new SpinnerNumberModel(DEFAULT_BENCHMARK_RUNS, 1, MAX_BENCHMARK_RUNS, 1));
    private final PillButton runButton =
            new PillButton("Lancer", PillButton.Style.PRIMARY, this::runSelectedAlgorithm);
    private final PillButton benchmarkButton =
            new PillButton("Benchmark tous", PillButton.Style.SECONDARY, this::runBenchmark);
    private final JSlider step = new JSlider(0, 0, 0);
    private final JLabel stepInfo = new JLabel("Étape 0 / 0");
    private final Timer replay = new Timer(REPLAY_MIN_DELAY, e -> advanceReplay());

    public EditorFrame() {
        super("Pathfinding Studio");
        setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);

        JPanel content = new JPanel(new BorderLayout(Theme.PADDING_MD, Theme.PADDING_MD));
        content.setBorder(Theme.padding(Theme.PADDING_MD));
        content.add(buildTopBar(), BorderLayout.NORTH);
        content.add(Widgets.split(JSplitPane.HORIZONTAL_SPLIT, buildCanvasCard(), buildSidebar()), BorderLayout.CENTER);
        setContentPane(content);

        algorithmChoice.addActionListener(e -> showSettingsOfSelectedAlgorithm());
        showSettingsOfSelectedAlgorithm();

        setSize(Theme.windowSize());
        setMinimumSize(Theme.windowMinimumSize());
        setLocationRelativeTo(null);
    }

    private JComponent buildTopBar() {
        JLabel title = new JLabel(getTitle(), SwingConstants.CENTER);
        title.setFont(Theme.FONT_TITLE);
        status.setFont(Theme.FONT_CAPTION);
        status.setForeground(Theme.TEXT_SECONDARY);

        JPanel bar = new JPanel(new BorderLayout());
        bar.setOpaque(false);
        bar.add(title, BorderLayout.CENTER);
        bar.add(status, BorderLayout.EAST);
        return bar;
    }

    private JComponent buildCanvasCard() {
        JScrollPane scroll = new JScrollPane(canvas);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        Card card = new Card();
        card.setLayout(new BorderLayout());
        card.add(scroll, BorderLayout.CENTER);
        card.setMinimumSize(new Dimension(Theme.CANVAS_MIN_WIDTH, 0));
        return card;
    }

    /**
     * Les réglages en haut, qui défilent si la place manque, et la carte de résultats en bas. Une poignée les
     * sépare, une autre sépare la barre latérale de la grille : on donne à chaque panneau la taille qu'on veut.
     */
    private JComponent buildSidebar() {
        Card settings = new Card();
        settings.setLayout(new BoxLayout(settings, BoxLayout.Y_AXIS));
        settings.add(buildEditSection());
        settings.add(buildGridSection());
        settings.add(buildCleanupSection());
        settings.add(new SidebarSection("Algorithme").row(algorithmChoice));
        settings.add(turnSection);
        settings.add(flightSection);
        settings.add(buildRunSection());
        settings.add(buildReplaySection());
        settings.add(Box.createVerticalGlue());

        JScrollPane scroll = new JScrollPane(settings, ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED,
                ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);

        scroll.setMinimumSize(new Dimension(0, Theme.PANEL_MIN_HEIGHT));
        results.setMinimumSize(new Dimension(0, Theme.PANEL_MIN_HEIGHT));

        JSplitPane sidebar = Widgets.split(JSplitPane.VERTICAL_SPLIT, scroll, results);
        sidebar.setPreferredSize(new Dimension(Theme.sidebarWidth(), 0));
        sidebar.setMinimumSize(new Dimension(Theme.SIDEBAR_MIN_WIDTH, 0));
        return sidebar;
    }

    private SidebarSection buildEditSection() {
        // Les segments sont dans l'ordre des valeurs de EditMode : l'indice du segment désigne le mode.
        SegmentedControl mode = new SegmentedControl(List.of("Départ", "Arrivée", "Obstacle", "Effacer"),
                EditMode.OBSTACLE.ordinal(), index -> canvas.setEditMode(EditMode.values()[index]));
        return new SidebarSection("Édition").row(mode);
    }

    private SidebarSection buildGridSection() {
        JSpinner width = new JSpinner(new SpinnerNumberModel(world.gridWidth(), MIN_GRID_SIZE, MAX_GRID_SIZE, 1));
        JSpinner height = new JSpinner(new SpinnerNumberModel(world.gridHeight(), MIN_GRID_SIZE, MAX_GRID_SIZE, 1));
        JPanel size = new JPanel(new GridLayout(1, 4, Theme.ROW_GAP, 0));
        size.setOpaque(false);
        size.add(new JLabel("L"));
        size.add(width);
        size.add(new JLabel("H"));
        size.add(height);

        JSlider zoom = new JSlider(GridCanvas.MIN_CELL_SIZE, GridCanvas.MAX_CELL_SIZE, canvas.cellSize());
        zoom.addChangeListener(e -> canvas.setCellSize(zoom.getValue()));

        JCheckBox showExplored = new JCheckBox("Afficher les cases parcourues");
        showExplored.setToolTipText(
                "Cases visitées par la recherche, plus foncées si elles l'ont été plusieurs fois.");
        showExplored.addActionListener(e -> canvas.setShowExplored(showExplored.isSelected()));

        return new SidebarSection("Grille & affichage")
                .row(size)
                .row(new PillButton("Redimensionner", PillButton.Style.SECONDARY,
                        () -> resizeGrid((int) width.getValue(), (int) height.getValue())))
                .row(new JLabel("Zoom"))
                .row(zoom)
                .row(showExplored);
    }

    private SidebarSection buildCleanupSection() {
        return new SidebarSection("Nettoyage")
                .row(new PillButton("Effacer obstacles", PillButton.Style.SECONDARY, () -> {
                    world.clearObstacles();
                    showOnCanvas(null);
                }))
                .row(new PillButton("Tout effacer", PillButton.Style.SECONDARY, () -> {
                    world.clearAll();
                    showOnCanvas(null);
                }));
    }

    private SidebarSection buildTurnSection() {
        maxTurn.setMajorTickSpacing(TURN_TICK_DEGREES);
        maxTurn.setPaintTicks(true);
        maxTurn.setSnapToTicks(true);
        return new SidebarSection("Virages")
                .row(new JLabel("Angle max par pas (°), 180 = libre"))
                .row(maxTurn)
                .row(new JLabel("Poids du coût de virage (× 0.01)"))
                .row(turnCost);
    }

    private SidebarSection buildRunSection() {
        JPanel runs = new JPanel(new BorderLayout(Theme.PADDING_SM, 0));
        runs.setOpaque(false);
        runs.add(new JLabel("Runs"), BorderLayout.WEST);
        runs.add(benchmarkRuns, BorderLayout.CENTER);
        return new SidebarSection("Exécution")
                .row(runButton)
                .gap()
                .row(runs)
                .row(benchmarkButton);
    }

    /** Le pas à pas rejoue la dernière recherche : le curseur choisit combien de cases explorées sont montrées. */
    private SidebarSection buildReplaySection() {
        step.addChangeListener(e -> {
            if (step.getValueIsAdjusting()) replay.stop();   // l'utilisateur reprend la main sur le rejeu
            canvas.showSteps(step.getValue());
            stepInfo.setText("Étape " + step.getValue() + " / " + step.getMaximum());
        });
        stepInfo.setFont(Theme.FONT_CAPTION);
        stepInfo.setForeground(Theme.TEXT_SECONDARY);
        return new SidebarSection("Pas à pas")
                .row(new PillButton("Rejouer la recherche", PillButton.Style.SECONDARY, this::startReplay))
                .row(step)
                .row(stepInfo);
    }

    /** Un rejeu dure quelques secondes : une petite recherche avance case par case, une grande par bonds. */
    private void startReplay() {
        int delay = REPLAY_DURATION / Math.max(1, step.getMaximum());
        replay.setDelay(Math.clamp(delay, REPLAY_MIN_DELAY, REPLAY_MAX_DELAY));
        step.setValue(0);
        replay.start();
    }

    private void advanceReplay() {
        step.setValue(step.getValue() + Math.max(1, step.getMaximum() / REPLAY_FRAMES));
        if (step.getValue() == step.getMaximum()) replay.stop();
    }

    /** Affiche un résultat en entier ({@code null} pour n'en afficher aucun) et cale le pas à pas sur sa fin. */
    private void showOnCanvas(PathResult result) {
        replay.stop();
        canvas.showResult(result);
        step.setMaximum(result == null ? 0 : result.explored().size());
        step.setValue(step.getMaximum());
    }

    /** Grille vide, avec un départ et une arrivée à mi-hauteur, face à face près des bords gauche et droit. */
    private static GridWorld newWorld(int width, int height) {
        GridWorld world = new GridWorld(width, height);
        int inset = width / MARKER_INSET;
        world.setStart(inset, height / 2);
        world.setGoal(width - 1 - inset, height / 2);
        return world;
    }

    private void resizeGrid(int width, int height) {
        world = newWorld(width, height);
        canvas.setWorld(world);
        showOnCanvas(null);
        results.clear();
    }

    /** Chaque algorithme ne lit que certains réglages : seules les sections qui le concernent sont affichées. */
    private void showSettingsOfSelectedAlgorithm() {
        Pathfinder algorithm = newSelectedAlgorithm();
        turnSection.setVisible(algorithm.usesTurnLimit());
        flightSection.setVisible(algorithm.usesTurningRadius());
        updateHeadingArrows();
    }

    private void updateHeadingArrows() {
        boolean shown = flightSection.isVisible();
        canvas.setHeadings(shown ? flightSection.startHeading() : null, shown ? flightSection.goalHeading() : null);
    }

    /** Une instance neuve à chaque appel : pour une exécution, ou seulement pour lire son nom et ses capacités. */
    private Pathfinder newSelectedAlgorithm() {
        return Catalog.ALL.get(algorithmChoice.getSelectedIndex()).get();
    }

    private void runSelectedAlgorithm() {
        Pathfinder algorithm = newSelectedAlgorithm();
        runInBackground("Exécution " + algorithm.name() + "…", algorithm::find, result -> {
            showOnCanvas(result);
            results.showRun(result);
            showStatus(summary(result));
        });
    }

    private void runBenchmark() {
        int runs = (int) benchmarkRuns.getValue();
        List<Pathfinder> algorithms = Catalog.ALL.stream().map(Supplier::get).toList();
        runInBackground("Benchmark · " + runs + " runs/algo…",
                request -> Benchmark.run(algorithms, runs, request),
                byName -> {
                    results.showBenchmark(byName);
                    showOnCanvas(byName.get(newSelectedAlgorithm().name()).last());
                    showStatus("Benchmark terminé (" + byName.size() + " algos).");
                });
    }

    /**
     * Exécute {@code search} hors du thread d'affichage, puis remet son résultat à {@code display}.
     * Les deux lanceurs restent bloqués pendant le calcul : deux recherches simultanées afficheraient
     * leurs résultats dans un ordre imprévisible.
     */
    private <T> void runInBackground(String announcement, Function<PathRequest, T> search, Consumer<T> display) {
        if (world.start() == null || world.goal() == null) {
            JOptionPane.showMessageDialog(this, "Place un départ et une arrivée.", "Manque",
                    JOptionPane.WARNING_MESSAGE);
            return;
        }
        // La recherche lit une copie de la grille : l'utilisateur peut continuer à dessiner pendant le calcul.
        PathRequest request = new PathRequest(world.copy(), turnLimit(), flightSection.turningRadius(),
                flightSection.startHeading(), flightSection.goalHeading());
        showStatus(announcement);
        setLaunchersEnabled(false);
        new SwingWorker<T, Void>() {
            @Override protected T doInBackground() {
                return search.apply(request);
            }
            @Override protected void done() {
                setLaunchersEnabled(true);
                try {
                    display.accept(get());
                } catch (Exception e) {
                    JOptionPane.showMessageDialog(EditorFrame.this, e.toString(), "Erreur",
                            JOptionPane.ERROR_MESSAGE);
                }
            }
        }.execute();
    }

    private void setLaunchersEnabled(boolean enabled) {
        runButton.setEnabled(enabled);
        benchmarkButton.setEnabled(enabled);
    }

    private TurnLimit turnLimit() {
        return new TurnLimit(maxTurn.getValue(), (double) turnCost.getValue() / TURN_COST_STEPS);
    }

    private void showStatus(String message) {
        status.setText("  " + message);
    }

    private static String summary(PathResult r) {
        if (!r.success()) return "Échec : " + r.failureReason();
        return String.format("OK · %.2f ms · long. %.2f · virage %.0f°",
                r.elapsedMillis(), r.pathLength(), r.totalTurnDegrees());
    }
}
