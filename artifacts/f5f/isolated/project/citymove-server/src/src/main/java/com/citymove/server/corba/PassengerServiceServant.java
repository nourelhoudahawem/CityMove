package com.citymove.server.corba;

import com.citymove.common.model.Bus;
import com.citymove.common.model.BusState;
import com.citymove.common.model.CityMoveNetworkDefinition;
import com.citymove.common.model.Eta;
import com.citymove.common.model.Line;
import com.citymove.common.model.NetworkGeometry;
import com.citymove.common.model.Station;
import com.citymove.common.model.ScheduledStop;
import com.citymove.common.model.ScheduledTrip;
import com.citymove.corba.BusDTO;
import com.citymove.corba.CityMoveException;
import com.citymove.corba.EtaDTO;
import com.citymove.corba.LineDTO;
import com.citymove.corba.PassengerServicePOA;
import com.citymove.corba.StationDTO;
import com.citymove.corba.ScheduledArrivalDTO;
import com.citymove.server.repository.NetworkRepository;
import com.citymove.server.repository.NetworkRepository.ScheduledTripProgress;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Servant CORBA pour les consultations destinees aux voyageurs. */
public class PassengerServiceServant extends PassengerServicePOA {

    private final NetworkRepository repository;

    public PassengerServiceServant(NetworkRepository repository) {
        if (repository == null) {
            throw new IllegalArgumentException("Le depot reseau est obligatoire.");
        }
        this.repository = repository;
    }

    @Override
    public LineDTO[] getLines() {
        List<Line> lines = repository.findAllLines();
        LineDTO[] result = new LineDTO[lines.size()];
        for (int i = 0; i < lines.size(); i++) {
            result[i] = CorbaDtoMapper.toDto(lines.get(i));
        }
        return result;
    }

    @Override
    public StationDTO[] getStationsForLine(String lineId) throws CityMoveException {
        Line line = findLine(lineId);
        List<StationDTO> result = new ArrayList<StationDTO>();
        for (String stationId : line.getStationIds()) {
            Optional<Station> station = repository.findStationById(stationId);
            if (station.isPresent()) {
                result.add(CorbaDtoMapper.toDto(station.get()));
            }
        }
        return result.toArray(new StationDTO[result.size()]);
    }

    @Override
    public BusDTO[] getBusesForLine(String lineId) throws CityMoveException {
        findLine(lineId);
        List<Bus> buses = repository.findBusesByLine(lineId);
        BusDTO[] result = new BusDTO[buses.size()];
        for (int i = 0; i < buses.size(); i++) {
            result[i] = CorbaDtoMapper.toDto(buses.get(i));
        }
        return result;
    }

    @Override
    public EtaDTO[] getEstimatedArrivals(String stationId) throws CityMoveException {
        Optional<Station> station = repository.findStationById(stationId);
        if (!station.isPresent()) {
            throw new CityMoveException("Station introuvable : " + stationId);
        }

        List<EtaDTO> result = new ArrayList<EtaDTO>();
        for (Line line : repository.findAllLines()) {
            if (!line.getStationIds().contains(stationId)) {
                continue;
            }
            for (Bus bus : repository.findBusesByLine(line.getId())) {
                if (!isEligible(bus, line, stationId) || isWaitingForScheduledDepartureAtOrigin(bus)) {
                    continue;
                }
                Optional<Integer> minutes = estimateMinutes(bus, line, stationId);
                if (!minutes.isPresent()) continue;
                Eta eta = new Eta(bus.getId(), bus.getPlateNumber(), bus.getLineId(), stationId,
                        minutes.get(), bus.getStatus());
                result.add(new EtaDTO(eta.getBusId(), eta.getPlateNumber(), eta.getLineId(), eta.getStationId(),
                        eta.getEstimatedMinutes(), CorbaDtoMapper.toDto(eta.getStatus())));
            }
        }
        return result.toArray(new EtaDTO[result.size()]);
    }

    @Override
    public ScheduledArrivalDTO[] getScheduledArrivals(String stationId) throws CityMoveException {
        if (!repository.findStationById(stationId).isPresent()) {
            throw new CityMoveException("Station introuvable : " + stationId);
        }
        long now = repository.currentTimeMillis();
        List<ScheduledArrivalDTO> result = new ArrayList<ScheduledArrivalDTO>();
        for (ScheduledTrip trip : repository.findAllScheduledTrips()) {
            Optional<ScheduledStop> scheduledStop = trip.getStopAtStation(stationId);
            if (!scheduledStop.isPresent() || repository.isScheduledTripCompleted(trip.getTripId())) continue;

            int stationIndex = stopIndex(trip, stationId);
            Optional<ScheduledTripProgress> progress = trip.getBusId() == null
                    ? Optional.<ScheduledTripProgress>empty()
                    : repository.findActiveScheduledTripProgress(trip.getBusId());
            boolean activeMatch = progress.isPresent()
                    && trip.getTripId().equals(progress.get().getTrip().getTripId());
            Bus bus = null;
            Integer etaMinutes = null;
            long estimatedArrivalAt = 0L;

            if (activeMatch) {
                ScheduledTripProgress active = progress.get();
                if (stationIndex < active.getNextTargetIndex()) continue;
                bus = active.getBus();
                Optional<Integer> eta = estimateScheduledMinutes(bus, trip, active.getNextTargetIndex(), stationIndex);
                if (eta.isPresent()) {
                    etaMinutes = eta.get();
                    estimatedArrivalAt = now + etaMinutes.longValue() * 60_000L;
                }
            } else {
                if (trip.getDepartureAt().toEpochMilli() <= now
                        && now - trip.getDepartureAt().toEpochMilli() > 5_000L) continue;
                if (scheduledStop.get().getPlannedArrivalAt().toEpochMilli() <= now) continue;
                if (trip.getBusId() != null) {
                    Optional<Bus> assignedBus = repository.findBusById(trip.getBusId());
                    if (assignedBus.isPresent()) bus = assignedBus.get();
                }
            }
            result.add(CorbaDtoMapper.toDto(trip, scheduledStop.get(), bus, etaMinutes, estimatedArrivalAt));
        }
        return result.toArray(new ScheduledArrivalDTO[result.size()]);
    }

