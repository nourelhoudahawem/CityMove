package com.citymove.ui.theme;

import org.junit.jupiter.api.Test;
import javax.swing.UIManager;
import static org.junit.jupiter.api.Assertions.*;

class CityMoveThemeTest {
    @Test void themeInstallsWithCompatibleSansSerifFontOnCurrentJavaRuntime(){
        System.setProperty("java.awt.headless","true");
        assertTrue(CityMoveTheme.install());
        assertEquals(CityMoveTokens.ACCENT,UIManager.get("@accentColor"));
        assertEquals(6,UIManager.get("Button.arc"));
        assertEquals(CityMoveTokens.FONT_FAMILY,UIManager.getFont("defaultFont").getFamily());
    }
}
