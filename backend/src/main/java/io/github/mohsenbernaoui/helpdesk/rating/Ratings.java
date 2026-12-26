package io.github.mohsenbernaoui.helpdesk.rating;

import java.security.SecureRandom;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Kept apart from the ticket row, so a customer's score never makes an agent's edit look stale. */
@Repository
public class Ratings {

    public record Rating(String token, Integer score, String comment, Instant ratedAt) {
    }

    record Request(long ticketId, String subject, String status, Integer score) {
    }

    private static final SecureRandom RANDOM = new SecureRandom();

    private final JdbcClient db;

    Ratings(JdbcClient db) {
        this.db = db;
    }

    /** Makes the customer's link. Resolving a reopened ticket again keeps the first one. */
    public void invite(long ticketId) {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        db.sql("insert into ticket_rating (ticket_id, token) values (?, ?) on conflict (ticket_id) do nothing")
                .params(ticketId, Base64.getUrlEncoder().withoutPadding().encodeToString(bytes))
                .update();
    }

    public Optional<Rating> of(long ticketId) {
        return db.sql("select token, score, comment, rated_at from ticket_rating where ticket_id = ?")
                .param(ticketId)
                .query((rs, row) -> new Rating(rs.getString("token"), (Integer) rs.getObject("score", Integer.class),
                        rs.getString("comment"),
                        rs.getTimestamp("rated_at") == null ? null : rs.getTimestamp("rated_at").toInstant()))
                .optional();
    }

    Optional<Request> byToken(String token) {
        return db.sql("""
                        select t.id, t.subject, t.status, r.score from ticket_rating r
                        join ticket t on t.id = r.ticket_id where r.token = ?""")
                .param(token)
                .query((rs, row) -> new Request(rs.getLong("id"), rs.getString("subject"), rs.getString("status"),
                        rs.getObject("score", Integer.class)))
                .optional();
    }

    /** True only for the first score, and only while the ticket is still resolved or closed. */
    public boolean record(String token, int score, String comment, Instant now) {
        return db.sql("""
                        update ticket_rating r set score = ?, comment = ?, rated_at = ?
                        from ticket t
                        where r.token = ? and r.score is null and t.id = r.ticket_id
                          and t.status in ('RESOLVED', 'CLOSED')""")
                .params(score, comment, Timestamp.from(now), token)
                .update() == 1;
    }
}
