package edu.uec.utms.fleet;

import edu.uec.utms.common.audit.AuditAction;
import edu.uec.utms.common.audit.AuditService;
import edu.uec.utms.common.error.ApiException;
import edu.uec.utms.common.error.ErrorCode;
import edu.uec.utms.directory.Driver;
import edu.uec.utms.directory.DriverRepository;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.UUID;

/** Bus management incl. capacity validation (spec §10, §21). */
@Service
public class BusService {

    private final BusRepository busRepository;
    private final DriverRepository driverRepository;
    private final AuditService auditService;

    public BusService(BusRepository busRepository, DriverRepository driverRepository,
                      AuditService auditService) {
        this.busRepository = busRepository;
        this.driverRepository = driverRepository;
        this.auditService = auditService;
    }

    public record BusRequest(
            @NotBlank @Size(max = 32) String busNumber,
            @Size(max = 32) String plateNumber,
            @Min(value = 1, message = "must be greater than 0")
            @Max(value = 200, message = "must be 200 or less") int capacity,
            @NotNull BusStatus status,
            UUID driverId,
            UUID backupDriverId,
            @Size(max = 64) String gpsDeviceId,
            Boolean active) {}

    public record BusResponse(UUID id, String busNumber, String plateNumber, int capacity,
                              BusStatus status, UUID driverId, String driverName,
                              UUID backupDriverId, String gpsDeviceId, boolean active) {}

    @Transactional(readOnly = true)
    public Page<BusResponse> list(String q, BusStatus status, Boolean active, Pageable pageable) {
        return busRepository.search(q == null ? null : q.trim().toLowerCase(Locale.ROOT),
                status, active, pageable).map(this::toResponse);
    }

    @Transactional(readOnly = true)
    public BusResponse get(UUID id) {
        return toResponse(busRepository.findByIdWithDrivers(id)
                .orElseThrow(() -> ApiException.notFound("Bus")));
    }

    @Transactional
    public BusResponse create(BusRequest request) {
        if (busRepository.existsByBusNumberIgnoreCase(request.busNumber().trim())) {
            throw new ApiException(ErrorCode.DUPLICATE_RESOURCE, "Bus number already exists.");
        }
        Bus bus = new Bus();
        apply(bus, request);
        Bus saved = busRepository.save(bus);
        auditService.record(AuditAction.BUS_CREATE, "Bus", saved.getId(),
                null, MapSnap.of("busNumber", saved.getBusNumber(), "capacity", saved.getCapacity()));
        return toResponse(saved);
    }

    @Transactional
    public BusResponse update(UUID id, BusRequest request) {
        Bus bus = busRepository.findByIdWithDrivers(id).orElseThrow(() -> ApiException.notFound("Bus"));
        if (!bus.getBusNumber().equalsIgnoreCase(request.busNumber().trim())
                && busRepository.existsByBusNumberIgnoreCase(request.busNumber().trim())) {
            throw new ApiException(ErrorCode.DUPLICATE_RESOURCE, "Bus number already exists.");
        }
        BusStatus oldStatus = bus.getStatus();
        apply(bus, request);
        Bus saved = busRepository.save(bus);
        if (oldStatus != saved.getStatus()) {
            auditService.record(AuditAction.BUS_STATUS_CHANGE, "Bus", id,
                    oldStatus.name(), saved.getStatus().name());
        }
        auditService.record(AuditAction.BUS_UPDATE, "Bus", id);
        return toResponse(saved);
    }

    @Transactional
    public BusResponse changeStatus(UUID id, BusStatus status) {
        Bus bus = busRepository.findById(id).orElseThrow(() -> ApiException.notFound("Bus"));
        BusStatus old = bus.getStatus();
        bus.setStatus(status);
        Bus saved = busRepository.save(bus);
        auditService.record(AuditAction.BUS_STATUS_CHANGE, "Bus", id, old.name(), status.name());
        return toResponse(saved);
    }

    @Transactional
    public void delete(UUID id) {
        Bus bus = busRepository.findById(id).orElseThrow(() -> ApiException.notFound("Bus"));
        busRepository.delete(bus);
        try {
            busRepository.flush();
        } catch (org.springframework.dao.DataIntegrityViolationException e) {
            throw new ApiException(ErrorCode.CONFLICT,
                    "This bus is still assigned to routes, subscriptions or trips and cannot be deleted.",
                    e);
        }
        auditService.record(AuditAction.BUS_DELETE, "Bus", id, bus.getBusNumber(), null);
    }

    private void apply(Bus bus, BusRequest request) {
        bus.setBusNumber(request.busNumber().trim());
        bus.setPlateNumber(request.plateNumber());
        bus.setCapacity(request.capacity());
        bus.setStatus(request.status());
        bus.setGpsDeviceId(request.gpsDeviceId());
        if (request.active() != null) {
            bus.setActive(request.active());
        }
        if (request.driverId() != null) {
            Driver driver = driverRepository.findById(request.driverId())
                    .orElseThrow(() -> ApiException.notFound("Driver"));
            bus.setDriver(driver);
        } else {
            bus.setDriver(null);
        }
        if (request.backupDriverId() != null) {
            Driver backup = driverRepository.findById(request.backupDriverId())
                    .orElseThrow(() -> ApiException.notFound("Backup driver"));
            bus.setBackupDriver(backup);
        } else {
            bus.setBackupDriver(null);
        }
    }

    private BusResponse toResponse(Bus bus) {
        return new BusResponse(bus.getId(), bus.getBusNumber(), bus.getPlateNumber(),
                bus.getCapacity(), bus.getStatus(),
                bus.getDriver() == null ? null : bus.getDriver().getId(),
                bus.getDriver() == null ? null : bus.getDriver().getFullName(),
                bus.getBackupDriver() == null ? null : bus.getBackupDriver().getId(),
                bus.getGpsDeviceId(), bus.isActive());
    }

    static final class MapSnap {
        private MapSnap() {}

        static java.util.Map<String, Object> of(Object... kv) {
            java.util.Map<String, Object> map = new java.util.LinkedHashMap<>();
            for (int i = 0; i + 1 < kv.length; i += 2) {
                map.put(String.valueOf(kv[i]), kv[i + 1]);
            }
            return map;
        }
    }
}
