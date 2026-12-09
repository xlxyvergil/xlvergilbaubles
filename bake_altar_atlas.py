# -*- coding: utf-8 -*-
"""从 altar_geo_solid.bbmodel 里取每个方块的材质，烘焙成一张竖向 atlas，
并把 atlas 的分块 UV 写回 altar.geo.json。

起因：基岩版 geo 格式只有一个贴图，Blockbench 导出时把 9 种方块贴图压成了
一个 16x16、全脸 UV，材质信息全部丢失。这里用 .bbmodel 里的 faces[].texture
索引把材质找回来，重排 UV。

用法：python bake_altar_atlas.py
"""
import base64
import io
import json
import os
import shutil

from PIL import Image

ROOT = os.path.dirname(os.path.abspath(__file__))
BBMODEL = os.path.join(ROOT, "altar_geo_solid.bbmodel")
GEO = os.path.join(ROOT, "src/main/resources/assets/xlvergilbaubles/models/bedrock/altar.geo.json")
OUT_PNG = os.path.join(ROOT, "src/main/resources/assets/xlvergilbaubles/textures/block/altar_model.png")

FACES = ("north", "east", "south", "west", "up", "down")
FLIPPED = ("up", "down")


def load_textures(bb):
    """解码 bbmodel 内嵌的 base64 贴图，返回 (名称列表, 16x16 图像列表)。"""
    names, images = [], []
    for tex in bb["textures"]:
        src = tex["source"]
        assert src.startswith("data:image/png;base64,"), tex["name"]
        img = Image.open(io.BytesIO(base64.b64decode(src.split(",", 1)[1]))).convert("RGBA")
        if img.size != (16, 16):
            img = img.resize((16, 16), Image.NEAREST)
        names.append(tex["name"])
        images.append(img)
    return names, images


def key_of(ox, oy, oz, sx, sy, sz):
    return (round(ox, 4), round(oy, 4), round(oz, 4), round(sx, 4), round(sy, 4), round(sz, 4))


def main():
    with open(BBMODEL, "r", encoding="utf-8") as f:
        bb = json.load(f)
    names, images = load_textures(bb)

    # bbmodel 元素 → 基岩坐标。Blockbench 导出时 x 轴镜像：origin.x = -(to.x)
    mat_of = {}
    conflicts = 0
    for el in bb["elements"]:
        if el.get("type", "cube") != "cube":
            continue
        fx, fy, fz = el["from"]
        tx, ty, tz = el["to"]
        k = key_of(-tx, fy, fz, tx - fx, ty - fy, tz - fz)
        # 同一几何体上六个面的材质应当一致，取第一个有效面的
        idx = None
        for face in FACES:
            item = el.get("faces", {}).get(face)
            if item and item.get("texture") is not None:
                idx = item["texture"]
                break
        if idx is None:
            continue
        if k in mat_of and mat_of[k] != idx:
            conflicts += 1
        mat_of[k] = idx

    print("bbmodel cubes with material: %d, key conflicts: %d" % (len(mat_of), conflicts))

    # 竖向 atlas：16 x (16 * N)
    count = len(images)
    atlas = Image.new("RGBA", (16, 16 * count), (0, 0, 0, 0))
    for i, img in enumerate(images):
        atlas.paste(img, (0, 16 * i))
    os.makedirs(os.path.dirname(OUT_PNG), exist_ok=True)
    atlas.save(OUT_PNG)
    print("atlas: %s  %dx%d  (%d tiles)" % (OUT_PNG, atlas.width, atlas.height, count))
    for i, n in enumerate(names):
        print("  tile %d -> %s" % (i, n))

    # 回写 geo.json 的 UV
    shutil.copyfile(GEO, GEO + ".bak")
    with open(GEO, "r", encoding="utf-8") as f:
        geo = json.load(f)
    g = geo["minecraft:geometry"][0]
    g["description"]["texture_width"] = 16
    g["description"]["texture_height"] = 16 * count

    matched = 0
    missing = []
    for bone in g["bones"]:
        for cube in bone.get("cubes", []):
            ox, oy, oz = cube["origin"]
            sx, sy, sz = cube["size"]
            idx = mat_of.get(key_of(ox, oy, oz, sx, sy, sz))
            if idx is None:
                missing.append((bone["name"], ox, oy, oz, sx, sy, sz))
                continue
            matched += 1
            top = 16 * idx
            cube["uv"] = {}
            for face in FACES:
                if face in FLIPPED:
                    cube["uv"][face] = {"uv": [16, top + 16], "uv_size": [-16, -16]}
                else:
                    cube["uv"][face] = {"uv": [0, top], "uv_size": [16, 16]}

    print("geo cubes matched: %d, missing: %d" % (matched, len(missing)))
    for m in missing[:10]:
        print("  MISSING", m)

    with open(GEO, "w", encoding="utf-8") as f:
        json.dump(geo, f, ensure_ascii=False, separators=(",", ":"))


if __name__ == "__main__":
    main()
