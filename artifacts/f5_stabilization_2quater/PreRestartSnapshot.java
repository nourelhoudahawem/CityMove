import com.citymove.common.config.AppConfig;
import com.citymove.corba.*;
import org.omg.CORBA.ORB;
import org.omg.CosNaming.*;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.regex.*;

public final class PreRestartSnapshot {
  private static final DateTimeFormatter F = DateTimeFormatter.ISO_OFFSET_DATE_TIME.withZone(ZoneId.of("Africa/Lagos"));
  private static org.omg.CORBA.Object localize(ORB orb, org.omg.CORBA.Object ref) {
    String ior=orb.object_to_string(ref);
    byte[] raw=new byte[(ior.length()-4)/2]; for(int j=0;j<raw.length;j++) raw[j]=(byte)Integer.parseInt(ior.substring(4+j*2,6+j*2),16);
    byte[] a="10.26.15.19".getBytes(StandardCharsets.ISO_8859_1), b="172.28.96.1".getBytes(StandardCharsets.ISO_8859_1);
    for(int i=0;i<=raw.length-a.length;i++){ boolean eq=true; for(int k=0;k<a.length;k++)if(raw[i+k]!=a[k]){eq=false;break;} if(eq)System.arraycopy(b,0,raw,i,b.length); }
    StringBuilder out=new StringBuilder("IOR:"); for(byte v:raw)out.append(String.format("%02X",v&255));
    return orb.string_to_object(out.toString());
  }
  private static String time(long millis){return millis==0?"0":F.format(Instant.ofEpochMilli(millis));}
  public static void main(String[] args) throws Exception {
    System.out.println("capture="+F.format(Instant.now()));
    ORB orb=ORB.init(new String[]{"-ORBInitialHost","localhost","-ORBInitialPort","1050"},null);
    try {
      NamingContextExt naming=NamingContextExtHelper.narrow(localize(orb,orb.resolve_initial_references("NameService")));
      BindingListHolder bl=new BindingListHolder(); BindingIteratorHolder bi=new BindingIteratorHolder(); naming.list(20,bl,bi);
      for(Binding x:bl.value)System.out.println("binding="+x.binding_name[0].id);
      AdminService admin=AdminServiceHelper.narrow(localize(orb,naming.resolve_str(AppConfig.CORBA_ADMIN_SERVICE)));
      ControlService control=ControlServiceHelper.narrow(localize(orb,naming.resolve_str(AppConfig.CORBA_CONTROL_SERVICE)));
      PassengerService pass=PassengerServiceHelper.narrow(localize(orb,naming.resolve_str(AppConfig.CORBA_PASSENGER_SERVICE)));
      BusDTO[] buses=admin.listAllBuses(); for(BusDTO b:buses)System.out.println("BUS|"+b.id+"|"+b.plateNumber+"|"+b.lineId+"|"+b.status.value()+"|"+b.x+"|"+b.y+"|"+b.speedKmh+"|"+b.targetStationId+"|"+time(b.lastUpdated));
      for(LineDTO l:admin.listAllLines())System.out.println("LINE|"+l.id+"|"+l.name+"|"+l.colorHex+"|"+String.join(",",l.stationIds));
      for(StationDTO s:admin.listAllStations())System.out.println("STATION|"+s.id+"|"+s.name+"|"+s.x+"|"+s.y);
      for(ScheduledTripDTO t:admin.listScheduledTrips()){StringBuilder stops=new StringBuilder();for(ScheduledStopDTO q:t.stops){if(stops.length()>0)stops.append(",");stops.append(q.stationId).append("@").append(time(q.plannedArrivalAtEpochMillis));}System.out.println("TRIP|"+t.tripId+"|"+t.lineId+"|"+t.busId+"|"+time(t.departureAtEpochMillis)+"|"+stops);}
      for(AlertDTO a:control.getRecentAlerts())System.out.println("ALERT|"+a.id+"|"+a.busId+"|"+a.alertType+"|"+a.message+"|"+time(a.timestamp)+"|"+a.acknowledged);
      for(IncidentDTO i:control.getRecentIncidents())System.out.println("INCIDENT|"+i.id+"|"+i.busId+"|"+i.lineId+"|"+i.incidentType+"|"+i.description+"|"+time(i.reportedAt)+"|"+i.resolved+"|"+time(i.resolvedAt));
      System.out.println("PASSENGER_STATIONS="+pass.getLines().length);
    } finally {orb.destroy();}
  }
}
