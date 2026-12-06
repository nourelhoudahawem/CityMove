package com.citymove.server.corba;

import com.citymove.common.model.Bus;
import com.citymove.common.model.BusState;
import com.citymove.common.model.Line;
import com.citymove.common.model.ScheduledTrip;
import com.citymove.common.model.Station;
import com.citymove.corba.AdminServicePOA;
import com.citymove.corba.BusDTO;
import com.citymove.corba.CityMoveException;
import com.citymove.corba.LineDTO;
import com.citymove.corba.StationDTO;
import com.citymove.corba.ScheduledTripDTO;
import com.citymove.server.repository.NetworkRepository;

import java.util.ArrayList;
import java.util.List;

/** Servant CORBA pour les operations d'administration du reseau. */
public class AdminServiceServant extends AdminServicePOA {

    private final NetworkRepository repository;

    public AdminServiceServant(NetworkRepository repository) {
        if (repository == null) {
            throw new IllegalArgumentException("Le depot reseau est obligatoire.");
        }
        this.repository = repository;
    }

    @Override
    public BusDTO addBus(String id, String plateNumber, String lineId) throws CityMoveException {
        requireText(id, "Identifiant du bus obligatoire.");
        requireText(plateNumber, "Immatriculation obligatoire.");
        requireLine(lineId);
        if (repository.findBusById(id.trim()).isPresent()) {
            throw error("Un bus avec cet identifiant existe deja : " + id);
        }
        Bus bus = new Bus(id.trim(), plateNumber.trim(), lineId.trim(), 50, 0.0, 0.0, 0.0,
                BusState.HORS_LIGNE, "", System.currentTimeMillis());
        try {
            repository.saveBus(bus);
        } catch (IllegalArgumentException ex) {
            throw error(ex.getMessage());
        }
        return CorbaDtoMapper.toDto(bus);
    }

    @Override
    public void removeBus(String busId) throws CityMoveException {
        try {
            if (!repository.removeBus(busId)) throw error("Bus introuvable : " + busId);
        } catch (IllegalArgumentException ex) {
            throw error(ex.getMessage());
        }
    }

    @Override
    public BusDTO updateBus(String busId, String plateNumber, String lineId) throws CityMoveException {
        requireText(plateNumber, "Immatriculation obligatoire."); requireLine(lineId);
        java.util.Optional<Bus> updated;
        try {
            updated = repository.updateBusDetails(busId, plateNumber.trim(), lineId.trim());
        } catch (IllegalArgumentException ex) {
            throw error(ex.getMessage());
        }
        if (!updated.isPresent()) throw error("Bus introuvable : " + busId);
        return CorbaDtoMapper.toDto(updated.get());
    }

    @Override
    public void assignBusToLine(String busId, String lineId) throws CityMoveException {
        requireLine(lineId);
        try {
            if (!repository.assignBusToLine(busId, lineId).isPresent()) {
                throw error("Bus introuvable : " + busId);
            }
        } catch (IllegalArgumentException ex) {
            throw error(ex.getMessage());
        }
    }

    @Override
    public StationDTO addStation(String id, String name, double x, double y) throws CityMoveException {
        requireText(id, "Identifiant de station obligatoire.");
        requireText(name, "Nom de station obligatoire.");
        if (Double.isNaN(x) || Double.isInfinite(x) || Double.isNaN(y) || Double.isInfinite(y)) {
            throw error("Les coordonnees de la station doivent etre finies.");
        }
        if (repository.findStationById(id.trim()).isPresent()) {
            throw error("Une station avec cet identifiant existe deja : " + id);
        }
        Station station = new Station(id.trim(), name.trim(), x, y);
        repository.saveStation(station);
        return CorbaDtoMapper.toDto(station);
    }

    @Override
    public void removeStation(String stationId) throws CityMoveException {
        if (!repository.findStationById(stationId).isPresent()) {
            throw error("Station introuvable : " + stationId);
        }
        if (!repository.removeStation(stationId)) {
            throw error("La station est utilisée par une ligne, une course planifiée ou comme cible d'un bus.");
        }
    }

    @Override
    public StationDTO updateStation(String stationId, String name, double x, double y) throws CityMoveException {
        requireText(name, "Nom de station obligatoire.");
        if (!Double.isFinite(x) || !Double.isFinite(y)) throw error("Coordonnées de station invalides.");
        java.util.Optional<Station> updated = repository.updateStation(stationId, name.trim(), x, y);
        if (!updated.isPresent()) throw error("Station introuvable : " + stationId);
        return CorbaDtoMapper.toDto(updated.get());
    }

    @Override
    public LineDTO addLine(String id, String name, String colorHex, String[] stationIds) throws CityMoveException {
        requireText(id, "Identifiant de ligne obligatoire.");
        requireText(name, "Nom de ligne obligatoire.");
        if (repository.findLineById(id.trim()).isPresent()) {
            throw error("Une ligne avec cet identifiant existe deja : " + id);
        }
        if (stationIds == null || stationIds.length == 0) {
            throw error("Une ligne doit contenir au moins une station.");
        }
        List<String> ids = new ArrayList<String>();
        for (String stationId : stationIds) {
            if (!repository.findStationById(stationId).isPresent()) {
                throw error("Station introuvable : " + stationId);
            }
            ids.add(stationId);
        }
        Line line = new Line(id.trim(), name.trim(), colorHex == null ? "" : colorHex.trim(), ids);
        try {
            repository.saveLine(line);
        } catch (IllegalArgumentException ex) {
            throw error(ex.getMessage());
        }
        return CorbaDtoMapper.toDto(line);
    }

