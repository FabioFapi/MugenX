-- ComposeStream cloud sync: run once in your Supabase project (Dashboard → SQL Editor → New query → Run).
-- One row per synced record of each user. Row level security limits every user to their own rows.
-- Safe to run again: it only creates what is missing and replaces the trigger function.

create table if not exists public.composestream_sync (
    user_id    uuid    not null default auth.uid() references auth.users (id) on delete cascade,
    kind       text    not null,           -- watchlist, progress, setting, plugin_android…
    key        text    not null,           -- stable id of the record inside its kind
    payload    jsonb,                      -- the record (null when deleted)
    updated_at bigint  not null,           -- when the record changed, client clock, epoch ms (last write wins)
    deleted    boolean not null default false,
    device     text,                       -- random id of the device that wrote it (diagnostics)
    server_ms  bigint  not null default (extract(epoch from clock_timestamp()) * 1000)::bigint,
    primary key (user_id, kind, key)
);

create index if not exists composestream_sync_user_server_ms on public.composestream_sync (user_id, server_ms);

alter table public.composestream_sync enable row level security;

drop policy if exists "composestream_sync_select_own" on public.composestream_sync;
drop policy if exists "composestream_sync_insert_own" on public.composestream_sync;
drop policy if exists "composestream_sync_update_own" on public.composestream_sync;
drop policy if exists "composestream_sync_delete_own" on public.composestream_sync;

create policy "composestream_sync_select_own" on public.composestream_sync
    for select to authenticated using ((select auth.uid()) = user_id);
create policy "composestream_sync_insert_own" on public.composestream_sync
    for insert to authenticated with check ((select auth.uid()) = user_id);
create policy "composestream_sync_update_own" on public.composestream_sync
    for update to authenticated using ((select auth.uid()) = user_id) with check ((select auth.uid()) = user_id);
create policy "composestream_sync_delete_own" on public.composestream_sync
    for delete to authenticated using ((select auth.uid()) = user_id);

-- Stamps the server time of every write (the devices pull "what changed since server_ms") and
-- ignores writes older than the stored record, so the last write wins even with late uploads.
create or replace function public.composestream_sync_stamp()
returns trigger
language plpgsql
set search_path = ''
as $$
begin
    if tg_op = 'UPDATE' and new.updated_at < old.updated_at then
        return null;
    end if;
    new.server_ms := (extract(epoch from clock_timestamp()) * 1000)::bigint;
    return new;
end;
$$;

drop trigger if exists composestream_sync_stamp on public.composestream_sync;
create trigger composestream_sync_stamp
    before insert or update on public.composestream_sync
    for each row execute function public.composestream_sync_stamp();

grant select, insert, update, delete on public.composestream_sync to authenticated;
