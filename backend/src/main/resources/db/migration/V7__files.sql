create table indexed_files(
 repo uuid references repos on delete cascade not null,
 path varchar(512) not null,
 blob_id varchar(40) not null,
 content text not null,
 primary key(repo,path)
);
create table run_events(
 id uuid primary key, repo uuid references repos on delete cascade not null,
 intent varchar(32) not null, tool varchar(64) not null, elapsed_ms bigint not null,
 created timestamp with time zone default current_timestamp
);