package com.citymove.ui.icon;

import com.formdev.flatlaf.extras.FlatSVGIcon;

import javax.swing.AbstractButton;
import javax.swing.Icon;
import java.awt.Color;

/** Registry for the handoff's 24px outline SVG icons. */
public final class CityMoveIcons {
    public enum Name { BUS, ROUTE, MAP_PIN, OVERVIEW, ALERT, BELL, LIST, PLAY, PAUSE, STOP, PLUS, MINUS, RECENTER, CHEVRON_DOWN, CHECK }
    private CityMoveIcons() { }

    public static Icon icon(Name name, int size) {
        return new FlatSVGIcon("com/citymove/ui/icon/" + name.name().toLowerCase(java.util.Locale.ROOT) + ".svg", size, size);
    }

    public static Icon icon(Name name, int size, Color color) {
        FlatSVGIcon svg = new FlatSVGIcon("com/citymove/ui/icon/" + name.name().toLowerCase(java.util.Locale.ROOT) + ".svg", size, size);
        svg.setColorFilter(new FlatSVGIcon.ColorFilter(original -> color));
        return svg;
    }

    /** Sets both the icon and an accessible name on an icon-only button. */
    public static void apply(AbstractButton button, Name name, int size, Color color, String accessibleName) {
        if (button == null || accessibleName == null || accessibleName.trim().isEmpty())
            throw new IllegalArgumentException("An icon button needs a descriptive accessible name.");
        button.setIcon(icon(name, size, color));
        button.getAccessibleContext().setAccessibleName(accessibleName);
        button.setToolTipText(accessibleName);
    }
}
