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
import org.springframework.data.domain.Limit;

public interface TicketRepository extends JpaRepository<Ticket, Long>, JpaSpecificationExecutor<Ticket> {

    interface Load {
        Long getAgentId();

        long getTickets();
    }

    interface PriorityCount {
        Priority getPriority();

        long getTickets();
    }

    /** What a ticket said and how it was filed, for learning suggestions. */
    interface Wording {
        String getSubject();

        String getDescription();

        String getCategory();

        Priority getPriority();
    }

    interface Similar {
        Long getId();

        String getSubject();

        String getCategory();
    }

    @Query("""
            select t.subject as subject, t.description as description, t.category.name as category,
                   t.priority as priority
            from Ticket t order by t.id desc""")
    List<Wording> findWording(Limit limit);

    /**
     * Finished tickets with at least two telling words in common with this text, most shared first and each
     * subject once. A word is telling unless more than a quarter of all tickets (and more than ten) use it.
     * Postgres stems the words.
     */
    @Query(nativeQuery = true, value = """
            with word as (
                select t.id, w from ticket t
                cross join unnest(tsvector_to_array(to_tsvector('english', t.subject || ' ' || t.description))) as w
            ), telling as (
                select w from word
                where w = any(tsvector_to_array(to_tsvector('english', :text)))
                group by w
                having count(*) <= greatest(10, (select count(*) from ticket) / 4)
            ), shared as (
                select word.id, count(*) as words from word join telling using (w) group by word.id
            ), best as (
                select distinct on (lower(t.subject)) t.id, t.subject, c.name as category, shared.words
                from shared
                join ticket t on t.id = shared.id
                join category c on c.id = t.category_id
                where t.id <> :id and t.status in ('RESOLVED', 'CLOSED') and shared.words >= 2
                order by lower(t.subject), shared.words desc, t.id desc
            )
            select id, subject, category from best order by words desc, id desc limit 3""")
    List<Similar> findSimilarResolved(Long id, String text);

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
