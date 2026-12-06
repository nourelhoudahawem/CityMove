import com.citymove.common.config.AppConfig;
import com.citymove.common.messaging.JmsJndiConnection;
import javax.jms.Connection;
public final class ReadOnlyJmsProbe {
  public static void main(String[] args) throws Exception {
    try(JmsJndiConnection j = new JmsJndiConnection()) {
      Object topic=j.lookupDestination(AppConfig.JNDI_ALERTS_TOPIC);
      Object queue=j.lookupDestination(AppConfig.JNDI_INCIDENTS_QUEUE);
      Connection c=j.connection();
      System.out.println("JMS=CONNECTED clientId="+c.getClientID()+" client="+c.getClass().getName());
      System.out.println("topic="+topic.getClass().getName()+" queue="+queue.getClass().getName());
    }
  }
}
