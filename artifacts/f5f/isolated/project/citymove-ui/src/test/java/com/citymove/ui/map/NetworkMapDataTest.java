package com.citymove.ui.map;

import org.junit.jupiter.api.Test;
import java.awt.Color;
import java.util.ArrayList;
import java.util.Arrays;
import static org.junit.jupiter.api.Assertions.*;

class NetworkMapDataTest {
    @Test void snapshotCopiesCollectionsAndPreservesOrderedLineStations(){
        ArrayList<MapLine> lines=new ArrayList<MapLine>();lines.add(new MapLine("L1","Line 1",Color.BLUE,Arrays.asList("S1","S2")));
        NetworkMapData data=new NetworkMapData(lines,null,null,"L1",null,null);lines.clear();
        assertEquals(1,data.getLines().size());assertEquals(Arrays.asList("S1","S2"),data.getLines().get(0).getStationIds());
        assertThrows(UnsupportedOperationException.class,()->data.getLines().clear());
    }
}
