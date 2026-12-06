package com.citymove.ui.component.table;

import com.citymove.ui.theme.CityMoveTokens;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.JTable;
import java.awt.Component;
import java.awt.Font;

/** 30px subtle table header with uppercase compact labels. */
public final class HeaderRenderer extends DefaultTableCellRenderer {
    public HeaderRenderer(){setHorizontalAlignment(LEFT);setBorder(javax.swing.BorderFactory.createEmptyBorder(0,10,0,8));}
    @Override public Component getTableCellRendererComponent(JTable table,Object value,boolean selected,boolean focus,int row,int column){super.getTableCellRendererComponent(table,value,selected,focus,row,column);setText(value==null?"":value.toString().toUpperCase(java.util.Locale.ROOT));setFont(CityMoveTokens.font(CityMoveTokens.FontRole.TABLE_HEADER));setForeground(CityMoveTokens.TEXT_SECONDARY);setBackground(CityMoveTokens.SUBTLE);setPreferredSize(new java.awt.Dimension(0,30));return this;}
}
