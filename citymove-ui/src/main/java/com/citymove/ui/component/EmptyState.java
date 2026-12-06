package com.citymove.ui.component;

import com.citymove.ui.theme.CityMoveTokens;
import javax.swing.JPanel;
import javax.swing.JLabel;
import java.awt.BorderLayout;
import java.awt.Font;

/** Centered message for an empty, loading, or unavailable content region. */
public final class EmptyState extends JPanel {
    public EmptyState(String title, String detail) {
        super(new BorderLayout(0,CityMoveTokens.SPACE_8)); JLabel heading=new JLabel(title,JLabel.CENTER); heading.setFont(CityMoveTokens.font(Font.BOLD,14)); heading.setForeground(CityMoveTokens.NAVY); add(heading,BorderLayout.CENTER);
        if(detail!=null&&!detail.isEmpty()){JLabel subtitle=new JLabel(detail,JLabel.CENTER);subtitle.setForeground(CityMoveTokens.TEXT_SECONDARY);subtitle.setFont(CityMoveTokens.font(Font.PLAIN,13));add(subtitle,BorderLayout.SOUTH);}
        setOpaque(false); getAccessibleContext().setAccessibleName(detail==null?title:title+". "+detail);
    }
}
