package com.citymove.ui.theme;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CityMoveTokensTest {
    @Test void handoffPaletteAndDimensionsAreCentralized(){
        assertEquals(0x0F1E33,CityMoveTokens.NAVY.getRGB()&0xFFFFFF);
        assertEquals(0x16314F,CityMoveTokens.NAVY_ACTIVE.getRGB()&0xFFFFFF);
        assertEquals(0xF3F5F9,CityMoveTokens.PAGE.getRGB()&0xFFFFFF);
        assertEquals(0xFFFFFF,CityMoveTokens.SURFACE.getRGB()&0xFFFFFF);
        assertEquals(0xF8FAFC,CityMoveTokens.SUBTLE.getRGB()&0xFFFFFF);
        assertEquals(0xE1E6EE,CityMoveTokens.BORDER.getRGB()&0xFFFFFF);
        assertEquals(0x0E7C86,CityMoveTokens.ACCENT.getRGB()&0xFFFFFF);
        assertEquals(0x14B8C4,CityMoveTokens.ACCENT_BRIGHT.getRGB()&0xFFFFFF);
        assertEquals(0xE3F6F8,CityMoveTokens.ACCENT_TINT.getRGB()&0xFFFFFF);
        assertEquals(232,CityMoveTokens.SIDEBAR_WIDTH);assertEquals(64,CityMoveTokens.HEADER_HEIGHT);
        assertEquals(4,CityMoveTokens.SPACE_4);assertEquals(8,CityMoveTokens.SPACE_8);assertEquals(12,CityMoveTokens.SPACE_12);assertEquals(16,CityMoveTokens.SPACE_16);assertEquals(24,CityMoveTokens.SPACE_24);
        assertEquals(0x16A34A,CityMoveTokens.ACTIVE.getRGB()&0xFFFFFF);assertEquals(0xF59E0B,CityMoveTokens.DELAYED.getRGB()&0xFFFFFF);
        assertEquals(0xDC2626,CityMoveTokens.BROKEN.getRGB()&0xFFFFFF);assertEquals(0x64748B,CityMoveTokens.OFFLINE.getRGB()&0xFFFFFF);
        assertEquals(0x2F6FED,CityMoveTokens.LINE_1.getRGB()&0xFFFFFF);assertEquals(0x8B5CF6,CityMoveTokens.LINE_2.getRGB()&0xFFFFFF);assertEquals(0xE0559A,CityMoveTokens.LINE_3.getRGB()&0xFFFFFF);
    }
}
