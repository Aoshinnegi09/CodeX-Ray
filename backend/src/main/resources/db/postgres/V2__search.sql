create extension if not exists vector;
alter table chunks add column embedding vector(256);
create index lexical on chunks using gin(to_tsvector('simple',body));