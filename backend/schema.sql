-- MAS STORE developer backend. TEST ONLY: run on a separate test Supabase project first, never on the live store project
-- before the owner confirms go-live. Not yet executed anywhere (no dashboard access yet).
create extension if not exists pgcrypto;

create table store_settings (key text primary key, value text not null default '');
insert into store_settings(key, value) values ('vodafone_cash_number',''), ('admin_email','') on conflict do nothing;

create table plans (
  id text primary key, name_en text, name_ar text, price_egp int not null,
  max_apps int not null, max_games int not null, max_app_mb int not null, max_game_mb int not null,
  needs_approval boolean not null
);
-- 90 MB is the global cap (owner decision). Normal keeps 40 app / 80 game.
insert into plans values
 ('normal','Normal','العادية',300, 5,5, 40,80, true),
 ('pro','Pro','برو',600, 10,5, 90,80, false),
 ('promax','Pro Max','برو ماكس',1200, 15,10, 90,90, false);

-- Admin is claimed by EMAIL and only counts once Supabase has confirmed that the signed-in user owns the inbox
-- (email confirmation by 6-digit code must be ON), so installing the app first does not let anyone else take it.
create table admins (email text primary key check (email = lower(email)));
insert into admins(email) values ('hamojoker25@gmail.com') on conflict do nothing;

create table developers (
  user_id uuid primary key references auth.users on delete cascade,
  first_name text not null, last_name text not null,
  age int not null check (age >= 12),
  pin_hash text not null,                -- bcrypt via crypt(); never stored in clear
  pin_fails int not null default 0, pin_locked_until timestamptz,
  plan_id text references plans, plan_status text not null default 'none'
    check (plan_status in ('none','pending','active','suspended','banned')),
  plan_expires_at timestamptz, created_at timestamptz not null default now()
);

create table payments (
  id bigint generated always as identity primary key,
  developer_id uuid not null references developers on delete cascade,
  plan_id text not null references plans, amount_egp int not null,
  txn_number text not null unique,        -- Vodafone Cash transaction number, entered by the developer
  sender_phone text,                      -- optional
  status text not null default 'pending' check (status in ('pending','approved','rejected')),
  created_at timestamptz not null default now(), decided_at timestamptz, decided_by uuid
);

create table dev_apps (
  id text primary key,                    -- catalog id
  developer_id uuid not null references developers on delete cascade,
  package text not null unique, category text not null check (category in ('app','game')),
  name_en text, name_ar text, subtitle_en text, subtitle_ar text, description_en text, description_ar text,
  version text, version_code bigint, size_bytes bigint, sha256 text, apk_url text, icon_url text,
  status text not null default 'pending' check (status in ('pending','published','unlisted','rejected')),
  created_at timestamptz not null default now(), updated_at timestamptz not null default now()
);

create or replace function is_admin() returns boolean language sql stable security definer as
$$ select exists (
     select 1 from auth.users u join admins a on a.email = lower(u.email)
     where u.id = auth.uid() and u.email_confirmed_at is not null) $$;

alter table store_settings enable row level security;
alter table plans enable row level security;
alter table admins enable row level security;
alter table developers enable row level security;
alter table payments enable row level security;
alter table dev_apps enable row level security;

create policy plans_read on plans for select using (true);
create policy settings_admin on store_settings for all using (is_admin()) with check (is_admin());
create policy dev_own_read on developers for select using (user_id = auth.uid() or is_admin());
create policy pay_own_read on payments for select using (developer_id = auth.uid() or is_admin());
create policy apps_public_read on dev_apps for select using (status = 'published' or developer_id = auth.uid() or is_admin());
-- all writes go through the security-definer functions below, so there are no insert/update policies for users.

-- Register as a developer: age >= 12, PIN is exactly 6 digits, stored hashed.
create or replace function dev_register(p_first text, p_last text, p_age int, p_pin text) returns void
language plpgsql security definer as $$
begin
  if auth.uid() is null then raise exception 'not signed in'; end if;
  if p_age < 12 then raise exception 'age must be 12 or older'; end if;
  if p_pin !~ '^[0-9]{6}$' then raise exception 'PIN must be 6 digits'; end if;
  insert into developers(user_id, first_name, last_name, age, pin_hash)
  values (auth.uid(), trim(p_first), trim(p_last), p_age, crypt(p_pin, gen_salt('bf')));
end $$;

-- Developer-area login: checks the PIN with attempt limits (5 fails -> 15 min lock).
create or replace function dev_check_pin(p_pin text) returns boolean
language plpgsql security definer as $$
declare d developers;
begin
  select * into d from developers where user_id = auth.uid();
  if not found then return false; end if;
  if d.pin_locked_until is not null and d.pin_locked_until > now() then raise exception 'locked, try later'; end if;
  if d.pin_hash = crypt(p_pin, d.pin_hash) then
    update developers set pin_fails = 0, pin_locked_until = null where user_id = d.user_id; return true;
  end if;
  update developers set
    pin_locked_until = case when pin_fails + 1 >= 5 then now() + interval '15 minutes' else null end,
    pin_fails = case when pin_fails + 1 >= 5 then 0 else pin_fails + 1 end
  where user_id = d.user_id;
  return false;
