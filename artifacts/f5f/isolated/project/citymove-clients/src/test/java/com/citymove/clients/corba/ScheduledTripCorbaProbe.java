package com.citymove.clients.corba;

import com.citymove.common.config.AppConfig;
import com.citymove.corba.AdminService;
import com.citymove.corba.AdminServiceHelper;
import com.citymove.corba.PassengerService;
import com.citymove.corba.PassengerServiceHelper;
import com.citymove.corba.ScheduledArrivalDTO;
import com.citymove.corba.ScheduledStopDTO;
import com.citymove.corba.ScheduledTripDTO;
import org.omg.CORBA.ORB;
import org.omg.CosNaming.NamingContextExt;
import org.omg.CosNaming.NamingContextExtHelper;

/** Separate-JVM probe for the additive scheduled-trip AdminService operations. */
public final class ScheduledTripCorbaProbe {
    private ScheduledTripCorbaProbe() { }

    public static void main(String[] args) throws Exception {
        String host = args.length > 0 ? args[0] : AppConfig.ORBD_HOST;
        int port = args.length > 1 ? Integer.parseInt(args[1]) : AppConfig.ORBD_PORT;
        ORB orb = ORB.init(new String[]{"-ORBInitialHost", host, "-ORBInitialPort", String.valueOf(port)}, null);
        try {
            NamingContextExt naming = NamingContextExtHelper.narrow(orb.resolve_initial_references("NameService"));
            AdminService admin = AdminServiceHelper.narrow(naming.resolve_str(AppConfig.CORBA_ADMIN_SERVICE));
            PassengerService passenger = PassengerServiceHelper.narrow(
                    naming.resolve_str(AppConfig.CORBA_PASSENGER_SERVICE));
            String id = "TRIP-REMOTE-" + System.currentTimeMillis();
            long departure = System.currentTimeMillis() + 3_600_000L;
            ScheduledTripDTO created = admin.createScheduledTrip(new ScheduledTripDTO(id, "L1", "BUS-101",
                    departure, stops(departure)));
            if (!id.equals(created.tripId) || created.stops.length != 5) throw new AssertionError("Scheduled trip create round trip failed.");
            boolean found = false;
            for (ScheduledTripDTO trip : admin.listScheduledTrips()) if (id.equals(trip.tripId)) found = true;
            if (!found) throw new AssertionError("Scheduled trip list did not return the created trip.");
            assertPassengerArrival(passenger, id, departure + 300_000L);

            long changedDeparture = departure + 60_000L;
            ScheduledTripDTO updated = admin.updateScheduledTrip(new ScheduledTripDTO(id, "L1", "BUS-101",
                    changedDeparture, stops(changedDeparture)));
            if (!id.equals(updated.tripId) || changedDeparture != updated.departureAtEpochMillis) {
                throw new AssertionError("Scheduled trip update failed to preserve identity and epoch time.");
            }
            assertPassengerArrival(passenger, id, changedDeparture + 300_000L);
            admin.removeScheduledTrip(id);
            for (ScheduledTripDTO trip : admin.listScheduledTrips()) {
                if (id.equals(trip.tripId)) throw new AssertionError("Scheduled trip delete did not remove the trip.");
            }
            System.out.println("REMOTE schedule CRUD and Passenger read round trip=OK");
        } finally {
            orb.shutdown(true);
            orb.destroy();
        }
    }

    private static void assertPassengerArrival(PassengerService passenger, String tripId, long plannedAt)
            throws Exception {
        for (ScheduledArrivalDTO arrival : passenger.getScheduledArrivals("ST-2")) {
            if (tripId.equals(arrival.tripId)) {
                if (arrival.plannedArrivalAtEpochMillis != plannedAt || arrival.etaAvailable) {
                    throw new AssertionError("Passenger schedule view returned inconsistent or premature ETA data.");
                }
                return;
            }
        }
        throw new AssertionError("Passenger schedule view did not return the matching planned arrival.");
    }

    private static ScheduledStopDTO[] stops(long departure) {
        return new ScheduledStopDTO[]{
                new ScheduledStopDTO("ST-1", departure),
                new ScheduledStopDTO("ST-2", departure + 300_000L),
                new ScheduledStopDTO("ST-8", departure + 600_000L),
                new ScheduledStopDTO("ST-3", departure + 900_000L),
                new ScheduledStopDTO("ST-4", departure + 1_200_000L)
        };
    }
}
