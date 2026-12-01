-- Grants: direct table reads used by the apps (plans list, vcash setting, storage policy subquery).
grant select on plans to anon, authenticated;
grant select on store_settings to anon, authenticated;
grant select on dev_apps to anon, authenticated;

-- Store-owned catalog apps have no developer account behind them.
alter table dev_apps alter column developer_id drop not null;

-- Admin list and store catalog must include store-owned apps (developer_id null).
create or replace function admin_list_apps() returns setof json language plpgsql security definer as $$
begin
  if not is_admin() then raise exception 'admin only'; end if;
  return query select json_build_object('id', a.id, 'name_en', a.name_en, 'name_ar', a.name_ar,
    'subtitle_en', a.subtitle_en, 'subtitle_ar', a.subtitle_ar, 'description_en', a.description_en, 'description_ar', a.description_ar,
    'category', a.category, 'version', a.version, 'version_code', a.version_code, 'size_bytes', a.size_bytes,
    'package', a.package, 'status', a.status, 'developer', coalesce(trim(d.first_name || ' ' || d.last_name), 'MAS STORE'))
    from dev_apps a left join developers d on d.user_id = a.developer_id order by a.created_at desc limit 200;
end $$;

create or replace function store_catalog() returns json language sql security definer stable as $$
  select coalesce(json_agg(json_build_object(
    'id', a.id,
    'package', a.package,
    'name', json_build_object('en', coalesce(a.name_en,''), 'ar', coalesce(a.name_ar,'')),
    'subtitle', json_build_object('en', coalesce(a.subtitle_en,''), 'ar', coalesce(a.subtitle_ar,'')),
    'category', a.category,
    'icon', coalesce(a.icon_url,''),
    'color', '#4F8BFF',
    'screenshots', '[]'::json,
    'apk', case when a.apk_url like 'http%' then a.apk_url
                else 'https://ndstcrrizqomokxxrymc.supabase.co/storage/v1/object/dev-uploads/' || a.apk_url end,
    'version', coalesce(a.version,''),
    'versionCode', coalesce(a.version_code,0),
    'size', coalesce(a.size_bytes,0),
    'sha256', coalesce(a.sha256,''),
    'description', json_build_object('en', coalesce(a.description_en,''), 'ar', coalesce(a.description_ar,'')),
    'whatsNew', json_build_object('en','', 'ar',''),
    'featured', false,
    'developer', coalesce(trim(d.first_name || ' ' || d.last_name), 'MAS STORE')
  ) order by a.created_at desc), '[]'::json)
  from dev_apps a left join developers d on d.user_id = a.developer_id
  where a.status = 'published' and coalesce(a.apk_url,'') <> ''
$$;