end $$;

-- Developer sends the Vodafone Cash transaction number for a plan. Manual verification by the admin follows.
create or replace function dev_submit_payment(p_plan text, p_txn text, p_sender_phone text) returns bigint
language plpgsql security definer as $$
declare pr plans; pid bigint;
begin
  select * into pr from plans where id = p_plan;
  if not found then raise exception 'unknown plan'; end if;
  if not exists (select 1 from developers where user_id = auth.uid()) then raise exception 'not a developer'; end if;
  insert into payments(developer_id, plan_id, amount_egp, txn_number, sender_phone)
  values (auth.uid(), p_plan, pr.price_egp, trim(p_txn), nullif(trim(p_sender_phone),'')) returning id into pid;
  update developers set plan_status = 'pending' where user_id = auth.uid() and plan_status = 'none';
  return pid;
end $$;

-- Admin approves or rejects a payment. Approval activates the plan for 30 days from now (renewal term is configurable later).
create or replace function admin_decide_payment(p_id bigint, p_ok boolean) returns void
language plpgsql security definer as $$
declare pay payments;
begin
  if not is_admin() then raise exception 'admin only'; end if;
  select * into pay from payments where id = p_id and status = 'pending' for update;
  if not found then raise exception 'not pending'; end if;
  update payments set status = case when p_ok then 'approved' else 'rejected' end, decided_at = now(), decided_by = auth.uid() where id = p_id;
  if p_ok then
    update developers set plan_id = pay.plan_id, plan_status = 'active', plan_expires_at = now() + interval '30 days' where user_id = pay.developer_id;
  else
    update developers set plan_status = case when plan_id is null then 'none' else plan_status end where user_id = pay.developer_id;
  end if;
end $$;

-- Server-side limits check used by the publish path: count and size per plan, plan active, not expired.
create or replace function dev_can_publish(p_category text, p_size_bytes bigint) returns text
language plpgsql security definer stable as $$
declare d developers; pr plans; n int;
begin
  select * into d from developers where user_id = auth.uid();
  if not found or d.plan_status <> 'active' or d.plan_expires_at < now() then return 'plan not active'; end if;
  select * into pr from plans where id = d.plan_id;
  select count(*) into n from dev_apps where developer_id = d.user_id and category = p_category and status <> 'rejected';
  if p_category = 'app'  and (n >= pr.max_apps  or p_size_bytes > pr.max_app_mb  * 1048576::bigint) then return 'limit reached or file too large'; end if;
  if p_category = 'game' and (n >= pr.max_games or p_size_bytes > pr.max_game_mb * 1048576::bigint) then return 'limit reached or file too large'; end if;
  return 'ok';
end $$;

-- Admin can unlist/ban anything.
create or replace function admin_unlist(p_app text) returns void language plpgsql security definer as $$
begin
  if not is_admin() then raise exception 'admin only'; end if;
  update dev_apps set status = 'unlisted', updated_at = now() where id = p_app;
end $$;
create or replace function admin_set_developer(p_user uuid, p_status text) returns void language plpgsql security definer as $$
begin
  if not is_admin() then raise exception 'admin only'; end if;
  update developers set plan_status = p_status where user_id = p_user;
  if p_status in ('suspended','banned') then update dev_apps set status = 'unlisted' where developer_id = p_user and status = 'published'; end if;
end $$;

-- Developer status for the client screen.
create or replace function dev_my_status() returns json language plpgsql security definer stable as $$
declare d developers; pay text;
begin
  select * into d from developers where user_id = auth.uid();
  if not found then return json_build_object('registered', false, 'plan_status', 'none'); end if;
  select status into pay from payments where developer_id = d.user_id order by id desc limit 1;
  return json_build_object('registered', true, 'plan_id', d.plan_id, 'plan_status', d.plan_status, 'user_id', d.user_id,
    'expires', d.plan_expires_at, 'payment', pay);
end $$;

-- Admin app helpers.
create or replace function admin_whoami() returns boolean language sql stable security definer as $$ select is_admin() $$;
create or replace function admin_list_payments() returns setof json language plpgsql security definer stable as $$
begin
  if not is_admin() then raise exception 'admin only'; end if;
  return query select json_build_object('id', p.id, 'developer', d.first_name || ' ' || d.last_name, 'plan_id', p.plan_id,
    'amount_egp', p.amount_egp, 'txn_number', p.txn_number, 'sender_phone', p.sender_phone, 'status', p.status, 'created_at', p.created_at)
    from payments p join developers d on d.user_id = p.developer_id order by p.id desc limit 200;
