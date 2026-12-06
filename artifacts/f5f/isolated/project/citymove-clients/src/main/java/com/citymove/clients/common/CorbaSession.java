package com.citymove.clients.common;

import com.citymove.common.config.AppConfig;
import com.citymove.corba.AdminService;
import com.citymove.corba.AdminServiceHelper;
import com.citymove.corba.ControlService;
import com.citymove.corba.ControlServiceHelper;
import com.citymove.corba.PassengerService;
import com.citymove.corba.PassengerServiceHelper;
import org.omg.CORBA.ORB;
import org.omg.CosNaming.NamingContextExt;
import org.omg.CosNaming.NamingContextExtHelper;
import java.util.Properties;

/** Gere l'ORB client et fournit les references aux services CityMove publies par nom. */
public final class CorbaSession implements AutoCloseable {

    private final ORB orb;
    private final NamingContextExt naming;

    private CorbaSession(ORB orb, NamingContextExt naming) {
        this.orb = orb;
        this.naming = naming;
    }

    public static CorbaSession connect(String host, int port) throws Exception {
        return connect(host, port, null);
    }

    public static CorbaSession connect(String host, int port, Properties properties) throws Exception {
        ORB orb = ORB.init(new String[]{"-ORBInitialHost", host,
                "-ORBInitialPort", String.valueOf(port)}, properties);
        try {
            NamingContextExt naming = NamingContextExtHelper.narrow(
                    orb.resolve_initial_references("NameService"));
            return new CorbaSession(orb, naming);
        } catch (Exception ex) {
            orb.shutdown(false);
            orb.destroy();
            throw ex;
        }
    }

    public static CorbaSession connectDefault() throws Exception {
        return connect(AppConfig.corbaInitialHost(), AppConfig.corbaInitialPort());
    }

    public static CorbaSession connectDefault(Properties properties) throws Exception {
        return connect(AppConfig.corbaInitialHost(), AppConfig.corbaInitialPort(), properties);
    }

    public AdminService adminService() throws Exception {
        return AdminServiceHelper.narrow(naming.resolve_str(AppConfig.CORBA_ADMIN_SERVICE));
    }

    public ControlService controlService() throws Exception {
        return ControlServiceHelper.narrow(naming.resolve_str(AppConfig.CORBA_CONTROL_SERVICE));
    }

    public PassengerService passengerService() throws Exception {
        return PassengerServiceHelper.narrow(naming.resolve_str(AppConfig.CORBA_PASSENGER_SERVICE));
    }

    @Override
    public void close() {
        close(true);
    }

    /** Shuts down a Passenger client ORB without waiting for active invocations. */
    public void closeWithoutWaiting() {
        close(false);
    }

    private void close(boolean waitForInvocations) {
        try {
            orb.shutdown(waitForInvocations);
        } finally {
            orb.destroy();
        }
    }
}
