package com.xlxyvergil.xlvergilbaubles.items;

import java.nio.charset.StandardCharsets;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import javax.annotation.Nullable;

import com.google.common.collect.LinkedHashMultimap;
import com.google.common.collect.Multimap;
import com.xlxyvergil.tcclib.util.AttributeHelper;
import com.xlxyvergil.tcclib.util.GunTypeChecker;
import com.xlxyvergil.tcclib.util.ItemNbtHelper;
import com.xlxyvergil.tcclib.variant.plain.ItemVariantDefinition;
import com.xlxyvergil.tcclib.weapon.api.ModifierContext;
import com.xlxyvergil.tcclib.weapon.api.ModifierSink;
import com.xlxyvergil.tcclib.weapon.api.WeaponModItem;
import com.xlxyvergil.tcclib.weapon.api.WeaponModProfile;
import com.xlxyvergil.tcclib.weapon.api.WeaponRestriction;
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
 * xlvb 武器改装件基类（逐火之蛾 / 神之键 26 个宿主共用）。
 *
 * <p>从旧 Curios 基类迁移：不再实现 {@code ICurioItem}、不再有装备槽与绑定语义，改为继承
 * tcclib 0.3.0 的 {@link WeaponModItem}。物品只安装进武器 {@code tcclib_mods}；是否生效由
 * xlvb 的主手生命周期分派器决定。</p>
 *
 * <p>各宿主既有的 {@code declareVariantModifiers} / {@code removeVariantModifiers} 原样保留：
 * 被分派器在主手激活变更时调用，经 {@link #declaredEffects} 的收集模式汇总后幂等写入实体属性。
 * 这是面向「数值随击杀/状态实时变化」的功能型改装件通道；纯静态单属性也可以覆写新的
 * {@code collectModifiers} 走原生物品属性。</p>
 */
public class XlBoundCurioItem extends WeaponModItem {

    /** 绑定归属标记（键名沿用旧 Curios 实现，数据包/需求匹配与旧存档可继续识别）。 */
    public static final String TAG_BOUND = "IsBound";
    public static final String TAG_BOUND_PLAYER = "BoundPlayer";
    public static final String TAG_BOUND_PLAYER_NAME = "BoundPlayerName";

    public XlBoundCurioItem(Properties properties, String... allowedVariantIds) {
        super(properties, allowedVariantIds);
    }

    // ================================================================== 配方绑定归属

    /**
     * 把未绑定的宿主产物绑定给触发本次配方的玩家。已经绑定（例如祭坛进化继承了目标物 NBT）时不覆盖。
     * @return 本次是否写入了绑定
     */
    public static boolean bindIfNeeded(ItemStack stack, @Nullable Player player) {
        if (player == null || stack == null || stack.isEmpty() || !(stack.getItem() instanceof XlBoundCurioItem)) {
            return false;
        }
        if (isBound(stack)) {
            return false;
        }
        String uuid = player.getStringUUID();
        String name = player.getGameProfile().getName();
        ItemNbtHelper.updateTag(stack, tag -> {
            if (tag.getBoolean(TAG_BOUND)) {
                return;
            }
            tag.putBoolean(TAG_BOUND, true);
            tag.putString(TAG_BOUND_PLAYER, uuid);
            tag.putString(TAG_BOUND_PLAYER_NAME, name);
        });
        return true;
    }

    public static boolean isBound(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        CompoundTag tag = ItemNbtHelper.getTag(stack);
        return tag != null && tag.getBoolean(TAG_BOUND);
    }

    public static String boundPlayerId(ItemStack stack) {
        CompoundTag tag = stack == null || stack.isEmpty() ? null : ItemNbtHelper.getTag(stack);
        return tag == null ? "" : tag.getString(TAG_BOUND_PLAYER);
    }

    public static String boundPlayerName(ItemStack stack) {
        CompoundTag tag = stack == null || stack.isEmpty() ? null : ItemNbtHelper.getTag(stack);
        return tag == null ? "" : tag.getString(TAG_BOUND_PLAYER_NAME);
    }

    /** 安装资格：未绑定放行；已绑定只允许归属玩家安装进武器。 */
    @Override
    public boolean canBeInstalledBy(ItemStack self, @Nullable Player player) {
        if (!isBound(self)) {
            return true;
        }
        String owner = boundPlayerId(self);
        return owner.isEmpty() || (player != null && owner.equals(player.getStringUUID()));
    }

    // ================================================================== 属性声明通道

    /** 旧入口：按当前物品栈的变体转调 {@link #declareVariantModifiers}。 */
    protected void declareModifiers(LivingEntity entity, ItemStack stack) {
        ItemVariantDefinition def = definitionOf(stack);
        if (def == null) {
            return;
        }
        declareVariantModifiers(entity, stack, def);
    }

    /** 子类覆写点：向 AttributeHelper 声明/写入本档属性。 */
    protected void declareVariantModifiers(LivingEntity entity, ItemStack stack, ItemVariantDefinition definition) {
    }

    /** 旧入口：卸载时移除本类挂过的全部属性。 */
    public void removeModifiers(LivingEntity entity) {
        removeVariantModifiers(entity);
    }

    /** 子类覆写点：与 declareVariantModifiers 成对清除修饰符。 */
    protected void removeVariantModifiers(LivingEntity entity) {
    }

    /** 声明之外的副作用（直接下发的效果等），只在真正施加时调用。 */
    protected void applySideEffects(LivingEntity entity, ItemStack stack) {
    }

    /** 主手持有期间的周期逻辑（旧 curioTick 语义）。 */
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

    /** 刚成为主手生效件时的一次性逻辑（旧 onEquip 语义；不需要绑定）。 */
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
        applySideEffects(entity, stack);
    }

    public final void refreshEffects(LivingEntity entity, ItemStack stack) {
        rebuildEffects(entity, stack);
    }

    public final void rebuildEffects(LivingEntity entity, ItemStack stack) {
        if (entity == null || stack.isEmpty()) {
            return;
        }
        removeModifiers(entity);
        applyDeclaredEffects(entity, stack);
    }

    public final void reapplyEffects(LivingEntity entity, ItemStack stack) {
        applyDeclaredEffects(entity, stack);
    }

    private static void applyIfChanged(LivingEntity entity, Attribute attribute, AttributeModifier modifier) {
        AttributeInstance instance = entity.getAttributes().getInstance(attribute);
        if (instance == null) {
            return;
        }
        AttributeModifier existing = instance.getModifier(modifier.getId());
        if (existing != null
                && existing.getAmount() == modifier.getAmount()
                && existing.getOperation() == modifier.getOperation()) {
            return;
        }
        if (existing != null) {
            instance.removeModifier(modifier.getId());
        }
        instance.addTransientModifier(modifier);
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

    /** 旧事件驱动标记，保留供宿主覆写与分派器读取。 */
    public boolean isEventDriven() {
        return false;
    }

    public boolean dependsOnOtherAttributes() {
        return false;
    }

    // ================================================================== 枪型限制（安装准入时由 tcclib 使用）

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

    /** tcclib 安装准入：把旧的「限定枪械/仅近战」列表翻译成 WeaponRestriction。 */
    @Override
    protected WeaponRestriction restrictionFor(String variantId) {
        List<String> restriction = getWeaponTypeRestriction();
        if (restriction == null || restriction.isEmpty()) {
            return WeaponRestriction.any();
        }
        if (restriction.size() == 1 && "melee".equals(restriction.get(0))) {
            return WeaponRestriction.meleeOnly();
        }
        if (restriction.equals(GunTypeChecker.ALL_GUN_TYPES_LIST)) {
            return WeaponRestriction.any();
        }
        return WeaponRestriction.gunTypes(restriction.toArray(new String[0]));
    }

    // ================================================================== 常驻属性：交给 tcclib 原生通道

    /**
     * 向 tcclib 输出该变体的<b>常驻、可静态确定的属性</b>（与原 TCC 属性件同一通道）：
     * {@code WeaponModAttributeHandler} 会在主手物品属性事件里施加，{@code WeaponModStats} 用同一份
     * 原生收集结果统一显示在改装页属性栏，不再由 xlvb 自己写第二份面板数据。
     *
     * <p>全属性成长、事件触发或依赖其它属性实时读值的部分仍留在 {@link #declareVariantModifiers}，
     * 由主手生命周期分派器施加，不进入这里的展示。每个宿主按变体覆写本方法。</p>
     */
    protected void collectNativeModifiers(ItemStack self, ItemVariantDefinition definition, ModifierSink sink) {
    }

    @Override
    protected void collectModifiers(ItemStack self, ItemVariantDefinition def, WeaponModProfile profile,
                                    ModifierContext ctx, ModifierSink sink) {
        collectNativeModifiers(self, def, sink);
    }

    // ================================================================== tooltip 与共用工具

    @Override
    protected void appendVariantTooltip(ItemStack stack, @Nullable Level level, List<Component> tooltip,
                                        TooltipFlag flag, ItemVariantDefinition definition) {
        super.appendVariantTooltip(stack, level, tooltip, flag, definition);
        if (isBound(stack)) {
            String name = boundPlayerName(stack);
            MutableComponent boundLine = name.isEmpty()
                    ? Component.translatable("tooltip.xlvergilbaubles.bound_unknown")
                    : Component.translatable("tooltip.xlvergilbaubles.bound", name);
            tooltip.add(boundLine.withStyle(ChatFormatting.RED));
        }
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
        String key = value >= 0 ? "tooltip.tcclib.modifier.plus" : "tooltip.tcclib.modifier.take";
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
        return XlvbModLookup.findFirstEquippedStack(entity, stack -> stack.getItem() == this);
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
