# 从旧成就数据生成 72 条祭坛配方 JSON。
#
# 与 _gen_recipe_md.py 共用同一套映射规则；本脚本产出可直接放进
# data/xlvergilbaubles/recipes/ 的文件，MD 只用于人工审阅。
#
# 环境变量：
#   ACHP   旧成就 JSON（$env:TEMP\old_ach.json）
#   VARDIR src/main/resources/data/xlvergilbaubles/curio_variants
#   OUTDIR src/main/resources/data/xlvergilbaubles/recipes
import json
import os
import pathlib

ach = json.loads(pathlib.Path(os.environ['ACHP']).read_text(encoding='utf-8-sig'))['achievements']
vdir = pathlib.Path(os.environ['VARDIR'])
outdir = pathlib.Path(os.environ['OUTDIR'])

EVENT_HOST = 'xlvergilbaubles:event_charm'


def short(x):
    return x.split(':')[-1] if x else x


# 变体定义：系列 -> {tier: (变体名, 宿主物品 id)}
tiers = {}
series_of = {}
host_of = {}
for f in sorted(vdir.glob('*.json')):
    j = json.loads(f.read_text(encoding='utf-8'))
    s = j.get('series')
    if not s or s == 'event':
        continue
    tiers.setdefault(s, {})[str(j.get('tier'))] = f.stem
    series_of[f.stem] = s
    host_of[f.stem] = j.get('icon')

by_out = {}
auto_parent = {}
for k, v in ach.items():
    r = v.get('reward') or {}
    if r.get('type') in ('grant', 'evolve'):
        by_out[short(r.get('to') or r.get('item'))] = (short(k), v)
    for le, auto_id in zip(r.get('linkedEvolves') or [], r.get('autoAchievements') or []):
        node = ach.get(auto_id)
        if node is not None:
            by_out.setdefault(short(le.get('to')), (short(auto_id), node))
            auto_parent[auto_id] = k

# 旧击杀对象 -> 现成变体（不写 target 条件）
ENTITY_VARIANT = {
    '*': 'event_kill',
    'minecraft:wither': 'event_kill_wither',
    'minecraft:ender_dragon': 'event_kill_ender_dragon',
    '#minecraft:undead': 'event_kill_undead',
    '#minecraft:arthropod': 'event_kill_arthropod',
}

# 旧击杀对象 -> eventCond.target 写法（枪械类必须靠它过滤，因为变体本身不限目标）
ENTITY_TARGET = {
    'minecraft:wither': 'entity:minecraft:wither',
    'minecraft:ender_dragon': 'entity:minecraft:ender_dragon',
    '#minecraft:undead': 'mob_type:undead',
    '#minecraft:arthropod': 'mob_type:arthropod',
    '#minecraft:illager': 'mob_type:illager',
}

NETHER_MOBS = {
    'minecraft:zombified_piglin', 'minecraft:wither_skeleton', 'minecraft:ghast',
    'minecraft:blaze', 'minecraft:magma_cube', 'minecraft:hoglin',
    'minecraft:piglin', 'minecraft:piglin_brute', 'minecraft:strider', 'minecraft:zoglin',
}

TRIGGER_VARIANT = {
    'raid_victory': 'event_raid',
    'fish_caught': 'event_fishing',
    'fish_food_eaten': 'event_fish_eaten',
    'items_crafted': 'event_craft',
}

STAT_VARIANT = {
    'minecraft:mob_kills': 'event_kill',
    'minecraft:traded_with_villager': 'event_trade',
    'minecraft:animals_bred': 'event_breed',
}

# T1 的第二件条件饰品。T1 的 target 统一是下界合金锭、固定素材统一 6 钻石，
# 只有条件饰品能区分 24 条配方；单靠第一条件会撞车（hua/kosma 都是「主世界击杀 200」，
# eden_star/xukong_wancang 都是「交易 200」），所以每条 T1 再叠一件。
# 六个变体按系列名字典序轮转，24 = 6 × 4，同组内第一条件天然不同，组合唯一。
# 刻意避开 event_kill_ender_dragon —— T1 是根节点，不该要求末地进度。
T1_SECOND = [
    ('event_mine', 100),
    ('event_survival_time', 1800),
    ('event_kill_taller', 10),
    ('event_kill_shorter', 10),
    ('event_kill_arthropod', 20),
    ('event_kill_illager', 5),
]

# 个别配方需要手工调阈值，理由写在 _gen_recipe_md.py 的同名表里
COUNT_OVERRIDE = {
    'kalpas_to_huajie_zhiyan': ('event_kill_wither', 2, None),
}


