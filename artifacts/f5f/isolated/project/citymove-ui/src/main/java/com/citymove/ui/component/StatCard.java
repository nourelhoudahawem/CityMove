package com.citymove.ui.component;

import com.citymove.ui.theme.CityMoveTokens;
import javax.swing.JLabel;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Font;

/** Standard label/value statistic card, optionally marked with a status-colored top rule. */
public final class StatCard extends Card {
    private final JLabel valueLabel;
    public StatCard(String label, String value) { this(label,value,null); }
    public StatCard(String label, String value, Color accent) {
        super(new BorderLayout(CityMoveTokens.SPACE_8,CityMoveTokens.SPACE_8));
        JLabel heading=new JLabel(label.toUpperCase(java.util.Locale.ROOT)); heading.setFont(CityMoveTokens.font(CityMoveTokens.FontRole.CARD_LABEL)); heading.setForeground(CityMoveTokens.TEXT_SECONDARY);
        valueLabel=new JLabel(value==null?"—":value); valueLabel.setFont(CityMoveTokens.font(CityMoveTokens.FontRole.STAT_VALUE)); valueLabel.setForeground(CityMoveTokens.NAVY);
        add(heading,BorderLayout.NORTH); add(valueLabel,BorderLayout.CENTER); setBorder(javax.swing.BorderFactory.createEmptyBorder(14,16,14,16));
        if(accent!=null) putClientProperty("CityMove.statAccent",accent);
    }
    public void setValue(String value) { valueLabel.setText(value==null?"—":value); }
    public JLabel getValueLabel() { return valueLabel; }
}