    @Override
    public void removeLine(String lineId) throws CityMoveException {
        if (!repository.findLineById(lineId).isPresent()) {
            throw error("Ligne introuvable : " + lineId);
        }
        try {
            if (!repository.removeLine(lineId)) throw error("La ligne est encore utilisée par un bus.");
        } catch (IllegalArgumentException ex) {
            throw error(ex.getMessage());
        }
    }

    @Override
    public LineDTO updateLine(String lineId, String name, String colorHex, String[] stationIds) throws CityMoveException {
        requireText(name, "Nom de ligne obligatoire.");
        if (stationIds == null || stationIds.length == 0) throw error("Une ligne doit contenir au moins une station.");
        List<String> ids = new ArrayList<String>();
        for (String stationId : stationIds) {
            if (!repository.findStationById(stationId).isPresent()) throw error("Station introuvable : " + stationId);
            ids.add(stationId);
        }
        java.util.Optional<Line> updated;
        try {
            updated = repository.updateLine(lineId, name.trim(), colorHex == null ? "" : colorHex.trim(), ids);
        } catch (IllegalArgumentException ex) {
            throw error(ex.getMessage());
        }
        if (!updated.isPresent()) throw error("Ligne introuvable : " + lineId);
        return CorbaDtoMapper.toDto(updated.get());
    }

    @Override
    public BusDTO[] listAllBuses() {
        List<Bus> buses = repository.findAllBuses();
        BusDTO[] result = new BusDTO[buses.size()];
        for (int i = 0; i < buses.size(); i++) {
            result[i] = CorbaDtoMapper.toDto(buses.get(i));
        }
        return result;
    }

    @Override
    public LineDTO[] listAllLines() {
        List<Line> lines = repository.findAllLines();
        LineDTO[] result = new LineDTO[lines.size()];
        for (int i = 0; i < lines.size(); i++) {
            result[i] = CorbaDtoMapper.toDto(lines.get(i));
        }
        return result;
    }

    @Override
    public StationDTO[] listAllStations() {
        List<Station> stations = repository.findAllStations();
        StationDTO[] result = new StationDTO[stations.size()];
        for (int i = 0; i < stations.size(); i++) {
            result[i] = CorbaDtoMapper.toDto(stations.get(i));
        }
        return result;
    }

    @Override
    public ScheduledTripDTO[] listScheduledTrips() {
        List<ScheduledTrip> trips = repository.findAllScheduledTrips();
        ScheduledTripDTO[] result = new ScheduledTripDTO[trips.size()];
        for (int i = 0; i < trips.size(); i++) result[i] = CorbaDtoMapper.toDto(trips.get(i));
        return result;
    }

    @Override
    public ScheduledTripDTO createScheduledTrip(ScheduledTripDTO dto) throws CityMoveException {
        try {
            ScheduledTrip trip = scheduledTripFromDto(dto);
            repository.createScheduledTrip(trip);
            return CorbaDtoMapper.toDto(trip);
        } catch (IllegalArgumentException ex) {
            throw error(ex.getMessage());
        }
    }

    @Override
    public ScheduledTripDTO updateScheduledTrip(ScheduledTripDTO dto) throws CityMoveException {
        try {
            ScheduledTrip trip = scheduledTripFromDto(dto);
            java.util.Optional<ScheduledTrip> updated = repository.updateScheduledTrip(trip);
            if (!updated.isPresent()) throw error("Course planifiée introuvable : " + trip.getTripId());
            return CorbaDtoMapper.toDto(updated.get());
        } catch (IllegalArgumentException ex) {
            throw error(ex.getMessage());
        }
    }

    @Override
    public void removeScheduledTrip(String tripId) throws CityMoveException {
        if (!repository.removeScheduledTrip(tripId)) throw error("Course planifiée introuvable : " + tripId);
    }

    private ScheduledTrip scheduledTripFromDto(ScheduledTripDTO dto) {
        ScheduledTrip trip = CorbaDtoMapper.fromDto(dto);
        String busId = dto.busId == null ? "" : dto.busId.trim();
        if (!busId.isEmpty()) {
            Bus bus = repository.findBusById(busId).orElseThrow(
                    () -> new IllegalArgumentException("Bus introuvable pour la course : " + busId));
            trip = trip.assignTo(bus);
        }
        return trip;
    }

    private void requireLine(String lineId) throws CityMoveException {
        requireText(lineId, "Identifiant de ligne obligatoire.");
        if (!repository.findLineById(lineId.trim()).isPresent()) {
            throw error("Ligne introuvable : " + lineId);
        }
    }

    private static void requireText(String value, String message) throws CityMoveException {
        if (value == null || value.trim().isEmpty()) {
            throw error(message);
        }
    }

    private static CityMoveException error(String reason) {
        return new CityMoveException(reason);
    }
}
