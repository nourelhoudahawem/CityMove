package com.citymove.ui.component;

import com.citymove.ui.theme.CityMoveTokens;
import javax.swing.JTextField;
import javax.swing.BorderFactory;
import java.awt.Dimension;

/** 36px standard form field with optional placeholder tooltip and error state. */
public class FormTextField extends JTextField {
    public FormTextField() { this(18); }
    public FormTextField(int columns) {
        super(columns);
        setPreferredSize(new Dimension(Math.max(0, getPreferredSize().width), 36));
        setMaximumSize(new Dimension(Integer.MAX_VALUE, 36));
        setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(CityMoveTokens.INPUT_BORDER, 1, true),
                BorderFactory.createEmptyBorder(0, 11, 0, 11)));
    }
    public void setError(boolean error) { putClientProperty("JComponent.outline",error?"error":null); }
}
