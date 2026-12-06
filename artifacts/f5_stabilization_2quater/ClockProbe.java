import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.TimeZone;
public final class ClockProbe {
  public static void main(String[] args){
    System.out.println("instant="+Instant.now());
    System.out.println("local="+OffsetDateTime.now().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME));
    System.out.println("zone="+ZoneId.systemDefault()+" tz="+TimeZone.getDefault().getID());
    System.out.println("epochMillis="+System.currentTimeMillis());
  }
}
