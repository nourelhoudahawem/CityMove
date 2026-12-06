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

/** Small accessible status pill. The text is always shown alongside its color dot. */
public class StatusBadge extends JComponent {
    public enum Tone { ACTIVE, DELAYED, BROKEN, OFFLINE, INFO }
    private final String text;
    private final Tone tone;
    public StatusBadge(String text, Tone tone) {
        if (text == null || text.trim().isEmpty() || tone == null) throw new IllegalArgumentException("Status text and tone are required.");
        this.text = text; this.tone = tone; setOpaque(false); setFocusable(false);
        getAccessibleContext().setAccessibleName(text);
    }
    public String getText() { return text; }
    public Tone getTone() { return tone; }
    public Color getDotColor() { return dot(tone); }
    private Color dot(Tone value) { switch (value) { case ACTIVE:return CityMoveTokens.ACTIVE; case DELAYED:return CityMoveTokens.DELAYED; case BROKEN:return CityMoveTokens.BROKEN; case OFFLINE:return CityMoveTokens.OFFLINE; default:return CityMoveTokens.ACCENT; } }
    private Color tint() { switch (tone) { case ACTIVE:return CityMoveTokens.ACTIVE_TINT; case DELAYED:return CityMoveTokens.DELAYED_TINT; case BROKEN:return CityMoveTokens.BROKEN_TINT; case OFFLINE:return CityMoveTokens.OFFLINE_TINT; default:return CityMoveTokens.ACCENT_TINT; } }
    private Color ink() { switch (tone) { case ACTIVE:return CityMoveTokens.ACTIVE_TEXT; case DELAYED:return CityMoveTokens.DELAYED_TEXT; case BROKEN:return CityMoveTokens.BROKEN_TEXT; case OFFLINE:return CityMoveTokens.OFFLINE_TEXT; default:return CityMoveTokens.ACCENT_TEXT; } }
    @Override public Dimension getPreferredSize() { Font f=CityMoveTokens.font(CityMoveTokens.FontRole.BADGE); return new Dimension(30+getFontMetrics(f).stringWidth(text),22); }
    @Override public Dimension getMinimumSize() { return getPreferredSize(); }
    @Override public Dimension getMaximumSize() { return getPreferredSize(); }
    @Override protected void paintComponent(Graphics graphics) {
        Graphics2D g=(Graphics2D)graphics.create(); g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(tint()); g.fillRoundRect(0,0,getWidth(),getHeight(),CityMoveTokens.PILL_RADIUS*2,CityMoveTokens.PILL_RADIUS*2);
        g.setColor(dot(tone)); g.fillOval(9,(getHeight()-6)/2,6,6); Font f=CityMoveTokens.font(CityMoveTokens.FontRole.BADGE); g.setFont(f); g.setColor(ink());
        java.awt.FontMetrics fm=g.getFontMetrics();
        g.drawString(text,21,(getHeight()+fm.getAscent()-fm.getDescent())/2); g.dispose();
    }
    @Override public AccessibleContext getAccessibleContext() { if(accessibleContext==null)accessibleContext=new AccessibleStatusBadge();return accessibleContext; }
    protected class AccessibleStatusBadge extends AccessibleJComponent { private static final long serialVersionUID=1L; }
}
