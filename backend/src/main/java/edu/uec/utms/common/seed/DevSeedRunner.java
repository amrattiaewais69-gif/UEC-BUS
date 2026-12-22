package edu.uec.utms.common.seed;

import edu.uec.utms.common.config.AppProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * Kicks off {@link DevSeedService} after the context is up (Flyway migrations
 * have already run at that point). Guarded by {@code app.dev-seed.enabled};
 * a seeding failure is logged loudly but never prevents the API from starting.
 */
@Component
public class DevSeedRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DevSeedRunner.class);

    private final AppProperties props;
    private final DevSeedService devSeedService;

    public DevSeedRunner(AppProperties props, DevSeedService devSeedService) {
        this.props = props;
        this.devSeedService = devSeedService;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!props.getDevSeed().isEnabled()) {
            log.debug("Dev seed skipped (app.dev-seed.enabled=false).");
            return;
        }
        try {
            devSeedService.seed();
        } catch (Exception e) {
            log.error("DEV SEED FAILED — no login will work until this is fixed. "
                    + "Database state was rolled back.", e);
        }
    }
}
