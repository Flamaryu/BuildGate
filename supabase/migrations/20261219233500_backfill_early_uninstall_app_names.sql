-- Backfill existing generic EARLY_UNINSTALL_PENALTY notes with the actual app title & target_days
update public.karma_ledger k
set note = format(
    'Uninstalled %s before Day %s',
    left(coalesce(nullif(trim(a.title), ''), 'closed-test app'), 45),
    coalesce(a.target_days, 14)
)
from public.app_listings a
where k.app_id = a.id
  and k.reason = 'EARLY_UNINSTALL_PENALTY'
  and k.note = 'Uninstalled closed-test app before Day 14';
