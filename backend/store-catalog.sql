-- Store-facing read of published developer apps (public, anon-safe).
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
    'developer', trim(d.first_name || ' ' || d.last_name)
  ) order by a.created_at desc), '[]'::json)
  from dev_apps a join developers d on d.user_id = a.developer_id
  where a.status = 'published' and coalesce(a.apk_url,'') <> ''
$$;
revoke all on function store_catalog() from public, anon, authenticated;
grant execute on function store_catalog() to anon, authenticated;

-- Developer records the storage path of a direct (<=50 MB) upload into their own folder.
create or replace function dev_set_apk_path(p_app text, p_path text) returns void language plpgsql security definer as $$
begin
  if not (p_path like auth.uid()::text || '/%') then raise exception 'path outside your folder'; end if;
  update dev_apps set apk_url = p_path, updated_at = now() where id = p_app and developer_id = auth.uid();
end $$;
revoke all on function dev_set_apk_path(text, text) from public, anon;
grant execute on function dev_set_apk_path(text, text) to authenticated;

-- Anyone may download an object in dev-uploads whose app is published.
create policy dev_uploads_published_read on storage.objects for select
  using (bucket_id = 'dev-uploads' and exists (
    select 1 from dev_apps a where a.status = 'published' and a.apk_url = storage.objects.name));
