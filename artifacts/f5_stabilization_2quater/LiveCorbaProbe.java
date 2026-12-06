import com.citymove.common.config.AppConfig;
import com.citymove.corba.*;
import org.omg.CORBA.ORB;
import org.omg.CosNaming.*;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.regex.*;
public final class LiveCorbaProbe {
  static final DateTimeFormatter F=DateTimeFormatter.ISO_OFFSET_DATE_TIME.withZone(ZoneId.of("Africa/Lagos"));
  static String host(ORB orb,org.omg.CORBA.Object o){String s=orb.object_to_string(o);byte[] b=new byte[(s.length()-4)/2];for(int i=0;i<b.length;i++)b[i]=(byte)Integer.parseInt(s.substring(4+i*2,6+i*2),16);Matcher m=Pattern.compile("(?:[0-9]{1,3}\\.){3}[0-9]{1,3}").matcher(new String(b,StandardCharsets.ISO_8859_1));return m.find()?m.group():"no-ipv4";}
  static String time(long t){return t==0?"0":F.format(Instant.ofEpochMilli(t));}
  static String status(BusStatus s){if(s.value()==BusStatus._EN_SERVICE)return "EN_SERVICE";if(s.value()==BusStatus._EN_RETARD)return "EN_RETARD";if(s.value()==BusStatus._EN_PANNE)return "EN_PANNE";if(s.value()==BusStatus._HORS_LIGNE)return "HORS_LIGNE";return "UNKNOWN_"+s.value();}
  public static void main(String[] args)throws Exception{
    System.out.println("capture="+F.format(Instant.now()));ORB orb=ORB.init(new String[]{"-ORBInitialHost","localhost","-ORBInitialPort","1050"},null);
    try{NamingContextExt n=NamingContextExtHelper.narrow(orb.resolve_initial_references("NameService"));BindingListHolder l=new BindingListHolder();BindingIteratorHolder it=new BindingIteratorHolder();n.list(20,l,it);System.out.println("bindings="+l.value.length);
      org.omg.CORBA.Object ar=n.resolve_str(AppConfig.CORBA_ADMIN_SERVICE),cr=n.resolve_str(AppConfig.CORBA_CONTROL_SERVICE),pr=n.resolve_str(AppConfig.CORBA_PASSENGER_SERVICE);
      System.out.println("IOR|admin="+host(orb,ar)+"|control="+host(orb,cr)+"|passenger="+host(orb,pr));
      AdminService a=AdminServiceHelper.narrow(ar);ControlService c=ControlServiceHelper.narrow(cr);PassengerService p=PassengerServiceHelper.narrow(pr);
      BusDTO[] buses=a.listAllBuses();System.out.println("buses="+buses.length);for(BusDTO b:buses)System.out.println("BUS|"+b.id+"|"+status(b.status)+"|"+b.x+"|"+b.y+"|"+b.targetStationId+"|"+time(b.lastUpdated));
      for(ScheduledTripDTO t:a.listScheduledTrips())System.out.println("TRIP|"+t.tripId+"|"+t.busId+"|"+time(t.departureAtEpochMillis));
      for(String station:new String[]{"ST-3","ST-7","ST-10"}){
        for(EtaDTO e:p.getEstimatedArrivals(station))System.out.println("LIVE_ETA|"+e.busId+"|"+e.stationId+"|"+e.estimatedMinutes);
        for(ScheduledArrivalDTO e:p.getScheduledArrivals(station))System.out.println("SCHEDULED|"+e.tripId+"|"+e.busId+"|"+e.stationId+"|"+time(e.plannedArrivalAtEpochMillis)+"|etaAvailable="+e.etaAvailable+"|minutes="+e.estimatedMinutes+"|statusAvailable="+e.statusAvailable);
      }
      AlertDTO[] alerts=c.getRecentAlerts();System.out.println("alerts="+alerts.length);for(AlertDTO x:alerts)System.out.println("ALERT|"+x.busId+"|"+x.alertType+"|"+time(x.timestamp));
      if(buses.length!=6)throw new IllegalStateException("Expected six buses");if(!"127.0.0.1".equals(host(orb,ar))||!"127.0.0.1".equals(host(orb,cr))||!"127.0.0.1".equals(host(orb,pr)))throw new IllegalStateException("Bad servant IOR host");
    }finally{orb.destroy();}}
}
