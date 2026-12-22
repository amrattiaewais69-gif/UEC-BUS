package edu.uec.utms.common.seed;

import edu.uec.utms.common.config.AppProperties;
import edu.uec.utms.identity.UserDtos;
import edu.uec.utms.identity.UserRepository;
import edu.uec.utms.identity.UserService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * First SUPER_ADMIN for production (DEPLOYMENT.md §3). Enabled explicitly
 * via {@code app.bootstrap-admin.*}; ensures the role catalog, then creates
 * the admin ONLY when the users table is empty (safe to leave enabled, but
 * removing the credentials after first boot is recommended). A missing
 * password fails startup loudly — a silent no-login production is worse.
 */
@Component
public class AdminBootstrapRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrapRunner.class);

    private final AppProperties props;
    private final UserRepository userRepository;
    private final DevSeedService devSeedService;
    private final UserService userService;

    public AdminBootstrapRunner(AppProperties props,
                                UserRepository userRepository,
                                DevSeedService devSeedService,
                                UserService userService) {
        this.props = props;
        this.userRepository = userRepository;
        this.devSeedService = devSeedService;
        this.userService = userService;
    }

    @Override
    public void run(ApplicationArguments args) {
        AppProperties.BootstrapAdmin conf = props.getBootstrapAdmin();
        if (!conf.isEnabled()) {
            log.debug("Admin bootstrap skipped (app.bootstrap-admin.enabled=false).");
            return;
        }
        if (userRepository.count() > 0) {
            log.info("Admin bootstrap skipped: users already exist.");
            return;
        }
        if (conf.getPassword() == null || conf.getPassword().isBlank()) {
            throw new IllegalStateException(
                    "app.bootstrap-admin.enabled=true but app.bootstrap-admin.password is not set.");
        }
        devSeedService.ensureRolesAndPermissions();
        UserDtos.UserSummary created = userService.create(new UserDtos.CreateUserRequest(
                conf.getEmail(), conf.getDisplayName(), conf.getPassword(),
                List.of("SUPER_ADMIN")));
        log.warn("BOOTSTRAP ADMIN created: {} — remove bootstrap credentials and restart.",
                created.email());
    }
}
