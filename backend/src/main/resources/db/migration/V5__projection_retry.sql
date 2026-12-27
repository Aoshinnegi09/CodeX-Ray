alter table projections add column retry_at timestamp with time zone default current_timestamp not null;
create index due_projection on projections(retry_at);