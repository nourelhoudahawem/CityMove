package com.citymove.ui.dialog;

import org.junit.jupiter.api.Test;
import javax.swing.JRootPane;
import java.awt.event.ActionEvent;
import java.util.concurrent.atomic.AtomicBoolean;
import static org.junit.jupiter.api.Assertions.*;

class CityMoveDialogTest {
    @Test void escapeBindingInvokesCancelCallback(){
        JRootPane root=new JRootPane();AtomicBoolean cancelled=new AtomicBoolean();CityMoveDialog.bindEscape(root,()->cancelled.set(true));
        javax.swing.Action action=root.getActionMap().get("citymove.cancel");assertNotNull(action);action.actionPerformed(new ActionEvent(root,ActionEvent.ACTION_PERFORMED,"escape"));assertTrue(cancelled.get());
    }
}
