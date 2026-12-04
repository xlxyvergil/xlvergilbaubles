# -*- coding: utf-8 -*-
r"""S6 数据生成器：把旧工程的神之键成就树 / 成就定义 / 进化链搬进新工程。

输入（只读）：
  旧\src\main\resources\data\tcc\advancements\*.json          75 份
  旧\src\main\resources\tcc_defaults\achievement_definitions.json
  旧\src\main\resources\assets\tcc\lang\{zh_cn,en_us}.json
  新\src\main\resources\data\xlvergilbaubles\curio_variants\*.json（74 份，取变体→宿主物品映射）

输出：
  新\src\main\resources\data\xlvergilbaubles\advancements\*.json       75 份
  新\src\main\resources\data\xlvergilbaubles\achievements\definitions.json
  新\src\main\resources\data\xlvergilbaubles\achievements\evolves.json
  新\src\main\resources\assets\xlvergilbaubles\lang\{zh_cn,en_us}.json（追加 advancement 键）
"""
import json
import os
import sys

sys.stdout.reconfigure(encoding="utf-8")

OLD = r"D:\Mods Engineering\TaczCurios\TaczCurios 1.20.1\TaczCurios\src\main\resources"
NEW = r"D:\Mods Engineering\TccMods\1.20.1\xlvergilbaubles\src\main\resources"
MODID = "xlvergilbaubles"

OLD_ADV = os.path.join(OLD, "data", "tcc", "advancements")
NEW_ADV = os.path.join(NEW, "data", MODID, "advancements")
NEW_ACH = os.path.join(NEW, "data", MODID, "achievements")
NEW_VAR = os.path.join(NEW, "data", MODID, "curio_variants")

warnings = []


def load(path):
    with open(path, "r", encoding="utf-8-sig") as f:
        return json.load(f)


def dump(obj, path):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        json.dump(obj, f, ensure_ascii=False, indent=2)
        f.write("\n")


# ---------------------------------------------------------------- 变体 -> 宿主物品 / 系列
variants = {}
for name in sorted(os.listdir(NEW_VAR)):
    if not name.endswith(".json"):
        continue
    vid = name[:-5]
    data = load(os.path.join(NEW_VAR, name))
    variants[vid] = {
        "host": data.get("icon", "").split(":")[-1],
        "series": data.get("series") or "",
    }

print("变体数 =", len(variants))
unmapped = [k for k, v in variants.items() if not v["host"]]
if unmapped:
    warnings.append("变体缺少 icon（无法定位宿主物品）: " + ", ".join(unmapped))
no_series = [k for k, v in variants.items() if not v["series"]]
if no_series:
    warnings.append("变体缺少 series（无法写 tcc_series）: " + ", ".join(no_series))


def host_item_of(variant_path):
    """变体 path -> 宿主物品 id（新命名空间）。取不到返回 None。"""
    host = variants.get(variant_path, {}).get("host")
    if not host:
        return None
    return f"{MODID}:{host}"


def icon_of(variant_path):
    """变体 path -> advancement 的 display.icon 对象（带变体 NBT，模型谓词才会取到正确档位）。

    <p>NBT 用 SNBT 字符串写法（1.20.1 的 ItemStack JSON 里 `nbt` 就是字符串）。
    `tcc_variant` 只写 path：模型谓词经 `VariantNbt.read` → `VariantDatapackSource.get(String)`
    解析，不带命名空间时按 path 跨源唯一匹配，与真实物品里写的全 id 等效。</p>
    """
    nbt = None
    series = variants.get(variant_path, {}).get("series") or ""
    if series:
        nbt = '{tcc_variant:"%s",tcc_series:"%s"}' % (variant_path, series)
    icon = {"item": host_item_of(variant_path)}
    if nbt:
        icon["nbt"] = nbt
    return icon


# ---------------------------------------------------------------- 1. advancements
def rewrite_adv_id(old_id):
    """tcc:xxx -> xlvergilbaubles:xxx（id 本身保持不变，只换命名空间）。"""
    if ":" not in old_id:
        return f"{MODID}:{old_id}"
    ns, path = old_id.split(":", 1)
    return f"{MODID}:{path}"


