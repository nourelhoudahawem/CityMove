package com.citymove.ui.component;

import com.citymove.ui.component.table.HeaderRenderer;
import com.citymove.ui.theme.CityMoveTokens;
import javax.swing.JTable;
import javax.swing.ListSelectionModel;
import javax.swing.table.TableModel;
import javax.swing.table.TableColumnModel;
import java.awt.Font;
import java.awt.Component;
import javax.swing.BorderFactory;

/** Shared JTable defaults; applications retain their own models and renderers. */
public class DataTable extends JTable {
    public DataTable(TableModel model){this(model,40);}
    public DataTable(TableModel model,int rowHeight){super(model);if(rowHeight<=0)throw new IllegalArgumentException("Row height must be positive.");setFillsViewportHeight(true);setRowHeight(rowHeight);setShowVerticalLines(false);setShowHorizontalLines(true);setGridColor(CityMoveTokens.ROW_LINE);setIntercellSpacing(new java.awt.Dimension(0,1));setSelectionBackground(CityMoveTokens.ACCENT_TINT);setSelectionForeground(CityMoveTokens.NAVY);setFont(CityMoveTokens.font(CityMoveTokens.FontRole.TABLE_CELL));setSelectionMode(ListSelectionModel.SINGLE_SELECTION);getTableHeader().setReorderingAllowed(false);getTableHeader().setDefaultRenderer(new HeaderRenderer());}
    @Override public Component prepareRenderer(javax.swing.table.TableCellRenderer renderer,int row,int column){
        Component c=super.prepareRenderer(renderer,row,column);
        boolean firstCol=convertColumnIndexToModel(column)==0;
        if(isRowSelected(row)){
            c.setBackground(CityMoveTokens.ACCENT_TINT);
            c.setForeground(CityMoveTokens.NAVY);
            if(firstCol&&c instanceof javax.swing.JComponent){
                javax.swing.JComponent jc=(javax.swing.JComponent)c;
                if(c instanceof javax.swing.table.DefaultTableCellRenderer){
                    jc.setBorder(BorderFactory.createCompoundBorder(
                            BorderFactory.createMatteBorder(0,3,0,0,CityMoveTokens.ACCENT_BRIGHT),
                            BorderFactory.createEmptyBorder(0,7,0,8)));
                }else{
                    jc.setBorder(BorderFactory.createCompoundBorder(
                            BorderFactory.createMatteBorder(0,3,0,0,CityMoveTokens.ACCENT_BRIGHT),
                            BorderFactory.createEmptyBorder(0,7,0,0)));
                }
            }else if(c instanceof javax.swing.table.DefaultTableCellRenderer){
                ((javax.swing.JComponent)c).setBorder(BorderFactory.createEmptyBorder(0,10,0,8));
            }
        }else if(c instanceof javax.swing.table.DefaultTableCellRenderer){
            ((javax.swing.JComponent)c).setBorder(BorderFactory.createEmptyBorder(0,10,0,8));
        }else if(firstCol&&c instanceof javax.swing.JComponent){
            ((javax.swing.JComponent)c).setBorder(BorderFactory.createEmptyBorder(0,10,0,0));
        }
        return c;
    }
}
