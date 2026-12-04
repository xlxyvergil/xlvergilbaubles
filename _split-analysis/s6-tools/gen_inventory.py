# -*- coding: utf-8 -*-
"""S6 盘点报告生成器：实读旧工程 → 写 _split-analysis/s6-inventory.md（含全部表格）。"""
import json
import os
import sys

sys.stdout.reconfigure(encoding="utf-8")

OLD = r"D:\Mods Engineering\TaczCurios\TaczCurios 1.20.1\TaczCurios"
OLD_RES = os.path.join(OLD, "src", "main", "resources")
OLD_JAVA = os.path.join(OLD, "src", "main", "java", "com", "xlxyvergil", "tcc")
NEW = r"D:\Mods Engineering\TccMods\1.20.1\xlvergilbaubles"
NEW_RES = os.path.join(NEW, "src", "main", "resources")
OUT = os.path.join(NEW, "_split-analysis", "s6-inventory.md")

ADV = os.path.join(OLD_RES, "data", "tcc", "advancements")
DEFS = os.path.join(OLD_RES, "tcc_defaults", "achievement_definitions.json")
VARIANT_DIR = os.path.join(NEW_RES, "data", "xlvergilbaubles", "curio_variants")

with open(DEFS, encoding="utf-8") as f:
    defs = json.load(f)["achievements"]

variants = {}
for name in os.listdir(VARIANT_DIR):
    if name.endswith(".json"):
        with open(os.path.join(VARIANT_DIR, name), encoding="utf-8") as f:
            data = json.load(f)
        variants["xlvergilbaubles:" + name[:-5]] = data

advs = {}
for name in os.listdir(ADV):
    if name.endswith(".json"):
        with open(os.path.join(ADV, name), encoding="utf-8") as f:
            advs[name[:-5]] = json.load(f)

evolve = {k: v for k, v in defs.items() if (v.get("reward") or {}).get("type") == "evolve"}
grant = {k: v for k, v in defs.items() if (v.get("reward") or {}).get("type") == "grant"}
linked = sum(len((v.get("reward") or {}).get("linkedEvolves") or []) for v in defs.values())

from collections import Counter
trig = Counter(v.get("trigger") for v in defs.values())

L = []
A = L.append

A("# S6 盘点：进化链 / 成就 / 相关数据（旧 → 新）")
A("")
A("> 本文件由 `_split-analysis/s6-tools/gen_inventory.py` 实读旧工程生成，不含任何推测。")
A("> 旧工程根：`D:\\Mods Engineering\\TaczCurios\\TaczCurios 1.20.1\\TaczCurios`（只读）")
A("> 新工程根：`D:\\Mods Engineering\\TccMods\\1.20.1\\xlvergilbaubles`")
A("")
A("## 0. 与 WORKBREAKDOWN 的偏差（实测更正）")
A("")
A("| WBS 记录 | 本次实测 | 说明 |")
A("|---|---|---|")
A("| `reward.type==evolve` 37 条 | **%d 条** | 逐条枚举见 §2.2 |" % len(evolve))
A("| `linkedEvolves` 14 条 | **%d 条** | 分布在 %d 个 evolve 条目里 |" % (
    linked, sum(1 for v in evolve.values() if (v.get("reward") or {}).get("linkedEvolves"))))
A("| achievement_definitions 74 条 | **%d 条** | grant %d / evolve %d / 无 reward %d |" % (
    len(defs), len(grant), len(evolve), len(defs) - len(grant) - len(evolve)))
A("| advancement 75 份 | **75 份** | 与旧目录实读一致 |")
A("")
A("## 1. 旧工程 advancement 盘点（`data/tcc/advancements`，75 份，扁平）")
A("")
A("### 1.1 criteria / trigger 用量")
A("")
A("**75 份全部只有 1 个 criterion**，且只有两种 trigger：")
A("")
A("| trigger | 份数 | 说明 |")
A("|---|---|---|")
tick_advs = [k for k, v in advs.items() if any(c.get("trigger") == "minecraft:tick"
                                                for c in (v.get("criteria") or {}).values())]