def event_cond_of(cond, trigger):
    """把旧条件里的位置/状态修饰翻成 eventCond 对象。"""
    nbt = {}
    if cond.get('dimension'):
        nbt['dimension'] = cond['dimension']
    if cond.get('minHeight') is not None:
        nbt.setdefault('height', {})['min'] = float(cond['minHeight'])
    if cond.get('maxHeight') is not None:
        nbt.setdefault('height', {})['max'] = float(cond['maxHeight'])
    if cond.get('minDistance') is not None:
        nbt.setdefault('distance', {})['min'] = float(cond['minDistance'])
    if cond.get('healthMax') is not None:
        nbt.setdefault('victim', {})['healthMax'] = float(cond['healthMax'])
    if cond.get('requiredEffects'):
        effs = list(cond['requiredEffects'])
        # 气息遮蔽与隐身视为同一条豁免路径，旧数据两家各写一个
        if any(e in ('xlvlib:qi_xi_zhe_bi', 'minecraft:invisibility') for e in effs):
            effs = ['xlvlib:qi_xi_zhe_bi', 'minecraft:invisibility']
        nbt.setdefault('attacker', {})['effects'] = effs
    return nbt


def cond_items(aid, trigger, cond):
    """返回条件饰品列表 [(变体名, 需要的最少计数, eventCond 或 None), ...]。

    与 _gen_recipe_md.py 的 new_cond 一一对应 —— 那边输出给人看，这边输出给代码用。
    """
    cond = cond or {}
    cc = cond.get('criteria_count') or 0
    kills = cond.get('kills') or []
    gun = trigger == 'gun_kill'
    headshot = trigger == 'gun_headshot_kill'
    out = []

    if aid in COUNT_OVERRIDE:
        vid, n, _ = COUNT_OVERRIDE[aid]
        return [(vid, n, None)]

    if (gun or headshot) and kills:
        vid = 'event_headshot' if headshot else 'event_gunkill'
        nbt = event_cond_of(cond, trigger)
        if len(kills) > 1:
            if all(k['entity'] in NETHER_MOBS for k in kills):
                nbt['dimension'] = 'minecraft:the_nether'
        else:
            ent = kills[0]['entity']
            tgt = ENTITY_TARGET.get(ent)
            if tgt:
                nbt['target'] = tgt
            elif ent != '*':
                nbt['target'] = 'entity:' + ent
        types = cond.get('holdingGunTypes') or []
        if types:
            nbt['gunTypes'] = ['rifle' if t == 'dmr' else t for t in types]
        out.append((vid, kills[0]['criteria_count'], nbt or None))
        return out

    if kills:
        if len(kills) > 1:
            nbt = event_cond_of(cond, trigger)
            if all(k['entity'] in NETHER_MOBS for k in kills):
                nbt['dimension'] = 'minecraft:the_nether'
            out.append(('event_kill', kills[0]['criteria_count'], nbt or None))
        else:
            ent = kills[0]['entity']
            n = kills[0]['criteria_count']
            nbt = event_cond_of(cond, trigger)
            if ent in ENTITY_VARIANT:
                out.append((ENTITY_VARIANT[ent], n, nbt or None))
            else:
                nbt['target'] = 'entity:' + ent
                out.append(('event_kill', n, nbt))
        return out

    if trigger in TRIGGER_VARIANT:
        nbt = event_cond_of(cond, trigger)
        out.append((TRIGGER_VARIANT[trigger], cc or 1, nbt or None))
        return out

    if trigger == 'stat_polling':
        st = cond.get('stat')
        if st in STAT_VARIANT:
            nbt = event_cond_of(cond, trigger)
            out.append((STAT_VARIANT[st], cc, nbt or None))
            return out
        if st == 'minecraft:aviate_one_cm':
            # 鞘翅滑行改成连续存活 3 小时
            return [('event_survival_time', 10800, None)]
        return []

    if trigger == 'play_time':
        hours = cc / 20.0 / 3600.0
        return [('event_survival_time', int(hours * 3600), None)]

    if trigger == 'zombie_villager_cured':
        return [('event_kill', 100, {'target': 'entity:minecraft:zombie_villager'})]

    if trigger == 'biome_visit':
        dim = cond.get('dimension')
        return [('event_dimension_visit', 1, {'dimension': dim} if dim else None)]

    if trigger == 'bleeding_settlement':
        return [('event_kill', 100, None)]

    if cond.get('killer'):
        k = cond['killer']
        vid = ENTITY_VARIANT.get(k, 'event_kill')
        nbt = {'attacker': {'healthMin': 10.0}}
        if k not in ENTITY_VARIANT:
            nbt['target'] = 'entity:' + k
        return [(vid, 1, nbt)]

    for e in cond.get('extraStats') or []:
        if e['stat'] == 'minecraft:mob_kills':
            return [('event_kill', e['criteria_count'], None)]

    return []