adv_files = sorted(n for n in os.listdir(OLD_ADV) if n.endswith(".json"))
moved = []
icon_fallbacks = []
for name in adv_files:
    raw = load(os.path.join(OLD_ADV, name))
    out = {}

    # parent
    if "parent" in raw:
        out["parent"] = rewrite_adv_id(raw["parent"])

    # display
    disp = raw.get("display")
    if disp is not None:
        nd = {}
        icon = disp.get("icon")
        if isinstance(icon, dict) and "item" in icon:
            raw_item = icon["item"]
            path = raw_item.split(":")[-1]
            if path in variants:
                # 变体物品：宿主 id + 变体 NBT（否则模型谓词取默认值 0.0，贴图永远是最低档）
                nd["icon"] = icon_of(path)
            elif path == "soldier_basic_tag":
                # 根节点旧图标是 tcc 的 T0 材料，拆分后不在本工程；按 S6 裁决改指本模组的
                # 终章变体 xiora（必须带变体 NBT，否则整棵树的根图标是模型默认档）
                nd["icon"] = icon_of("xiora")
                icon_fallbacks.append((name, raw_item, f"{MODID}:xiora"))
            else:
                nd["icon"] = {"item": f"{MODID}:{path}"}
                icon_fallbacks.append((name, raw_item, f"{MODID}:{path}"))
        elif icon is not None:
            nd["icon"] = icon
        if "title" in disp:
            t = disp["title"]
            if "translate" in t:
                nd["title"] = {"translate": t["translate"].replace("advancement.tcc.", "advancement." + MODID + ".", 1)}
            else:
                nd["title"] = t
        if "description" in disp:
            d = disp["description"]
            if "translate" in d:
                nd["description"] = {"translate": d["translate"].replace("advancement.tcc.", "advancement." + MODID + ".", 1)}
            else:
                nd["description"] = d
        for k in ("frame", "background", "show_toast", "announce_to_chat", "hidden"):
            if k in disp:
                nd[k] = disp[k]
        out["display"] = nd

    # criteria：旧工程全部由代码 award("step_1")，条件保持 impossible / tick 不变
    out["criteria"] = raw.get("criteria", {})
    if "requirements" in raw:
        out["requirements"] = raw["requirements"]
    if "rewards" in raw:
        out["rewards"] = raw["rewards"]

    dump(out, os.path.join(NEW_ADV, name))
    moved.append(name)

print("advancements 写出 =", len(moved))
if icon_fallbacks:
    print("icon 非变体（沿用同名物品 id）:")
    for row in icon_fallbacks:
        print("   ", row)
    warnings.append(f"{len(icon_fallbacks)} 个 advancement 的 icon 指向非变体物品: " + ", ".join(r[1] for r in icon_fallbacks))

# ---------------------------------------------------------------- 2. achievements/definitions.json
old_defs = load(os.path.join(OLD, "tcc_defaults", "achievement_definitions.json"))["achievements"]


def rewrite_item(old_id):
    """旧物品 id -> 新变体 id（同为 tcc:<variant> 的 path，只换命名空间）。"""
    if old_id is None:
        return None
    if ":" in old_id:
        ns, path = old_id.split(":", 1)
    else:
        ns, path = "tcc", old_id
    if ns != "tcc":
        return old_id  # 原版 / 其它模组的 id 不动
    return f"{MODID}:{path}"


def rewrite_effect(old_id):
    """旧 tcc 的 mob effect -> 共用库 tcclib 的同名 effect（18 件效果拆在 tcclib）。"""
    if not isinstance(old_id, str):
        return old_id
    if old_id.startswith("tcc:"):
        return "tcclib:" + old_id.split(":", 1)[1]
    return old_id


def rewrite_cond(cond):
    if not isinstance(cond, dict):
        return cond
    out = {}
    for k, v in cond.items():
        if k == "equippedCurios" and isinstance(v, list):
            out[k] = [rewrite_item(x) for x in v]
        elif k == "requiredEffects" and isinstance(v, list):
            out[k] = [rewrite_effect(x) for x in v]
        elif k == "kills" and isinstance(v, list):
            ks = []
            for kill in v:
                nk = dict(kill)
                if "entity" in nk:
                    ent = nk["entity"]
                    # "*"（任意实体）、"#tag"（实体标签）、非 tcc 命名空间的实体 id 一律不动
                    if ent == "*" or ent.startswith("#") or ent.startswith("minecraft:"):
                        nk["entity"] = ent
                    else:
                        nk["entity"] = rewrite_item(ent)
                ks.append(nk)
            out[k] = ks
        elif k == "stat" and isinstance(v, str):
            # tcc:xxx 自定义 stat -> 新命名空间下的自定义计数器
            ns, path = (v.split(":", 1) + [""])[:2] if ":" in v else ("minecraft", v)
            out[k] = f"{MODID}:{path}" if ns == "tcc" else v
        elif k == "killer" and isinstance(v, str) and ":" in v and v.split(":")[0] == "tcc":
            out[k] = rewrite_item(v)
        else:
            out[k] = v
    return out


