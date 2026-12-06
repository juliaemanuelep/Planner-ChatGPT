-- Meu Planner 3.0: armazenamento seguro de backup por usuário
create table if not exists public.planner_backups (
    user_id uuid primary key references auth.users(id) on delete cascade,
    payload jsonb not null,
    updated_at timestamptz not null default now()
);

alter table public.planner_backups enable row level security;

revoke all on table public.planner_backups from anon;
grant select, insert, update, delete on table public.planner_backups to authenticated;

drop policy if exists "Users can read own planner backup" on public.planner_backups;
create policy "Users can read own planner backup"
    on public.planner_backups for select
    to authenticated
    using (auth.uid() = user_id);

drop policy if exists "Users can insert own planner backup" on public.planner_backups;
create policy "Users can insert own planner backup"
    on public.planner_backups for insert
    to authenticated
    with check (auth.uid() = user_id);

drop policy if exists "Users can update own planner backup" on public.planner_backups;
create policy "Users can update own planner backup"
    on public.planner_backups for update
    to authenticated
    using (auth.uid() = user_id)
    with check (auth.uid() = user_id);

drop policy if exists "Users can delete own planner backup" on public.planner_backups;
create policy "Users can delete own planner backup"
    on public.planner_backups for delete
    to authenticated
    using (auth.uid() = user_id);
