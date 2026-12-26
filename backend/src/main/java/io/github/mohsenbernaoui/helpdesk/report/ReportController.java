package io.github.mohsenbernaoui.helpdesk.report;

import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Tickets resolved in the last 30 days (UTC days), split by whether both SLA deadlines were met. */
@RestController
class ReportController {

    static final int DAYS = 30;

    record Day(LocalDate date, long met, long missed) {
    }

    private final JdbcClient db;
    private final Clock clock;

    ReportController(JdbcClient db, Clock clock) {
        this.db = db;
        this.clock = clock;
    }

    @GetMapping("/api/reports/sla")
    List<Day> trend() {
        LocalDate today = LocalDate.ofInstant(clock.instant(), ZoneOffset.UTC);
        Map<LocalDate, Day> found = db.sql("""
                        select (resolved_at at time zone 'UTC')::date as day,
                               count(*) filter (where sla_state <> 'BREACHED') as met,
                               count(*) filter (where sla_state = 'BREACHED') as missed
                        from ticket where resolved_at >= ? group by 1""")
                .param(start(today))
                .query((rs, row) -> new Day(rs.getObject("day", LocalDate.class), rs.getLong("met"),
                        rs.getLong("missed")))
                .list().stream().collect(Collectors.toMap(Day::date, d -> d));
        var days = new ArrayList<Day>();
        for (LocalDate date = today.minusDays(DAYS - 1); !date.isAfter(today); date = date.plusDays(1)) {
            days.add(found.getOrDefault(date, new Day(date, 0, 0)));
        }
        return days;
    }

    @GetMapping("/api/reports/sla.csv")
    ResponseEntity<byte[]> export() {
        LocalDate today = LocalDate.ofInstant(clock.instant(), ZoneOffset.UTC);
        var csv = new StringBuilder("\uFEFFTicket,Subject,Priority,Team,Assignee,Opened (UTC),Resolved (UTC),SLA,Rating\r\n");
        db.sql("""
                        select t.id, t.subject, t.priority, m.name as team, u.display_name as assignee,
                               t.created_at, t.resolved_at, t.sla_state, r.score
                        from ticket t
                        join team m on m.id = t.team_id
                        left join user_account u on u.id = t.assignee_id
                        left join ticket_rating r on r.ticket_id = t.id
                        where t.resolved_at >= ? order by t.resolved_at, t.id""")
                .param(start(today))
                .query(rs -> {
                    csv.append(rs.getLong("id")).append(',')
                            .append(cell(rs.getString("subject"))).append(',')
                            .append(cell(rs.getString("priority"))).append(',')
                            .append(cell(rs.getString("team"))).append(',')
                            .append(cell(rs.getString("assignee"))).append(',')
                            .append(rs.getTimestamp("created_at").toInstant()).append(',')
                            .append(rs.getTimestamp("resolved_at").toInstant()).append(',')
                            .append("BREACHED".equals(rs.getString("sla_state")) ? "Missed" : "Met").append(',')
                            .append(rs.getString("score") == null ? "" : rs.getString("score")).append("\r\n");
                });
        return ResponseEntity.ok()
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename("sla-report-" + today + ".csv").build().toString())
                .body(csv.toString().getBytes(StandardCharsets.UTF_8));
    }

    private static Timestamp start(LocalDate today) {
        return Timestamp.from(today.minusDays(DAYS - 1).atStartOfDay(ZoneOffset.UTC).toInstant());
    }

    /** Quoted, and never readable by a spreadsheet as a formula. */
    static String cell(String value) {
        if (value == null) {
            return "";
        }
        if (!value.isEmpty() && "=+-@\t\r".indexOf(value.charAt(0)) >= 0) {
            value = "'" + value;
        }
        return '"' + value.replace("\"", "\"\"") + '"';
    }
}
