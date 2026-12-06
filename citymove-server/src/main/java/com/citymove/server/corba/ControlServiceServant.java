package com.citymove.server.corba;

import com.citymove.common.model.Alert;
import com.citymove.common.model.Bus;
import com.citymove.common.model.BusState;
import com.citymove.common.model.Incident;
import com.citymove.corba.AlertDTO;
import com.citymove.corba.BusDTO;
import com.citymove.corba.BusStatus;
import com.citymove.corba.CityMoveException;
import com.citymove.corba.ControlServicePOA;
import com.citymove.corba.IncidentDTO;
import com.citymove.server.repository.NetworkRepository;
import com.citymove.server.messaging.NetworkEventService;

import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/** Servant CORBA donnant une vue de supervision du reseau. */
public class ControlServiceServant extends ControlServicePOA {

    private final NetworkRepository repository;
    private final NetworkEventService eventService;

    public ControlServiceServant(NetworkRepository repository) {
        this(repository, null);
    }

    public ControlServiceServant(NetworkRepository repository, NetworkEventService eventService) {
        if (repository == null) {
            throw new IllegalArgumentException("Le depot reseau est obligatoire.");
        }
        this.repository = repository;
        this.eventService = eventService;
    }

    @Override
    public BusDTO[] getFleetSnapshot() {
        List<Bus> buses = repository.findAllBuses();
        BusDTO[] result = new BusDTO[buses.size()];
        for (int i = 0; i < buses.size(); i++) {
            result[i] = CorbaDtoMapper.toDto(buses.get(i));
        }
        return result;
    }

    @Override
    public AlertDTO[] getRecentAlerts() {
        List<Alert> alerts = repository.findAllAlerts();
        Collections.sort(alerts, new Comparator<Alert>() {
            @Override
            public int compare(Alert left, Alert right) {
                return Long.compare(right.getTimestamp(), left.getTimestamp());
            }
        });
        AlertDTO[] result = new AlertDTO[alerts.size()];
        for (int i = 0; i < alerts.size(); i++) {
            result[i] = CorbaDtoMapper.toDto(alerts.get(i));
        }
        return result;
    }

    @Override
    public void acknowledgeAlert(String alertId) throws CityMoveException {
        if (!repository.acknowledgeAlert(alertId)) {
            throw new CityMoveException("Alerte introuvable : " + alertId);
        }
    }

    @Override
    public void updateBusStatus(String busId, BusStatus newStatus) throws CityMoveException {
        if (newStatus == null) {
            throw new CityMoveException("Le nouvel etat est obligatoire.");
        }
        BusState state;
        try {
            state = CorbaDtoMapper.fromDto(newStatus);
        } catch (IllegalArgumentException ex) {
            throw new CityMoveException(ex.getMessage());
        }
        Optional<Bus> previous = repository.findBusById(busId);
        Optional<Bus> updated = repository.updateBusStatus(busId, state);
        if (!updated.isPresent()) {
            throw new CityMoveException("Bus introuvable : " + busId);
        }
        if (eventService != null && previous.isPresent()) {
            eventService.onStatusChanged(previous.get(), updated.get());
        }
    }

    @Override
    public IncidentDTO[] getRecentIncidents() {
        List<Incident> incidents = repository.findAllIncidents();
        Collections.sort(incidents, new Comparator<Incident>() {
            @Override
            public int compare(Incident left, Incident right) {
                return Long.compare(right.getReportedAt(), left.getReportedAt());
            }
        });
        IncidentDTO[] result = new IncidentDTO[incidents.size()];
        for (int i = 0; i < incidents.size(); i++) {
            result[i] = CorbaDtoMapper.toDto(incidents.get(i));
        }
        return result;
    }

    @Override
    public void resolveIncident(String incidentId) throws CityMoveException {
        if (!repository.resolveIncident(incidentId)) throw new CityMoveException("Incident introuvable : " + incidentId);
    }
}
