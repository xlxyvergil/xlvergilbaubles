# -*- coding: utf-8 -*-
"""S6 盘点脚本（只读旧工程，输出统计到 stdout，供写入 s6-inventory.md）。"""
import json
import os
import sys

OLD = r"D:\Mods Engineering\TaczCurios\TaczCurios 1.20.1\TaczCurios\src\main\resources"
ADV = os.path.join(OLD, "data", "tcc", "advancements")
DEFS = os.path.join(OLD, "tcc_defaults", "achievement_definitions.json")

sys.stdout.reconfigure(encoding="utf-8")

with open(DEFS, encoding="utf-8") as f:
    defs = json.load(f)

ach = defs["achievements"]
print("defs_total=%d" % len(ach))

from collections import Counter

trig = Counter(v.get("trigger") for v in ach.values())
print("trigger_histogram:", dict(sorted(trig.items(), key=lambda kv: -kv[1])))

evolve = {k: v for k, v in ach.items() if (v.get("reward") or {}).get("type") == "evolve"}
grant = {k: v for k, v in ach.items() if (v.get("reward") or {}).get("type") == "grant"}
linked_total = sum(len((v.get("reward") or {}).get("linkedEvolves") or []) for v in ach.values())
print("evolve_entries=%d grant_entries=%d linked_total=%d no_reward=%d" % (
    len(evolve), len(grant), linked_total, len(ach) - len(evolve) - len(grant)))

print("\n--- EVOLVE / LINKED (achievement -> source -> target) ---")
for k in sorted(evolve):
    r = evolve[k]["reward"]
    print("EV %s | %s -> %s | bind=%s" % (k, r.get("item"), r.get("to"), r.get("bindToPlayer")))
    for le in r.get("linkedEvolves") or []:
        print("   LK %s -> %s | auto=%s" % (le.get("item"), le.get("to"), le.get("autoAchievements")))

print("\n--- ADVANCEMENT TREE (file | parent | icon | frame) ---")
for name in sorted(os.listdir(ADV)):
    if not name.endswith(".json"):
        continue
    with open(os.path.join(ADV, name), encoding="utf-8") as f:
        data = json.load(f)
    disp = data.get("display") or {}
    icon = (disp.get("icon") or {}).get("item")
    print("%-50s | parent=%-45s | icon=%-42s | %s" % (name[:-5], data.get("parent"), icon, disp.get("frame")))

print("\n--- PREREQUISITES ---")
for k in sorted(ach):
    pre = ach[k].get("prerequisites")
    if pre:
        print("%s -> %s" % (k, pre))
