package io.github.mohsenbernaoui.helpdesk.ticket;

import io.github.mohsenbernaoui.helpdesk.sla.SlaState;
import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;

public interface TicketRepository extends JpaRepository<Ticket, Long>, JpaSpecificationExecutor<Ticket> {

    interface Load {
        Long getAgentId();

        long getTickets();
    }

    interface PriorityCount {
        Priority getPriority();

        long getTickets();
    }

    @Override
    @EntityGraph(attributePaths = {"category", "team", "assignee"})
    Page<Ticket> findAll(Specification<Ticket> spec, Pageable pageable);

    /** Every write to a ticket goes through this lock, so writers never overwrite each other. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from Ticket t where t.id = :id")
    Optional<Ticket> lockById(Long id);

    @Query("select t.id from Ticket t where t.customerToken = :token")
    Optional<Long> idByCustomerToken(String token);

    /** Skips a ticket somebody else is writing; the next scan picks it up. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "-2"))
    @Query("select t from Ticket t where t.id = :id and t.nextAlertAt <= :now")
    Optional<Ticket> lockIfAlertDue(Long id, Instant now);

    @Query("select t.id from Ticket t where t.nextAlertAt <= :now order by t.nextAlertAt")
    List<Long> findIdsWithAlertDue(Instant now);

    @Query("""
            select t.assignee.id as agentId, count(t) as tickets from Ticket t
            where t.assignee.id in :agentIds and t.status in :statuses
            group by t.assignee.id""")
    List<Load> countByAssignee(Collection<Long> agentIds, Collection<TicketStatus> statuses);

    @Query("select t.priority as priority, count(t) as tickets from Ticket t where t.status in :statuses group by t.priority")
    List<PriorityCount> countByPriority(Collection<TicketStatus> statuses);

    long countByStatusIn(Collection<TicketStatus> statuses);

    long countByStatusInAndSlaState(Collection<TicketStatus> statuses, SlaState slaState);

    long countByStatusInAndAssigneeIsNull(Collection<TicketStatus> statuses);

    long countByResolvedAtAfter(Instant since);

    long countByResolvedAtAfterAndSlaStateNot(Instant since, SlaState slaState);
}
