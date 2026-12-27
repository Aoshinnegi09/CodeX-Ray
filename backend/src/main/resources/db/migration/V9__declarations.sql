create table declarations(
 repo uuid references repos on delete cascade not null,
 path varchar(512) not null,
 symbol text not null,
 first_line int not null,
 last_line int not null,
 detail text not null
);
create index declarations_repo on declarations(repo,path);
alter table indexed_files add column analyzed boolean default false not null;