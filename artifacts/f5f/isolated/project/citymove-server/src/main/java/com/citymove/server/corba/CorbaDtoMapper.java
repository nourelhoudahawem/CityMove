package com.citymove.server.corba;

import com.citymove.common.model.Alert;
import com.citymove.common.model.Bus;
import com.citymove.common.model.BusState;
import com.citymove.common.model.Incident;
import com.citymove.common.model.Line;
import com.citymove.common.model.ScheduledStop;
import com.citymove.common.model.ScheduledTrip;
import com.citymove.common.model.Station;
import com.citymove.corba.AlertDTO;
import com.citymove.corba.BusDTO;
import com.citymove.corba.BusStatus;
import com.citymove.corba.IncidentDTO;
import com.citymove.corba.LineDTO;
import com.citymove.corba.StationDTO;
import com.citymove.corba.ScheduledStopDTO;
import com.citymove.corba.ScheduledArrivalDTO;
import com.citymove.corba.ScheduledTripDTO;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** Conversions entre les modeles metier partages et les DTO de l'IDL. */
final class CorbaDtoMapper {

    private CorbaDtoMapper() {
    }

    static BusDTO toDto(Bus bus) {
        return new BusDTO(value(bus.getId()), value(bus.getPlateNumber()), value(bus.getLineId()),
                bus.getX(), bus.getY(), bus.getSpeedKmh(), toDto(bus.getStatus()),
                value(bus.getTargetStationId()), bus.getLastUpdated());
    }

    static LineDTO toDto(Line line) {
        List<String> stationIds = line.getStationIds();
        return new LineDTO(value(line.getId()), value(line.getName()), value(line.getColorHex()),
                stationIds.toArray(new String[stationIds.size()]));
    }

    static StationDTO toDto(Station station) {
        return new StationDTO(value(station.getId()), value(station.getName()), station.getX(), station.getY());
    }

    static AlertDTO toDto(Alert alert) {
        String type = alert.getAlertType() == null ? "" : alert.getAlertType().name();
        return new AlertDTO(value(alert.getId()), value(alert.getBusId()), type,
                value(alert.getMessage()), alert.getTimestamp(), alert.isAcknowledged());
    }

    static IncidentDTO toDto(Incident incident) {
        String type = incident.getType() == null ? "" : incident.getType().name();
        return new IncidentDTO(value(incident.getId()), value(incident.getBusId()), value(incident.getLineId()),
                type, value(incident.getDescription()), incident.getReportedAt(), incident.isResolved(),
                incident.getResolvedAt());
    }

    static ScheduledTripDTO toDto(ScheduledTrip trip) {
        ScheduledStopDTO[] stops = new ScheduledStopDTO[trip.getStops().size()];
        for (int i = 0; i < stops.length; i++) {
            ScheduledStop stop = trip.getStops().get(i);
            stops[i] = new ScheduledStopDTO(value(stop.getStationId()), stop.getPlannedArrivalAt().toEpochMilli());
        }
        return new ScheduledTripDTO(value(trip.getTripId()), value(trip.getLineId()), value(trip.getBusId()),
                trip.getDepartureAt().toEpochMilli(), stops);
    }

    static ScheduledArrivalDTO toDto(ScheduledTrip trip, ScheduledStop stop, Bus bus,
                                     Integer etaMinutes, long estimatedArrivalAtEpochMillis) {
        boolean etaAvailable = etaMinutes != null;
        boolean statusAvailable = bus != null && bus.getStatus() != null;
        return new ScheduledArrivalDTO(value(trip.getTripId()), value(bus == null ? trip.getBusId() : bus.getId()),
                value(trip.getLineId()), value(stop.getStationId()), stop.getPlannedArrivalAt().toEpochMilli(),
                etaAvailable, etaAvailable ? etaMinutes.intValue() : 0,
                etaAvailable ? estimatedArrivalAtEpochMillis : 0L, statusAvailable,
                statusAvailable ? toDto(bus.getStatus()) : BusStatus.HORS_LIGNE);
    }

    static ScheduledTrip fromDto(ScheduledTripDTO dto) {
        if (dto == null) throw new IllegalArgumentException("Course planifiée obligatoire.");
        if (dto.stops == null || dto.stops.length < 2) {
            throw new IllegalArgumentException("Une course doit contenir au moins deux stations distinctes.");
        }
        List<ScheduledStop> stops = new ArrayList<ScheduledStop>(dto.stops.length);
        for (ScheduledStopDTO stop : dto.stops) {
            if (stop == null) throw new IllegalArgumentException("Les arrêts ne peuvent pas être nuls.");
            stops.add(new ScheduledStop(stop.stationId, Instant.ofEpochMilli(stop.plannedArrivalAtEpochMillis)));
        }
        return new ScheduledTrip(dto.tripId, dto.lineId,
                Instant.ofEpochMilli(dto.departureAtEpochMillis), stops);
    }

    static BusStatus toDto(BusState state) {
        if (state == null) {
            return BusStatus.HORS_LIGNE;
        }
        switch (state) {
            case EN_SERVICE:
                return BusStatus.EN_SERVICE;
            case EN_RETARD:
                return BusStatus.EN_RETARD;
            case EN_PANNE:
                return BusStatus.EN_PANNE;
            case HORS_LIGNE:
            default:
                return BusStatus.HORS_LIGNE;
        }
    }

    static BusState fromDto(BusStatus status) {
        if (status == null) {
            return null;
        }
        switch (status.value()) {
            case BusStatus._EN_SERVICE:
                return BusState.EN_SERVICE;
            case BusStatus._EN_RETARD:
                return BusState.EN_RETARD;
            case BusStatus._EN_PANNE:
                return BusState.EN_PANNE;
            case BusStatus._HORS_LIGNE:
                return BusState.HORS_LIGNE;
            default:
                throw new IllegalArgumentException("Etat CORBA inconnu : " + status.value());
        }
    }

    private static String value(String value) {
        return value == null ? "" : value;
    }
}
