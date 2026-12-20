package com.xlxyvergil.xlvergilbaubles.attribute;

import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.ItemAttributeModifierEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * 只在原版物品属性 tooltip 收集期间，隐藏 xlvb 两个全属性来源生成的修饰符行：
 * <ul>
 *   <li>真我（固定全属性）：变体 {@code zhen_wo}</li>
 *   <li>梅比乌斯成长线：{@code mebius / shijie_zhi_she / wuxian}</li>
 * </ul>
 *
 * <p>原生 modifier 一个属性一个 UUID（tcclib 由
 * {@code tcclib:mod/<group>/<index>/<variantId>/all_attributes/<attributeId>} 派生）。
 * 本类重建同一 UUID 集合，在 tooltip 调用栈内以最低优先级从 {@link ItemAttributeModifierEvent}
 * 结果里精确移除这些 UUID；其它来源、其它属性、其它改装件与实体实际属性完全不受影响。
 * 真正的全属性按钮说明仍由各宿主自己的定制 tooltip 展示。</p>
 */
public final class XlvbHiddenFullAttributeTooltips {

    /** tcclib 安装槽组与下标：真我/梅比乌斯同属 xlvb 的逐火之蛾槽。 */
    private static final String GROUP = Xlvergilbaubles.MODID + ":flame_moth";
    private static final int INDEX = 0;
    private static final String KEY_PREFIX = "all_attributes/";
    private static final List<String> FULL_ATTRIBUTE_VARIANTS = List.of(
            "zhen_wo", "mebius", "shijie_zhi_she", "wuxian");

    private static final ThreadLocal<Integer> TOOLTIP_DEPTH = ThreadLocal.withInitial(() -> 0);
    private static volatile Set<UUID> hiddenUuidCache;

    private XlvbHiddenFullAttributeTooltips() {
    }

    /** 1.20.1 ItemStack#getTooltipLines 的 Mixin 在进入时调用。 */
    public static void beginTooltip() {
        TOOLTIP_DEPTH.set(TOOLTIP_DEPTH.get() + 1);
    }

    /** 1.20.1 ItemStack#getTooltipLines 的 Mixin 在返回时调用。 */
    public static void endTooltip() {
        int depth = TOOLTIP_DEPTH.get() - 1;
        if (depth <= 0) {
            TOOLTIP_DEPTH.remove();
        } else {
            TOOLTIP_DEPTH.set(depth);
        }
    }

    private static boolean hidingTooltipModifiers() {
        return TOOLTIP_DEPTH.get() > 0;
    }

    /** 在所有已注册属性上重建当前版本 tcclib 实际会生成的确定性 UUID。 */
    private static Set<UUID> hiddenUuids() {
        Set<UUID> cached = hiddenUuidCache;
        if (cached != null) {
            return cached;
        }
        Set<UUID> built = new HashSet<>();
        for (String variant : FULL_ATTRIBUTE_VARIANTS) {
            for (Attribute attribute : ForgeRegistries.ATTRIBUTES.getValues()) {
                ResourceLocation attributeId = ForgeRegistries.ATTRIBUTES.getKey(attribute);
                if (attributeId == null) {
                    continue;
                }
                String logicalKey = "tcclib:mod/" + GROUP + "/" + INDEX + "/" + variant
                        + "/" + KEY_PREFIX + attributeId;
                built.add(UUID.nameUUIDFromBytes(logicalKey.getBytes(StandardCharsets.UTF_8)));
            }
        }
        Set<UUID> frozen = Set.copyOf(built);
        hiddenUuidCache = frozen;
        return frozen;
    }

    /**
     * 在 tcclib 的正常优先级处理器添加完原生 modifier 之后运行。只有 tooltip 调用栈内才移除；
     * 普通属性查询、攻击伤害结算、实体属性同步均拿到完整结果。
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onItemAttributes(ItemAttributeModifierEvent event) {
        if (!hidingTooltipModifiers() || event.getSlotType() != EquipmentSlot.MAINHAND) {
            return;
        }
        ItemStack stack = event.getItemStack();
        if (stack.isEmpty()) {
            return;
        }
        Set<UUID> hidden = hiddenUuids();
        java.util.List<AttributeModifier> doomed = new java.util.ArrayList<>();
        for (java.util.Map.Entry<Attribute, AttributeModifier> entry : event.getModifiers().entries()) {
            if (hidden.contains(entry.getValue().getId())) {
                doomed.add(entry.getValue());
            }
        }
        if (doomed.isEmpty()) {
            return;
        }
        for (java.util.Map.Entry<Attribute, AttributeModifier> entry
                : new java.util.ArrayList<>(event.getModifiers().entries())) {
            if (doomed.contains(entry.getValue())) {
                event.removeModifier(entry.getKey(), entry.getValue());
            }
        }
    }
}
