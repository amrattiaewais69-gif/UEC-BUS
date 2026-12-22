package edu.uec.utms.tracking;

import edu.uec.utms.fleet.Bus;
import edu.uec.utms.routing.Trip;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Latest known position per bus (one row per bus — upserted on every ping).
 * History lives in {@link TripGpsPoint}.
 */
@Entity
@Table(name = "bus_locations")
public class BusLocation {

    @Id
    @Column(name = "bus_id", nullable = false, updatable = false)
    private UUID busId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "bus_id", insertable = false, updatable = false)
    private Bus bus;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "trip_id")
    private Trip trip;

    @Column(name = "latitude", nullable = false, precision = 9, scale = 6)
    private BigDecimal latitude;

    @Column(name = "longitude", nullable = false, precision = 9, scale = 6)
    private BigDecimal longitude;

    @Column(name = "speed_kph", precision = 5, scale = 1)
    private BigDecimal speedKph;

    @Column(name = "heading")
    private Short heading;

    @Column(name = "recorded_at", nullable = false)
    private Instant recordedAt;

    @Column(name = "recorded_by")
    private UUID recordedBy;

    @PrePersist
    protected void onCreate() {
        if (recordedAt == null) {
            recordedAt = Instant.now();
        }
    }

    @PreUpdate
    protected void onTouch() {
        if (recordedAt == null) {
            recordedAt = Instant.now();
        }
    }

    public UUID getBusId() { return busId; }
    public void setBusId(UUID busId) { this.busId = busId; }

    public Bus getBus() { return bus; }
    public void setBus(Bus bus) { this.bus = bus; }

    public Trip getTrip() { return trip; }
    public void setTrip(Trip trip) { this.trip = trip; }

    public BigDecimal getLatitude() { return latitude; }
    public void setLatitude(BigDecimal latitude) { this.latitude = latitude; }

    public BigDecimal getLongitude() { return longitude; }
    public void setLongitude(BigDecimal longitude) { this.longitude = longitude; }

    public BigDecimal getSpeedKph() { return speedKph; }
    public void setSpeedKph(BigDecimal speedKph) { this.speedKph = speedKph; }

    public Short getHeading() { return heading; }
    public void setHeading(Short heading) { this.heading = heading; }

    public Instant getRecordedAt() { return recordedAt; }
    public void setRecordedAt(Instant recordedAt) { this.recordedAt = recordedAt; }

    public UUID getRecordedBy() { return recordedBy; }
    public void setRecordedBy(UUID recordedBy) { this.recordedBy = recordedBy; }
}
