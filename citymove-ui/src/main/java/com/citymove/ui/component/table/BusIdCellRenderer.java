package com.citymove.ui.component.table;

import com.citymove.ui.theme.CityMoveTokens;
import javax.swing.JTable;
import javax.swing.table.DefaultTableCellRenderer;
import java.awt.Component;
import java.awt.Font;

/** Left-aligned bold bus identifier renderer. */
public final class BusIdCellRenderer extends DefaultTableCellRenderer {
    @Override public Component getTableCellRendererComponent(JTable table,Object value,boolean selected,boolean focus,int row,int column){Component c=super.getTableCellRendererComponent(table,value,selected,focus,row,column);setHorizontalAlignment(LEFT);setFont(CityMoveTokens.font(Font.BOLD,13));if(!selected)setForeground(CityMoveTokens.NAVY);return c;}
}
