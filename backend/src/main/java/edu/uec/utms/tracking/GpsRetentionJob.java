package edu.uec.utms.tracking;

import edu.uec.utms.platform.SettingService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/**
 * Prunes the append-only GPS trail (bus_locations keeps the latest fix per
 * bus and is never pruned). Runs daily at 03:00 server time.
 */
@Component
public class GpsRetentionJob {

    private static final Logger log = LoggerFactory.getLogger(GpsRetentionJob.class);

    private final TripGpsPointRepository pointRepository;
    private final SettingService settings;

    public GpsRetentionJob(TripGpsPointRepository pointRepository, SettingService settings) {
        this.pointRepository = pointRepository;
        this.settings = settings;
    }

    @Scheduled(cron = "0 0 3 * * *")
    @Transactional
    public int prune() {
        long days = settings.getLong("gps.history_retention_days", 30L);
        int deleted = pointRepository.deleteOlderThan(Instant.now().minusSeconds(days * 86400L));
        if (deleted > 0) {
            log.info("GPS retention pruned {} points older than {} days", deleted, days);
        }
        return deleted;
    }
}
