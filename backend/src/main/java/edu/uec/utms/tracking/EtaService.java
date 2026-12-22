package edu.uec.utms.tracking;

import edu.uec.utms.routing.RouteDirection;
import edu.uec.utms.routing.RouteStop;
import edu.uec.utms.routing.Trip;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * Dead-reckoning ETA over the route stop polyline (no external routing
 * dependency): nearest stop → cumulative haversine distances → speed.
 * Honest confidence levels instead of fake precision.
 */
@Service
public class EtaService {

    public record StopEta(
            UUID stopId, String stopName, int sequence,
            Double etaMinutes, String confidence) {}

    public record EtaResult(
            UUID tripId, UUID busId, Instant fixAt, boolean stale,
            double speedKmh, boolean measuredSpeed,
            List<StopEta> stops) {}

    public static double haversineKm(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return 2 * 6371.0 * Math.asin(Math.sqrt(a));
    }

    public EtaResult estimate(Trip trip, List<RouteStop> stopsInSequence,
                              Double busLat, Double busLng, Instant fixAt,
                              Double measuredSpeedKmh, double defaultSpeedKmh,
                              long staleSeconds) {
        List<RouteStop> ordered = new ArrayList<>(stopsInSequence);
        if (trip.getDirection() == RouteDirection.RETURN_FROM_UNIVERSITY) {
            Collections.reverse(ordered);
        }
        boolean stale = fixAt == null
                || fixAt.isBefore(Instant.now().minusSeconds(staleSeconds));
        double speed = measuredSpeedKmh != null
                ? Math.min(90.0, Math.max(5.0, measuredSpeedKmh)) : defaultSpeedKmh;
        boolean measured = measuredSpeedKmh != null && !stale;

        List<StopEta> result = new ArrayList<>();
        if (busLat == null || busLng == null || fixAt == null) {
            for (RouteStop stop : ordered) {
                result.add(new StopEta(stop.getId(), stop.getStopName(),
                        stop.getSequence(), null, "LOW"));
            }
            return new EtaResult(trip.getId(), trip.getBus().getId(), null,
                    true, speed, false, result);
        }

        List<RouteStop> geo = ordered.stream()
                .filter(s -> s.getLatitude() != null && s.getLongitude() != null)
                .toList();
        int nearest = 0;
        double best = Double.MAX_VALUE;
        for (int i = 0; i < geo.size(); i++) {
            double d = haversineKm(busLat, busLng,
                    geo.get(i).getLatitude().doubleValue(),
                    geo.get(i).getLongitude().doubleValue());
            if (d < best) {
                best = d;
                nearest = i;
            }
        }
        // remaining legs from the nearest stop onward (bus may be between stops)
        double ahead = 0.0;
        for (int i = nearest; i < geo.size(); i++) {
            if (i > nearest) {
                RouteStop prev = geo.get(i - 1);
                RouteStop cur = geo.get(i);
                ahead += haversineKm(prev.getLatitude().doubleValue(), prev.getLongitude().doubleValue(),
                        cur.getLatitude().doubleValue(), cur.getLongitude().doubleValue());
            }
            double total = ahead + (i == nearest ? best : 0.0);
            Double eta = speed > 0 ? (total / speed) * 60.0 : null;
            String confidence = stale ? "LOW" : (measured ? "HIGH" : "MEDIUM");
            result.add(new StopEta(geo.get(i).getId(), geo.get(i).getStopName(),
                    geo.get(i).getSequence(), eta == null ? null : Math.round(eta * 10.0) / 10.0,
                    confidence));
        }
        // stops behind the bus: already passed
        for (int i = 0; i < nearest; i++) {
            RouteStop s = geo.get(i);
            result.add(new StopEta(s.getId(), s.getStopName(), s.getSequence(), 0.0,
                    stale ? "LOW" : "HIGH"));
        }
        result.sort((a, b) -> Integer.compare(a.sequence(), b.sequence()));
        return new EtaResult(trip.getId(), trip.getBus().getId(), fixAt, stale,
                Math.round(speed * 10.0) / 10.0, measured, result);
    }

    /** Mean speed from a chronological point trail; null when unmeasurable. */
    public static Double measuredSpeedKmh(List<TripGpsPoint> chronological) {
        if (chronological == null || chronological.size() < 2) {
            return null;
        }
        double km = 0.0;
        long seconds = 0;
        for (int i = 1; i < chronological.size(); i++) {
            TripGpsPoint a = chronological.get(i - 1);
            TripGpsPoint b = chronological.get(i);
            long dt = b.getRecordedAt().getEpochSecond() - a.getRecordedAt().getEpochSecond();
            if (dt <= 0 || dt > 600) {
                continue;
            }
            double d = haversineKm(a.getLatitude().doubleValue(), a.getLongitude().doubleValue(),
                    b.getLatitude().doubleValue(), b.getLongitude().doubleValue());
            if (d / (dt / 3600.0) > 150.0) {
                continue; // GPS jump, ignore
            }
            km += d;
            seconds += dt;
        }
        if (seconds < 30 || km <= 0) {
            return null;
        }
        return km / (seconds / 3600.0);
    }
}
