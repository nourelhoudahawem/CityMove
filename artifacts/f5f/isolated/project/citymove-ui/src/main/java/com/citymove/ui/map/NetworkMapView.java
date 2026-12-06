package com.citymove.ui.map;

import javax.swing.JComponent;
import java.util.function.Consumer;

/** Contract for a reusable map renderer; callbacks report selection only and never access a service. */
public interface NetworkMapView {
    JComponent getComponent();
    void setData(NetworkMapData data);
    void setOnBusSelected(Consumer<String> listener);
    void setOnStationSelected(Consumer<String> listener);
}
