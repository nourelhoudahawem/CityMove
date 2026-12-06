package com.citymove.ui.theme;

import java.awt.Color;
import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.util.Locale;

/** Central design tokens copied from CityMove UI/UX Handoff v1.0. */
public final class CityMoveTokens {
    public static final Color NAVY = color(0x0F1E33), NAVY_ACTIVE = color(0x16314F), NAVY_BORDER = color(0x1F3A5A);
    public static final Color NAV_TEXT = color(0xB6C4D6), NAV_MUTED = color(0x8FA3BA), NAV_BODY = color(0xD5DEE9);
    public static final Color PAGE = color(0xF3F5F9), SURFACE = color(0xFFFFFF), SUBTLE = color(0xF8FAFC);
    public static final Color BORDER = color(0xE1E6EE), ROW_LINE = color(0xEEF1F6), INPUT_BORDER = color(0xC9D2DE);
    public static final Color TEXT_SECONDARY = color(0x5B6B7F), TEXT_BODY_2 = color(0x475569);
    public static final Color ACCENT = color(0x0E7C86), ACCENT_BRIGHT = color(0x14B8C4);
    public static final Color ACCENT_TINT = color(0xE3F6F8), ACCENT_TEXT = color(0x0E5F68), ACCENT_LIGHT = color(0xCFF3F6);
    public static final Color GRID = color(0xE6EBF2);
    public static final Color ACTIVE = color(0x16A34A), ACTIVE_TEXT = color(0x166534), ACTIVE_TINT = color(0xDCFCE7);
    public static final Color DELAYED = color(0xF59E0B), DELAYED_TEXT = color(0x92400E), DELAYED_STAT = color(0xB45309), DELAYED_TINT = color(0xFEF3C7);
    public static final Color BROKEN = color(0xDC2626), BROKEN_TEXT = color(0x991B1B), BROKEN_TINT = color(0xFEE2E2);
    public static final Color OFFLINE = color(0x64748B), OFFLINE_TEXT = color(0x475569), OFFLINE_TINT = color(0xE2E8F0);
    public static final Color CRITICAL = color(0xDC2626), DANGER_TEXT = color(0xB91C1C), DANGER_BORDER = color(0xF3B4B4);
    public static final Color LINE_1 = color(0x2F6FED), LINE_1_TINT = color(0xDBE7FD), LINE_1_TEXT = color(0x1E40AF);
    public static final Color LINE_2 = color(0x8B5CF6), LINE_2_TINT = color(0xEDE5FD), LINE_2_TEXT = color(0x5B21B6);
    public static final Color LINE_3 = color(0xE0559A), LINE_3_TINT = color(0xFCE4EF), LINE_3_TEXT = color(0x9D174D);

    public static final int SPACE_4 = 4, SPACE_8 = 8, SPACE_12 = 12, SPACE_16 = 16, SPACE_24 = 24;
    public static final int SIDEBAR_WIDTH = 232, HEADER_HEIGHT = 64;
    public static final int CONTROL_RADIUS = 6, CARD_RADIUS = 8, PILL_RADIUS = 11, CHECKBOX_RADIUS = 4;
    public static final int FONT_BRAND = 18, FONT_PAGE_TITLE = 20, FONT_SUBTITLE = 13, FONT_STAT_VALUE = 28;
    public static final int FONT_ETA_HERO = 36, FONT_SELECTED_BUS = 22, FONT_KEY_VALUE = 15, FONT_BODY = 14;
    public static final int FONT_TABLE_CELL = 13, FONT_PASSENGER_TAB = 15, FONT_STATION_ROW = 14;
    public static final int FONT_CARD_LABEL = 12, FONT_BADGE = 12, FONT_TABLE_HEADER = 11;
    public static final float DISABLED_ALPHA = 0.45f;
    public static final String FONT_FALLBACK = Font.SANS_SERIF;
    public static final String FONT_FAMILY = resolveFontFamily();
    /** Named type roles from the handoff. Swing's plain/bold styles are used for the requested weights. */
    public enum FontRole {
        BRAND(18,Font.BOLD), PAGE_TITLE(20,Font.BOLD), PAGE_SUBTITLE(13,Font.PLAIN), STAT_VALUE(28,Font.BOLD),
        ETA_HERO(36,Font.BOLD), SELECTED_BUS(22,Font.BOLD), KEY_VALUE(15,Font.BOLD), BODY(14,Font.PLAIN),
        NAV_ITEM(14,Font.PLAIN), TABLE_CELL(13,Font.PLAIN), PASSENGER_TAB(15,Font.PLAIN), STATION_ROW(14,Font.PLAIN),
        CARD_LABEL(12,Font.BOLD), BADGE(12,Font.BOLD), TABLE_HEADER(11,Font.BOLD);
        private final int size,style; FontRole(int size,int style){this.size=size;this.style=style;}
        public int getSize(){return size;} public int getStyle(){return style;}
    }

    private CityMoveTokens() { }
    private static Color color(int rgb) { return new Color(rgb); }
    private static String resolveFontFamily() {
        try {
            String[] families = GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames(Locale.ROOT);
            for (String family : families) {
                if ("Segoe UI".equalsIgnoreCase(family)) {
                    return family;
                }
            }
        } catch (RuntimeException ignored) {
            // Fall back to the platform logical sans-serif family.
        }
        return FONT_FALLBACK;
    }
    /** Returns Segoe UI when available on the runtime, otherwise the platform sans-serif. */
    public static Font font(int style, int size) {
        return new Font(FONT_FAMILY, style, size);
    }
    public static Font font(FontRole role) { if(role==null)throw new IllegalArgumentException("Font role is required.");return font(role.getStyle(),role.getSize()); }
}
