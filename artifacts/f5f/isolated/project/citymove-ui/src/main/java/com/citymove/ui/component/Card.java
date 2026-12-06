package com.citymove.ui.component;

import com.citymove.ui.theme.CityMoveTokens;
import javax.swing.JPanel;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.LayoutManager;
import java.awt.RenderingHints;

/** White rounded surface with a one-pixel border and no shadow. */
public class Card extends JPanel {
    public Card() { this(new java.awt.BorderLayout()); }
    public Card(LayoutManager layout) { super(layout); setOpaque(false); setBorder(javax.swing.BorderFactory.createEmptyBorder(16,16,16,16)); }
    @Override protected void paintComponent(Graphics graphics) { Graphics2D g=(Graphics2D)graphics.create(); g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON); g.setColor(CityMoveTokens.SURFACE); g.fillRoundRect(0,0,getWidth()-1,getHeight()-1,CityMoveTokens.CARD_RADIUS*2,CityMoveTokens.CARD_RADIUS*2); g.setColor(CityMoveTokens.BORDER); g.drawRoundRect(0,0,getWidth()-1,getHeight()-1,CityMoveTokens.CARD_RADIUS*2,CityMoveTokens.CARD_RADIUS*2); Object accent=getClientProperty("CityMove.statAccent");if(accent instanceof java.awt.Color){g.setColor((java.awt.Color)accent);g.fillRoundRect(0,0,getWidth()-1,3,CityMoveTokens.CARD_RADIUS*2,CityMoveTokens.CARD_RADIUS*2);}g.dispose(); super.paintComponent(graphics); }
}
