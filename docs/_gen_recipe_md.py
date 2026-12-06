# 从旧成就数据生成配方草案 MD
import json, pathlib, os

ach = json.loads(pathlib.Path(os.environ['ACHP']).read_text(encoding='utf-8-sig'))['achievements']
vdir = pathlib.Path(os.environ['VARDIR'])
out = pathlib.Path(os.environ['OUTMD'])


def short(x):
    return x.split(':')[-1] if x else x


# trigger -> 计数对象的语义。criteria_count 只有配上它才有意义。
TRIGGERS = {
    'gun_kill': '枪械击杀',
    'gun_headshot_kill': '爆头击杀',
    'living_death': '击杀生物',
    'raid_victory': '袭击胜利',
    'fish_caught': '钓到鱼',
    'fish_food_eaten': '吃鱼',
    'items_crafted': '合成物品',
    'stat_polling': '统计轮询',
    'biome_visit': '到访群系',
    'zombie_villager_cured': '治愈僵尸村民',
    'play_time': '游戏时长',
    'bleeding_settlement': '流血定居点',
    # 旧系统里被别的成就 linkedEvolves 顺带点亮，自身没有任何判定条件
    'auto': '联动自动完成',
}

tiers = {}
series_of = {}
for f in sorted(vdir.glob('*.json')):
    j = json.loads(f.read_text(encoding='utf-8'))
    s = j.get('series')
    if not s or s == 'event':
        continue
    tiers.setdefault(s, {})[str(j.get('tier'))] = f.stem
    series_of[f.stem] = s

by_out = {}
auto_parent = {}
for k, v in ach.items():
    r = v.get('reward') or {}
    if r.get('type') in ('grant', 'evolve'):
        by_out[short(r.get('to') or r.get('item'))] = (short(k), v)
    # 旧系统里 12 条 T3 走的是「联动升级」：主成就的 linkedEvolves 顺带把另一系列也升了，
    # 目标成就本身 reward 为空、trigger=auto，靠 autoAchievements 被联动点亮。
    # 那个 auto 成就就是拆分后该独立成条的那一个 —— 它的达成条件就是主成就的达成条件。
    for le, auto_id in zip(r.get('linkedEvolves') or [], r.get('autoAchievements') or []):
        node = ach.get(auto_id)
        if node is not None:
            by_out.setdefault(short(le.get('to')), (short(auto_id), node))
            auto_parent[auto_id] = k


# 旧数据的击杀对象 -> 已经做好的事件变体。没出现在表里的走 event_kill + eventTarget。
ENTITY_VARIANT = {
    '*': ('event_kill', '击杀任意生物'),
    'minecraft:wither': ('event_kill_wither', '击杀凋零'),
    'minecraft:ender_dragon': ('event_kill_ender_dragon', '击杀末影龙'),
    '#minecraft:undead': ('event_kill_undead', '击杀亡灵'),
    '#minecraft:arthropod': ('event_kill_arthropod', '击杀节肢动物'),
}

ENTITY_CN = {
    'minecraft:zombie': '僵尸',
    'minecraft:zombified_piglin': '僵尸猪灵',
    'minecraft:wither_skeleton': '凋零骷髅',
    'minecraft:ghast': '恶魂',
    'minecraft:blaze': '烈焰人',
    'minecraft:magma_cube': '岩浆怪',
}

# 旧击杀对象 -> eventTarget 写法。枪械类事件（event_gunkill / event_headshot）没有专属变体，
# 只能靠 eventTarget 过滤目标，所以这张表把「变体表里的那几种」也翻回 eventTarget 串。
ENTITY_TARGET = {
    'minecraft:wither': 'entity:minecraft:wither',
    'minecraft:ender_dragon': 'entity:minecraft:ender_dragon',
    '#minecraft:undead': 'mob_type:undead',
    '#minecraft:arthropod': 'mob_type:arthropod',
    '#minecraft:illager': 'mob_type:illager',
}

