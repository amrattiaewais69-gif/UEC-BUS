package edu.uec.utms.common.seed;

import edu.uec.utms.common.config.AppProperties;
import edu.uec.utms.identity.UserDtos;
import edu.uec.utms.identity.UserRepository;
import edu.uec.utms.identity.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.DefaultApplicationArguments;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Production admin bootstrap: disabled by default, skips when users exist,
 * fails loudly without a password, creates exactly one SUPER_ADMIN otherwise.
 */
class AdminBootstrapRunnerTest extends edu.uec.utms.AbstractIntegrationTest {

    private AppProperties props(boolean enabled, String email, String password) {
        AppProperties props = new AppProperties();
        props.getBootstrapAdmin().setEnabled(enabled);
        props.getBootstrapAdmin().setEmail(email);
        props.getBootstrapAdmin().setDisplayName("Boot Admin");
        props.getBootstrapAdmin().setPassword(password);
        return props;
    }

    private ApplicationArguments noArgs() {
        return new DefaultApplicationArguments();
    }

    @Test
    void disabledDoesNothing() {
        UserRepository users = mock(UserRepository.class);
        DevSeedService seed = mock(DevSeedService.class);
        UserService userService = mock(UserService.class);
        new AdminBootstrapRunner(props(false, "boot@uec.edu.eg", "x"), users, seed, userService)
                .run(noArgs());
        verify(users, never()).count();
        verify(seed, never()).ensureRolesAndPermissions();
        verify(userService, never()).create(any());
    }

    @Test
    void skipsWhenUsersExist() {
        UserRepository users = mock(UserRepository.class);
        when(users.count()).thenReturn(3L);
        DevSeedService seed = mock(DevSeedService.class);
        UserService userService = mock(UserService.class);
        new AdminBootstrapRunner(
                props(true, "boot@uec.edu.eg", "Boot!Pass1234"), users, seed, userService)
                .run(noArgs());
        verify(seed, never()).ensureRolesAndPermissions();
        verify(userService, never()).create(any());
    }

    @Test
    void missingPasswordFailsFast() {
        UserRepository users = mock(UserRepository.class);
        when(users.count()).thenReturn(0L);
        DevSeedService seed = mock(DevSeedService.class);
        UserService userService = mock(UserService.class);
        assertThrows(IllegalStateException.class, () -> new AdminBootstrapRunner(
                props(true, "boot@uec.edu.eg", "  "), users, seed, userService).run(noArgs()));
        verify(userService, never()).create(any());
    }

    @Test
    void createsSuperAdminWhenEmpty() {
        UserRepository users = mock(UserRepository.class);
        when(users.count()).thenReturn(0L);
        DevSeedService seed = mock(DevSeedService.class);
        UserService userService = mock(UserService.class);
        var summary = new UserDtos.UserSummary(UUID.randomUUID(), "boot@uec.edu.eg",
                "Boot Admin", List.of("SUPER_ADMIN"), true, true, java.time.Instant.now());
        when(userService.create(any())).thenReturn(summary);
        new AdminBootstrapRunner(
                props(true, "boot@uec.edu.eg", "Boot!Pass1234"), users, seed, userService)
                .run(noArgs());
        verify(seed).ensureRolesAndPermissions();
        var captor = org.mockito.ArgumentCaptor.forClass(UserDtos.CreateUserRequest.class);
        verify(userService).create(captor.capture());
        assertEquals("boot@uec.edu.eg", captor.getValue().email());
        assertEquals(List.of("SUPER_ADMIN"), captor.getValue().roles());
    }

    @Autowired
    private UserRepository userRepository;

    @Test
    void realServiceSkipsOnPopulatedDatabase() {
        long before = userRepository.count();
        assertTrue(before > 0, "shared test DB must be seeded for this guard test");
        AppProperties realProps = props(true, "boot-probe@uec.edu.eg", "Boot!Pass1234");
        new AdminBootstrapRunner(realProps, userRepository,
                org.mockito.Mockito.mock(DevSeedService.class),
                org.mockito.Mockito.mock(UserService.class)).run(noArgs());
        assertEquals(before, userRepository.count());
        assertTrue(userRepository.findByEmail("boot-probe@uec.edu.eg").isEmpty());
    }
}
