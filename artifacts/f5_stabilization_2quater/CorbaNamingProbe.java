import org.omg.CORBA.ORB;
import org.omg.CosNaming.*;
import java.nio.charset.StandardCharsets;
import java.util.regex.*;
public final class CorbaNamingProbe {
  public static void main(String[] args) throws Exception {
    ORB orb=ORB.init(new String[]{"-ORBInitialHost","localhost","-ORBInitialPort","1050"},null);
    try {
      org.omg.CORBA.Object raw=orb.resolve_initial_references("NameService");
      String ior=orb.object_to_string(raw); byte[] b=new byte[(ior.length()-4)/2];
      for(int i=0;i<b.length;i++) b[i]=(byte)Integer.parseInt(ior.substring(4+2*i,6+2*i),16);
      Matcher m=Pattern.compile("(?:[0-9]{1,3}\\.){3}[0-9]{1,3}").matcher(new String(b,StandardCharsets.ISO_8859_1));
      String host=m.find()?m.group():"no-ipv4"; System.out.println("NameServiceIORHost="+host);
      NamingContextExt n=NamingContextExtHelper.narrow(raw); BindingListHolder l=new BindingListHolder(); BindingIteratorHolder it=new BindingIteratorHolder(); n.list(20,l,it);
      System.out.println("NamingReachable=true bindings="+l.value.length);
      for(Binding x:l.value)System.out.println("binding="+x.binding_name[0].id);
      if(!"127.0.0.1".equals(host)) throw new IllegalStateException("unexpected NameService IOR host "+host);
    } finally {orb.destroy();}
  }
}