# 只在下界生成的生物。旧数据用这几个凑出一组多目标击杀，新配方合并成
# 「击杀任意生物 N 只 + 在下界」，用维度条件替代生物种类限制。
NETHER_MOBS = {
    'minecraft:zombified_piglin',
    'minecraft:wither_skeleton',
    'minecraft:ghast',
    'minecraft:blaze',
    'minecraft:magma_cube',
    'minecraft:hoglin',
    'minecraft:piglin',
    'minecraft:piglin_brute',
    'minecraft:strider',
    'minecraft:zoglin',
}

# 不带 kills 列表的触发类型，一一对应到现成变体
TRIGGER_VARIANT = {
    'raid_victory': ('event_raid', '击退袭击'),
    'fish_caught': ('event_fishing', '钓上鱼'),
    'fish_food_eaten': ('event_fish_eaten', '吃鱼'),
    'items_crafted': ('event_craft', '合成物品'),
}

# stat_polling 里的原版统计 -> 现成变体
STAT_VARIANT = {
    'minecraft:mob_kills': ('event_kill', '击杀任意生物'),
    'minecraft:traded_with_villager': ('event_trade', '与村民交易'),
    'minecraft:animals_bred': ('event_breed', '繁殖动物'),
}

# TACZ 枪械类型 → 中文名；dmr 在数据里出现时按 rifle 处理
GUN_TYPE_CN = {
    'pistol': '手枪',
    'rifle': '步枪',
    'shotgun': '霰弹枪',
    'sniper': '狙击枪',
    'smg': '冲锋枪',
    'mg': '机枪',
    'rpg': '火箭筒',
}


def cond_extra(cond, trigger=None):
    """旧条件里的位置/状态修饰，逐项对应到 eventCond 的字段。"""
    parts = []
    if cond.get('dimension'):
        parts.append('维度 `%s`' % cond['dimension'])
    if cond.get('minHeight') is not None:
        parts.append('高度 `height.min` ≥%s' % cond['minHeight'])
    if cond.get('maxHeight') is not None:
        parts.append('高度 `height.max` ≤%s' % cond['maxHeight'])
    if cond.get('minDistance') is not None:
        parts.append('距离 `distance.min` ≥%sm' % cond['minDistance'])
    if cond.get('healthMax') is not None:
        parts.append('目标 `victim.healthMax` ≤%s' % cond['healthMax'])
    if cond.get('holdingGunTypes') and trigger in ('gun_kill', 'gun_headshot_kill'):
        # 枪械类事件的 gunTypes 由 _gun_part 合并进主条件里，这里不再重复输出
        pass
    if cond.get('requiredEffects'):
        # requiredEffects 是「击杀时佩戴者身上要有」的效果，落在 attacker 侧。
        # 气息遮蔽（tcclib:qi_xi_zhe_bi）与隐身（minecraft:invisibility）视为同一条豁免路径，
        # 旧数据里两家各写一个，新配方统一成「有任意一个即可」。
        effs = list(cond['requiredEffects'])
        if any(e in ('tcclib:qi_xi_zhe_bi', 'minecraft:invisibility') for e in effs):
            effs = ['tcclib:qi_xi_zhe_bi', 'minecraft:invisibility']
        parts.append('自身 `attacker.effects` = %s（任一即可）'
                     % ' 或 '.join(short(e) for e in effs))
    if cond.get('extraStats'):
        # 旧系统在击杀之外还叠了原版统计门槛。新系统完全不读原版统计，
        # damage_dealt / damage_taken 一律丢弃 —— 伤害量到击杀数没有任何等价换算，
        # 硬折出来的数字既不准确也无法在游戏里解释。只有 mob_kills 本身就是击杀数，直接搬。
        for e in cond['extraStats']:
            if e['stat'] == 'minecraft:mob_kills':
                parts.append('`event_kill` ×%s（击杀任意生物）' % e['criteria_count'])
    return parts


