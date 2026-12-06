"""把 tcc 泰辛工作台的蓝色核心贴图重映射成金色，输出为祭坛核心贴图。

映射规则（逐像素，保留 alpha）：
    R' = B * 1.02
    G' = G
    B' = R * 0.52

青蓝亮线 (150,235,245) -> (250,235,78) 亮金
淡蓝底色 (190,200,240) -> (245,200,99) 暖金
纯白星点 (255,255,255) -> (255,255,133) 淡金
"""
import os

from PIL import Image

SRC = r"D:\Mods Engineering\TaczCurios\TaczCurios 1.20.1\TaczCurios\src\main\resources\assets\tcc\textures\block\teshin_workbench_core.png"
OUT = os.path.join(
    os.environ["RES"],
    "assets", "xlvergilbaubles", "textures", "block", "altar_core.png",
)

src = Image.open(SRC).convert("RGBA")
out = Image.new("RGBA", src.size)

for y in range(src.height):
    for x in range(src.width):
        r, g, b, a = src.getpixel((x, y))
        nr = min(255, round(b * 1.02))
        ng = g
        nb = round(r * 0.52)
        out.putpixel((x, y), (nr, ng, nb, a))

os.makedirs(os.path.dirname(OUT), exist_ok=True)
out.save(OUT)
print("written", OUT, src.size, os.path.getsize(OUT))
