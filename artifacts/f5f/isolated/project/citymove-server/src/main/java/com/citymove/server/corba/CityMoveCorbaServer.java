package com.citymove.server.corba;

import com.citymove.common.config.AppConfig;
import com.citymove.server.repository.DataSeeder;
import com.citymove.server.repository.NetworkRepository;
import com.citymove.corba.AdminService;
import com.citymove.corba.AdminServiceHelper;
import com.citymove.corba.ControlService;
import com.citymove.corba.ControlServiceHelper;
import com.citymove.corba.PassengerService;
import com.citymove.corba.PassengerServiceHelper;
import org.omg.CORBA.ORB;
import org.omg.CosNaming.NamingContextExt;
import org.omg.CosNaming.NamingContextExtHelper;
import org.omg.PortableServer.POA;
import org.omg.PortableServer.POAHelper;

import java.io.BufferedReader;
import java.io.InputStreamReader;

/** Point d'entree du serveur CORBA CityMove. */
public final class CityMoveCorbaServer {

    private CityMoveCorbaServer() {
    }

    public static void main(String[] args) throws Exception {
        String host = args.length > 0 ? args[0] : AppConfig.ORBD_HOST;
        int port = args.length > 1 ? Integer.parseInt(args[1]) : AppConfig.ORBD_PORT;
        String[] orbArgs = new String[]{"-ORBInitialHost", host, "-ORBInitialPort", String.valueOf(port)};

        final ORB orb = ORB.init(orbArgs, null);
        NamingContextExt naming = null;
        String[] boundNames = new String[0];
        try {
            POA rootPoa = POAHelper.narrow(orb.resolve_initial_references("RootPOA"));
            rootPoa.the_POAManager().activate();
            naming = NamingContextExtHelper.narrow(orb.resolve_initial_references("NameService"));

            NetworkRepository repository = new NetworkRepository();
            DataSeeder.seedIfEmpty(repository);

            AdminService admin = AdminServiceHelper.narrow(rootPoa.servant_to_reference(
                    new AdminServiceServant(repository)));
            ControlService control = ControlServiceHelper.narrow(rootPoa.servant_to_reference(
                    new ControlServiceServant(repository)));
            PassengerService passenger = PassengerServiceHelper.narrow(rootPoa.servant_to_reference(
                    new PassengerServiceServant(repository)));

            naming.rebind(naming.to_name(AppConfig.CORBA_ADMIN_SERVICE), admin);
            naming.rebind(naming.to_name(AppConfig.CORBA_CONTROL_SERVICE), control);
            naming.rebind(naming.to_name(AppConfig.CORBA_PASSENGER_SERVICE), passenger);
            boundNames = new String[]{AppConfig.CORBA_ADMIN_SERVICE,
                    AppConfig.CORBA_CONTROL_SERVICE, AppConfig.CORBA_PASSENGER_SERVICE};

            final ORB shutdownOrb = orb;
            Runtime.getRuntime().addShutdownHook(new Thread(new Runnable() {
                @Override
                public void run() {
                    shutdownOrb.shutdown(false);
                }
            }, "citymove-corba-shutdown"));

            System.out.println("READY host=" + host + " namingPort=" + port);
            System.out.flush();
            watchStandardInput(orb);
            orb.run();
        } finally {
            if (naming != null) {
                for (String name : boundNames) {
                    try {
                        naming.unbind(naming.to_name(name));
                    } catch (Exception ignored) {
                        // Le service de noms peut deja etre arrete pendant l'extinction.
                    }
                }
            }
            orb.destroy();
        }
    }

    private static void watchStandardInput(final ORB orb) {
        Thread watcher = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    BufferedReader input = new BufferedReader(new InputStreamReader(System.in));
                    String command;
                    while ((command = input.readLine()) != null) {
                        if ("stop".equalsIgnoreCase(command.trim())) {
                            orb.shutdown(false);
                            return;
                        }
                    }
                } catch (Exception ex) {
                    // La console peut etre indisponible quand le serveur tourne en arriere-plan.
                }
            }
        }, "citymove-corba-console");
        watcher.setDaemon(true);
        watcher.start();
    }
}