def _gun_part(vid, label, kills, cond):
    """枪械类事件的单条描述：变体 + 目标过滤 + 枪械类型过滤。"""
    n = kills[0]['criteria_count']
    bits = [label]
    if len(kills) > 1:
        if all(k['entity'] in NETHER_MOBS for k in kills):
            bits.append('维度 `dimension` = minecraft:the_nether')
    else:
        ent = kills[0]['entity']
        target = ENTITY_TARGET.get(ent)
        if target:
            bits.append('`target: %s`' % target)
        elif ent != '*':
            bits.append('`target: entity:%s`' % ent)
    types = cond.get('holdingGunTypes') or []
    if types:
        types = ['rifle' if t == 'dmr' else t for t in types]
        bits.append('`gunTypes` = %s（用%s）'
                    % (' 或 '.join(types),
                       ' / '.join(GUN_TYPE_CN.get(t, t) for t in types)))
    return '`%s` ×%s（%s）' % (vid, n, '，'.join(bits))


COND_OVERRIDE = {
    # 旧条件「击杀凋灵 ×1 + 造成伤害 50000」。伤害统计新系统不读，又不能凭空折算，
    # 于是把凋灵击杀数提到 2 —— 既保留「比 T1 的击杀凋灵 ×1 更难」的梯度，
    # 也和 T1 的 heaven_fire_3rd（击杀凋灵 ×1 + 血量≥10）拉开区别。
    'kalpas_to_huajie_zhiyan': '`event_kill_wither` ×2（击杀凋灵）',
}


def new_cond(trigger, cond):
    """把旧达成条件翻成新配方需要的「条件饰品 + 条件」。

    <p>新系统只认事件计数饰品（{@code event_charm} 的 20 个变体），原版统计不再读取，
    所以旧数据里凡是用 {@code stat} / {@code extraStats} 表达的维度，要么找现成变体替换，
    要么明确标成待新增。</p>
    """
    cond = cond or {}
    cc = cond.get('criteria_count') or 0
    kills = cond.get('kills') or []

    # 枪械类：event_gunkill / event_headshot 同时支持 eventTarget 与 gunTypes，
    # 一个饰品就能表达「用什么枪打什么怪」，不用拆成两件条件饰品。
    gun = trigger == 'gun_kill'
    headshot = trigger == 'gun_headshot_kill'
    if (gun or headshot) and kills:
        parts = [_gun_part('event_headshot' if headshot else 'event_gunkill',
                           '爆头击杀' if headshot else '枪械击杀',
                           kills, cond)]
        parts.extend(cond_extra(cond, trigger))
        return ' + '.join(parts)

    # 击杀类：按击杀对象挑变体。多目标（旧的下界五种生物各 25）不再逐一列举，
    # 合并成「击杀任意生物 N 只」；全是下界生物时用维度条件兜住生物种类。
    if kills:
        if len(kills) > 1:
            vid = 'event_gunkill' if gun else 'event_kill'
            parts = ['`%s` ×%s（%s）'
                     % (vid, kills[0]['criteria_count'], '枪械击杀' if gun else '击杀任意生物')]
            if all(k['entity'] in NETHER_MOBS for k in kills):
                parts.append('维度 `dimension` = minecraft:the_nether')
        else:
            ent = kills[0]['entity']
            n = kills[0]['criteria_count']
            if ent in ENTITY_VARIANT:
                vid, cn = ENTITY_VARIANT[ent]
                parts = ['`%s` ×%s（%s）' % (vid, n, cn)]
            else:
                cn = ENTITY_CN.get(ent, short(ent))
                parts = ['`event_kill` ×%s（击杀%s，`target: entity:%s`）' % (n, cn, ent)]
        parts.extend(cond_extra(cond, trigger))
        return ' + '.join(parts)

    if trigger in TRIGGER_VARIANT:
        vid, cn = TRIGGER_VARIANT[trigger]
        return ' + '.join(['`%s` ×%s（%s）' % (vid, cc or 1, cn)] + cond_extra(cond, trigger))

    if trigger == 'stat_polling':
        st = cond.get('stat')
        if st in STAT_VARIANT:
            vid, cn = STAT_VARIANT[st]
            return ' + '.join(['`%s` ×%s（%s）' % (vid, cc, cn)] + cond_extra(cond, trigger))
        if st == 'minecraft:aviate_one_cm':
            # 旧条件是鞘翅滑行 25.565 公里，已确认换成连续存活 3 小时
            return '`event_survival_time` ×10800（连续存活 3 小时）'
        return '**待新增事件**（旧条件 `%s`）' % short(str(st))

    if trigger == 'play_time':
        hours = cc / 20.0 / 3600.0
        return '`event_survival_time` ×%d（连续存活 %g 小时）' % (int(hours * 3600), hours)

    if trigger == 'zombie_villager_cured':
        # 旧条件是「治愈僵尸村民 x20」，事件系统没有治愈事件；改成击杀僵尸村民
        return '`event_kill` ×100（击杀僵尸村民，`target: entity:minecraft:zombie_villager`）'
    if trigger == 'biome_visit':
        # 维度到访不是计数：饰品 NBT 的 dimension 键记最后一次佩戴的维度，配方用 nbt 子集匹配
        dim = cond.get('dimension')
        return '`event_dimension_visit` + NBT `{"dimension": "%s"}`（在 `%s` 佩戴过）' % (dim, dim)
    if trigger == 'bleeding_settlement':
        # 旧条件是「流血结算未死亡」，本质是靠生存扛住一次濒死，换成通用的击杀计数
        return '`event_kill` ×100（击杀任意生物）'
    if cond.get('killer'):
        # 旧条件是「被 X 杀死」—— 这是消极条件，改成正向的「击杀 X，同时自己血量高于 10」
        k = cond['killer']
        vid = ENTITY_VARIANT.get(k)
        if vid:
            return '`%s` ×1（%s，且击杀时自身 `attacker.healthMin` ≥10）' % (vid[0], vid[1])
        return '`event_kill` ×1（击杀%s，且击杀时自身 `attacker.healthMin` ≥10）' % short(k)
    if cond.get('extraStats'):
        stats = '/'.join('%s ≥%s' % (short(e['stat']), e['criteria_count'])
                         for e in cond['extraStats'])
        return '**待新增事件**（旧条件 %s）' % stats

    return TRIGGERS.get(trigger, trigger or '—')


