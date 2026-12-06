package com.citymove.ui.dialog;

import com.citymove.ui.component.CityMoveButtons;
import com.citymove.ui.theme.CityMoveTokens;
import javax.swing.BorderFactory;
import javax.swing.JDialog;
import javax.swing.JPanel;
import javax.swing.JButton;
import javax.swing.JRootPane;
import javax.swing.JScrollPane;
import javax.swing.KeyStroke;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.GraphicsEnvironment;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;

/** Modal dialog convention with centered placement, Enter default action, and Escape cancellation. */
public class CityMoveDialog extends JDialog {
    public CityMoveDialog(Window owner,String title,JPanel body,JButton primary,Runnable cancel){
        super(owner,title,ModalityType.APPLICATION_MODAL);if(body==null||primary==null||cancel==null)throw new IllegalArgumentException("Body, primary action and cancel callback are required.");
        JPanel root=new JPanel(new BorderLayout(0,CityMoveTokens.SPACE_16));root.setBackground(CityMoveTokens.SURFACE);root.setBorder(BorderFactory.createEmptyBorder(24,24,24,24));
        javax.swing.JLabel heading=new javax.swing.JLabel(title);heading.setFont(CityMoveTokens.font(java.awt.Font.BOLD,18));heading.setForeground(CityMoveTokens.NAVY);
        JScrollPane bodyScroll=new JScrollPane(body,JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        bodyScroll.setBorder(BorderFactory.createEmptyBorder());
        bodyScroll.setOpaque(false);
        bodyScroll.getViewport().setOpaque(false);
        bodyScroll.getVerticalScrollBar().setUnitIncrement(16);
        JPanel content=new JPanel(new BorderLayout(0,CityMoveTokens.SPACE_16));content.setOpaque(false);content.add(heading,BorderLayout.NORTH);content.add(bodyScroll,BorderLayout.CENTER);root.add(content,BorderLayout.CENTER);
        Runnable closeAction=()->{cancel.run();dispose();};
        JPanel footer=new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.RIGHT,8,0));footer.setOpaque(false);JButton cancelButton=CityMoveButtons.secondary("Cancel");cancelButton.addActionListener(e->closeAction.run());footer.add(cancelButton);footer.add(primary);root.add(footer,BorderLayout.SOUTH);setContentPane(root);
        getRootPane().setDefaultButton(primary);bindEscape(getRootPane(),closeAction);setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        Dimension bodyPref=body.getPreferredSize();
        int width=Math.max(480,Math.min(680,bodyPref.width+84));
        int maxHeight=maxDialogHeight(owner);
        int height=Math.min(maxHeight,Math.max(220,bodyPref.height+164));
        setPreferredSize(new Dimension(width,height));
        pack();setLocationRelativeTo(owner);
        javax.swing.SwingUtilities.invokeLater(()->bodyScroll.getVerticalScrollBar().setValue(0));
        addWindowListener(new WindowAdapter(){@Override public void windowClosing(WindowEvent e){closeAction.run();}});
    }
    private static int maxDialogHeight(Window owner){
        int screenMax=640;
        if(!GraphicsEnvironment.isHeadless()){
            try{screenMax=Math.max(480,GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds().height-64);}
            catch(RuntimeException ignored){}
        }
        if(owner!=null&&owner.getHeight()>0){
            return Math.min(screenMax,Math.max(480,owner.getHeight()-48));
        }
        return screenMax;
    }
    /** Public for focused headless tests of keyboard conventions. */
    public static void bindEscape(JRootPane root,Runnable cancel){root.getInputMap(JRootPane.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke("ESCAPE"),"citymove.cancel");root.getActionMap().put("citymove.cancel",new javax.swing.AbstractAction(){public void actionPerformed(ActionEvent e){cancel.run();}});}
}
