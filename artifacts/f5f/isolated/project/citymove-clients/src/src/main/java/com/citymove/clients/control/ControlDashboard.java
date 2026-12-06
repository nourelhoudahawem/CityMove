package com.citymove.clients.control;

import com.citymove.ui.theme.CityMoveTheme;

import javax.swing.SwingUtilities;

/** Point d'entrée du tableau de bord du centre de contrôle. */
public final class ControlDashboard {
    private ControlDashboard() { }
    public static void main(String[] args) {
        CityMoveTheme.install();
        SwingUtilities.invokeLater(() -> {
            ControlDashboardFrame frame = new ControlDashboardFrame();
            frame.setVisible(true);
            frame.connect();
        });
    }
}