    private Optional<Integer> estimateScheduledMinutes(Bus bus, ScheduledTrip trip,
                                                       int nextTargetIndex, int stationIndex) {
        if (bus == null || bus.getStatus() == null
                || (bus.getStatus() != BusState.EN_SERVICE && bus.getStatus() != BusState.EN_RETARD)
                || !Double.isFinite(bus.getSpeedKmh()) || bus.getSpeedKmh() <= 0.0
                || !trip.getLineId().equals(bus.getLineId())
                || !trip.getBusId().equals(bus.getId())
                || nextTargetIndex < 1 || nextTargetIndex >= trip.getStops().size()
                || stationIndex < nextTargetIndex || stationIndex >= trip.getStops().size()) {
            return Optional.empty();
        }
        String nextTarget = trip.getStops().get(nextTargetIndex).getStationId();
        if (!nextTarget.equals(bus.getTargetStationId())) return Optional.empty();

        List<NetworkGeometry.RoutePoint> route = new ArrayList<NetworkGeometry.RoutePoint>();
        for (ScheduledStop stop : trip.getStops()) {
            Optional<Station> station = repository.findStationById(stop.getStationId());
            if (!station.isPresent()) return Optional.empty();
            route.add(new NetworkGeometry.RoutePoint(station.get().getId(), station.get().getX(), station.get().getY()));
        }
        if (!Double.isFinite(bus.getX()) || !Double.isFinite(bus.getY())
                || !NetworkGeometry.isOnTargetSegment(bus.getX(), bus.getY(), route, nextTarget, 1.0)) {
            return Optional.empty();
        }
        double remaining = NetworkGeometry.remainingDistance(bus.getX(), bus.getY(), route,
                nextTarget, trip.getStops().get(stationIndex).getStationId());
        return Optional.of(NetworkGeometry.etaMinutes(remaining, bus.getSpeedKmh()));
    }

    private static int stopIndex(ScheduledTrip trip, String stationId) {
        for (int i = 0; i < trip.getStops().size(); i++) {
            if (stationId.equals(trip.getStops().get(i).getStationId())) return i;
        }
        return -1;
    }

    private Line findLine(String lineId) throws CityMoveException {
        Optional<Line> line = repository.findLineById(lineId);
        if (!line.isPresent()) {
            throw new CityMoveException("Ligne introuvable : " + lineId);
        }
        return line.get();
    }

    private boolean isEligible(Bus bus, Line line, String destinationId) {
        if (bus == null || bus.getStatus() == null
                || (bus.getStatus() != BusState.EN_SERVICE && bus.getStatus() != BusState.EN_RETARD)
                || !Double.isFinite(bus.getSpeedKmh()) || bus.getSpeedKmh() <= 0.0) return false;
        return line.getId().equals(bus.getLineId()) && line.getStationIds().contains(destinationId);
    }

    private boolean isWaitingForScheduledDepartureAtOrigin(Bus bus) {
        if (bus == null || bus.getId() == null
                || repository.findActiveScheduledTripProgress(bus.getId()).isPresent()) return false;

        long now = repository.currentTimeMillis();
        for (ScheduledTrip trip : repository.findAllScheduledTrips()) {
            if (!bus.getId().equals(trip.getBusId())
                    || trip.getDepartureAt().toEpochMilli() <= now
                    || repository.isScheduledTripCompleted(trip.getTripId())
                    || trip.getStops().isEmpty()) continue;

            Optional<Station> origin = repository.findStationById(trip.getStops().get(0).getStationId());
            if (origin.isPresent() && NetworkGeometry.distance(bus.getX(), bus.getY(),
                    origin.get().getX(), origin.get().getY()) <= 0.01) return true;
        }
        return false;
    }

    private Optional<Integer> estimateMinutes(Bus bus, Line line, String destinationId) {
        List<String> route = line.getStationIds();
        int targetIndex = route.indexOf(bus.getTargetStationId());
        int destinationIndex = route.indexOf(destinationId);
        if (targetIndex < 0 || destinationIndex < 0) return Optional.empty();

        List<NetworkGeometry.RoutePoint> routeStations = new ArrayList<NetworkGeometry.RoutePoint>();
        for (String id : route) {
            Optional<Station> station = repository.findStationById(id);
            if (!station.isPresent() || !Double.isFinite(station.get().getX())
                    || !Double.isFinite(station.get().getY())) return Optional.empty();
            routeStations.add(new NetworkGeometry.RoutePoint(id, station.get().getX(), station.get().getY()));
        }
        double x = bus.getX();
        double y = bus.getY();
        if (!Double.isFinite(x) || !Double.isFinite(y)) return Optional.empty();
        double remainingMapUnits = NetworkGeometry.remainingDistance(x, y, routeStations,
                bus.getTargetStationId(), destinationId);
        return Optional.of(NetworkGeometry.etaMinutes(remainingMapUnits, bus.getSpeedKmh()));
    }
}
