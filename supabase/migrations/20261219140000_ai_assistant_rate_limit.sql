-- ============================================================================
-- BG-011 + Play Packet v2: AI QA Assistant Rate-Limit Log Table
-- ============================================================================
create table if not exists public.ai_usage_logs (
    id bigint generated always as identity primary key,
    user_id uuid not null references public.profiles(id) on delete cascade,
    app_id bigint references public.app_listings(id) on delete set null,
    action text not null check (action in ('polish_play_packet', 'generate_missions')),
    created_at timestamptz not null default now()
);

create index if not exists idx_ai_usage_logs_user_day
    on public.ai_usage_logs (user_id, created_at desc);

alter table public.ai_usage_logs enable row level security;

-- Lock down direct client access; only service_role (Edge Function) reads/writes
revoke all on public.ai_usage_logs from public, anon, authenticated;
grant all on public.ai_usage_logs to service_role;
