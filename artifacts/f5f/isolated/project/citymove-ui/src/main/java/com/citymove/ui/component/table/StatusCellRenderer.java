package com.citymove.ui.component.table;

import com.citymove.ui.component.StatusBadge;
import com.citymove.ui.theme.CityMoveTokens;
import javax.swing.JTable;
import javax.swing.table.TableCellRenderer;
import javax.swing.JPanel;
import java.awt.Component;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.function.Function;

/** Maps a table value to a status badge and preserves a visible label on selected rows. */
public final class StatusCellRenderer implements TableCellRenderer {
    private final Function<Object,StatusBadge> mapper;
    public StatusCellRenderer(Function<Object,StatusBadge> mapper){if(mapper==null)throw new IllegalArgumentException("Status mapper is required.");this.mapper=mapper;}
    @Override public Component getTableCellRendererComponent(JTable table,Object value,boolean selected,boolean focus,int row,int column){StatusBadge badge=mapper.apply(value);JPanel host=new JPanel(new GridBagLayout());host.setOpaque(true);host.setBackground(selected?CityMoveTokens.ACCENT_TINT:table.getBackground());if(badge!=null){GridBagConstraints c=new GridBagConstraints();c.anchor=GridBagConstraints.WEST;c.weightx=1;c.insets=new Insets(0,10,0,6);host.add(badge,c);}return host;}
}
