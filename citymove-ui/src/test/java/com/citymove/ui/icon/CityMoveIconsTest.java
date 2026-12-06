package com.citymove.ui.icon;

import com.citymove.ui.theme.CityMoveTokens;
import org.junit.jupiter.api.Test;
import javax.swing.JButton;
import java.awt.image.BufferedImage;
import static org.junit.jupiter.api.Assertions.*;

class CityMoveIconsTest {
    @Test void iconOnlyControlsHaveAccessibleNameAndRenderableSvg(){
        JButton button=new JButton();CityMoveIcons.apply(button,CityMoveIcons.Name.BELL,18,CityMoveTokens.NAVY,"Open alerts");
        assertEquals("Open alerts",button.getAccessibleContext().getAccessibleName());assertEquals("Open alerts",button.getToolTipText());
        BufferedImage image=new BufferedImage(24,24,BufferedImage.TYPE_INT_ARGB);java.awt.Graphics graphics=image.getGraphics();button.getIcon().paintIcon(button,graphics,3,3);graphics.dispose();
    }
}
