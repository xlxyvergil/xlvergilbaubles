package com.xlxyvergil.xlvergilbaubles.client;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.GatherSkippedAttributeTooltipsEvent;

/**
 * xlvb 自己的物品 tooltip 过滤（不改 tcclib）：只跳过真我固定全属性与梅比乌斯成长线
 * 生成的 {@code all_attributes/<属性>} 原生修饰符 ID。修饰符本身、实体实际属性与其它
 * 来源的 tooltip 行均保留。
 */
@EventBusSubscriber(modid = Xlvergilbaubles.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.GAME)
public final class XlvbAttributeTooltipFilter {

    private static final String GROUP = Xlvergilbaubles.MODID + ":flame_moth";
    private static final int INDEX = 0;
    private static final List<String> FULL_ATTRIBUTE_VARIANTS = List.of(
            "zhen_wo", "mebius", "shijie_zhi_she", "wuxian");

    private static volatile List<ResourceLocation> hiddenIdsCache;

    private XlvbAttributeTooltipFilter() {
    }

    /** 按 tcclib 的同一逻辑键派生 UUID，再组装为 1.21.1 AttributeModifier 的 tcclib:&lt;uuid&gt; id。 */
    private static List<ResourceLocation> hiddenIds() {
        List<ResourceLocation> cached = hiddenIdsCache;
        if (cached != null) {
            return cached;
        }
        List<ResourceLocation> built = new ArrayList<>();
        for (String variant : FULL_ATTRIBUTE_VARIANTS) {
            for (var entry : BuiltInRegistries.ATTRIBUTE.entrySet()) {
                String logicalKey = "tcclib:mod/" + GROUP + "/" + INDEX + "/" + variant
                        + "/all_attributes/" + entry.getKey().location();
                UUID uuid = UUID.nameUUIDFromBytes(logicalKey.getBytes(StandardCharsets.UTF_8));
                built.add(ResourceLocation.fromNamespaceAndPath("tcclib", uuid.toString()));
            }
        }
        List<ResourceLocation> frozen = List.copyOf(built);
        hiddenIdsCache = frozen;
        return frozen;
    }

    @SubscribeEvent
    public static void onGatherSkipped(GatherSkippedAttributeTooltipsEvent event) {
        for (ResourceLocation id : hiddenIds()) {
            event.skipId(id);
        }
    }
}