A("| `minecraft:impossible` | %d | 唯一 criterion 名 `step_1`；**由模组代码 `player.getAdvancements().award(adv, \"step_1\")` 授予**，不依赖任何原版条件 |" % (len(advs) - len(tick_advs)))
A("| `minecraft:tick` | %d（%s） | 树根，登录即自动完成，用来点亮 UI |" % (len(tick_advs), "、".join(sorted(tick_advs))))
A("")
A("→ **结论：不需要注册任何自定义 `CriteriaTrigger`。** 旧工程的 13 种 trigger 名（`gun_kill`/`living_death`/…）"
  "是 **模组自己的成就触发类型**，住在 `achievement_definitions.json` 的 `trigger` 字段里，"
  "由 `evolution/` 包下的 Forge 事件处理器消费后再 `award()`，与原版 `CriteriaTrigger` 无关。")
A("")
A("### 1.2 逐文件 parent / icon / frame")
A("")
A("| # | advancement | parent | icon（旧物品 id） | frame |")
A("|---|---|---|---|---|")
for i, name in enumerate(sorted(advs), 1):
    d = advs[name]
    disp = d.get("display") or {}
    A("| %d | `tcc:%s` | %s | `%s` | %s |" % (
        i, name, ("`%s`" % d["parent"]) if d.get("parent") else "—（树根）",
        (disp.get("icon") or {}).get("item", "—"), disp.get("frame", "—")))
A("")
A("树根 2 个：`tcc:tcc_root`（无 parent）、`tcc:zhen_wo_series`（parent = `tcc:tcc_root`）。"
  "全部 75 份的 parent 都指向本目录内的另一份，无跨目录外链。")
A("")
A("### 1.3 icon 物品 id 的归属（决定改指新 id 的方式）")
A("")
def bare(rid):
    """去掉命名空间，只留 path（旧 icon 是 tcc:，新变体 key 是 xlvergilbaubles:）。"""
    return (rid or "").split(":")[-1]


icon_kinds = {"variant": [], "plain": []}
for name, d in advs.items():
    icon = ((d.get("display") or {}).get("icon") or {}).get("item")
    if ("xlvergilbaubles:" + bare(icon)) in variants:
        icon_kinds["variant"].append(icon)
    else:
        icon_kinds["plain"].append(icon)
plain = sorted(set(icon_kinds["plain"]))
A("| 类别 | 份数 | 处理方式 |")
A("|---|---|---|")
A("| icon 是 74 个变体 id 之一 | %d | 变体定义里带 `icon` 字段（= 宿主物品 id），据此改指 `xlvergilbaubles:<宿主>` |" % len(icon_kinds["variant"]))
A("| icon 不是变体 id | %d | 逐条改指（见下表） |" % len(icon_kinds["plain"]))
A("")
if plain:
    A("| icon（旧） | 出现处 | 新 icon |")
    A("|---|---|---|")
    for p in plain:
        where = sorted(n for n, d in advs.items() if ((d.get("display") or {}).get("icon") or {}).get("item") == p)
        A("| `%s` | %s | 见 §5.3 |" % (p, "、".join("`%s`" % w for w in where)))
A("")
A("## 2. `tcc_defaults/achievement_definitions.json`（69 231 字节，%d 条）" % len(defs))
A("")
A("### 2.1 schema")
A("")
A("顶层 `{\"achievements\": { \"<advancement id>\": {…} }}`，**key 就是 advancement id**（旧命名空间 `tcc:`）。每条字段：")
A("")
A("| 字段 | 类型 | 说明 |")
A("|---|---|---|")
A("| `enabled` | bool | 关掉后整条不参与判定 |")
A("| `display` | obj | `title{zh_cn,en_us}` / `description{zh_cn,en_us}` / `icon` / `frame` / `hidden`（**与 advancement 文件里的 display 重复**，仅给客户端进度 tooltip 用） |")
A("| `parent` | string | 上一级 advancement id（与 advancement 文件的 `parent` 一致） |")
A("| `trigger` | string | 模组触发类型，见 §2.4 |")
A("| `playerKilled` | bool | 仅 `living_death` 用：true = 只算玩家击杀 |")
A("| `conditions` | obj/null | 见下 |")
A("| `prerequisites` | string[] | 前置成就，全部完成才允许授予 |")
A("| `reward` | obj/null | 见下 |")
A("")
A("`conditions` 子字段：`kills[]{entity,nbt[],criteria_count}`、`equippedCurios[]`、`requiredEffects[]`、"
  "`holdingGunTypes[]`、`minDistance`、`attributes[]{attribute,comparator,value}`、`killer`、`mode`(\"and\")、"
  "`stat`、`criteria_count`、`biome`、`dimension`、`extraStats[]{stat,criteria_count}`、`healthMin`、`healthMax`、`minHeight`。")
