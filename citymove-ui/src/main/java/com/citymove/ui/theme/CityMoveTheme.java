package com.citymove.ui.theme;

import com.formdev.flatlaf.FlatLightLaf;
import com.formdev.flatlaf.FlatLaf;

import javax.swing.UIManager;
import java.awt.Font;

/** Installs FlatLaf and the shared CityMove defaults. Call before creating Swing widgets. */
public final class CityMoveTheme {
    private CityMoveTheme() { }

    public static boolean install() {
        FlatLaf.setPreferredFontFamily(CityMoveTokens.FONT_FAMILY);
        boolean installed = FlatLightLaf.setup();
        UIManager.put("defaultFont", CityMoveTokens.font(Font.PLAIN, 14));
        UIManager.put("Button.arc", CityMoveTokens.CONTROL_RADIUS);
        UIManager.put("Component.arc", CityMoveTokens.CONTROL_RADIUS);
        UIManager.put("TextComponent.arc", CityMoveTokens.CONTROL_RADIUS);
        UIManager.put("Table.rowHeight", 40);
        UIManager.put("Table.showHorizontalLines", Boolean.TRUE);
        UIManager.put("Table.showVerticalLines", Boolean.FALSE);
        UIManager.put("Table.intercellSpacing", new java.awt.Dimension(0, 1));
        UIManager.put("ScrollBar.thumbArc", 999);
        UIManager.put("@accentColor", CityMoveTokens.ACCENT);
        return installed;
    }
}
