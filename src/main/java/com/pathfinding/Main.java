package com.pathfinding;

import com.pathfinding.ui.EditorFrame;
import com.pathfinding.ui.Theme;

import javax.swing.SwingUtilities;
import javax.swing.UIManager;

/** Point d'entrée : adopte l'apparence du système, applique la charte graphique et ouvre l'éditeur. */
public final class Main {

    private Main() {}

    public static void main(String[] args) {
        // Swing n'est pas thread-safe : tout ce qui touche à l'interface s'exécute sur son thread d'affichage.
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (Exception e) {
                // Sans l'apparence du système, Swing garde la sienne : l'application reste utilisable.
            }
            Theme.applyGlobalDefaults();
            new EditorFrame().setVisible(true);
        });
    }
}
