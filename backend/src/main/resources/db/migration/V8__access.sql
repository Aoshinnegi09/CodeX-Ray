create table memberships(
 workspace uuid references workspaces on delete cascade,
 account uuid references accounts on delete cascade,
 permission varchar(12) not null check (permission in ('VIEWER','MEMBER')),
 primary key(workspace,account)
);
alter table sessions add column scope_id uuid references workspaces on delete cascade;
create index session_expiry on sessions(expires);
create index membership_account on memberships(account);
create table previous_snapshots(
 repo uuid primary key references repos on delete cascade,
 revision varchar(64) not null,
 manifest text not null
);