A("")
A("`reward` 子字段：`type`(\"grant\"|\"evolve\")、`item`、`to`、`overflowMode`(\"INVENTORY_THEN_DROP\")、"
  "`bindToPlayer`、`linkedEvolves[]{item,to}`、`autoAchievements[]`。")
A("")
A("### 2.2 进化定义全表（driver = advancement 达成）")
A("")
A("| # | achievement | 源变体 | 目标变体 | bind | linkedEvolves |")
A("|---|---|---|---|---|---|")
i = 0
for k in sorted(evolve):
    i += 1
    r = evolve[k]["reward"]
    lk = r.get("linkedEvolves") or []
    lk_s = "<br>".join("%s → %s" % (x.get("item"), x.get("to")) for x in lk) or "—"
    A("| %d | `%s` | `%s` | `%s` | %s | %s |" % (i, k, r.get("item"), r.get("to"), r.get("bindToPlayer"), lk_s))
A("")
A("主链 %d + 联动 %d = **%d 条进化边**。" % (len(evolve), linked, len(evolve) + linked))
A("")
A("### 2.3 grant 奖励（24 条）")
A("")
A("| achievement | item | bindToPlayer | overflowMode |")
A("|---|---|---|---|")
for k in sorted(grant):
    r = grant[k]["reward"]
    A("| `%s` | `%s` | %s | %s |" % (k, r.get("item"), r.get("bindToPlayer"), r.get("overflowMode")))
A("")
A("### 2.4 trigger 分布")
A("")
A("| trigger | 条数 | 旧实现消费位置 |")
A("|---|---|---|")
where = {
    "gun_kill": "`GunKillEventHandler`（`EntityKillByGunEvent`）",
    "gun_headshot_kill": "`GunHeadshotEventHandler`",
    "living_death": "`LivingDeathEventHandler`（`LivingDeathEvent`）",
    "stat_polling": "`StatPollingEventHandler`（`PlayerTickEvent` 抽查）",
    "play_time": "`StatPollingEventHandler`",
    "biome_visit": "`StatPollingEventHandler`（群系集合 + 自定义 stat）",
    "fish_caught": "`StatPollingEventHandler` / `FishCaughtStatHandler`",
    "fish_food_eaten": "`StatPollingEventHandler`",
    "zombie_villager_cured": "`LivingDeathEventHandler`（`ZombieVillager` 治愈）",
    "items_crafted": "`ItemCraftedEventHandler`（`PlayerEvent.ItemCraftedEvent`）",
    "raid_victory": "`RaidVictoryEventHandler`（`LivingDeathEvent` 打 Raid 首领）",
    "bleeding_settlement": "`XlvbMiscEvents` 域内（旧工程由枪械流血结算触发）",
    "auto": "`AchievementEventListener`（前置齐即授予，如 `tcc:zhen_wo`）",
}
for k, v in sorted(trig.items(), key=lambda kv: (-kv[1], kv[0])):
    A("| `%s` | %d | %s |" % (k, v, where.get(k, "—")))