def snbt_str(value):
    """把 Python 值写成 SNBT 字面量。只覆盖配方用得到的类型。"""
    if isinstance(value, bool):
        return '1b' if value else '0b'
    if isinstance(value, str):
        return '"%s"' % value.replace('\\', '\\\\').replace('"', '\\"')
    if isinstance(value, (int, float)):
        return repr(value) if isinstance(value, float) else str(value)
    if isinstance(value, list):
        return '[' + ','.join(snbt_str(v) for v in value) + ']'
    if isinstance(value, dict):
        return '{' + ','.join('%s:%s' % (k, snbt_str(v)) for k, v in value.items()) + '}'
    raise TypeError('不支持的 SNBT 类型: %r' % (value,))


def cond_ingredient(vid, count, cond_nbt):
    """条件饰品的 ingredient 条目。"""
    tag = {'xlcc_variant': vid}
    if cond_nbt:
        tag['eventCond'] = cond_nbt
    return {
        'item': EVENT_HOST,
        'nbt': snbt_str(tag),
        'nbt_min': {'event_count': count},
    }


def variant_ingredient(host, vid):
    return {'item': host, 'nbt': snbt_str({'xlcc_variant': vid})}


def serialise(recipe):
    return json.dumps(recipe, ensure_ascii=False, indent=2) + '\n'


def main():
    outdir.mkdir(parents=True, exist_ok=True)
    written = 0
    skipped = []

    def emit(name, recipe):
        nonlocal written
        path = outdir / (name + '.json')
        path.write_text(serialise(recipe), encoding='utf-8')
        written += 1

    t1_order = [s for s in sorted(tiers) if not s.startswith('finale') and tiers[s].get('1')]

    for series in sorted(tiers):
        if series.startswith('finale'):
            continue
        t = tiers[series]
        t1 = t.get('1')
        t2 = t.get('2')
        t3 = t.get('3') or t.get('special')
        if not (t1 and t2 and t3):
            continue

        # T1 根节点：中心是下界合金锭，基座 6 钻石 + 两件条件饰品
        src = by_out.get(t1)
        first = cond_items(*(src[0], src[1].get('trigger'), src[1].get('conditions') or {})) if src else []
        idx = t1_order.index(series)
        svid, sn = T1_SECOND[idx % len(T1_SECOND)]
        if not first:
            skipped.append('%s: T1 条件翻译不出事件饰品' % t1)
            continue
        ingredients = [{'item': 'minecraft:diamond'} for _ in range(6)]
        ingredients.extend(cond_ingredient(v, n, c) for v, n, c in first)
        ingredients.append(cond_ingredient(svid, sn, None))
        emit('altar_%s_t1' % t1, {
            'type': 'xlvergilbaubles:altar',
            'target': {'item': 'minecraft:netherite_ingot'},
            'ingredients': ingredients,
            'result': {
                'item': host_of[t1],
                'count': 1,
                'nbt': snbt_str({'xlcc_variant': t1, 'xlcc_series': series}),
            },
        })

        for lvl, mat, prod, extra_item in (
                ('t2', t1, t2, 'minecraft:netherite_ingot'),
                ('t3', t2, t3, 'minecraft:netherite_block')):
            src = by_out.get(prod)
            if not src:
                skipped.append('%s: 旧数据里找不到对应成就' % prod)
                continue
            main_id = auto_parent.get('xlvergilbaubles:' + src[0])
            node = src[1]
            if node.get('trigger') == 'auto' and main_id and main_id in ach:
                node = ach[main_id]
            items = cond_items(src[0], node.get('trigger'), node.get('conditions') or {})
            if not items:
                skipped.append('%s: 条件翻译不出事件饰品' % prod)
                continue
            ingredients = [{'item': extra_item} for _ in range(6)]
            ingredients.extend(cond_ingredient(v, n, c) for v, n, c in items)
            emit('altar_%s_to_%s' % (mat, prod), {
                'type': 'xlvergilbaubles:altar',
                'target': {
                    'item': host_of[mat],
                    'nbt': snbt_str({'xlcc_variant': mat}),
                },
                'ingredients': ingredients,
                'result': {
                    'item': host_of[prod],
                    'count': 1,
                    'nbt': snbt_str({'xlcc_variant': prod, 'xlcc_series': series}),
                },
            })

    print('written %d recipes -> %s' % (written, outdir))
    if skipped:
        print('skipped %d:' % len(skipped))
        for s in skipped:
            print('  ' + s)


main()
