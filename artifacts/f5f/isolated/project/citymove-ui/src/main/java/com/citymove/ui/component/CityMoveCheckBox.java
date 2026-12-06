package com.citymove.ui.component;

import com.citymove.ui.theme.CityMoveTokens;
import javax.swing.JCheckBox;
import javax.swing.BorderFactory;

/** Accessible standard Swing checkbox with CityMove spacing and accent selection. */
public final class CityMoveCheckBox extends JCheckBox {
    public CityMoveCheckBox(String text) { super(text); setOpaque(false); setFocusPainted(true); setBorder(BorderFactory.createEmptyBorder(0,CityMoveTokens.SPACE_4,0,CityMoveTokens.SPACE_4)); setIconTextGap(CityMoveTokens.SPACE_8); }
}
