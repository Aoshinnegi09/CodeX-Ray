create table conversations(
 id uuid primary key,
 repo uuid references repos on delete cascade not null,
 title varchar(96) not null,
 created timestamp with time zone default current_timestamp
);
alter table messages add column thread_id uuid references conversations on delete cascade;
create index by_conversation on messages(thread_id,created);
create index conversation_repo on conversations(repo,created);