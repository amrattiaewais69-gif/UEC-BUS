package edu.uec.utms;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import edu.uec.utms.common.seed.DevSeedService;
import edu.uec.utms.directory.Faculty;
import edu.uec.utms.directory.FacultyRepository;
import edu.uec.utms.directory.Student;
import edu.uec.utms.directory.StudentRepository;
import edu.uec.utms.identity.RoleRepository;
import edu.uec.utms.identity.User;
import edu.uec.utms.identity.UserRepository;
import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Shared Spring context backed by a real (Zonky embedded) PostgreSQL, so tests
 * run the actual Flyway schema, constraints and state machines — no H2, no mocks.
 *
 * <p>The {@code test} profile enables the dev seed, therefore every test class
 * runs against the documented baseline from README.md: 9 roles, 8 accounts,
 * faculties, drivers, buses, routes, stops, a live period and assignments.</p>
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public abstract class AbstractIntegrationTest {

    /** Started once per JVM and shared by every context (schema = fresh DB). */
    private static final EmbeddedPostgres POSTGRES = startPostgres();

    private static EmbeddedPostgres startPostgres() {
        try {
            return EmbeddedPostgres.builder().start();
        } catch (IOException e) {
            throw new IllegalStateException("Cannot start embedded PostgreSQL for tests", e);
        }
    }

    @DynamicPropertySource
    static void registerDatasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> POSTGRES.getJdbcUrl("postgres", "postgres"));
        registry.add("spring.datasource.username", () -> "postgres");
        registry.add("spring.datasource.password", () -> "postgres");
    }

    protected static final String DEV_PASSWORD = DevSeedService.DEV_PASSWORD;

    @Autowired protected MockMvc mockMvc;
    @Autowired protected ObjectMapper objectMapper;
    @Autowired protected PasswordEncoder passwordEncoder;
    @Autowired protected UserRepository userRepository;
    @Autowired protected RoleRepository roleRepository;
    @Autowired protected StudentRepository studentRepository;
    @Autowired protected FacultyRepository facultyRepository;

    // ------------------------------------------------------------- requests
    protected String json(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }

    protected JsonNode jsonNode(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    protected String bearer(String accessToken) {
        return "Bearer " + accessToken;
    }

    /** Logs in a seeded dev account; asserts HTTP 200 and returns the access token. */
    protected String login(String email, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", email, "password", password))))
                .andExpect(status().isOk())
                .andReturn();
        return jsonNode(result).path("data").path("accessToken").asText();
    }

    protected String loginAsDev(String email) throws Exception {
        return login(email, DEV_PASSWORD);
    }

    // --------------------------------------------------------- test fixtures
    protected String newEmail(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8) + "@utms.local";
    }

    protected User createUser(String email, String password, String displayName,
                              String... roleNames) {
        User user = new User();
        user.setEmail(email);
        user.setDisplayName(displayName);
        user.setPasswordHash(passwordEncoder.encode(password));
        user.setEnabled(true);
        user.setActive(true);
        user.setEmailVerified(true);
        for (String roleName : roleNames) {
            user.getRoles().add(roleRepository.findByName(roleName).orElseThrow(
                    () -> new IllegalStateException("Unknown role in fixture: " + roleName)));
        }
        return userRepository.save(user);
    }

    protected Student createStudent(User user, String fullName) {
        Faculty faculty = facultyRepository.findByCodeIgnoreCase("ENG").orElseThrow();
        Student student = new Student();
        student.setUserId(user.getId());
        student.setStudentNumber("S" + UUID.randomUUID().toString()
                .replace("-", "").substring(0, 12).toUpperCase());
        student.setFullName(fullName);
        student.setFaculty(faculty);
        student.setMobile("+201000000000");
        student.setEmail(user.getEmail());
        student.setActive(true);
        return studentRepository.save(student);
    }

    /** Creates a throwaway student account (unique email/number) for one test. */
    protected User newStudent(String namePrefix) {
        User user = createUser(newEmail(namePrefix), DEV_PASSWORD, "Test " + namePrefix, "STUDENT");
        createStudent(user, "Test " + namePrefix);
        return user;
    }
}
