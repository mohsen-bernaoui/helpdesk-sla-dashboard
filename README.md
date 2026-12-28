<p align="center"><img src="docs/banner.gif" alt="Helpdesk" width="800"></p>

# Helpdesk: support tickets with live SLA tracking

[![CI](https://github.com/mohsen-bernaoui/helpdesk-sla-dashboard/actions/workflows/ci.yml/badge.svg)](https://github.com/mohsen-bernaoui/helpdesk-sla-dashboard/actions/workflows/ci.yml)

A ticketing system for a support team. New tickets are routed to an agent, each one carries a first-response and a
resolution deadline, and every signed-in screen updates live when something changes or a deadline is at risk.
While a ticket is typed, a small model suggests its category and priority.

Built with Java 21, Spring Boot 4, Angular 22, PostgreSQL, Redis and WebSockets (STOMP).

![Dashboard with ticket counts, a 30-day chart of met and missed targets and recent SLA alerts](docs/screenshots/dashboard.png)

## Try it

You need Docker.

```bash
git clone https://github.com/mohsen-bernaoui/helpdesk-sla-dashboard.git
cd helpdesk-sla-dashboard
docker compose up --build
```

Open <http://localhost:4200> and press **Enter as supervisor** or **Enter as agent**. No typing needed.
API documentation is at <http://localhost:8081/swagger-ui.html>.

| Username | Password   | Role       |
|----------|------------|------------|
| `sam`    | `demo1234` | Supervisor |
| `amy`    | `demo1234` | Agent      |

The accounts, the one-click buttons, the sample tickets and a month of resolved history all come from the `demo`
profile and are meant for local use only.
To see live updates, open two browser windows, one per user, and create a ticket in one of them.

## What it does

- **Routing:** the category picks the team, then the available agent with the fewest open tickets gets it.
- **SLA clocks:** first response and resolution, set per priority. A ticket is *at risk* with a quarter of its time
  left. The resolution clock pauses while waiting on the customer.
- **Live alerts:** at-risk and breach warnings reach every signed-in browser over a WebSocket, once each.
- **Queue:** countdowns with a bar showing how much of the time is used, filters that live in the address bar,
  and paging.
- **Ticket page:** replies and internal notes, status changes, reassignment and a history of who did what.
- **Customer's own page:** every ticket has a private link. Without an account, the customer sees its progress and
  the public replies (never internal notes) and answers; a ticket that was waiting on them goes back to the team.
- **Customer ratings:** a resolved ticket gets a private link. The customer scores it from 1 to 5 without an
  account, once, and the average appears on the dashboard. There is no email sending: the agent copies the link.
- **SLA reports:** a 30-day chart of met and missed targets, and a CSV export for supervisors.
- **Roles:** agents work tickets; supervisors also reassign them, change SLA targets and export reports.
- **Suggestions from the wording** and **past tickets like this one**, described below.
- Light and dark themes, keyboard operable, checked with axe against WCAG 2.2 AA.

| Ticket queue | Ticket |
|---|---|
| ![Queue with time left per ticket](docs/screenshots/queue.png) | ![Ticket with conversation, deadlines and history](docs/screenshots/ticket.png) |

| Customer's page | |
|---|---|
| ![A customer following their ticket and answering](docs/screenshots/follow.png) | No account needed: the link itself is the key. |

| Sign in | Customer rating |
|---|---|
| ![Sign-in page with one-click demo buttons](docs/screenshots/login.png) | ![Rating page with scores from 1 to 5](docs/screenshots/rating.png) |

| Dark theme |
|---|
| ![The dashboard in the dark theme](docs/screenshots/dashboard-dark.png) |

## Help from past tickets

| Suggested while typing | Solved before |
|---|---|
| ![A category and priority offered for a billing complaint](docs/screenshots/suggestion.png) | ![A finished ticket about the same problem, linked beside an open one](docs/screenshots/solved-before.png) |

**Category and priority.** A naive Bayes classifier, written in under a hundred lines of Java, offers both while the
ticket is typed. The agent applies them with a button or ignores them. It starts from 120 example sentences and
learns again every ten minutes from how tickets were actually filed, so it needs no model file or outside service.

On 48 sentences kept out of training it picks the category 44 times (always guessing the same one gets 8) and the
priority 38 times (21). I wrote the examples and the test sentences, so real tickets will score lower.

**Solved before.** The ticket page links up to three finished tickets that share at least two telling words with it,
each subject once. PostgreSQL stems the words, and words used by a large share of all tickets do not count. It
matches words, so a problem described in entirely different terms is missed, and it reads every ticket each time.

## How it fits together

```mermaid
flowchart LR
    B[Angular app] -->|REST + JWT| N[nginx]
    B <-->|STOMP over WebSocket| N
    N --> A[Spring Boot API]
    A --> P[(PostgreSQL<br/>Flyway migrations)]
    A --> R[(Redis<br/>queue cache)]
    S[SLA scanner<br/>every 15 s] --> A
```

## Design decisions

| Problem | Decision |
|---|---|
| A browser must not hear about a change that was rolled back | Events are published inside the transaction and sent only after it commits |
| A screen reloading after an event must not get stale cached data | Every cache key carries a generation number, raised after commit and before the event is sent |
| Scans and user actions can hit the same ticket at once | Writers take a row lock, and a unique constraint makes each alert happen once |
| Two agents edit the same ticket | The client sends the version it saw; an old one gets `409 Conflict` |
| A background SLA check should not make an open edit look stale | SLA bookkeeping columns are excluded from the version number |
| Tickets arriving together should not pile onto one agent | Routing locks the team row while it chooses |
| Deadline rules must be testable without waiting | All time comes from an injected `Clock` |
| Redis goes down | The queue is read from PostgreSQL instead |
| A customer must follow and answer without an account | The same kind of 256-bit link, limited to public replies, with at most ten unanswered messages in a row |
| A customer must rate without an account | The link carries 256 random bits; it shows only the subject and works once |
| A rating should not make an agent's open edit look stale | Ratings live in their own table, outside the ticket's version |
| A ticket subject could run as a formula in a spreadsheet | The CSV export quotes every text cell and defuses leading `=`, `+`, `-` and `@` |

## Tests

```bash
cd backend && ./mvnw verify          # JUnit, Mockito and Testcontainers (needs Docker)
cd frontend && npm ci && npx ng test --watch=false
cd e2e && npm ci && npx playwright install chromium && npx playwright test   # with the stack running
```

The backend tests cover the SLA rules at their exact boundaries, routing, roles, stale updates, concurrent creation,
overlapping scans, cache invalidation, customer and rating links, the report and its export, and WebSocket delivery, including
refused and forged messages. The browser tests cover live updates between two users, a real breach alert, a ticket's
lifecycle, a customer's answer and rating, the suggestions and past tickets, the export and accessibility in both themes.

GitHub Actions runs all three on every push and then publishes the images
`ghcr.io/mohsen-bernaoui/helpdesk-api` and `ghcr.io/mohsen-bernaoui/helpdesk-web`.

## Limits

- Deadlines are counted in calendar time; there are no business hours or holidays.
- It runs as a single API instance. The message broker is in memory, so scaling out would need a broker relay.
- There is no user management screen and no email integration.
- It has not been tested with a screen reader or on a physical phone.

## Layout

```
backend/    Spring Boot API     frontend/   Angular app
e2e/        Playwright tests    docs/       Screenshots
```

Domain terms are defined in [GLOSSARY.md](GLOSSARY.md). Released under the [MIT license](LICENSE).
