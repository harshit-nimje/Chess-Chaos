create table if not exists duels(
  code text primary key, hk uuid default gen_random_uuid(), gk uuid,
  helo int, gelo int, hking int, gking int, harmy int[], garmy int[],
  moves int[] not null default '{}', quit int, hseen timestamptz default now(), gseen timestamptz);
alter table duels enable row level security; -- no policies: only the function below can touch rows

create or replace function duel(act text, room text default null, key uuid default null, arg int[] default '{}')
returns jsonb language plpgsql security definer set search_path = public as $$
declare d duels; host boolean; n int;
begin
  if act = 'create' then
    delete from duels where hseen < now() - interval '1 day';
    loop
      insert into duels(code, helo) values (lpad(floor(random()*1000000)::text, 6, '0'), arg[1])
        on conflict do nothing returning * into d;
      exit when d.code is not null;
    end loop;
    return jsonb_build_object('room', d.code, 'key', d.hk);
  end if;
  if act = 'join' then
    update duels set gk = gen_random_uuid(), gelo = arg[1], gseen = now()
      where code = room and gk is null and hseen > now() - interval '45 seconds' returning * into d;
    if d.code is null then return jsonb_build_object('error', 'Room not found or full'); end if;
    return jsonb_build_object('room', d.code, 'key', d.gk);
  end if;
  select * into d from duels where code = room for update;
  if d.code is null or (key is distinct from d.hk and key is distinct from d.gk) then
    return jsonb_build_object('error', 'Bad room'); end if;
  host := key = d.hk;
  if host then d.hseen := now(); else d.gseen := now(); end if;
  n := cardinality(d.moves);
  if act = 'king' then
    if host then d.hking := coalesce(d.hking, arg[1]); else d.gking := coalesce(d.gking, arg[1]); end if;
  elsif act = 'army' and d.hking is not null and d.gking is not null then
    if host then d.harmy := coalesce(d.harmy, arg); else d.garmy := coalesce(d.garmy, arg); end if;
  elsif act = 'move' and d.harmy is not null and d.garmy is not null and arg[1] = n
      and host = ((n + d.code::int) % 2 = 0) then
    d.moves := d.moves || arg[2];
  elsif act = 'quit' then d.quit := coalesce(d.quit, case when host then 1 else -1 end);
  end if;
  update duels set hking=d.hking, gking=d.gking, harmy=d.harmy, garmy=d.garmy, moves=d.moves,
    quit=d.quit, hseen=d.hseen, gseen=d.gseen where code = room;
  -- the enemy army is only released once both are locked in
  return jsonb_build_object(
    'joined', d.gk is not null,
    'elo', case when host then d.gelo else d.helo end,
    'myKing', case when host then d.hking else d.gking end,
    'foeKing', case when d.hking is not null and d.gking is not null then case when host then d.gking else d.hking end end,
    'myArmy', (case when host then d.harmy else d.garmy end) is not null,
    'foeArmy', case when d.harmy is not null and d.garmy is not null then case when host then d.garmy else d.harmy end end,
    'moves', d.moves,
    'quit', coalesce(d.quit = case when host then -1 else 1 end, false),
    'gone', coalesce((case when host then d.gseen else d.hseen end) < now() - interval '45 seconds', false));
end $$;
grant execute on function duel to anon;
