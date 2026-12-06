package com.citymove.ui.component;

import com.citymove.ui.theme.CityMoveTokens;
import javax.swing.JComboBox;
import java.awt.Dimension;

/** Standard 36px form combo box. */
public class FormComboBox<E> extends JComboBox<E> {
    public FormComboBox() { super(); configure(); }
    public FormComboBox(E[] items) { super(items); configure(); }
    private void configure() {
        Dimension pref = getPreferredSize();
        setPreferredSize(new Dimension(Math.max(0, pref.width), 36));
        setMaximumSize(new Dimension(Integer.MAX_VALUE, 36));
        setBorder(javax.swing.BorderFactory.createLineBorder(CityMoveTokens.INPUT_BORDER, 1, true));
    }
}
