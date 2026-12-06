package com.citymove.clients;

import com.citymove.corba.AdminServiceHelper;
import com.citymove.corba.BusDTO;
import com.citymove.corba.BusStatus;
import com.citymove.corba.ControlServiceHelper;
import com.citymove.corba.PassengerServiceHelper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class ClientCorbaTypesTest {

    @Test
    void generatedCorbaClientHelpersAndDtosAreAccessible() {
        assertNotNull(AdminServiceHelper.id());
        assertNotNull(ControlServiceHelper.id());
        assertNotNull(PassengerServiceHelper.id());

        BusDTO dto = new BusDTO(
                "BUS-2", "999-TN-10", "L2",
                50.0, 75.0, 0.0,
                BusStatus.EN_PANNE, "ST-3", 1000L
        );
        assertEquals(BusStatus.EN_PANNE, dto.status);
    }
}
