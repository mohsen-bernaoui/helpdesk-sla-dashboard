package io.github.mohsenbernaoui.helpdesk;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import io.github.mohsenbernaoui.helpdesk.sla.SlaScanner;
import io.github.mohsenbernaoui.helpdesk.ticket.TeamRepository;
import io.github.mohsenbernaoui.helpdesk.user.Role;
import io.github.mohsenbernaoui.helpdesk.user.UserAccount;
import io.github.mohsenbernaoui.helpdesk.user.UserRepository;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "helpdesk.sla.scan-interval=1h")
@AutoConfigureMockMvc
@Import(TestContainers.class)
abstract class IntegrationTest {

    record Response(int status, JsonNode body) {
    }

    @Autowired
    MockMvc mvc;
    @Autowired
    JsonMapper json;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    StringRedisTemplate redis;
    @Autowired
    UserRepository users;
    @Autowired
    TeamRepository teams;
    @Autowired
    PasswordEncoder passwords;
    @Autowired
    SlaScanner scanner;
    @Autowired
    TestContainers.MovableClock clock;

    String agent;
    String supervisor;

    @BeforeEach
    void freshData() throws Exception {
        clock.reset();
        jdbc.execute("truncate ticket, ticket_comment, ticket_history, sla_alert, user_account restart identity cascade");
        jdbc.update("update sla_policy set first_response_minutes = 15, resolution_minutes = 240 where priority = 'URGENT'");
        redis.execute((org.springframework.data.redis.core.RedisCallback<Object>) c -> {
            c.serverCommands().flushDb();
            return null;
        });
        user("boss", "Boss", Role.SUPERVISOR, null);
        user("ann", "Ann", Role.AGENT, "Technical");
        user("ben", "Ben", Role.AGENT, "Technical");
        user("bill", "Bill", Role.AGENT, "Billing");
        agent = token("ann");
        supervisor = token("boss");
    }

    private void user(String username, String name, Role role, String team) {
        users.save(new UserAccount(username, name, passwords.encode("password-1"), role,
                team == null ? null : teams.findByName(team).orElseThrow()));
    }

    String token(String username) throws Exception {
        return send(post("/api/auth/login"), null, Map.of("username", username, "password", "password-1"))
                .body().get("token").asString();
    }

    Response send(MockHttpServletRequestBuilder request, String token, Object body) throws Exception {
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        }
        var response = mvc.perform(request).andReturn().getResponse();
        String text = response.getContentAsString();
        return new Response(response.getStatus(), text.isBlank() ? null : json.readTree(text));
    }

    Response fetch(String url, String token) throws Exception {
        return send(get(url), token, null);
    }

    Response create(String subject) throws Exception {
        long category = jdbc.queryForObject("select id from category where name = 'Bug report'", Long.class);
        return send(post("/api/tickets"), agent, Map.of("subject", subject, "description", "Details",
                "customerName", "Ada", "customerEmail", "ada@example.com", "priority", "URGENT",
                "categoryId", category));
    }

    Response status(long id, String to, long version) throws Exception {
        return send(put("/api/tickets/" + id + "/status"), agent, Map.of("status", to, "version", version));
    }

    int count(String sql) {
        return jdbc.queryForObject(sql, Integer.class);
    }
}
