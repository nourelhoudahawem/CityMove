package com.citymove.ui.component.table;

import com.citymove.ui.component.LineChip;
import com.citymove.ui.theme.CityMoveTokens;
import javax.swing.JTable;
import javax.swing.table.TableCellRenderer;
import javax.swing.JPanel;
import java.awt.Component;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.function.Function;

/** Renders line labels as chips while respecting row selection. */
public final class LineChipCellRenderer implements TableCellRenderer {
    private final Function<Object,LineChip> mapper;
    public LineChipCellRenderer(Function<Object,LineChip> mapper){if(mapper==null)throw new IllegalArgumentException("Line mapper is required.");this.mapper=mapper;}
    @Override public Component getTableCellRendererComponent(JTable table,Object value,boolean selected,boolean focus,int row,int column){JPanel host=new JPanel(new GridBagLayout());host.setOpaque(true);host.setBackground(selected?CityMoveTokens.ACCENT_TINT:table.getBackground());LineChip chip=mapper.apply(value);if(chip!=null){GridBagConstraints c=new GridBagConstraints();c.anchor=GridBagConstraints.WEST;c.weightx=1;c.insets=new Insets(0,10,0,6);host.add(chip,c);}return host;}
}
