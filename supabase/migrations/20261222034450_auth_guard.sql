-- Captcha and attempt-limit storage for the auth-api Edge Function.
--
-- The tables live in a private schema that the Data API never exposes. The only
-- way in is through the functions below, and only the backend's secret key
-- (service_role) may call them.

create schema if not exists private;
revoke all on schema private from public, anon, authenticated;

create table private.captcha_challenges (
  id          uuid primary key,
  answer_hash bytea not null,
  expires_at  timestamptz not null
);
create index captcha_challenges_expires_at_idx on private.captcha_challenges (expires_at);
alter table private.captcha_challenges enable row level security;

create table private.rate_limits (
  bucket    text primary key,
  hits      integer not null,
  resets_at timestamptz not null
);
create index rate_limits_resets_at_idx on private.rate_limits (resets_at);
alter table private.rate_limits enable row level security;


-- Counts one attempt against a bucket. Returns 0 while the bucket is within its
-- limit, otherwise the number of seconds until it opens again. The count and the
-- check are one statement, so parallel requests cannot slip past the limit.
create function public.auth_rate_limit_hit(
  p_bucket text, p_max_hits integer, p_window_seconds integer
) returns integer
language plpgsql security definer set search_path = ''
as $$
declare
  v_hits      integer;
  v_resets_at timestamptz;
begin
  delete from private.rate_limits where bucket in (
    select bucket from private.rate_limits
    where resets_at < now() and bucket <> p_bucket
    limit 50 for update skip locked
  );

  insert into private.rate_limits as r (bucket, hits, resets_at)
  values (p_bucket, 1, now() + make_interval(secs => p_window_seconds))
  on conflict (bucket) do update set
    hits      = case when r.resets_at <= now() then 1 else r.hits + 1 end,
    resets_at = case when r.resets_at <= now() then excluded.resets_at else r.resets_at end
  returning r.hits, r.resets_at into v_hits, v_resets_at;

  if v_hits <= p_max_hits then
    return 0;
  end if;
  return greatest(1, ceil(extract(epoch from v_resets_at - now())))::integer;
end;
$$;


-- Forgets the failed attempts on an account after a successful sign-in.
create function public.auth_rate_limit_clear(p_bucket text) returns void
language sql security definer set search_path = ''
as $$
  delete from private.rate_limits where bucket = p_bucket;
$$;


-- Stores a new captcha. Only a salted hash of the answer is kept.
create function public.auth_captcha_create(
  p_answer text, p_ttl_seconds integer,
  p_ip_bucket text, p_ip_max integer, p_window_seconds integer
) returns jsonb
language plpgsql security definer set search_path = ''
as $$
declare
  v_id          uuid := gen_random_uuid();
  v_retry_after integer;
begin
  v_retry_after := public.auth_rate_limit_hit(p_ip_bucket, p_ip_max, p_window_seconds);
  if v_retry_after > 0 then
    return jsonb_build_object('outcome', 'rate_limited', 'retry_after', v_retry_after);
  end if;

  delete from private.captcha_challenges where id in (
    select id from private.captcha_challenges
    where expires_at < now()
    limit 50 for update skip locked
  );

  insert into private.captcha_challenges (id, answer_hash, expires_at)
  values (
    v_id,
    sha256(convert_to(v_id::text || ':' || upper(p_answer), 'UTF8')),
    now() + make_interval(secs => p_ttl_seconds)
  );
  return jsonb_build_object('outcome', 'ok', 'id', v_id);
end;
$$;


-- The gate every sign-in and sign-up passes through, in this order:
--   1. limit attempts per network address
--   2. check the captcha, which is used up whether the answer is right or wrong
--   3. limit attempts per account (sign-in only; p_account_bucket is null for sign-up)
-- The captcha comes before the account limit so that nobody can lock another
-- person's account without solving a captcha for every attempt.
create function public.auth_guard_check(
  p_ip_bucket text, p_ip_max integer,
  p_captcha_id uuid, p_captcha_answer text,
  p_account_bucket text, p_account_max integer,
  p_window_seconds integer
) returns jsonb
language plpgsql security definer set search_path = ''
as $$
declare
  v_retry_after integer;
  v_challenge   private.captcha_challenges;
begin
  v_retry_after := public.auth_rate_limit_hit(p_ip_bucket, p_ip_max, p_window_seconds);
  if v_retry_after > 0 then
    return jsonb_build_object('outcome', 'rate_limited', 'retry_after', v_retry_after);
  end if;

  delete from private.captcha_challenges where id = p_captcha_id returning * into v_challenge;
  if v_challenge.id is null
     or v_challenge.expires_at <= now()
     or p_captcha_answer is null
     or v_challenge.answer_hash <> sha256(convert_to(p_captcha_id::text || ':' || upper(p_captcha_answer), 'UTF8'))
  then
    return jsonb_build_object('outcome', 'captcha_failed');
  end if;

  if p_account_bucket is not null then
    v_retry_after := public.auth_rate_limit_hit(p_account_bucket, p_account_max, p_window_seconds);
    if v_retry_after > 0 then
      return jsonb_build_object('outcome', 'rate_limited', 'retry_after', v_retry_after);
    end if;
  end if;

  return jsonb_build_object('outcome', 'ok');
end;
$$;


-- Supabase lets public keys call new functions by default. Take that away.
revoke execute on function
  public.auth_rate_limit_hit(text, integer, integer),
  public.auth_rate_limit_clear(text),
  public.auth_captcha_create(text, integer, text, integer, integer),
  public.auth_guard_check(text, integer, uuid, text, text, integer, integer)
from public, anon, authenticated;

grant execute on function
  public.auth_rate_limit_hit(text, integer, integer),
  public.auth_rate_limit_clear(text),
  public.auth_captcha_create(text, integer, text, integer, integer),
  public.auth_guard_check(text, integer, uuid, text, text, integer, integer)
to service_role;