def rewrite_reward(rw):
    if not isinstance(rw, dict):
        return rw
    out = dict(rw)
    if rw.get("type") == "evolve":
        out["item"] = rewrite_item(rw.get("item"))
        out["to"] = rewrite_item(rw.get("to"))
        if isinstance(rw.get("linkedEvolves"), list):
            out["linkedEvolves"] = [
                {"item": rewrite_item(x["item"]), "to": rewrite_item(x["to"])} for x in rw["linkedEvolves"]
            ]
        if isinstance(rw.get("autoAchievements"), list):
            out["autoAchievements"] = [rewrite_adv_id(x) for x in rw["autoAchievements"]]
    elif rw.get("type") == "grant":
        out["item"] = rewrite_item(rw.get("item"))
    return out


new_defs = {}
for old_id, d in old_defs.items():
    nd = {}
    if "enabled" in d:
        nd["enabled"] = d["enabled"]
    disp = d.get("display")
    if isinstance(disp, dict):
        n_disp = {}
        for k, v in disp.items():
            if k == "icon" and isinstance(v, str):
                path = v.split(":")[-1]
                host = host_item_of(path)
                n_disp["icon"] = host if host else f"{MODID}:{path}"
            elif k in ("title", "description") and isinstance(v, dict):
                n_disp[k] = {
                    loc: text.replace("advancement.tcc.", f"advancement.{MODID}.", 1) for loc, text in v.items()
                }
            else:
                n_disp[k] = v
        nd["display"] = n_disp
    if "parent" in d:
        nd["parent"] = rewrite_adv_id(d["parent"])
    nd["trigger"] = d.get("trigger")
    if "playerKilled" in d and d["playerKilled"] is not None:
        nd["playerKilled"] = d["playerKilled"]
    if "conditions" in d and d["conditions"] is not None:
        nd["conditions"] = rewrite_cond(d["conditions"])
    if "prerequisites" in d:
        nd["prerequisites"] = [rewrite_adv_id(x) for x in d["prerequisites"]]
    if "reward" in d and d["reward"] is not None:
        nd["reward"] = rewrite_reward(d["reward"])
    new_defs[rewrite_adv_id(old_id)] = nd

dump({"achievements": new_defs}, os.path.join(NEW_ACH, "definitions.json"))
print("achievement 定义写出 =", len(new_defs))

# ---------------------------------------------------------------- 3. achievements/evolves.json
evolves = []
linked = 0
for adv_id, d in new_defs.items():
    rw = d.get("reward") or {}
    if rw.get("type") != "evolve":
        continue
    entry = {
        "achievement": adv_id,
        "from": rw.get("item"),
        "to": rw.get("to"),
        "bindToPlayer": bool(rw.get("bindToPlayer", False)),
        # 铁砧语义：右槽必须是干净（无 NBT）的进化材料；只写 path，跨命名空间按 path 匹配，
        # 这样晶体由谁注册都不影响本工程（硬写命名空间会变成隐性跨 mod 依赖）
        "material": "collapse_crystal",
        # 旧 AnvilEvolutionHandler 硬要求左槽已绑定给合成者，故显式写死，便于数据侧审阅
        "requireBound": True,
    }
    if rw.get("linkedEvolves"):
        entry["linked"] = rw["linkedEvolves"]
        linked += len(rw["linkedEvolves"])
    if rw.get("autoAchievements"):
        entry["autoAchievements"] = rw["autoAchievements"]
    evolves.append(entry)

dump({"evolves": evolves}, os.path.join(NEW_ACH, "evolves.json"))
print("进化主链写出 =", len(evolves), "联动 =", linked)
if len(evolves) != 36:
    warnings.append(f"进化主链条数 {len(evolves)} != 36")
if linked != 12:
    warnings.append(f"联动条数 {linked} != 12")

# ---------------------------------------------------------------- 4. lang 追加
LANG = os.path.join(NEW, "assets", MODID, "lang")
for loc in ("zh_cn", "en_us"):
    old_lang = load(os.path.join(OLD, "assets", "tcc", "lang", loc + ".json"))
    new_path = os.path.join(LANG, loc + ".json")
    new_lang = load(new_path) if os.path.exists(new_path) else {}
    added = 0
    for k, v in old_lang.items():
        if not k.startswith("advancement.tcc."):
            continue
        nk = k.replace("advancement.tcc.", f"advancement.{MODID}.", 1)
        if nk not in new_lang:
            new_lang[nk] = v
            added += 1
    dump(new_lang, new_path)
    print(f'lang {loc}: 追加 {added} 键，总 {len(new_lang)} 键')

if warnings:
    print("\n[WARN]")
    for w in warnings:
        print("  -", w)
else:
    print("\n无告警")
