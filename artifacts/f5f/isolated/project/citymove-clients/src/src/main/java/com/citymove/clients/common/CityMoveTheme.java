package com.citymove.clients.common;

import com.formdev.flatlaf.FlatLightLaf;

import javax.swing.JTable;
import javax.swing.UIManager;
import javax.swing.table.JTableHeader;
import java.awt.Color;
import java.awt.Font;

/** Identite visuelle partagee par les trois applications CityMove. */
public final class CityMoveTheme {

    public static final Color NAVY = new Color(24, 39, 64);
    public static final Color NAVY_LIGHT = new Color(38, 57, 88);
    public static final Color BLUE = new Color(41, 98, 173);
    public static final Color BACKGROUND = new Color(245, 247, 250);
    public static final Color TEXT = new Color(35, 45, 60);
    public static final Color MUTED = new Color(111, 122, 138);
    public static final Color GREEN = new Color(35, 132, 92);
    public static final Color RED = new Color(190, 65, 65);

    private CityMoveTheme() {
    }

    public static void install() {
        FlatLightLaf.setup();
        UIManager.put("defaultFont", new Font("Segoe UI", Font.PLAIN, 13));
        UIManager.put("Component.arc", 10);
        UIManager.put("Button.arc", 10);
        UIManager.put("TextComponent.arc", 8);
        UIManager.put("Table.rowHeight", 34);
        UIManager.put("Table.showHorizontalLines", true);
        UIManager.put("Table.showVerticalLines", false);
        UIManager.put("Table.intercellSpacing", new java.awt.Dimension(0, 1));
    }

    public static void styleTable(JTable table) {
        table.setFillsViewportHeight(true);
        table.setRowHeight(36);
        table.setShowVerticalLines(false);
        table.setShowHorizontalLines(true);
        table.setGridColor(new Color(232, 236, 241));
        table.setSelectionBackground(new Color(224, 237, 253));
        table.setSelectionForeground(TEXT);
        table.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        JTableHeader header = table.getTableHeader();
        header.setFont(new Font("Segoe UI", Font.BOLD, 12));
        header.setForeground(MUTED);
        header.setBackground(new Color(248, 249, 251));
        header.setReorderingAllowed(false);
    }
}
