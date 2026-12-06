package com.citymove.ui.navigation;

import com.citymove.ui.icon.CityMoveIcons;

/** Immutable navigation metadata supplied by an application shell. */
public final class NavItem {
    private final String id,label; private final CityMoveIcons.Name icon; private final String count;
    public NavItem(String id,String label,CityMoveIcons.Name icon){this(id,label,icon,null);}
    public NavItem(String id,String label,CityMoveIcons.Name icon,String count){if(id==null||label==null||icon==null)throw new IllegalArgumentException("Navigation id, label and icon are required.");this.id=id;this.label=label;this.icon=icon;this.count=count;}
    public String getId(){return id;} public String getLabel(){return label;} public CityMoveIcons.Name getIcon(){return icon;} public String getCount(){return count;}
}
