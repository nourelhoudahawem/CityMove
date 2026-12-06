package com.citymove.ui.component;

import com.citymove.ui.theme.CityMoveTokens;
import javax.swing.JPanel;
import javax.swing.JToggleButton;
import javax.swing.ButtonGroup;
import javax.swing.BorderFactory;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.event.ActionListener;
import java.util.LinkedHashMap;
import java.util.Map;

/** Compact keyboard-accessible single-selection navigation strip. */
public final class SegmentedNavigation extends JPanel {
    private final Map<String,JToggleButton> buttons=new LinkedHashMap<String,JToggleButton>();
    public SegmentedNavigation(Map<String,String> items,String selectedId,ActionListener listener){super(new FlowLayout(FlowLayout.LEFT,CityMoveTokens.SPACE_4,0));if(items==null||listener==null)throw new IllegalArgumentException("Items and listener are required.");setOpaque(false);ButtonGroup group=new ButtonGroup();for(Map.Entry<String,String> e:items.entrySet()){JToggleButton b=new JToggleButton(e.getValue());b.setFont(CityMoveTokens.font(Font.BOLD,13));b.setForeground(CityMoveTokens.TEXT_SECONDARY);b.setOpaque(true);b.setBackground(CityMoveTokens.SURFACE);b.setBorder(BorderFactory.createEmptyBorder(5,10,5,10));b.setActionCommand(e.getKey());b.addActionListener(listener);group.add(b);buttons.put(e.getKey(),b);add(b);}setSelected(selectedId);}
    public void setSelected(String id){for(Map.Entry<String,JToggleButton> e:buttons.entrySet()){boolean active=e.getKey().equals(id);JToggleButton b=e.getValue();b.setSelected(active);b.setBackground(active?CityMoveTokens.ACCENT_TINT:CityMoveTokens.SURFACE);b.setForeground(active?CityMoveTokens.ACCENT_TEXT:CityMoveTokens.TEXT_SECONDARY);b.getAccessibleContext().setAccessibleName(b.getText());}}
}