def desc_of(node):
    d = ((node.get('display') or {}).get('description') or {})
    return (d.get('zh_cn') or d.get('en_us') or '').replace('|', '/').strip()


# 三阶配方的统一额外素材。祭坛中心放目标物，12 个基座放材料。
# 注意 matchesPedestals 只按槽位数量配对、不读 stack 数量，
# 所以「6 个钻石」必须写成 6 条 ingredient，占 6 个基座。
EXTRA_T1 = '6 × `minecraft:diamond`（钻石）'
EXTRA_T2 = '6 × `minecraft:netherite_ingot`（下界合金锭）'
EXTRA_T3 = '6 × `minecraft:netherite_block`（下界合金块）'

# T1 的 target 统一是下界合金锭、固定素材统一是 6 钻石，能区分 24 条配方的只有条件饰品。
# 单靠旧数据翻译出来的第一条件会撞车（hua/kosma 都是「主世界击杀 200」，
# eden_star/xukong_wancang 都是「交易 200」），所以每条 T1 再叠第二件条件饰品。
# 六个变体按系列名字典序轮转，24 = 6 × 4，同组内第一条件天然不同，组合唯一。
# 刻意避开 event_kill_ender_dragon —— T1 是根节点，不该要求末地进度。
T1_SECOND = [
    ('event_mine', '挖掘方块', 100),
    ('event_survival_time', '连续存活 30 分钟', 1800),
    ('event_kill_taller', '击杀比自己高的生物', 10),
    ('event_kill_shorter', '击杀比自己矮的生物', 10),
    ('event_kill_arthropod', '击杀节肢动物', 20),
    ('event_kill_illager', '击杀灾厄村民', 5),
]