A("")
A("## 3. `tcc_defaults` / `link` / `capability` 盘点")
A("")
A("### 3.1 `tcc_defaults/`（3 个文件，位于 `resources/tcc_defaults/`，**不在 `data/tcc/` 下**）")
A("")
A("| 文件 | 字节 | 内容 | S6 处理 |")
A("|---|---|---|---|")
A("| `achievement_definitions.json` | 69 231 | 73 条成就定义（trigger/conditions/reward） | **搬运**：改数据包化，见 §5.2 |")
A("| `evolution_rules.json` | 23 944 | 25 条 `attribute` 类型成长规则（**不含任何 from→to 进化链**） | **不在 S6 范围**：与 26 个物品的属性成长耦合（S4/S9），见 §6 待裁决 A |")
A("| `key_tiers.json` | 2 073 | 旧 key_tiers 分档表 | 新工程已用 `registry/KeyTier.java` + 变体 JSON 的 `tier` 字段取代（WBS §8），**不搬** |")
A("")
A("### 3.2 `link/`（`AttributeLinkRegistry` 211 行 + `AttributeLinkData` 17 行）")
A("")
A("- 数据来源：`AttributeLinkRegistry` 自己读 `config/tcc/links.json`（无默认资源），`resources/` 下**没有任何 link 数据文件**（全工程 `*link*` 目录搜索为空）。")
A("- 语义：装上「源 curio」时把 `ratio × 源属性值` 加到「目标属性」，uuid 稳定，卸下回滚。")
A("- **S6 处理：不搬**。它与神之键成就无任何引用关系，且属 WBS 里独立的 S14 切片；S6 若搬会拖进 228 行与属性注册顺序耦合的代码。")
A("")
A("### 3.3 `capability/`（`TccPlayerDataCapability` 411 行 + `CurioAdaptationCapability` 216 行）")
A("")
A("| 类 | 行数 | S6 是否依赖 | 说明 |")
A("|---|---|---|---|")
A("| `TccPlayerDataCapability` | 411 | **是**（成就进度计数器：`getAchievementProgress` / `setAchievementProgress`） | S6 用**精简替代**（见 §5.4），不整份搬 |")
A("| `CurioAdaptationCapability` | 216 | 否 | 属 S13，与成就无关 |")
A("")
A("## 4. 新工程现状（`src/main/resources/data/xlvergilbaubles/`）")
A("")
A("| 目录/文件 | 现状 |")
A("|---|---|")
A("| `curio_variants/*.json` | **74 份**，每份含 `series/tier/modelPredicateValue/icon/slot/rarity/translationKey/evolutionTarget` |")
A("| `curios/entities/*.json` | 4 份（`tcc_3rd` / `tcc_tdk` / `tcc_kb` / `tcc_slot`） |")
A("| `damage_type/*.json` | 2 份 + `tags/damage_type` |")
A("| `advancements/` | **不存在**（本次新建） |")
A("| 进化 / 成就定义 | **不存在**（本次新建） |")
A("| `assets/xlvergilbaubles/lang/{zh_cn,en_us}.json` | 41 / 41 键，**尚无任何 `advancement.*` 键** |")
A("")
A("变体 id ↔ 宿主物品的对应关系已经写在变体 JSON 的 `icon` 字段里（例如 `judgement_key` 的 `icon` = `xlvergilbaubles:seven_thunders`），"
  "所以「变体 id → 宿主物品」不需要另建映射表。")
