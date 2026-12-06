import com.citymove.common.config.AppConfig;
import com.citymove.corba.*;
import org.omg.CORBA.ORB;
import org.omg.CosNaming.*;
import java.nio.charset.StandardCharsets;
import java.util.regex.*;
public final class CorbaDirectFixtureProbe {
  public static void main(String[] args) throws Exception {
    ORB orb=ORB.init(new String[]{"-ORBInitialHost","localhost","-ORBInitialPort",args[0]},null);
    try {
      NamingContextExt naming=NamingContextExtHelper.narrow(orb.resolve_initial_references("NameService"));
      BindingListHolder list=new BindingListHolder(); BindingIteratorHolder it=new BindingIteratorHolder();
      naming.list(20,list,it);
      System.out.println("bindingCount="+list.value.length);
      for(Binding b:list.value)System.out.println("binding="+b.binding_name[0].id);
      String[] names={AppConfig.CORBA_ADMIN_SERVICE,AppConfig.CORBA_CONTROL_SERVICE,AppConfig.CORBA_PASSENGER_SERVICE};
      org.omg.CORBA.Object[] refs=new org.omg.CORBA.Object[names.length];
      for(int i=0;i<names.length;i++){
        refs[i]=naming.resolve_str(names[i]);
        String ior=orb.object_to_string(refs[i]);
        byte[] raw=new byte[(ior.length()-4)/2];for(int j=0;j<raw.length;j++)raw[j]=(byte)Integer.parseInt(ior.substring(4+j*2,6+j*2),16);
        Matcher matcher=Pattern.compile("(?:[0-9]{1,3}\\.){3}[0-9]{1,3}").matcher(new String(raw,StandardCharsets.ISO_8859_1));
        String host=matcher.find()?matcher.group():"no-ipv4";
        System.out.println("resolved="+names[i]+" iorHost="+host+" directNarrow=SUCCESS");
      }
      AdminService admin=AdminServiceHelper.narrow(refs[0]);
      BusDTO[] buses=admin.listAllBuses();
      System.out.println("AdminService.listAllBuses="+(buses==null?"NULL":"SUCCESS count="+buses.length));
      if(buses!=null)for(BusDTO b:buses)System.out.println("bus="+b.id);
      if(buses==null||buses.length!=6)throw new IllegalStateException("Expected six fixture buses");
    } finally {orb.destroy();}
  }
}
