package com.citymove.ui.component;

import com.citymove.ui.theme.CityMoveTokens;
import javax.swing.JPanel;
import javax.swing.JLabel;
import javax.swing.BorderFactory;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;

/** 64px page header with title/subtitle and caller supplied status/actions. */
public final class AppHeader extends JPanel {
    public AppHeader(String title,String subtitle,JPanel rightContent){
        super(new BorderLayout(16,0));
        JPanel copy=new JPanel(new BorderLayout(0,2));copy.setOpaque(false);
        JLabel heading=new JLabel(title);heading.setFont(CityMoveTokens.font(CityMoveTokens.FontRole.PAGE_TITLE));heading.setForeground(CityMoveTokens.NAVY);copy.add(heading,BorderLayout.NORTH);
        if(subtitle!=null){JLabel detail=new JLabel(subtitle);detail.setFont(CityMoveTokens.font(CityMoveTokens.FontRole.PAGE_SUBTITLE));detail.setForeground(CityMoveTokens.TEXT_SECONDARY);copy.add(detail,BorderLayout.SOUTH);}
        JPanel leftSlot=new JPanel(new GridBagLayout());leftSlot.setOpaque(false);
        GridBagConstraints lc=new GridBagConstraints();lc.weightx=1;lc.fill=GridBagConstraints.HORIZONTAL;lc.anchor=GridBagConstraints.WEST;
        leftSlot.add(copy,lc);
        add(leftSlot,BorderLayout.CENTER);
        if(rightContent!=null){
            rightContent.setOpaque(false);
            JPanel rightSlot=new JPanel(new GridBagLayout());rightSlot.setOpaque(false);
            GridBagConstraints rc=new GridBagConstraints();rc.anchor=GridBagConstraints.EAST;
            rightSlot.add(rightContent,rc);
            add(rightSlot,BorderLayout.EAST);
        }
        setBackground(CityMoveTokens.SURFACE);setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0,0,1,0,CityMoveTokens.BORDER),BorderFactory.createEmptyBorder(0,24,0,24)));setPreferredSize(new Dimension(0,CityMoveTokens.HEADER_HEIGHT));
    }
}
