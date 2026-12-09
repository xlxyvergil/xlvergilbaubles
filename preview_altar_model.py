# -*- coding: utf-8 -*-
"""把 altar.geo.json 用正交投影粗渲染成 PNG，用来肉眼检查几何与材质分配。

不是精确渲染器：每个面用材质贴图的平均色填充，按面心深度排序（画家算法），
只做背面剔除。目的是确认「形状对不对、材质贴到哪个部件上」，不是画质。
"""
import json
import os

from PIL import Image, ImageDraw

ROOT = os.path.dirname(os.path.abspath(__file__))
GEO = os.path.join(ROOT, "src/main/resources/assets/xlvergilbaubles/models/bedrock/altar.geo.json")
ATLAS = os.path.join(ROOT, "src/main/resources/assets/xlvergilbaubles/textures/block/altar_model.png")
OUT = os.path.join(ROOT, "..", "_audit", "altar_model_preview.png")

SCALE = 26  # 每个模型单位（= 1 方块）多少像素


def tile_colors(atlas, count):
    colors = []
    for i in range(count):
        tile = atlas.crop((0, 16 * i, 16, 16 * (i + 1))).convert("RGB")
        px = list(tile.getdata())
        avg = tuple(sum(c[k] for c in px) // len(px) for k in range(3))
        colors.append(avg)
    return colors


FACES = {
    # 名称: (固定轴, 值索引, 面法线轴向, 是否正面)
    "north": (0, 1, 2, -1),
    "south": (0, 1, 2, +1),
    "west": (2, 0, 0, -1),
    "east": (2, 0, 0, +1),
    "up": (1, 0, 1, +1),
    "down": (1, 0, 1, -1),
}


def main():
    with open(GEO, "r", encoding="utf-8") as f:
        geo = json.load(f)
    g = geo["minecraft:geometry"][0]
    tex_h = g["description"]["texture_height"]
    count = tex_h // 16
    atlas = Image.open(ATLAS)
    colors = tile_colors(atlas, count)

    quads = []  # (depth, [(x,y), ...], color)
    xs, ys, zs = [], [], []
    for bone in g["bones"]:
        for cube in bone.get("cubes", []):
            ox, oy, oz = cube["origin"]
            sx, sy, sz = cube["size"]
            xs += [ox, ox + sx]
            ys += [oy, oy + sy]
            zs += [oz, oz + sz]
            for face, (fixed, val_idx, axis, sign) in FACES.items():
                item = cube["uv"].get(face)
                if not item:
                    continue
                tile = int(round(item["uv"][1] / 16)) if face not in ("up", "down") else int(round((item["uv"][1] - 16) / 16))
                tile = max(0, min(count - 1, tile))
                col = colors[tile]
                x0, x1, y0, y1, z0, z1 = ox, ox + sx, oy, oy + sy, oz, oz + sz
                if fixed == 0:  # x 固定 → 面在 YZ 平面
                    x = x0 if sign < 0 else x1
                    pts3 = [(x, y0, z0), (x, y1, z0), (x, y1, z1), (x, y0, z1)]
                elif fixed == 1:  # y 固定
                    y = y0 if sign < 0 else y1
                    pts3 = [(x0, y, z0), (x1, y, z0), (x1, y, z1), (x0, y, z1)]
                else:  # z 固定
                    z = z0 if sign < 0 else z1
                    pts3 = [(x0, y0, z), (x1, y0, z), (x1, y1, z), (x0, y1, z)]
                quads.append((pts3, col, face))

    minx, maxx = min(xs), max(xs)
    miny, maxy = min(ys), max(ys)
    minz, maxz = min(zs), max(zs)
    print("bounds x %.2f..%.2f  y %.2f..%.2f  z %.2f..%.2f" % (minx, maxx, miny, maxy, minz, maxz))

    # 三个视角：正面(z-)、斜 45 度、俯视
    views = {
        "front": lambda p: (p[0], -p[1]),
        "iso": lambda p: (p[0] - p[2] * 0.7, -p[1] + p[2] * 0.4),
        "top": lambda p: (p[0], p[2]),
    }
    sheets = []
    for name, proj in views.items():
        pts2 = [[proj(p) for p in q[0]] for q in quads]
        allx = [p[0] for q in pts2 for p in q]
        ally = [p[1] for q in pts2 for p in q]
        w = int((max(allx) - min(allx)) * SCALE) + 20
        h = int((max(ally) - min(ally)) * SCALE) + 20
        img = Image.new("RGB", (w, h), (26, 26, 30))
        dr = ImageDraw.Draw(img)

        def depth(q, proj):
            c = [sum(p[k] for p in q) / 4 for k in range(3)]
            return proj(c)[1]  # 屏幕 y 越大越靠前（y 已取反）

        order = sorted(range(len(pts2)), key=lambda i: depth(quads[i][0], proj))
        for i in order:
            poly = [((p[0] - min(allx)) * SCALE + 10, (p[1] - min(ally)) * SCALE + 10) for p in pts2[i]]
            dr.polygon(poly, fill=quads[i][1], outline=(0, 0, 0))
        dr.text((6, 4), "%s  %dx%d" % (name, int(maxx - minx), int(maxy - miny)), fill=(255, 255, 255))
        sheets.append(img)
        print("view %s -> %dx%d" % (name, w, h))

    total_w = sum(s.width for s in sheets)
    total_h = max(s.height for s in sheets)
    out = Image.new("RGB", (total_w, total_h), (26, 26, 30))
    x = 0
    for s in sheets:
        out.paste(s, (x, 0))
        x += s.width
    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    out.save(OUT)
    print("saved:", os.path.abspath(OUT))


if __name__ == "__main__":
    main()
