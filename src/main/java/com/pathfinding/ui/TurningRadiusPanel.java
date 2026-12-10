package com.pathfinding.ui;

import com.pathfinding.core.PathRequest;
import com.pathfinding.ui.Widgets.SidebarSection;

import javax.swing.Box;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSlider;
import java.awt.BorderLayout;
import java.util.List;
import java.util.function.IntFunction;

/** La section Virage et headings de la barre latérale : les réglages lus par Hybrid A*. */
final class TurningRadiusPanel extends SidebarSection {

    // Le curseur du rayon compte en dixièmes de case.
    private static final double TENTHS_PER_CELL = 10;
    private static final int MIN_RADIUS_TENTHS = 5;
    private static final int MAX_RADIUS_TENTHS = 100;
    private static final int DEFAULT_RADIUS_TENTHS = (int) (PathRequest.DEFAULT_TURNING_RADIUS * TENTHS_PER_CELL);

    private static final int MAX_HEADING_DEGREES = 359;
    // Le nord du compas est à un quart de tour de l'axe des x, d'où le reste du programme compte les angles.
    private static final double COMPASS_NORTH_DEGREES = 90;

    private static final IntFunction<String> TENTHS = v -> String.format("%.1f", v / TENTHS_PER_CELL);
    private static final IntFunction<String> DEGREES = String::valueOf;

    private final JSlider radius = new JSlider(MIN_RADIUS_TENTHS, MAX_RADIUS_TENTHS, DEFAULT_RADIUS_TENTHS);
    private final JCheckBox startFixed = new JCheckBox("Imposer le heading initial");
    private final JSlider startHeading = new JSlider(0, MAX_HEADING_DEGREES, 0);
    private final JCheckBox goalFixed = new JCheckBox("Imposer le heading d'arrivée");
    private final JSlider goalHeading = new JSlider(0, MAX_HEADING_DEGREES, 0);
    private final Runnable onChange;

    TurningRadiusPanel(Runnable onChange) {
        super("Virage et headings");
        this.onChange = onChange;
        row(sliderRow("Rayon de virage (cases)", radius, TENTHS));
        gap();
        row(startFixed);
        row(sliderRow("Heading initial (0° = nord)", startHeading, DEGREES));
        row(goalFixed);
        row(sliderRow("Heading d'arrivée (0° = nord)", goalHeading, DEGREES));

        for (JSlider slider : List.of(startHeading, goalHeading)) slider.addChangeListener(e -> changed());
        startFixed.addActionListener(e -> changed());
        goalFixed.addActionListener(e -> changed());
        enableImposedHeadings();
    }

    /** Le virage le plus serré que l'Asset sait faire, en cases. */
    double turningRadius() { return radius.getValue() / TENTHS_PER_CELL; }

    /**
     * Les headings imposés, en degrés ; {@code null} quand le heading est libre. Un heading se saisit comme au
     * compas, 0° vers le nord (le haut de la grille) et 90° vers l'est ; il est rendu compté depuis l'axe des x.
     */
    Double startHeading() { return startFixed.isSelected() ? fromCompass(startHeading) : null; }

    Double goalHeading() { return goalFixed.isSelected() ? fromCompass(goalHeading) : null; }

    private static double fromCompass(JSlider heading) {
        return heading.getValue() - COMPASS_NORTH_DEGREES;
    }

    private void changed() {
        enableImposedHeadings();
        onChange.run();
    }

    private void enableImposedHeadings() {
        startHeading.setEnabled(startFixed.isSelected());
        goalHeading.setEnabled(goalFixed.isSelected());
    }

    /** Un curseur surmonté de son libellé, à gauche, et de sa valeur courante, à droite. */
    private static JComponent sliderRow(String label, JSlider slider, IntFunction<String> format) {
        JLabel value = new JLabel(format.apply(slider.getValue()));
        value.setForeground(Theme.TEXT_SECONDARY);
        slider.addChangeListener(e -> value.setText(format.apply(slider.getValue())));

        JPanel header = new JPanel(new BorderLayout());
        header.setOpaque(false);
        header.add(new JLabel(label), BorderLayout.WEST);
        header.add(value, BorderLayout.EAST);

        Box row = Box.createVerticalBox();
        row.add(header);
        row.add(slider);
        return row;
    }
}
