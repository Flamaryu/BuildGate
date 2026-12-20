-- ============================================================================
-- BG-028: On-Demand Cached Translation for QA Hub Bugs, Comments & Missions
-- ============================================================================

-- 1. Expand ai_usage_logs.action to include 'translate'
alter table public.ai_usage_logs
    drop constraint if exists ai_usage_logs_action_check;

alter table public.ai_usage_logs
    add constraint ai_usage_logs_action_check
    check (action in ('polish_play_packet', 'generate_missions', 'translate'));

-- 2. Shared translation cache (SHA-256 of source text + target ISO-639-1 language code)
--    Zero PII; once translated, subsequent readers get instant free cache hits.
create table if not exists public.translation_cache (
    source_hash text not null,
    target_lang text not null,
    translated_text text not null,
    created_at timestamptz not null default now(),
    primary key (source_hash, target_lang)
);

alter table public.translation_cache enable row level security;

revoke all on public.translation_cache from public, anon, authenticated;
grant all on public.translation_cache to service_role;
