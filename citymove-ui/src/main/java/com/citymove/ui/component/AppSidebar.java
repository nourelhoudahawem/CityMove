package com.citymove.ui.component;

import com.citymove.ui.icon.CityMoveIcons;
import com.citymove.ui.navigation.NavItem;
import com.citymove.ui.theme.CityMoveTokens;
import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.JLabel;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.BorderFactory;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** Handoff-sized role sidebar with one active navigation item. */
public final class AppSidebar extends JPanel {
    private final Map<String,NavButton> buttons=new LinkedHashMap<String,NavButton>();
    private final Consumer<String> selection;
    public AppSidebar(String brand,String role,List<NavItem> items,String activeId,Consumer<String> selection){
        this(brand,role,items,activeId,selection,null);
    }
    public AppSidebar(String brand,String role,List<NavItem> items,String activeId,Consumer<String> selection,JPanel footer){
        super(new BorderLayout()); if(items==null||selection==null)throw new IllegalArgumentException("Navigation items and callback are required."); this.selection=selection;
        setPreferredSize(new Dimension(CityMoveTokens.SIDEBAR_WIDTH,0));setMinimumSize(new Dimension(CityMoveTokens.SIDEBAR_WIDTH,0));setBackground(CityMoveTokens.NAVY);
        JPanel stack=new JPanel();stack.setOpaque(false);stack.setLayout(new BoxLayout(stack,BoxLayout.Y_AXIS));stack.setBorder(BorderFactory.createEmptyBorder(20,12,12,12));
        JPanel brandRow=new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT,10,0));brandRow.setOpaque(false);brandRow.setAlignmentX(LEFT_ALIGNMENT);brandRow.setMaximumSize(new Dimension(Integer.MAX_VALUE,36));
        JPanel logo=new JPanel(new BorderLayout()){@Override protected void paintComponent(Graphics graphics){Graphics2D g=(Graphics2D)graphics.create();g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);g.setColor(CityMoveTokens.ACCENT_BRIGHT);g.fillRoundRect(0,0,getWidth(),getHeight(),16,16);g.dispose();}};logo.setOpaque(false);logo.setPreferredSize(new Dimension(32,32));logo.setBorder(BorderFactory.createEmptyBorder());
        JLabel bus=new JLabel(CityMoveIcons.icon(CityMoveIcons.Name.BUS,20,CityMoveTokens.NAVY));bus.setHorizontalAlignment(JLabel.CENTER);logo.add(bus,BorderLayout.CENTER);brandRow.add(logo);
        JLabel brandLabel=new JLabel(brand);brandLabel.setForeground(Color.WHITE);brandLabel.setFont(CityMoveTokens.font(Font.BOLD,18));brandRow.add(brandLabel);stack.add(brandRow);
        JLabel roleLabel=new JLabel(role.toUpperCase(java.util.Locale.ROOT));roleLabel.setForeground(CityMoveTokens.NAV_MUTED);roleLabel.setFont(CityMoveTokens.font(Font.BOLD,12));roleLabel.setBorder(BorderFactory.createEmptyBorder(8,50,24,0));stack.add(roleLabel);
        for(final NavItem item:items){NavButton b=new NavButton(item);b.addActionListener(e->this.selection.accept(item.getId()));buttons.put(item.getId(),b);stack.add(b);stack.add(Box.createVerticalStrut(4));}
        add(stack,BorderLayout.NORTH);if(footer!=null){footer.setOpaque(false);footer.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(1,0,0,0,CityMoveTokens.NAVY_BORDER),BorderFactory.createEmptyBorder(14,8,8,8)));add(footer,BorderLayout.SOUTH);}
        setActive(activeId);
    }
    public void setActive(String id){for(Map.Entry<String,NavButton> entry:buttons.entrySet())entry.getValue().setActive(entry.getKey().equals(id));}
    private static final class NavButton extends JButton {
        private boolean active;
        private final NavItem item;
        NavButton(NavItem item){super(item.getLabel(),CityMoveIcons.icon(item.getIcon(),18,CityMoveTokens.NAV_TEXT));this.item=item;setHorizontalAlignment(LEFT);setIconTextGap(12);setPreferredSize(new Dimension(208,40));setMaximumSize(new Dimension(Integer.MAX_VALUE,40));setBorder(BorderFactory.createEmptyBorder(0,12,0,12));setFocusPainted(true);setContentAreaFilled(false);getAccessibleContext().setAccessibleName(item.getLabel());if(item.getCount()!=null)setToolTipText(item.getLabel()+", "+item.getCount());}
        void setActive(boolean active){this.active=active;setForeground(active?Color.WHITE:CityMoveTokens.NAV_TEXT);setIcon(CityMoveIcons.icon(item.getIcon(),18,active?Color.WHITE:CityMoveTokens.NAV_TEXT));repaint();}
        @Override protected void paintComponent(Graphics graphics){Graphics2D g=(Graphics2D)graphics.create();g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);if(active){g.setColor(CityMoveTokens.NAVY_ACTIVE);g.fillRoundRect(0,0,getWidth(),getHeight(),12,12);g.setColor(CityMoveTokens.ACCENT_BRIGHT);g.fillRoundRect(0,5,3,getHeight()-10,6,6);}super.paintComponent(graphics);if(item.getCount()!=null){String count=item.getCount();Font countFont=CityMoveTokens.font(Font.BOLD,12);int w=Math.max(20,getFontMetrics(countFont).stringWidth(count)+10);int x=getWidth()-w-10;g.setColor(CityMoveTokens.CRITICAL);g.fillRoundRect(x,10,w,20,20,20);g.setColor(Color.WHITE);g.setFont(countFont);g.drawString(count,x+(w-g.getFontMetrics().stringWidth(count))/2,24);}g.dispose();}
    }
}