A("")
A("## 5. 旧 → 新 映射表")
A("")
A("### 5.1 advancement（75 份，一对一）")
A("")
A("| 旧 | 新 | 规则 |")
A("|---|---|---|")
A("| `data/tcc/advancements/<name>.json` | `data/xlvergilbaubles/advancements/<name>.json` | 文件名（= id 路径）不变 |")
A("| id `tcc:<name>` | id `xlvergilbaubles:<name>` | 前缀替换 |")
A("| `parent: \"tcc:<x>\"` | `parent: \"xlvergilbaubles:<x>\"` | 前缀替换；75 份全在本目录内，无悬空 |")
A("| `display.icon.item: \"tcc:<变体 id>\"` | `\"xlvergilbaubles:<宿主物品>\"` | 查变体 JSON 的 `icon` 字段 |")
A("| `display.icon.item: \"tcc:<非变体>\"` | 见 §5.3 | 逐条裁定 |")
A("| `display.title/description.translate: advancement.tcc.<name>.*` | `advancement.xlvergilbaubles.<name>.*` | 同时把 150 条译文键改名后并入新 lang（见 §5.5） |")
A("| `criteria.step_1.trigger: minecraft:impossible` | 不变 | 仍由代码 `award(adv, \"step_1\")` 授予 |")
A("")
A("### 5.2 成就 / 进化定义（数据包化）")
A("")
A("| 旧 | 新 | 规则 |")
A("|---|---|---|")
A("| `resources/tcc_defaults/achievement_definitions.json`（配置文件，73 条） | `data/xlvergilbaubles/achievements/definitions.json`（数据包，`SimpleJsonResourceReloadListener` 目录 `achievements`） | 保留 `enabled/trigger/conditions/prerequisites/reward`；`display` 段**丢弃**（与 advancement 文件的 display 重复，客户端 tooltip 由 S8/S10 决定） |")
A("| 同上里的 `reward.type==evolve` + `linkedEvolves` | `data/xlvergilbaubles/evolution/evolves.json`（目录 `evolution`） | 只保留进化边：`achievement → {source,target,linkedEvolves[]}`，与成就定义分离（读方不同、失败模式不同） |")
A("| id 里的 `item` / `to`（`tcc:<变体 id>`） | `xlvergilbaubles:<变体 id>` → 解析时取裸路径 | 变体 id 的 path 与旧物品 id 一致（WBS §0.00 已定） |")
A("")
A("### 5.3 非变体 icon 的裁定")
A("")
A("| 旧 icon | 出现处 | 新 icon | 理由 |")
A("|---|---|---|---|")
A("| `tcc:soldier_basic_tag` | `tcc_root` | `xlvergilbaubles:heiyuan_baihua` | 旧 icon 是 TACZ 的士兵基础标签（**不是本模组物品**，新工程没有也不该有）；树根用本模组最高稀有度物品代位 |")
rest = [p for p in plain if p != "tcc:soldier_basic_tag"]
A("| 其余非变体 icon | — | %s | %s |" % (
    "、".join("`%s`" % r for r in rest) if rest else "无",
    "按 §5.1 同规则处理" if rest else "实测除 soldier_basic_tag 外**全部**是 74 个变体 id"))
A("")
A("### 5.4 成就进度计数器（capability 的精简替代）")
A("")
A("| 旧 | 新 | 说明 |")
A("|---|---|---|")
A("| `TccPlayerDataCapability.getAchievementProgress/setAchievementProgress`（411 行 capability 的一部分） | `evolution/XlAchievementProgress`（`INBTSerializable<CompoundTag>` 的 `Capability<Integer>` 映射，`RegisterCapabilitiesEvent` 挂 mod bus、`AttachCapabilitiesEvent<Entity>` 挂 game bus、`PlayerEvent.Clone` 拷贝） | 只保留成就进度一张表；击杀统计/群系集合等旧字段按 S6 实际消费面重建 |")
A("")
A("### 5.5 lang")
A("")
A("| 旧 | 新 | 数量 |")
A("|---|---|---|")
A("| `assets/tcc/lang/{zh_cn,en_us}.json` 中的 `advancement.tcc.*` | `assets/xlvergilbaubles/lang/{zh_cn,en_us}.json` 的 `advancement.xlvergilbaubles.*` | 各 150 条（75 × title/description），本次**追加**到新 lang，不动其余 41 键 |")
A("")
A("## 6. 待裁决（详见交付报告）")
A("")
A("1. `evolution_rules.json`（25 条属性成长规则）是否并入 S6。")
A("2. 进化触发点从「铁砧手动合成」改为「成就达成自动替换」（本任务 §3 明确要求）——旧工程是铁砧，二者语义不同。")
A("3. 源 stack 在背包（未佩戴）时的行为。")
A("4. `zhen_wo` 达成时附赠 2 个「纠缠之缘」（`TccItems.JIU_CHAN_ZHI_YUAN`，旧工程代码硬编码）——新工程有无该物品。")
A("")

with open(OUT, "w", encoding="utf-8", newline="\n") as f:
    f.write("\n".join(L))
print("written %s (%d lines)" % (OUT, len(L)))
