package com.citymove.ui.map;

/** Immutable map projection of a station. Coordinates use the domain's existing network coordinate space. */
public final class MapStation {
    private final String id,name; private final double x,y;
    public MapStation(String id,String name,double x,double y){if(id==null||name==null||Double.isNaN(x)||Double.isNaN(y)||Double.isInfinite(x)||Double.isInfinite(y))throw new IllegalArgumentException("Station identity and finite coordinates are required.");this.id=id;this.name=name;this.x=x;this.y=y;}
    public String getId(){return id;} public String getName(){return name;} public double getX(){return x;} public double getY(){return y;}
}
