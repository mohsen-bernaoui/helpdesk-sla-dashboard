-- Every ticket gets a private link its customer can follow and answer on.
alter table ticket add column customer_token varchar(64);
-- Existing tickets: two random UUIDs, from the database's secure generator.
update ticket set customer_token = replace(gen_random_uuid()::text || gen_random_uuid()::text, '-', '');
alter table ticket alter column customer_token set not null;
alter table ticket add constraint ticket_customer_token_key unique (customer_token);

alter table ticket_comment add column from_customer boolean not null default false;
-- A customer's message can never be an internal note.
alter table ticket_comment add constraint ticket_comment_customer_public check (not (from_customer and internal));
