package com.citymove.ui.navigation;

import org.junit.jupiter.api.Test;
import javax.swing.JPanel;
import java.awt.CardLayout;
import static org.junit.jupiter.api.Assertions.*;

class NavigationControllerTest {
    @Test void registeredPagesAreShownByIdOnEdt() throws Exception {
        javax.swing.SwingUtilities.invokeAndWait(()->{
            JPanel host=new JPanel(new CardLayout());CardLayout layout=(CardLayout)host.getLayout();
            NavigationController nav=new NavigationController(host,layout);JPanel first=new JPanel(),second=new JPanel();
            nav.addPage("first",first);nav.addPage("second",second);nav.show("second");
            assertEquals("second",nav.getSelectedId());assertEquals(2,nav.getPageCount());assertSame(second,host.getComponent(1));
            assertThrows(IllegalArgumentException.class,()->nav.show("missing"));
        });
    }
    @Test void rejectsNavigationOffEdt(){
        final NavigationController[] ref=new NavigationController[1];
        try{javax.swing.SwingUtilities.invokeAndWait(()->{JPanel host=new JPanel(new CardLayout());ref[0]=new NavigationController(host,(CardLayout)host.getLayout());ref[0].addPage("one",new JPanel());});}
        catch(Exception e){throw new AssertionError(e);}
        assertThrows(IllegalStateException.class,()->ref[0].show("one"));
    }
}
