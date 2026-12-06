package com.citymove.ui.component;

import com.citymove.ui.theme.CityMoveTokens;
import javax.swing.JLabel;
import java.awt.Font;

/** Standard label for a form control. */
public final class FieldLabel extends JLabel {
    public FieldLabel(String text) { super(text); setFont(CityMoveTokens.font(Font.BOLD,CityMoveTokens.FONT_BODY-1)); setForeground(CityMoveTokens.NAVY); }
}
