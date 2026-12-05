package com.xlxyvergil.xlvergilbaubles.link;

import net.neoforged.neoforge.common.NeoForge;
import net.minecraft.world.entity.ai.attributes.Attribute;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.items.KongbaiZhijian;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/**
 * 空白之键的属性联动规则表（服务端权威）。
 *
 * <p>数据源：{@code data/<任意命名空间>/xlvb_links/*.json}，schema 见 {@link CurioLinkData}。
 * 用 {@link SimpleJsonResourceReloadListener} 收集，因此与数据包一起在 {@code /reload} 时整体替换 ——
 * 不做增量合并，避免「删掉的规则只在下一次重启才失效」。</p>
 *
 * <p><b>必须挂 game bus</b>：{@link AddReloadListenerEvent} 不是 {@code IModBusEvent}，
 * 挂到 mod 总线既不会触发也不会报错，整张表会永远是空的。</p>
 *
 * <p><b>双端一致</b>：客户端不读数据包，只接受服务端下发的快照
 * （{@code SyncCurioLinksS2CPacket} → {@code XlvbClientLinks}）；本类的 {@link #toDocument()}
 * 就是那份载荷的唯一来源。</p>
 */
public class CurioLinkRegistry extends SimpleJsonResourceReloadListener {

    /** 数据包目录名。 */
    public static final String DIRECTORY = CurioLinkData.DIRECTORY;

    /** 与旧版 {@code AttributeLinkRegistry} 相同的解析器：纯 JSON，不需要 Codec。 */
    private static final Gson GSON = new Gson();

    /** 当前表；整体替换（不可变快照），读侧无锁。 */
    private static volatile Table table = Table.EMPTY;

    public CurioLinkRegistry() {
        super(GSON, DIRECTORY);
    }

    /** game bus 入口：由主类在 {@code AddReloadListenerEvent} 上注册一次。 */
    public static void onAddReloadListener(AddReloadListenerEvent event) {
        event.addListener(new CurioLinkRegistry());
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> objects, ResourceManager resourceManager,
                         ProfilerFiller profiler) {
        List<CurioLinkData> collected = new ArrayList<>();
        for (Map.Entry<ResourceLocation, JsonElement> entry : objects.entrySet()) {
            collected.addAll(CurioLinkData.readRoot(entry.getValue(), entry.getKey().toString()));
        }
        // 稳定顺序：tooltip、同步载荷与日志都按 (槽位, 规则 id) 排序，避免不同端看到不同顺序。
        collected.sort(Comparator.comparing(CurioLinkData::slot).thenComparing(CurioLinkData::id));

        Map<String, List<CurioLinkData>> grouped = new HashMap<>();
        for (CurioLinkData data : collected) {
            grouped.computeIfAbsent(data.slot(), key -> new ArrayList<>()).add(data);
        }
        Map<String, List<CurioLinkData>> bySlot = new HashMap<>(grouped.size());
        grouped.forEach((slot, links) -> bySlot.put(slot, List.copyOf(links)));

        int revision = table.revision() + 1;
        table = new Table(List.copyOf(collected), Map.copyOf(bySlot), revision);

        Xlvergilbaubles.LOGGER.info("Loaded {} blank-key link rule(s) from {} xlvb_links file(s) (revision {})",
                collected.size(), objects.size(), revision);

        // 规则变了，已佩戴的空白之键必须按新表重建修饰符（旧的按前缀扫掉，新的重新施加）。
        KongbaiZhijian.refreshOnline(ServerLifecycleHooks.getCurrentServer());
    }

    // ================================================================== 读侧

    /** 全表（不可变，按槽位/id 排序）。 */
    public static List<CurioLinkData> links() {
        return table.links();
    }

    /** 某个槽位下的规则（可能为空）。 */
    public static List<CurioLinkData> linksForSlot(String slot) {
        List<CurioLinkData> result = table.bySlot().get(slot);
        return result == null ? List.of() : result;
    }

    /** 表版本：每次 {@code /reload} 落地后 +1，客户端快照据此判断是否过期。 */
    public static int revision() {
        return table.revision();
    }

    /** 服务端 → 客户端的同步载荷（{@code {"links":[...]}}）。 */
    public static String toDocument() {
        return CurioLinkData.toDocument(table.links());
    }

    /** 不可变表快照。 */
    public record Table(List<CurioLinkData> links, Map<String, List<CurioLinkData>> bySlot, int revision) {
        public static final Table EMPTY = new Table(List.of(), Map.of(), 0);
    }
}
