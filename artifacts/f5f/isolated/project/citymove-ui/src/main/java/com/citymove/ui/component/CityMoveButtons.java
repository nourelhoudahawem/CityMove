package com.citymove.ui.component;

import com.citymove.ui.theme.CityMoveTokens;
import javax.swing.JButton;
import javax.swing.border.LineBorder;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.AlphaComposite;
import java.awt.Graphics;
import java.awt.Graphics2D;

/** Factories for the three approved button treatments and size variants. */
public final class CityMoveButtons {
    public enum Kind { PRIMARY, SECONDARY, DANGER }
    public enum Size { SMALL(28), STANDARD(32), LARGE(44); final int height; Size(int h){height=h;} }
    private CityMoveButtons() { }
    public static JButton primary(String text) { return create(text,Kind.PRIMARY,Size.STANDARD); }
    public static JButton secondary(String text) { return create(text,Kind.SECONDARY,Size.STANDARD); }
    public static JButton danger(String text) { return create(text,Kind.DANGER,Size.STANDARD); }
    public static JButton create(String text, Kind kind, Size size) {
        if(text==null||kind==null||size==null)throw new IllegalArgumentException("Button text, kind and size are required.");
        JButton b=new StyledButton(text); b.setFont(CityMoveTokens.font(Font.BOLD,13)); b.setFocusPainted(true); b.setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
        b.setPreferredSize(new Dimension(b.getPreferredSize().width+20,size.height));
        switch(kind){case PRIMARY:b.setBackground(CityMoveTokens.ACCENT);b.setForeground(Color.WHITE);b.setBorder(new LineBorder(CityMoveTokens.ACCENT,1,true));break;
            case DANGER:b.setBackground(CityMoveTokens.SURFACE);b.setForeground(CityMoveTokens.DANGER_TEXT);b.setBorder(new LineBorder(CityMoveTokens.DANGER_BORDER,1,true));break;
            default:b.setBackground(CityMoveTokens.SURFACE);b.setForeground(CityMoveTokens.NAVY);b.setBorder(new LineBorder(CityMoveTokens.INPUT_BORDER,1,true));}
        b.setOpaque(true); b.putClientProperty("CityMove.disabledOpacity",CityMoveTokens.DISABLED_ALPHA); return b;
    }
    private static final class StyledButton extends JButton {
        StyledButton(String text){super(text);}
        @Override protected void paintComponent(Graphics graphics){if(isEnabled()){super.paintComponent(graphics);return;}Graphics2D g=(Graphics2D)graphics.create();g.setComposite(AlphaComposite.SrcOver.derive(CityMoveTokens.DISABLED_ALPHA));super.paintComponent(g);g.dispose();}
    }
}
