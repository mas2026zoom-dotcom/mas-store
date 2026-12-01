-- App images: icon + screenshots.
alter table dev_apps add column if not exists shots jsonb not null default '[]'::jsonb;

-- Public bucket for icons/screenshots (images are meant to be shown in the store).
insert into storage.buckets (id, name, public) values ('dev-assets', 'dev-assets', true) on conflict do nothing;
create policy dev_assets_insert on storage.objects for insert to authenticated
  with check (bucket_id = 'dev-assets' and (storage.foldername(name))[1] = auth.uid()::text);
create policy dev_assets_update on storage.objects for update to authenticated
  using (bucket_id = 'dev-assets' and (storage.foldername(name))[1] = auth.uid()::text);

create or replace function dev_set_assets(p_app text, p_icon text, p_shots jsonb) returns void language plpgsql security definer as $$
begin
  update dev_apps set icon_url = p_icon, shots = coalesce(p_shots, '[]'::jsonb), updated_at = now()
  where id = p_app and developer_id = auth.uid();
end $$;
revoke all on function dev_set_assets(text, text, jsonb) from public, anon;
grant execute on function dev_set_assets(text, text, jsonb) to authenticated;

create or replace function admin_set_assets(p_app text, p_icon text, p_shots jsonb) returns void language plpgsql security definer as $$
begin
  if not is_admin() then raise exception 'admin only'; end if;
  update dev_apps set icon_url = p_icon, shots = coalesce(p_shots, '[]'::jsonb), updated_at = now() where id = p_app;
end $$;
revoke all on function admin_set_assets(text, text, jsonb) from public, anon;
grant execute on function admin_set_assets(text, text, jsonb) to authenticated;

-- Catalog returns real icon + screenshots.
create or replace function store_catalog() returns json language sql security definer stable as $$
  select coalesce(json_agg(json_build_object(
    'id', a.id,
    'package', a.package,
    'name', json_build_object('en', coalesce(a.name_en,''), 'ar', coalesce(a.name_ar,'')),
    'subtitle', json_build_object('en', coalesce(a.subtitle_en,''), 'ar', coalesce(a.subtitle_ar,'')),
    'category', a.category,
    'icon', coalesce(a.icon_url,''),
    'color', '#4F8BFF',
    'screenshots', coalesce(a.shots, '[]'::jsonb),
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
