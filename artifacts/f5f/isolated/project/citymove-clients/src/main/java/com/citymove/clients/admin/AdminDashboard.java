package com.citymove.clients.admin;

import com.citymove.ui.theme.CityMoveTheme;

import javax.swing.SwingUtilities;

/** Point d'entree du tableau de bord d'administration. */
public final class AdminDashboard {

    private AdminDashboard() {
    }

    public static void main(String[] args) {
        CityMoveTheme.install();
        SwingUtilities.invokeLater(new Runnable() {
            @Override
            public void run() {
                AdminDashboardFrame frame = new AdminDashboardFrame();
                frame.setVisible(true);
                frame.connect();
            }
        });
    }
}
