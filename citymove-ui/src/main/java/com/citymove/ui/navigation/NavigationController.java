package com.citymove.ui.navigation;

import javax.swing.JPanel;
import java.awt.CardLayout;
import java.util.LinkedHashMap;
import java.util.Map;

/** CardLayout-backed page registry. Page registration and selection are EDT operations. */
public final class NavigationController {
    private final CardLayout layout; private final JPanel host; private final Map<String,JPanel> pages=new LinkedHashMap<String,JPanel>(); private String selected;
    public NavigationController(JPanel host,CardLayout layout){if(host==null||layout==null)throw new IllegalArgumentException("Host and CardLayout are required.");this.host=host;this.layout=layout;}
    public void addPage(String id,JPanel page){if(!javax.swing.SwingUtilities.isEventDispatchThread())throw new IllegalStateException("Pages must be registered on the Swing EDT.");if(id==null||page==null||pages.containsKey(id))throw new IllegalArgumentException("Page id must be unique and page non-null.");pages.put(id,page);host.add(page,id);if(selected==null)selected=id;}
    public void show(String id){if(!pages.containsKey(id))throw new IllegalArgumentException("Unknown page: "+id);if(!javax.swing.SwingUtilities.isEventDispatchThread())throw new IllegalStateException("Navigation must be changed on the Swing EDT.");layout.show(host,id);selected=id;}
    public String getSelectedId(){return selected;} public boolean contains(String id){return pages.containsKey(id);} public int getPageCount(){return pages.size();}
}
