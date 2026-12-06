package com.citymove.simulator;

import com.citymove.ui.theme.CityMoveTheme;

import javax.swing.SwingUtilities;

/** Point d'entrée du simulateur graphique CityMove. */
public final class SimulatorDashboard {
    private SimulatorDashboard() { }
    public static void main(String[] args) {
        CityMoveTheme.install();
        SwingUtilities.invokeLater(() -> new SimulatorDashboardFrame().setVisible(true));
    }
}
