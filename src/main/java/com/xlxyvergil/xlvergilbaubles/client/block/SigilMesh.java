package com.xlxyvergil.xlvergilbaubles.client.block;

import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;

import net.minecraft.resources.ResourceLocation;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * 祭坛法阵的三角网格数据。
 *
 * <p>由 {@code build/mesh-sigil.py} 生成：potrace 取闭合轮廓 → 判定外环/孔洞 →
 * mapbox_earcut 三角化 → 归一化到 [-0.5, 0.5]。这里只负责读二进制。</p>
 *
 * <h3>为什么不用贴图</h3>
 * <p>法阵直径 15 格，玩家贴脸时一个符文要占屏幕 500+ px，而贴图只有 256px，
 * 放大 2 倍后边缘糊成台阶。几何边缘不受分辨率限制，16 格大还是 2 格大一样锐利。</p>
 *
 * <p>顶点是 int16 定点（±32767 对应 ±0.5），索引 int32。</p>
 *
 * <p><b>1.21.1 迁移点</b>：{@code new ResourceLocation(ns, path)} 已删除，
 * 资源路径统一走 {@link Xlvergilbaubles#id(String)}（内部是
 * {@code ResourceLocation.fromNamespaceAndPath}）。</p>
 */
public final class SigilMesh {

    private static final ResourceLocation DATA = Xlvergilbaubles.id("sigil-mesh.bin");

    /** 一个部件的网格。{@code v} 是交错的 xy，{@code t} 是三角索引。 */
    public record Part(short[] v, int[] t) {
        public int vertexCount() {
            return v.length / 2;
        }

        public int triangleCount() {
            return t.length / 3;
        }
    }

    private static Map<String, Part> parts;

    private SigilMesh() {
    }

    /** 懒加载，线程安全由客户端渲染线程的单线程性保证。 */
    public static Map<String, Part> parts() {
        if (parts == null) {
            parts = load();
        }
        return parts;
    }

    /** 取部件；不存在时返回空网格而不是 null，渲染循环里少一层判断。 */
    public static Part get(String name) {
        return parts().getOrDefault(name, new Part(new short[0], new int[0]));
    }

    private static Map<String, Part> load() {
        Map<String, Part> map = new HashMap<>();
        String path = "/assets/" + DATA.getNamespace() + "/" + DATA.getPath();
        try (InputStream raw = SigilMesh.class.getResourceAsStream(path)) {
            if (raw == null) {
                Xlvergilbaubles.LOGGER.error("[XLVB] 法阵网格缺失：{}", path);
                return map;
            }
            try (DataInputStream in = new DataInputStream(raw)) {
                byte[] magic = new byte[4];
                in.readFully(magic);
                if (magic[0] != 'X' || magic[1] != 'L' || magic[2] != 'M' || magic[3] != '1') {
                    Xlvergilbaubles.LOGGER.error("[XLVB] sigil-mesh.bin 魔数不匹配");
                    return map;
                }

                int count = in.readUnsignedShort();
                for (int i = 0; i < count; i++) {
                    int nameLen = in.readUnsignedShort();
                    byte[] nameBytes = new byte[nameLen];
                    in.readFully(nameBytes);
                    String name = new String(nameBytes, StandardCharsets.US_ASCII);

                    int vCount = in.readInt();
                    int tCount = in.readInt();
                    short[] v = new short[vCount * 2];
                    for (int k = 0; k < v.length; k++) {
                        v[k] = in.readShort();
                    }
                    int[] t = new int[tCount * 3];
                    for (int k = 0; k < t.length; k++) {
                        t[k] = in.readInt();
                    }
                    map.put(name, new Part(v, t));
                }
                Xlvergilbaubles.LOGGER.info("[XLVB] 法阵网格载入：{} 个部件", map.size());
            }
        } catch (IOException e) {
            Xlvergilbaubles.LOGGER.error("[XLVB] 法阵网格载入失败", e);
        }
        return map;
    }
}
