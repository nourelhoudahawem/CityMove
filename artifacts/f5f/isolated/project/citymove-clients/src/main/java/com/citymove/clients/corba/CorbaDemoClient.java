package com.citymove.clients.corba;

import com.citymove.common.config.AppConfig;
import com.citymove.corba.AdminService;
import com.citymove.corba.AdminServiceHelper;
import com.citymove.corba.BusDTO;
import com.citymove.corba.ControlService;
import com.citymove.corba.ControlServiceHelper;
import com.citymove.corba.CityMoveException;
import com.citymove.corba.BusStatus;
import com.citymove.corba.LineDTO;
import com.citymove.corba.StationDTO;
import com.citymove.corba.PassengerService;
import com.citymove.corba.PassengerServiceHelper;
import org.omg.CORBA.ORB;
import org.omg.CosNaming.NamingContextExt;
import org.omg.CosNaming.NamingContextExtHelper;

/** Client en ligne de commande qui invoque les trois services CORBA distants. */
public final class CorbaDemoClient {

    private CorbaDemoClient() {
    }

    public static void main(String[] args) throws Exception {
        String host = args.length > 0 ? args[0] : AppConfig.ORBD_HOST;
        int port = args.length > 1 ? Integer.parseInt(args[1]) : AppConfig.ORBD_PORT;
        ORB orb = ORB.init(new String[]{"-ORBInitialHost", host, "-ORBInitialPort", String.valueOf(port)}, null);
        try {
            NamingContextExt naming = NamingContextExtHelper.narrow(orb.resolve_initial_references("NameService"));
            AdminService admin = AdminServiceHelper.narrow(naming.resolve_str(AppConfig.CORBA_ADMIN_SERVICE));
            ControlService control = ControlServiceHelper.narrow(naming.resolve_str(AppConfig.CORBA_CONTROL_SERVICE));
            PassengerService passenger = PassengerServiceHelper.narrow(
                    naming.resolve_str(AppConfig.CORBA_PASSENGER_SERVICE));

            BusDTO[] buses = admin.listAllBuses();
            System.out.println("REMOTE admin buses=" + buses.length + " first="
                    + (buses.length == 0 ? "none" : buses[0].id));
            String suffix = String.valueOf(System.currentTimeMillis());
            StationDTO newStation = admin.addStation("ST-REMOTE-" + suffix, "Station distante", 12.0, 18.0);
            LineDTO newLine = admin.addLine("L-REMOTE-" + suffix, "Ligne distante", "#123456",
                    new String[]{newStation.id});
            BusDTO newBus = admin.addBus("BUS-REMOTE-" + suffix, "REMOTE-" + suffix, newLine.id);
            control.updateBusStatus(newBus.id, BusStatus.EN_SERVICE);
            System.out.println("REMOTE admin created=" + newBus.id + " station=" + newStation.id
                    + " line=" + newLine.id);
            System.out.println("REMOTE passenger lines=" + passenger.getLines().length
                    + " stationsOnL1=" + passenger.getStationsForLine("L1").length
                    + " busesOnL1=" + passenger.getBusesForLine("L1").length
                    + " arrivalsAtST2=" + passenger.getEstimatedArrivals("ST-2").length);
            System.out.println("REMOTE control fleet=" + control.getFleetSnapshot().length
                    + " alerts=" + control.getRecentAlerts().length
                    + " incidents=" + control.getRecentIncidents().length);

            try {
                admin.removeStation(newStation.id);
                throw new IllegalStateException("A station used by a line should not be removed.");
            } catch (CityMoveException expected) {
                System.out.println("EXPECTED_ERROR " + expected.reason);
            }

            try {
                passenger.getBusesForLine("UNKNOWN-LINE");
                throw new IllegalStateException("An unknown line should be rejected.");
            } catch (CityMoveException expected) {
                System.out.println("EXPECTED_ERROR " + expected.reason);
            }
        } finally {
            orb.shutdown(true);
            orb.destroy();
        }
    }
}
