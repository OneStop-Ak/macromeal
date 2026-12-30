package in.macromeal.support;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import in.macromeal.identity.api.Role;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.testcontainers.containers.PostgreSQLContainer;

import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Full application on real Postgres. One container and one Spring context are
 * shared by every subclass, so tests must create their own data rather than
 * assume an empty database.
 */
@SpringBootTest(properties = "macromeal.jobs.enabled=false")
@AutoConfigureMockMvc
public abstract class IntegrationTest {

    private static final PostgreSQLContainer<?> DB = new PostgreSQLContainer<>("postgres:16-alpine");
    private static final AtomicLong SEQ = new AtomicLong(1);

    static { DB.start(); }

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", DB::getJdbcUrl);
        r.add("spring.datasource.username", DB::getUsername);
        r.add("spring.datasource.password", DB::getPassword);
    }

    @Autowired protected MockMvc mvc;
    @Autowired protected ObjectMapper json;
    @Autowired protected JdbcClient db;

    protected static long next() { return SEQ.getAndIncrement(); }

    protected static String newPhone() { return "+919%09d".formatted(next()); }

    protected long user(Role role) {
        return db.sql("insert into app_user (phone, name, role) values (?, ?, ?) returning id")
                .params(newPhone(), "Test " + role, role.name()).query(Long.class).single();
    }

    /** Calls the API as a user (null = anonymous), asserts the status and returns the JSON body. */
    protected JsonNode call(HttpMethod method, String path, Long userId, Object body, int expectedStatus) {
        try {
            var request = MockMvcRequestBuilders.request(method, path).contentType(MediaType.APPLICATION_JSON);
            if (userId != null) {
                var role = db.sql("select role from app_user where id = ?").param(userId)
                        .query(String.class).single();
                request.with(SecurityMockMvcRequestPostProcessors.user(userId.toString()).roles(role));
            }
            if (body != null) {
                request.content(body instanceof String s ? s : json.writeValueAsString(body));
            }
            var response = mvc.perform(request).andReturn().getResponse();
            assertThat(response.getStatus()).as("%s %s -> %s", method, path, response.getContentAsString())
                    .isEqualTo(expectedStatus);
            return json.readTree(response.getContentAsByteArray());
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    protected JsonNode get(String path, Long user) { return call(HttpMethod.GET, path, user, null, 200); }
    protected JsonNode post(String path, Long user, Object body) { return call(HttpMethod.POST, path, user, body, 200); }
    protected JsonNode put(String path, Long user, Object body) { return call(HttpMethod.PUT, path, user, body, 200); }
}
