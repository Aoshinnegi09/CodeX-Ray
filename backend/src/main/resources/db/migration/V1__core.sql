create table accounts(id uuid primary key, login varchar(64) unique not null, digest varchar(100) not null);
create table workspaces(id uuid primary key, owner_id uuid references accounts not null);
create table sessions(token varchar(64) primary key, account uuid references accounts not null, expires timestamp with time zone not null);
create table repos(id uuid primary key, workspace uuid references workspaces not null, source varchar(240) not null, state varchar(32) not null, revision varchar(64), progress int default 0, unique(workspace,source));
create table chunks(id varchar(64) primary key, repo uuid references repos on delete cascade not null, path text not null, first_line int not null, last_line int not null, symbol text not null, kind text not null, body text not null, calls text not null, digest varchar(64) not null);
create index by_repo on chunks(repo);
create table messages(id uuid primary key,repo uuid references repos on delete cascade, question text, response text, created timestamp with time zone default current_timestamp);