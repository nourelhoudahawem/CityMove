package com.citymove.ui.component;

import com.citymove.ui.theme.CityMoveTokens;
import javax.swing.JComponent;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import javax.accessibility.AccessibleContext;

/** Compact pill for a line label. Colors are chosen by line number, not status. */
public final class LineChip extends JComponent {
    private final String label; private final Color tint, ink; private final boolean compact;
    public LineChip(String label, int lineNumber) { this(label,lineNumber,false); }
    public LineChip(String label, int lineNumber, boolean compact) {
        if (label == null || label.trim().isEmpty()) throw new IllegalArgumentException("Line label is required.");
        this.label=compact?Integer.toString(lineNumber):label; this.compact=compact;
        Color[] colors=colors(lineNumber); tint=colors[0]; ink=colors[1]; setOpaque(false); setFocusable(false);
        getAccessibleContext().setAccessibleName("Line " + lineNumber);
    }
    private static Color[] colors(int n) { if(n==1)return new Color[]{CityMoveTokens.LINE_1_TINT,CityMoveTokens.LINE_1_TEXT}; if(n==2)return new Color[]{CityMoveTokens.LINE_2_TINT,CityMoveTokens.LINE_2_TEXT}; if(n==3)return new Color[]{CityMoveTokens.LINE_3_TINT,CityMoveTokens.LINE_3_TEXT}; return new Color[]{CityMoveTokens.OFFLINE_TINT,CityMoveTokens.OFFLINE_TEXT}; }
    @Override public Dimension getPreferredSize() { return new Dimension(getFontMetrics(CityMoveTokens.font(CityMoveTokens.FontRole.BADGE)).stringWidth(label)+(compact?16:20),22); }
    @Override public Dimension getMaximumSize() { return getPreferredSize(); }
    @Override protected void paintComponent(Graphics graphics) { Graphics2D g=(Graphics2D)graphics.create(); g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON); g.setColor(tint); g.fillRoundRect(0,0,getWidth(),getHeight(),22,22); Font f=CityMoveTokens.font(CityMoveTokens.FontRole.BADGE); g.setFont(f); g.setColor(ink); java.awt.FontMetrics fm=g.getFontMetrics(); g.drawString(label,compact?8:10,(getHeight()+fm.getAscent()-fm.getDescent())/2); g.dispose(); }
    @Override public AccessibleContext getAccessibleContext() { if(accessibleContext==null)accessibleContext=new AccessibleLineChip();return accessibleContext; }
    protected class AccessibleLineChip extends AccessibleJComponent { private static final long serialVersionUID=1L; }
}