lines = []
A = lines.append

A('# 饰品进化配方草案')
A('')
A('> 材料 = 上一阶饰品，已经确定，不需要填。')
A('> 额外素材 = 每一阶统一追加的硬通货，T1 六钻石、T2 六个下界合金锭、T3 六个下界合金块。')
A('> 「条件」= 新配方要求玩家佩戴的计数饰品 + 需要达到的条件，由旧达成数据翻译而来。')
A('> 「旧原文描述」来自被废弃的成就定义，仅供找叙事依据时参考。')
A('> 原版统计（`stat` / `extraStats`）新系统不再读取，能在 19 个事件变体里找到对应的一律换掉。')
A('')

A('## 总览')
A('')
A('| 项目 | 数量 |')
A('|---|---|')
A('| 3rd 系列 | 12 |')
A('| tdk 系列 | 12 |')
A('| T1→T2 配方 | 24 |')
A('| T2→T3 配方 | 24 |')
A('| T1 根节点 | 24 |')
A('')

for grp, title in (('3rd', '3rd 系列'), ('tdk', 'tdk 系列')):
    A('---')
    A('')
    A('## ' + title)
    A('')
    for s in sorted(tiers):
        if not s.endswith(grp) or s.startswith('finale'):
            continue
        t = tiers[s]
        t1, t2, t3 = t.get('1'), t.get('2'), t.get('3') or t.get('special')
        A('### ' + s)
        A('')
        A('| 阶 | 成就 | 材料 | 产物 | 条件 | 旧原文描述 | 额外素材 |')
        A('|---|---|---|---|---|---|---|')
        for lvl, mat, prod, extra in (('T1→T2', t1, t2, EXTRA_T2),
                                      ('T2→T3', t2, t3, EXTRA_T3)):
            if not mat or not prod:
                continue
            src = by_out.get(prod)
            if src:
                aid = src[0]
                node = src[1]
                # auto 成就自身没有条件：旧系统里 A 达成时顺带点亮 B，
                # 所以 B 的达成条件就是 A 的达成条件，直接复制过来。
                main_id = auto_parent.get('xlvergilbaubles:' + aid)
                src_node = node
                if node.get('trigger') == 'auto' and main_id and main_id in ach:
                    src_node = ach[main_id]
                ctxt = new_cond(src_node.get('trigger'), src_node.get('conditions') or {})
                ctxt = COND_OVERRIDE.get(aid, ctxt)
                desc = desc_of(node) or '—'
            else:
                aid, ctxt, desc = '**（待新建）**', '—', '—'
            A('| %s | %s | `%s` | `%s` | %s | %s | %s |'
              % (lvl, aid, mat, prod, ctxt.replace('|', '/'), desc, extra))
        A('')

A('---')
A('')
A('## 24 条 T1 根节点')
A('')
A('| 系列 | T1 饰品 | 中心 target | 基座材料 | 条件饰品一 | 条件饰品二 | 旧原文描述 |')
A('|---|---|---|---|---|---|---|')
t1_order = [s for s in sorted(tiers) if not s.startswith('finale') and tiers[s].get('1')]
for idx, s in enumerate(t1_order):
    t1 = tiers[s].get('1')
    src = by_out.get(t1)
    desc = desc_of(src[1]) if src else '—'
    ctxt = new_cond(src[1].get('trigger'), src[1].get('conditions') or {}) if src else '—'
    svid, slabel, sn = T1_SECOND[idx % len(T1_SECOND)]
    second = '`%s` ×%d（%s）' % (svid, sn, slabel)
    A('| %s | `%s` | `minecraft:netherite_ingot` | %s | %s | %s | %s |'
      % (s, t1, EXTRA_T1, ctxt.replace('|', '/'), second, desc))
A('')

out.parent.mkdir(parents=True, exist_ok=True)
out.write_text('\n'.join(lines), encoding='utf-8')
print('written', out, len(lines), 'lines')
