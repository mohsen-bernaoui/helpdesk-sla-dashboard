package io.github.mohsenbernaoui.helpdesk.sla;

import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface SlaAlertRepository extends JpaRepository<SlaAlert, Long> {

    List<SlaAlert> findByTicketId(Long ticketId);

    /** Returns 1 when this call created the alert and 0 when it already existed. */
    @Modifying
    @Query(value = """
            insert into sla_alert (ticket_id, clock, level, raised_at)
            values (:ticketId, :clock, :level, :raisedAt)
            on conflict on constraint sla_alert_once do nothing""", nativeQuery = true)
    int insertIfAbsent(Long ticketId, String clock, String level, Instant raisedAt);

    @Query("""
            select new io.github.mohsenbernaoui.helpdesk.sla.AlertView(a.ticketId, t.subject, a.clock, a.level, a.raisedAt)
            from SlaAlert a join Ticket t on t.id = a.ticketId
            order by a.raisedAt desc, a.id desc""")
    List<AlertView> latest(Limit limit);
}
