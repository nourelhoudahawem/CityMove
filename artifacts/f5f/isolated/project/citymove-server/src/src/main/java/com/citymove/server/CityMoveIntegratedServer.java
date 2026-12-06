package com.citymove.server;

import com.citymove.common.config.AppConfig;
import com.citymove.server.corba.AdminServiceServant;
import com.citymove.server.corba.ControlServiceServant;
import com.citymove.server.corba.PassengerServiceServant;
import com.citymove.server.messaging.AlertPublicationService;
import com.citymove.server.messaging.BusCommunicationMonitor;
import com.citymove.server.messaging.IncidentPublicationService;
import com.citymove.server.messaging.JmsAlertProducer;
import com.citymove.server.messaging.JmsIncidentProducer;
import com.citymove.server.messaging.NetworkEventService;
import com.citymove.server.repository.DataSeeder;
import com.citymove.server.repository.NetworkRepository;
import com.citymove.server.tcp.TcpTelemetryServer;
import com.citymove.corba.AdminServiceHelper;
import com.citymove.corba.ControlServiceHelper;
import com.citymove.corba.PassengerServiceHelper;
import org.omg.CORBA.ORB;
import org.omg.CosNaming.NamingContextExt;
import org.omg.CosNaming.NamingContextExtHelper;
import org.omg.PortableServer.POA;
import org.omg.PortableServer.POAHelper;

import java.io.BufferedReader;
import java.io.InputStreamReader;

/** Serveur de démonstration : CORBA, TCP et JMS partagent le même repository. */
public final class CityMoveIntegratedServer {
    private CityMoveIntegratedServer() { }

    public static void main(String[] args) throws Exception {
        String host=args.length>0?args[0]:AppConfig.ORBD_HOST;
        int namingPort=args.length>1?Integer.parseInt(args[1]):AppConfig.ORBD_PORT;
        int tcpPort=args.length>2?Integer.parseInt(args[2]):AppConfig.TCP_SERVER_PORT;
        String tcpBindAddress=args.length>3?args[3]:AppConfig.tcpServerBindAddress();
        boolean f5fTestProfile="f5f-isolated-test".equals(System.getProperty("citymove.profile"));
        String brokerUrl=System.getProperty("java.naming.provider.url",AppConfig.ACTIVEMQ_BROKER_URL);
        if(f5fTestProfile&&(namingPort==AppConfig.ORBD_PORT||tcpPort==AppConfig.TCP_SERVER_PORT
                ||!"127.0.0.1".equals(tcpBindAddress)||isSharedOrRemoteBroker(brokerUrl)))
            throw new IllegalArgumentException("Le profil F5F exige des ports CORBA/TCP et un broker JMS privés, distincts de CityMove.");
        final ORB orb=ORB.init(new String[]{"-ORBInitialHost",host,"-ORBInitialPort",String.valueOf(namingPort)},null);
            NamingContextExt naming=null;String[] names=new String[0];
        try {
            POA root=POAHelper.narrow(orb.resolve_initial_references("RootPOA"));
            root.the_POAManager().activate();
            naming=NamingContextExtHelper.narrow(orb.resolve_initial_references("NameService"));
            NetworkRepository repository=new NetworkRepository();
            if (f5fTestProfile) {
                DataSeeder.seed(repository);
                F5FTestDataSeeder.seed(repository);
            } else {
                DataSeeder.seedIfEmpty(repository);
            }
            try(JmsAlertProducer alerts=new JmsAlertProducer();JmsIncidentProducer incidents=new JmsIncidentProducer()) {
                NetworkEventService events=new NetworkEventService(new AlertPublicationService(repository,alerts),new IncidentPublicationService(repository,incidents));
                org.omg.CORBA.Object admin=root.servant_to_reference(new AdminServiceServant(repository));
                org.omg.CORBA.Object control=root.servant_to_reference(new ControlServiceServant(repository,events));
                org.omg.CORBA.Object passenger=root.servant_to_reference(new PassengerServiceServant(repository));
                naming.rebind(naming.to_name(AppConfig.CORBA_ADMIN_SERVICE),AdminServiceHelper.narrow(admin));
                naming.rebind(naming.to_name(AppConfig.CORBA_CONTROL_SERVICE),ControlServiceHelper.narrow(control));
                naming.rebind(naming.to_name(AppConfig.CORBA_PASSENGER_SERVICE),PassengerServiceHelper.narrow(passenger));
                names=new String[]{AppConfig.CORBA_ADMIN_SERVICE,AppConfig.CORBA_CONTROL_SERVICE,AppConfig.CORBA_PASSENGER_SERVICE};
                try(BusCommunicationMonitor monitor=new BusCommunicationMonitor(repository,events);
                    TcpTelemetryServer tcp=new TcpTelemetryServer(repository,tcpPort,events,tcpBindAddress)) {
                    monitor.start();tcp.start();
                    Runtime.getRuntime().addShutdownHook(new Thread(()->orb.shutdown(false),"citymove-integrated-shutdown"));
                    System.out.println("READY CORBA host="+host+" namingPort="+namingPort+" TCP port="+tcp.getPort()+" JMS="+AppConfig.ACTIVEMQ_BROKER_URL);
                    System.out.println("Tapez stop pour arrêter proprement le serveur.");System.out.flush();watchInput(orb);orb.run();
                }
            }
        } finally {
            if(naming!=null)for(String name:names)try{naming.unbind(naming.to_name(name));}catch(Exception ignored){}
            orb.destroy();
        }
    }

    private static void watchInput(final ORB orb){
        Thread thread=new Thread(()->{try(BufferedReader input=new BufferedReader(new InputStreamReader(System.in))){String line;while((line=input.readLine())!=null)if("stop".equalsIgnoreCase(line.trim())){orb.shutdown(false);return;}}catch(Exception ignored){}},"citymove-integrated-console");
        thread.setDaemon(true);thread.start();
    }

    private static boolean isSharedOrRemoteBroker(String brokerUrl) {
        if (brokerUrl == null || !(brokerUrl.startsWith("tcp://127.0.0.1:")
                || brokerUrl.startsWith("tcp://localhost:"))) return true;
        return AppConfig.ACTIVEMQ_BROKER_URL.equalsIgnoreCase(brokerUrl)
                || "tcp://127.0.0.1:61616".equalsIgnoreCase(brokerUrl);
    }
}
