insert into team (name) values ('Billing'), ('Technical'), ('Accounts');

insert into category (name, team_id)
select c.name, t.id
from (values ('Invoice question', 'Billing'),
             ('Refund request', 'Billing'),
             ('Bug report', 'Technical'),
             ('Service outage', 'Technical'),
             ('Login problem', 'Accounts'),
             ('Account change', 'Accounts')) as c (name, team)
         join team t on t.name = c.team;

insert into sla_policy (priority, first_response_minutes, resolution_minutes)
values ('URGENT', 15, 240),
       ('HIGH', 60, 480),
       ('MEDIUM', 240, 1440),
       ('LOW', 480, 2880);
