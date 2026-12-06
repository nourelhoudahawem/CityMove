package com.citymove.clients.passenger;

import com.citymove.ui.theme.CityMoveTheme;
import javax.swing.SwingUtilities;

/** Point d'entrée de l'application d'information voyageurs. */
public final class PassengerDashboard {
    private PassengerDashboard() { }
    public static void main(String[] args) {
        CityMoveTheme.install();
        SwingUtilities.invokeLater(() -> {
            PassengerDashboardFrame frame = new PassengerDashboardFrame();
            frame.setVisible(true);
            frame.connect();
        });
    }
}
