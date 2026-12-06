package com.citymove.ui.component;

import com.citymove.ui.icon.CityMoveIcons;
import com.citymove.ui.navigation.NavItem;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import javax.swing.JPanel;
import java.awt.event.ActionListener;
import java.util.Arrays;
import static org.junit.jupiter.api.Assertions.*;

class ComponentConstructionTest {
    @BeforeAll static void headless(){System.setProperty("java.awt.headless","true");}
    @Test void sharedComponentsConstructWithoutConnectingToServices(){
        assertNotNull(new AppHeader("Title","Subtitle",new JPanel()));
        assertNotNull(new AppSidebar("CityMove","Control",Arrays.asList(new NavItem("map","Map",CityMoveIcons.Name.OVERVIEW)),"map",id->{}));
        assertNotNull(new StatusBadge("Active",StatusBadge.Tone.ACTIVE));
        assertNotNull(new ConnectionBadge(ConnectionBadge.State.CONNECTED,"Server connected"));
        assertNotNull(new LineChip("Line 1",1));assertNotNull(new Card());assertNotNull(new StatCard("Total", "3"));
        assertNotNull(CityMoveButtons.primary("Save"));assertNotNull(new DataTable(new javax.swing.table.DefaultTableModel(),28));
        assertNotNull(new FormTextField());assertNotNull(new FormComboBox<String>());assertNotNull(new FieldLabel("Name"));
        FormTextField textField = new FormTextField();
        FormComboBox<String> comboBox = new FormComboBox<String>();
        assertEquals(36, textField.getPreferredSize().height);
        assertEquals(36, textField.getMaximumSize().height);
        assertEquals(36, comboBox.getPreferredSize().height);
        assertEquals(36, comboBox.getMaximumSize().height);
        assertNotNull(new WrapLayout());
        assertNotNull(new CityMoveCheckBox("Select"));assertNotNull(new SegmentedNavigation(new java.util.LinkedHashMap<String,String>(){{put("a","A");}},"a",e->{}));
        ActionListener noop=e->{};assertNotNull(new MapControls(noop,noop,noop));assertNotNull(new InlineMessage(InlineMessage.Kind.INFO,"Info"));assertNotNull(new EmptyState("Empty",null));
    }
    @Test void statusToneSuppliesExpectedPresentation(){
        StatusBadge active=new StatusBadge("Active",StatusBadge.Tone.ACTIVE);
        StatusBadge broken=new StatusBadge("Out of service",StatusBadge.Tone.BROKEN);
        assertEquals("Active",active.getText());assertEquals(0x16A34A,active.getDotColor().getRGB()&0xFFFFFF);
        assertEquals(0xDC2626,broken.getDotColor().getRGB()&0xFFFFFF);
    }
}
