package com.xlxyvergil.xlvergilbaubles.items;

import java.nio.charset.StandardCharsets;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import javax.annotation.Nullable;

import com.google.common.collect.LinkedHashMultimap;
import com.google.common.collect.Multimap;
import com.xlxyvergil.xlvlib.util.AttributeHelper;
import com.xlxyvergil.xlvlib.util.GunTypeChecker;
import com.xlxyvergil.xlvlib.util.ItemNbtHelper;
import com.xlxyvergil.xlvlib.variant.plain.ItemVariantDefinition;
import com.xlxyvergil.xlvlib.weapon.api.ModifierContext;
import com.xlxyvergil.xlvlib.weapon.api.ModifierSink;
import com.xlxyvergil.xlvlib.weapon.api.VariantBehavior;
import com.xlxyvergil.xlvlib.weapon.api.WeaponModItem;
import com.xlxyvergil.xlvlib.weapon.api.WeaponModProfile;
import com.xlxyvergil.xlvlib.weapon.api.WeaponRestriction;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.client.LibClientTooltip;
import com.xlxyvergil.xlvergilbaubles.client.TooltipBuilder;
import com.xlxyvergil.xlvergilbaubles.util.XlvbModLookup;

import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.fml.DistExecutor;

/**
 * xlvb 逐火之蛾 / 神之键 26 个系列的行为基类。
 *
 * <p>本类实现 XLVLib 的 {@link VariantBehavior}，按变体 id 注册到行为表，<b>不是 Item / {@link WeaponModItem}</b>；
 * 通用载体物品由 {@code XlItems} 注册的 {@link WeaponModItem}（{@code flame_moth} / {@code divine_key} /
 * {@code event_record}）承担。安装件只安装进武器 {@code xlvlib_mods}，属性分两条通道：</p>
 * <ul>
 *   <li><b>原生物品属性通道</b>：不依赖使用者的固定属性由子类覆写 {@link #collectNativeModifiers}，
 *       XLVLib 从实际安装件收集并施加，面板展示同源。</li>
 *   <li><b>主手切换瞬态通道</b>：依赖使用者当时属性换算的动态属性由子类覆写
 *       {@link #declareVariantModifiers}；{@code XlvbRefreshEvents} 只在主手切换后的刷新时刻调用一次，
 *       经 {@link #declaredEffects} 在实体此刻的属性上收集，再由 {@link #applyDeclaredEffects} 以固定 UUID
 *       写成 transient 修饰符。切手/卸载时由 {@link #removeVariantModifiers} 摘除；持有期间不追踪变化，
 *       也不把任何换算结果写入改装件 NBT。</li>
 * </ul>
 */
public class XlBoundModItem implements VariantBehavior {

    private final java.util.Set<ResourceLocation> variantIds;

    public XlBoundModItem(String... allowedVariantIds) {
        java.util.Set<ResourceLocation> ids = new java.util.HashSet<>();
        for (String id : allowedVariantIds) {
            ResourceLocation parsed = ResourceLocation.tryParse(Xlvergilbaubles.MODID + ":" + id);
            if (parsed == null) {
                throw new IllegalArgumentException("Invalid xlvb variant: " + id);
            }
            ids.add(parsed);
        }
        this.variantIds = java.util.Set.copyOf(ids);
    }

    public final java.util.Set<ResourceLocation> variantIds() {
        return variantIds;
    }

