package edu.uec.utms.common.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

@Getter
@Setter
@ConfigurationProperties(prefix = "app")
public class AppProperties {

    private Jwt jwt = new Jwt();
    private Cors cors = new Cors();
    private University university = new University();
    private SecurityConf security = new SecurityConf();
    private DevSeed devSeed = new DevSeed();
    private BootstrapAdmin bootstrapAdmin = new BootstrapAdmin();
    private String mailFrom = "no-reply@localhost";
    private String timezone = "Africa/Cairo";

    @Getter
    @Setter
    public static class Jwt {
        private String secret = "";
        private long accessExpirationMs = 900_000;
        private long refreshExpirationDays = 14;
        private String cookieName = "utms_rt";
        private String cookiePath = "/api/auth";
        private boolean cookieSecure = true;
        private String cookieSameSite = "Lax";
        private String issuer = "utms";
    }

    @Getter
    @Setter
    public static class Cors {
        // NOTE: Spring matches these as full origins — partial wildcards like
        // 192.168.* do NOT match. List every exact origin (LAN IPs included).
        private List<String> allowedOrigins = List.of(
                "http://localhost:5173",
                "http://127.0.0.1:5173");

    }

    @Getter
    @Setter
    public static class University {
        private String name = "University of East Capital";
        private String emailDomain = "uec.edu.eg";
        /** Domains accepted when creating STUDENT/EMPLOYEE accounts. */
        private List<String> allowedEmailDomains = List.of("uec.edu.eg", "utms.local");
        private boolean strictEmailDomain = true;
    }

    @Getter
    @Setter
    public static class SecurityConf {
        private int loginMaxAttempts = 5;
        private long loginLockBaseSeconds = 60;
        private long loginLockMaxSeconds = 3600;
        private boolean rateLimitEnabled = true;
    }

    @Getter
    @Setter
    public static class DevSeed {
        private boolean enabled = false;
    }

    @Getter
    @Setter
    public static class BootstrapAdmin {
        /** First SUPER_ADMIN for production (roles are ensured, creation is skipped if any user exists). */
        private boolean enabled = false;
        private String email = "";
        private String displayName = "System Administrator";
        private String password = "";
    }
}
