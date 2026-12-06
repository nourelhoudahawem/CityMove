package com.citymove.ui.component;

import com.citymove.ui.icon.CityMoveIcons;
import com.citymove.ui.theme.CityMoveTokens;
import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.BorderFactory;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.awt.event.ActionListener;

/** Accessible vertical zoom/recenter controls. Callbacks are supplied by the map owner. */
public final class MapControls extends JPanel {
    public MapControls(ActionListener zoomIn,ActionListener zoomOut,ActionListener recenter){super(new GridLayout(3,1,0,6));if(zoomIn==null||zoomOut==null||recenter==null)throw new IllegalArgumentException("Map control callbacks are required.");setOpaque(false);add(button(CityMoveIcons.Name.PLUS,"Zoom in",zoomIn));add(button(CityMoveIcons.Name.MINUS,"Zoom out",zoomOut));add(button(CityMoveIcons.Name.RECENTER,"Recenter map",recenter));}
    private JButton button(CityMoveIcons.Name icon,String name,ActionListener action){JButton b=new JButton();CityMoveIcons.apply(b,icon,16,CityMoveTokens.NAVY,name);b.addActionListener(action);b.setPreferredSize(new Dimension(32,32));b.setBorder(BorderFactory.createLineBorder(CityMoveTokens.INPUT_BORDER,1,true));b.setBackground(CityMoveTokens.SURFACE);b.setOpaque(true);return b;}
}
