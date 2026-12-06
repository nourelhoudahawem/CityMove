package com.citymove.ui.component;

import com.citymove.ui.theme.CityMoveTokens;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import java.awt.BorderLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;

/** In-context information or error message; it performs no actions or I/O. */
public final class InlineMessage extends JPanel {
    public enum Kind { INFO, ERROR }
    private final Kind kind;
    public InlineMessage(Kind kind, String message) {
        super(new BorderLayout());
        if (kind == null || message == null) {
            throw new IllegalArgumentException("Message kind and text are required.");
        }
        this.kind = kind;
        JTextArea label = new JTextArea(message);
        label.setEditable(false);
        label.setFocusable(false);
        label.setOpaque(false);
        label.setLineWrap(true);
        label.setWrapStyleWord(true);
        label.setBorder(javax.swing.BorderFactory.createEmptyBorder());
        label.setFont(CityMoveTokens.font(CityMoveTokens.FontRole.TABLE_CELL));
        label.setForeground(kind == Kind.ERROR ? CityMoveTokens.BROKEN_TEXT : CityMoveTokens.ACCENT_TEXT);
        add(label, BorderLayout.CENTER);
        setOpaque(false);
        setBorder(javax.swing.BorderFactory.createEmptyBorder(8, 12, 8, 12));
        getAccessibleContext().setAccessibleName(message);
    }
    @Override protected void paintComponent(Graphics graphics){Graphics2D g=(Graphics2D)graphics.create();g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);g.setColor(kind==Kind.ERROR?CityMoveTokens.BROKEN_TINT:CityMoveTokens.ACCENT_TINT);g.fillRoundRect(0,0,getWidth(),getHeight(),CityMoveTokens.CONTROL_RADIUS*2,CityMoveTokens.CONTROL_RADIUS*2);g.dispose();super.paintComponent(graphics);}
}
