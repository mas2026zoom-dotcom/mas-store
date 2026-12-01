-- Full admin powers: plans, app edit/delete, direct publish, stats.

create or replace function admin_upsert_plan(p_id text, p_name_en text, p_name_ar text, p_price int,
  p_max_apps int, p_max_games int, p_max_app_mb int, p_max_game_mb int, p_needs_approval boolean) returns void
language plpgsql security definer as $$
begin
  if not is_admin() then raise exception 'admin only'; end if;
  insert into plans(id, name_en, name_ar, price_egp, max_apps, max_games, max_app_mb, max_game_mb, needs_approval)
  values (p_id, p_name_en, p_name_ar, p_price, p_max_apps, p_max_games, p_max_app_mb, p_max_game_mb, p_needs_approval)
  on conflict (id) do update set name_en = excluded.name_en, name_ar = excluded.name_ar, price_egp = excluded.price_egp,
    max_apps = excluded.max_apps, max_games = excluded.max_games, max_app_mb = excluded.max_app_mb,
    max_game_mb = excluded.max_game_mb, needs_approval = excluded.needs_approval;
end $$;
revoke all on function admin_upsert_plan(text, text, text, int, int, int, int, int, boolean) from public, anon;
grant execute on function admin_upsert_plan(text, text, text, int, int, int, int, int, boolean) to authenticated;

create or replace function admin_update_app(p_app text, p_name_en text, p_name_ar text,
  p_subtitle_en text, p_subtitle_ar text, p_description_en text, p_description_ar text,
  p_version text, p_category text) returns void
language plpgsql security definer as $$
begin
  if not is_admin() then raise exception 'admin only'; end if;
  if p_category not in ('app','game') then raise exception 'bad category'; end if;
  update dev_apps set name_en = p_name_en, name_ar = p_name_ar, subtitle_en = p_subtitle_en, subtitle_ar = p_subtitle_ar,
    description_en = p_description_en, description_ar = p_description_ar, version = p_version, category = p_category,
    updated_at = now() where id = p_app;
end $$;
revoke all on function admin_update_app(text, text, text, text, text, text, text, text, text) from public, anon;
grant execute on function admin_update_app(text, text, text, text, text, text, text, text, text) to authenticated;

create or replace function admin_delete_app(p_app text) returns void
language plpgsql security definer as $$
begin
  if not is_admin() then raise exception 'admin only'; end if;
  delete from dev_apps where id = p_app;
end $$;
revoke all on function admin_delete_app(text) from public, anon;
grant execute on function admin_delete_app(text) to authenticated;

-- Admin publishes an app/game directly, no plan limits. The admin acts as the "MAS STORE" publisher.
create or replace function admin_publish_direct(p_id text, p_package text, p_category text,
  p_name_en text, p_name_ar text, p_subtitle_en text, p_subtitle_ar text, p_description_en text, p_description_ar text,
  p_version text, p_version_code bigint, p_size bigint, p_sha256 text) returns void
language plpgsql security definer as $$
begin
  if not is_admin() then raise exception 'admin only'; end if;
  if p_category not in ('app','game') then raise exception 'bad category'; end if;
  insert into developers(user_id, first_name, last_name, age, pin_hash, plan_id, plan_status, plan_expires_at)
  values (auth.uid(), 'MAS', 'STORE', 30, crypt(gen_random_uuid()::text, gen_salt('bf')), 'promax', 'active', now() + interval '100 years')
  on conflict (user_id) do nothing;
  insert into dev_apps(id, developer_id, package, category, name_en, name_ar, subtitle_en, subtitle_ar, description_en, description_ar,
      version, version_code, size_bytes, sha256, status)
  values (p_id, auth.uid(), p_package, p_category, p_name_en, p_name_ar, p_subtitle_en, p_subtitle_ar, p_description_en, p_description_ar,
      p_version, p_version_code, p_size, p_sha256, 'published')
  on conflict (id) do update set version = excluded.version, version_code = excluded.version_code,
    size_bytes = excluded.size_bytes, sha256 = excluded.sha256, name_en = excluded.name_en, name_ar = excluded.name_ar,
    subtitle_en = excluded.subtitle_en, subtitle_ar = excluded.subtitle_ar,
    description_en = excluded.description_en, description_ar = excluded.description_ar,
    status = 'published', updated_at = now();
end $$;
revoke all on function admin_publish_direct(text, text, text, text, text, text, text, text, text, text, bigint, bigint, text) from public, anon;
grant execute on function admin_publish_direct(text, text, text, text, text, text, text, text, text, text, bigint, bigint, text) to authenticated;

create or replace function admin_set_apk_path(p_app text, p_path text) returns void
language plpgsql security definer as $$
begin
  if not is_admin() then raise exception 'admin only'; end if;
  update dev_apps set apk_url = p_path, updated_at = now() where id = p_app;
end $$;
revoke all on function admin_set_apk_path(text, text) from public, anon;
grant execute on function admin_set_apk_path(text, text) to authenticated;

-- Wider app list for management (includes edit fields and developer name).
create or replace function admin_list_apps() returns setof json language plpgsql security definer as $$
begin
  if not is_admin() then raise exception 'admin only'; end if;
  return query select json_build_object('id', a.id, 'name_en', a.name_en, 'name_ar', a.name_ar,
    'subtitle_en', a.subtitle_en, 'subtitle_ar', a.subtitle_ar, 'description_en', a.description_en, 'description_ar', a.description_ar,
    'category', a.category, 'version', a.version, 'version_code', a.version_code, 'size_bytes', a.size_bytes,
    'package', a.package, 'status', a.status, 'developer', trim(d.first_name || ' ' || d.last_name))
    from dev_apps a join developers d on d.user_id = a.developer_id order by a.created_at desc limit 200;
end $$;

-- Overview numbers for the home tab.
create or replace function admin_stats() returns json language plpgsql security definer stable as $$
declare r json;
begin
  if not is_admin() then raise exception 'admin only'; end if;
  select json_build_object(
    'developers', (select count(*) from developers),
    'active_developers', (select count(*) from developers where plan_status = 'active'),
    'pending_payments', (select count(*) from payments where status = 'pending'),
    'apps_total', (select count(*) from dev_apps),
    'apps_published', (select count(*) from dev_apps where status = 'published'),
    'apps_pending', (select count(*) from dev_apps where status = 'pending')
  ) into r;
  return r;
end $$;
revoke all on function admin_stats() from public, anon;
grant execute on function admin_stats() to authenticated;
