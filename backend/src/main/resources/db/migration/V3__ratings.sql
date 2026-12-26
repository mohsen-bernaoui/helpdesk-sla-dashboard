-- One row per ticket, made when it is first resolved. The token is the only thing the customer needs.
create table ticket_rating (
    ticket_id  bigint primary key references ticket (id) on delete cascade,
    token      varchar(43) not null unique,
    score      smallint check (score between 1 and 5),
    comment    varchar(1000),
    rated_at   timestamptz,
    check ((score is null) = (rated_at is null))
);
create index ticket_rating_rated_at on ticket_rating (rated_at) where rated_at is not null;
