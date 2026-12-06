package com.citymove.ui.map;

/** Immutable map projection of a bus; status remains caller-provided display wording. */
public final class MapBus {
    private final String id,lineId,status,targetStationId; private final double x,y,speedKmh; private final boolean selected;
    public MapBus(String id,String lineId,String status,String targetStationId,double x,double y,double speedKmh,boolean selected){if(id==null||status==null||!finite(x)||!finite(y)||!finite(speedKmh))throw new IllegalArgumentException("Bus identity, status and finite values are required.");this.id=id;this.lineId=lineId;this.status=status;this.targetStationId=targetStationId;this.x=x;this.y=y;this.speedKmh=speedKmh;this.selected=selected;}
    private static boolean finite(double n){return !Double.isNaN(n)&&!Double.isInfinite(n);}
    public String getId(){return id;} public String getLineId(){return lineId;} public String getStatus(){return status;} public String getTargetStationId(){return targetStationId;} public double getX(){return x;} public double getY(){return y;} public double getSpeedKmh(){return speedKmh;} public boolean isSelected(){return selected;}
}