    public final boolean isOwnVariant(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !(stack.getItem() instanceof WeaponModItem)) {
            return false;
        }
        return this.variantIds.contains(com.xlxyvergil.xlvlib.weapon.WeaponModNbt.readVariantId(stack));
    }

    public static boolean matchesAny(ItemStack stack, String... paths) {
        if (stack == null || stack.isEmpty() || !(stack.getItem() instanceof WeaponModItem)) {
            return false;
        }
        ResourceLocation id = com.xlxyvergil.xlvlib.weapon.WeaponModNbt.readVariantId(stack);
        if (id == null || !Xlvergilbaubles.MODID.equals(id.getNamespace())) {
            return false;
        }
        for (String path : paths) {
            if (path.equals(id.getPath())) {
                return true;
            }
        }
        return false;
    }

    @Nullable
    public static ItemVariantDefinition definitionOf(@Nullable ItemStack stack) {
        return WeaponModItem.definitionOf(stack);
    }

    // ================================================================== 属性声明通道

    /** 按当前物品栈的变体转调 {@link #declareVariantModifiers}。 */
    protected void declareModifiers(LivingEntity entity, ItemStack stack) {
        ItemVariantDefinition def = WeaponModItem.definitionOf(stack);
        if (def == null) {
            return;
        }
        declareVariantModifiers(entity, stack, def);
    }

    /** 子类覆写点：用 {@code AttributeHelper.applyModifier} 声明本档动态属性，仅在收集模式内执行。 */
    protected void declareVariantModifiers(LivingEntity entity, ItemStack stack, ItemVariantDefinition definition) {
    }

    /** 卸载/切手时移除本类挂过的全部属性（含原生物品 UUID 与 transient 动态 UUID）。 */
    public void removeModifiers(LivingEntity entity) {
        removeVariantModifiers(entity);
    }

    /** 子类覆写点：与 declareVariantModifiers 成对清除修饰符。 */
    protected void removeVariantModifiers(LivingEntity entity) {
    }

    /** 主手持有期间的周期功能逻辑（补弹、续药水效果等）；不得在此重算动态属性。 */
    public void tickWeaponMod(LivingEntity entity, ItemStack stack) {
    }

    /**
     * 功能型周期/激活逻辑是否也允许由副手武器承载。默认仅主手；
     * 只有明确白名单的宿主覆写为 {@code true}。原生属性声明始终只读主手，不受此开关影响。
     */
    public boolean supportsOffhandFunction() {
        return false;
    }

    /** 副手白名单功能件每 tick 的独立入口；默认不执行任何效果。原生属性永远不走这里。 */
    public void tickOffhandWeaponMod(LivingEntity entity, ItemStack stack) {
    }

    /** 副手白名单功能件离手/被替换时的清理钩子；默认无清理需求。 */
    public void onOffhandWeaponModDeactivated(LivingEntity entity) {
    }

    /** 刚成为主手生效件时的一次性功能逻辑（如补发一次增益）；在动态属性施加之后调用。 */
    public void onWeaponModActivated(LivingEntity entity, ItemStack stack) {
    }

    public final Multimap<Attribute, AttributeModifier> declaredEffects(LivingEntity entity, ItemStack stack) {
        if (entity == null || stack.isEmpty()) {
            return LinkedHashMultimap.create();
        }
        DeclarationCache cache = DECLARATION_CACHE.get();
        if (cache.entity != entity || cache.tick != entity.tickCount) {
            cache.entity = entity;
            cache.tick = entity.tickCount;
            cache.byStack.clear();
        }
        Multimap<Attribute, AttributeModifier> cached = cache.byStack.get(stack);
        if (cached != null) {
            return cached;
        }
        Multimap<Attribute, AttributeModifier> declared =
                AttributeHelper.collectDeclarations(() -> declareModifiers(entity, stack));
        cache.byStack.put(stack, declared);
        return declared;
    }

    public final void applyDeclaredEffects(LivingEntity entity, ItemStack stack) {
        if (entity == null) {
            return;
        }
        Multimap<Attribute, AttributeModifier> declared = declaredEffects(entity, stack);
        for (Map.Entry<Attribute, AttributeModifier> entry : declared.entries()) {
            applyIfChanged(entity, entry.getKey(), entry.getValue());
        }
    }

    private static boolean applyIfChanged(LivingEntity entity, Attribute attribute, AttributeModifier modifier) {
        AttributeInstance instance = entity.getAttributes().getInstance(attribute);
        if (instance == null) {
            return false;
        }
        AttributeModifier existing = instance.getModifier(modifier.getId());
        if (existing != null
                && existing.getAmount() == modifier.getAmount()
                && existing.getOperation() == modifier.getOperation()) {
            return true;
        }
        if (existing != null) {
            instance.removeModifier(modifier.getId());
        }
        instance.addTransientModifier(modifier);
        return true;
    }

    public static void invalidateDeclarationCache(LivingEntity entity) {
        if (entity == null) {
            return;
        }
        DeclarationCache cache = DECLARATION_CACHE.get();
        if (cache.entity == entity) {
            cache.entity = null;
            cache.tick = Integer.MIN_VALUE;
            cache.byStack.clear();
        }
    }

    private static final ThreadLocal<DeclarationCache> DECLARATION_CACHE =
            ThreadLocal.withInitial(DeclarationCache::new);

    private static final class DeclarationCache {
        private LivingEntity entity;
        private int tick = Integer.MIN_VALUE;
        private final Map<ItemStack, Multimap<Attribute, AttributeModifier>> byStack = new IdentityHashMap<>();
    }

    // ================================================================== 枪型限制（安装准入时由 xlvlib 使用）

    public boolean matchesRestriction(LivingEntity entity) {
        List<String> restriction = getWeaponTypeRestriction();
        if (restriction == null || restriction.isEmpty()) {
            return true;
        }
        if (restriction.size() == 1 && "melee".equals(restriction.get(0))) {
            return GunTypeChecker.isHoldingMeleeWeapon(entity);
        }
        if (restriction.equals(GunTypeChecker.ALL_GUN_TYPES_LIST)) {
            return GunTypeChecker.isHoldingAnyGun(entity);
        }
        return GunTypeChecker.isHoldingConfiguredGunTypes(entity, restriction);
    }

    protected boolean matchesRestrictionEitherHand(LivingEntity entity) {
        List<String> restriction = getWeaponTypeRestriction();
        if (restriction == null || restriction.isEmpty()) {
            return true;
        }
        if (restriction.size() == 1 && "melee".equals(restriction.get(0))) {
            return GunTypeChecker.isHoldingMeleeWeaponEitherHand(entity);
        }
        if (restriction.equals(GunTypeChecker.ALL_GUN_TYPES_LIST)) {
            return GunTypeChecker.isHoldingValidGunTypeEitherHand(entity, GunTypeChecker.ALL_GUN_TYPES);
        }
        return GunTypeChecker.isHoldingConfiguredGunTypesEitherHand(entity, restriction);
    }

    @Nullable
    public List<String> getWeaponTypeRestriction() {
        return null;
    }

    @Nullable
    public List<String> getWeaponTypeRestriction(ItemStack stack) {
        return getWeaponTypeRestriction();
    }

    // ================================================================== 常驻属性：交给 xlvlib 原生通道

    /**
     * 向 xlvlib 输出该变体的<b>常驻、可静态确定的属性</b>（与原 TCC 属性件同一通道）：
     * {@code WeaponModAttributeHandler} 会在主手物品属性事件里施加，{@code WeaponModStats} 用同一份
     * 原生收集结果统一显示在改装页属性栏，不再由 xlvb 自己写第二份面板数据。
     *
     * <p>依赖使用者当前属性换算的动态部分不进入这里，而由 {@link #declareVariantModifiers} 在主手切换后的
     * 刷新时刻声明为 transient 修饰符。每个宿主按变体覆写本方法。</p>
     */
    protected void collectNativeModifiers(ItemStack self, ItemVariantDefinition definition, ModifierSink sink) {
    }

    @Override
    public void collectModifiers(ItemStack self, ItemVariantDefinition def, WeaponModProfile profile,
                                    ModifierContext ctx, ModifierSink sink) {
        collectNativeModifiers(self, def, sink);
    }

    // ================================================================== tooltip 与共用工具

    @Override
    public void appendTooltip(ItemStack stack, @Nullable Level level, List<Component> tooltip,
                              TooltipFlag flag, ItemVariantDefinition definition) {
        com.xlxyvergil.xlvlib.weapon.api.WeaponModDefaultData.appendTooltip(stack, definition, tooltip);
        if (level != null && level.isClientSide()) {
            DistExecutor.unsafeRunForDist(
                    () -> () -> {
                        LibClientTooltip.extraLines(stack, TooltipBuilder.of(stack, tooltip));
                        return null;
                    },
                    () -> () -> null);
        }
    }

    public static MutableComponent formatModifierTooltip(double value, String valueFormat, Component attrName) {
        String formatted = String.format(valueFormat, value >= 0 ? value : -value);
        String key = value >= 0 ? "tooltip.xlvlib.modifier.plus" : "tooltip.xlvlib.modifier.take";
        return Component.translatable(key, formatted, attrName);
    }

    protected static MutableComponent effectLine(MobEffect effect, int amplifier) {
        int level = amplifier + 1;
        Component levelText = level <= 10
                ? Component.translatable("enchantment.level." + level)
                : Component.literal(String.valueOf(level));
        return Component.translatable(effect.getDescriptionId()).append(" ").append(levelText);
    }

    /** 当前主手武器上安装的这一件（副本）；未安装/未持有返回 EMPTY。 */
    protected ItemStack findWornStack(LivingEntity entity) {
        return XlvbModLookup.findFirstEquippedStack(entity, this::isOwnVariant);
    }

    protected boolean isWorn(LivingEntity entity) {
        return !findWornStack(entity).isEmpty();
    }

    /** 变体 + 属性 → 稳定 UUID（RFC 4122 v3）。 */
    protected static UUID uuidFor(String variantId, Attribute attribute) {
        ResourceLocation attrId = BuiltInRegistries.ATTRIBUTE.getKey(attribute);
        String seed = Xlvergilbaubles.MODID + ":" + variantId + "|" + (attrId == null ? attribute.getDescriptionId() : attrId.toString());
        return UUID.nameUUIDFromBytes(seed.getBytes(StandardCharsets.UTF_8));
    }

}
