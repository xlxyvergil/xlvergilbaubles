# -*- coding: utf-8 -*-
"""死代码/死资源排查：对每个候选，检查它在 Java 源码与资源引用图里是否还有引用。"""
import io
import json
import os
import re

ROOT = os.path.dirname(os.path.abspath(__file__))
RES = os.path.join(ROOT, "src", "main", "resources")
JAVA = os.path.join(ROOT, "src", "main", "java")
ASSETS = os.path.join(RES, "assets", "xlvergilbaubles")

# 1) 收集全部 java 源码文本
java_text = {}
for dirpath, _, files in os.walk(JAVA):
    for n in files:
        if n.endswith(".java"):
            p = os.path.join(dirpath, n)
            with io.open(p, encoding="utf-8", errors="ignore") as f:
                java_text[p] = f.read()
ALL_JAVA = "\n".join(java_text.values())

# 2) 资源引用图：所有 json 文本
json_text = {}
for dirpath, _, files in os.walk(RES):
    for n in files:
        if n.endswith(".json"):
            p = os.path.join(dirpath, n)
            with io.open(p, encoding="utf-8", errors="ignore") as f:
                json_text[p] = f.read()
ALL_JSON = "\n".join(json_text.values())


def lang_report():
    print("=" * 78)
    print("语言条目引用检查")
    print("=" * 78)
    dead = []
    for lang in ("zh_cn", "en_us"):
        p = os.path.join(ASSETS, "lang", lang + ".json")
        with io.open(p, encoding="utf-8") as f:
            d = json.load(f)
        for k in d:
            if not (k.startswith("message.xlvergilbaubles.altar")
                    or k.startswith("jei.xlvergilbaubles.altar")
                    or k.startswith("message.xlvergilbaubles.blueprint")
                    or k.startswith("tooltip.xlvergilbaubles")
                    or k.startswith("container.xlvergilbaubles")):
                continue
            if k not in ALL_JAVA:
                dead.append((lang, k))
    seen = set()
    for lang, k in dead:
        flag = "" if k in seen else "  <-- 两个文件都无引用，可删"
        seen.add(k)
        print("  %-58s %s%s" % (k, lang, flag))
    print("  涉及 key 数:", len(seen))
    return sorted(seen)


def class_report():
    print()
    print("=" * 78)
    print("Java 类引用检查（只查 altar / block / client.block 目录下的类）")
    print("=" * 78)
    dead = []
    for sub in ("altar", "block", "client\\block", "particle", "client\\particles"):
        d = os.path.join(JAVA, "com", "xlxyvergil", "xlvergilbaubles", sub)
        if not os.path.isdir(d):
            continue
        for n in sorted(os.listdir(d)):
            if not n.endswith(".java"):
                continue
            cls = n[:-5]
            p = os.path.join(d, n)
            others = "\n".join(t for k, t in java_text.items() if k != p)
            # 类名在其它文件里出现即算有引用
            if not re.search(r"\b" + re.escape(cls) + r"\b", others):
                dead.append((sub, n, os.path.getsize(p)))
    for sub, n, size in dead:
        print("  %-40s %-30s %6d 字节" % (sub, n, size))
    print("  无外部引用的类:", len(dead))
    return dead


def resource_report():
    print()
    print("=" * 78)
    print("资源文件引用检查")
    print("=" * 78)
    dead = []
    for dirpath, _, files in os.walk(ASSETS):
        for n in files:
            p = os.path.join(dirpath, n)
            rel = os.path.relpath(p, ASSETS).replace("\\", "/")
            if rel.startswith("lang/") or n.endswith(".mcmeta"):
                continue
            stem = os.path.splitext(n)[0]
            ns = "minecraft" if "/block/" in rel and False else "xlvergilbaubles"
            # 候选引用形式：完整相对路径、去掉扩展名的路径、仅文件名
            forms = [rel, os.path.splitext(rel)[0], stem]
            hit = False
            for form in forms:
                if form and (form in ALL_JSON or form in ALL_JAVA):
                    # 排除「自己引用自己」
                    hit = True
                    break
            if not hit:
                dead.append((rel, os.path.getsize(p)))
    for rel, size in dead:
        print("  %-56s %8d 字节" % (rel, size))
    print("  无引用的资源:", len(dead))
    return dead


if __name__ == "__main__":
    lang_report()
    class_report()
    resource_report()
