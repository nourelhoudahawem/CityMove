package com.citymove.ui.navigation;

import com.citymove.ui.component.AppHeader;
import com.citymove.ui.component.AppSidebar;
import com.citymove.ui.theme.CityMoveTokens;
import javax.swing.JPanel;
import javax.swing.BorderFactory;
import java.awt.BorderLayout;

/** Standard operator dashboard composition. Passenger applications may use the shared primitives separately. */
public final class DashboardShell extends JPanel {
    public DashboardShell(AppSidebar sidebar,AppHeader header,JPanel content){super(new BorderLayout());if(sidebar==null||header==null||content==null)throw new IllegalArgumentException("Sidebar, header and content are required.");JPanel center=new JPanel(new BorderLayout());center.setBackground(CityMoveTokens.PAGE);center.add(header,BorderLayout.NORTH);center.add(content,BorderLayout.CENTER);content.setBorder(BorderFactory.createEmptyBorder(20,24,24,24));content.setBackground(CityMoveTokens.PAGE);add(sidebar,BorderLayout.WEST);add(center,BorderLayout.CENTER);setBackground(CityMoveTokens.PAGE);}
}