end $$;
create or replace function admin_list_developers() returns setof json language plpgsql security definer stable as $$
begin
  if not is_admin() then raise exception 'admin only'; end if;
  return query select json_build_object('user_id', d.user_id, 'first_name', d.first_name, 'last_name', d.last_name, 'age', d.age,
    'email', u.email, 'plan_id', d.plan_id, 'plan_status', d.plan_status)
    from developers d join auth.users u on u.id = d.user_id order by d.created_at desc limit 200;
end $$;
create or replace function admin_list_apps() returns setof json language plpgsql security definer stable as $$
begin
  if not is_admin() then raise exception 'admin only'; end if;
  return query select json_build_object('id', a.id, 'name_en', a.name_en, 'category', a.category, 'version', a.version,
    'package', a.package, 'status', a.status) from dev_apps a order by a.created_at desc limit 200;
end $$;
create or replace function admin_publish(p_app text) returns void language plpgsql security definer as $$
begin
  if not is_admin() then raise exception 'admin only'; end if;
  update dev_apps set status = 'published', updated_at = now() where id = p_app and status = 'pending';
end $$;
create or replace function admin_get_settings() returns setof json language plpgsql security definer stable as $$
begin
  if not is_admin() then raise exception 'admin only'; end if;
  return query select json_build_object('key', key, 'value', value) from store_settings;
end $$;
create or replace function admin_set_setting(p_key text, p_value text) returns void language plpgsql security definer as $$
begin
  if not is_admin() then raise exception 'admin only'; end if;
  insert into store_settings(key, value) values (p_key, p_value) on conflict (key) do update set value = excluded.value;
end $$;

-- Private bucket for uploads up to 50 MB (free tier). Each developer may only write inside their own folder.
insert into storage.buckets (id, name, public, file_size_limit) values ('dev-uploads', 'dev-uploads', false, 52428800) on conflict do nothing;
create policy dev_uploads_insert on storage.objects for insert to authenticated
  with check (bucket_id = 'dev-uploads' and (storage.foldername(name))[1] = auth.uid()::text);
create policy dev_uploads_update on storage.objects for update to authenticated
  using (bucket_id = 'dev-uploads' and (storage.foldername(name))[1] = auth.uid()::text);

-- Register an upload. Always lands as 'pending': the relay validates the APK, then relay_finish sets the final status
-- (published directly for Pro/Pro Max, or left pending for the admin on the Normal plan).
create or replace function dev_register_app(p_id text, p_package text, p_category text, p_name_en text, p_name_ar text,
  p_subtitle_en text, p_subtitle_ar text, p_description_en text, p_description_ar text,
  p_version text, p_version_code bigint, p_size bigint, p_sha256 text) returns void
language plpgsql security definer as $$
declare chk text;
begin
  chk := dev_can_publish(p_category, p_size);
  if chk <> 'ok' and not exists (select 1 from dev_apps where id = p_id and developer_id = auth.uid()) then raise exception '%', chk; end if;
  if p_size > 90 * 1048576::bigint then raise exception 'file too large (90 MB max)'; end if;
  insert into dev_apps(id, developer_id, package, category, name_en, name_ar, subtitle_en, subtitle_ar, description_en, description_ar,
      version, version_code, size_bytes, sha256, status)
  values (p_id, auth.uid(), p_package, p_category, p_name_en, p_name_ar, p_subtitle_en, p_subtitle_ar, p_description_en, p_description_ar,
      p_version, p_version_code, p_size, p_sha256, 'pending')
  on conflict (id) do update set version = excluded.version, version_code = excluded.version_code, size_bytes = excluded.size_bytes,
      sha256 = excluded.sha256, name_en = excluded.name_en, name_ar = excluded.name_ar, status = 'pending', updated_at = now()
  where dev_apps.developer_id = auth.uid() and dev_apps.version_code < excluded.version_code;
end $$;

-- Developer dashboard list. downloads/rating/comments come from the store's existing stats tables once their names are confirmed.
create or replace function dev_my_apps() returns json language sql security definer stable as $$
  select coalesce(json_agg(json_build_object('id', id, 'name_en', name_en, 'category', category, 'version', version,
    'status', status, 'downloads', 0, 'rating', 0, 'comments', 0) order by created_at desc), '[]'::json)
  from dev_apps where developer_id = auth.uid()
$$;

-- Called by the relay workflow only (service role): set the result of the automated checks.
create or replace function relay_finish(p_app text, p_ok boolean, p_apk_url text) returns void
language plpgsql security definer as $$
declare needs boolean;
begin
  select pl.needs_approval into needs from dev_apps a join developers d on d.user_id = a.developer_id join plans pl on pl.id = d.plan_id where a.id = p_app;
  update dev_apps set apk_url = p_apk_url,
    status = case when not p_ok then 'rejected' when coalesce(needs, true) then 'pending' else 'published' end, updated_at = now()
  where id = p_app;
end $$;
revoke all on function relay_finish(text, boolean, text) from public, anon, authenticated;
