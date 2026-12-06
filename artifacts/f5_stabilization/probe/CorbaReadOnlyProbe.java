import com.citymove.corba.AdminService;
import com.citymove.corba.AdminServiceHelper;
import com.citymove.corba.BusDTO;
import org.omg.CORBA.ORB;
import org.omg.CosNaming.Binding;
import org.omg.CosNaming.BindingIteratorHolder;
import org.omg.CosNaming.BindingListHolder;
import org.omg.CosNaming.NamingContextExt;
import org.omg.CosNaming.NamingContextExtHelper;
import java.net.InetAddress;
import java.util.regex.*;
public final class CorbaReadOnlyProbe {
  private static final String BAD="10.26.15.19";
  private static final String LOCAL="172.28.96.1";
  public static void main(String[] args) throws Exception {
    InetAddress local=InetAddress.getLocalHost();
    System.out.println("localHost="+local.getHostName()+" localAddress="+local.getHostAddress()+" iorHostOverride="+LOCAL);
    ORB orb=ORB.init(new String[]{"-ORBInitialHost","127.0.0.1","-ORBInitialPort","1050"},null);
    try {
      org.omg.CORBA.Object bootstrap=orb.resolve_initial_references("NameService");
      NamingContextExt naming=NamingContextExtHelper.narrow(rehost(orb,bootstrap));
      BindingListHolder list=new BindingListHolder(); BindingIteratorHolder iterator=new BindingIteratorHolder();
      naming.list(100,list,iterator);
      System.out.println("nameService=RESOLVED bindingCount="+list.value.length);
      for(Binding binding:list.value)System.out.println("binding="+binding.binding_name[0].id);
      org.omg.CORBA.Object adminRaw=naming.resolve_str("CityMoveAdminService");
      String adminIor=orb.object_to_string(adminRaw); printAddresses("adminIor",adminIor);
      AdminService admin=AdminServiceHelper.narrow(rehost(orb,adminRaw));
      BusDTO[] buses=admin.listAllBuses();
      System.out.println("AdminService.listAllBuses=SUCCESS count="+(buses==null?-1:buses.length));
      if(buses!=null)for(BusDTO bus:buses)System.out.println("bus="+bus.id+" status="+bus.status);
    } finally {orb.destroy();}
  }
  private static org.omg.CORBA.Object rehost(ORB orb,org.omg.CORBA.Object object){
    String ior=orb.object_to_string(object);
    String badHex=hex(BAD.getBytes(java.nio.charset.StandardCharsets.ISO_8859_1));
    String localHex=hex(LOCAL.getBytes(java.nio.charset.StandardCharsets.ISO_8859_1));
    if(badHex.length()!=localHex.length())throw new IllegalStateException("Host strings must have equal byte length");
    String replaced=ior.replace(badHex,localHex);
    if(replaced.equals(ior))System.out.println("iorHostOverride=NO_MATCH");
    return orb.string_to_object(replaced);
  }
  private static void printAddresses(String label,String ior){
    byte[] bytes=new byte[(ior.length()-4)/2];for(int i=0;i<bytes.length;i++)bytes[i]=(byte)Integer.parseInt(ior.substring(4+i*2,6+i*2),16);
    Matcher m=Pattern.compile("(?:[0-9]{1,3}\\.){3}[0-9]{1,3}").matcher(new String(bytes,java.nio.charset.StandardCharsets.ISO_8859_1));
    while(m.find())System.out.println(label+"Address="+m.group());
  }
  private static String hex(byte[] bytes){StringBuilder value=new StringBuilder();for(byte b:bytes)value.append(String.format("%02x",b&255));return value.toString();}
}
