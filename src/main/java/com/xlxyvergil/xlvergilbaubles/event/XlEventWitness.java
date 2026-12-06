package com.xlxyvergil.xlvergilbaubles.event;

import javax.annotation.Nullable;

import com.xlxyvergil.xlvergilbaubles.altar.ItemReq;
import com.xlxyvergil.xlvergilbaubles.items.EventCharm;
import com.xlxyvergil.xlvergilbaubles.variant.XlEventCondition;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;

/**
 * 事件饰品的「首杀记录」。
 *
 * <p>事件饰品本身不带 {@code eventCond}，第一次真正计数时由本类把<b>那一次事件的条件</b>
 * 写进饰品自己的 NBT 键 {@code eventCond}；之后 {@link com.xlxyvergil.xlvergilbaubles.variant.XlEventVariantDefinition#effectiveCondition}
 * 会优先读这个键，于是这枚饰品的后续计数就只认记录下来的那套限定 —— 也就是玩家常说的
 * 「首杀限定，后面只按限定计数」。</p>
 *
 * <p>写进去的内容与配方 {@code eventCond} 的 JSON 结构完全一致（{@link XlEventCondition#fromNbt}），
 * 因此配方照旧用 {@code nbt} 子集匹配即可；但匹配不能按等值比 —— 记录的是「实测值」（例如
 * 距离 137.2、高度 63.0、目标僵尸），配方写的是「门槛」（距离 ≥100、高度 ≥200、目标亡灵类），
 * 所以要按 {@link #satisfies} 的满足关系判定。</p>
 *
 * <p><b>记录范围</b>：目标、维度、枪械类型、距离、高度、击杀者/受击者的效果与生命值 ——
 * 只记本次事件真实提供得了的项，记不到的键就不写（配方若要求该键则判不满足）。
 * 一旦写下，这枚饰品就「定型」了：之后的计数只在这个语境里累加，想要别的语境就再买一枚。</p>
 */
public final class XlEventWitness {

    /** 饰品 NBT 上的条件键，与配方 {@code eventCond} 同名同构。 */
    public static final String TAG_EVENT_COND = "eventCond";
    /** 记下来的 {@code mob_type:} 归类（不需要玩家理解，配方比对时才用）。 */
    private static final String TAG_MOB_TYPE = "mobType";

    private static final String TARGET_ENTITY = "entity:";
    private static final String TARGET_MOB_TYPE = "mob_type:";

    private XlEventWitness() {
    }

    /**
     * 生成一次击杀事件的快照。
     *
     * @param attacker 击杀者；{@code null} 表示没有直接击杀者（此时不记距离/击杀者侧）
     * @param victim   被击杀者
     * @param gunType  本次击杀所用枪械类型；{@code null} 表示不是枪杀
     */
    public static CompoundTag ofKill(@Nullable LivingEntity attacker, LivingEntity victim,
                                     @Nullable String gunType) {
        CompoundTag tag = new CompoundTag();
        ResourceLocation victimId = BuiltInRegistries.ENTITY_TYPE.getKey(victim.getType());
        if (victimId != null) {
            tag.putString("target", TARGET_ENTITY + victimId);
        }
        // 配方既可能写 entity: 也可能写 mob_type:，两个都记，比较时按需取
        String mobType = XlvbEventCurioEvents.mobTypeOf(victim);
        if (mobType != null) {
            tag.putString(TAG_MOB_TYPE, mobType);
        }
        tag.putString("dimension", victim.level().dimension().location().toString());
        if (gunType != null && !gunType.isBlank()) {
            ListTag gunTypes = new ListTag();
            gunTypes.add(StringTag.valueOf(gunType));
            tag.put("gunTypes", gunTypes);
        }
        if (attacker != null) {
            double distance = round(attacker.distanceTo(victim));
            if (distance > 0.0D) {
                tag.put("distance", bounds(distance));
            }
            // 高度看事件发生的位置：击杀事件里就是被击杀者的 y（与 XlEventCondition#matches 一致）
            tag.put("height", bounds(round(victim.getY())));
            tag.put("attacker", sideOf(attacker));
        }
        tag.put("victim", sideOf(victim));
        return tag;
    }

    /**
     * 生成一次维度访问事件的快照：只记维度。
     *
     * <p>{@code dimension_visit} 饰品没有别的语境，第一次记录就够。</p>
     */
    public static CompoundTag ofDimension(String dimension) {
        CompoundTag tag = new CompoundTag();
        tag.putString("dimension", dimension);
        return tag;
    }

    /**
     * 记录是否满足配方要求。
     *
     * @param required 配方 {@code eventCond} 的 NBT
     * @param actual   饰品上记录下来的 {@code eventCond}；{@code null} 视为空
     */
    public static boolean satisfies(@Nullable CompoundTag required, @Nullable CompoundTag actual) {
        if (required == null || required.isEmpty()) {
            return true;
        }
        XlEventCondition need = XlEventCondition.fromNbt(required);
        XlEventCondition got = actual == null ? XlEventCondition.EMPTY : XlEventCondition.fromNbt(actual);
        String witnessedMobType = actual != null && actual.contains(TAG_MOB_TYPE, Tag.TAG_STRING)
                ? actual.getString(TAG_MOB_TYPE) : null;
        return satisfies(need, got, witnessedMobType);
    }

    /** 条件之间的满足关系：记录值落在配方门槛之内即算数。 */
    private static boolean satisfies(XlEventCondition need, XlEventCondition got,
                                     @Nullable String witnessedMobType) {
        if (!need.gunTypes().isEmpty()) {
            if (got.gunTypes().isEmpty()) {
                return false;
            }
            for (String gun : got.gunTypes()) {
                if (!need.gunTypes().contains(gun)) {
                    return false;
                }
            }
        }
        if (need.target() != null && !targetSatisfies(need.target(), got.target(), witnessedMobType)) {
            return false;
        }
        if (need.dimension() != null && !need.dimension().equals(got.dimension())) {
            return false;
        }
        if (need.minDistance() > 0.0D && got.minDistance() < need.minDistance()) {
            return false;
        }
        if (need.maxDistance() > 0.0D
                && (got.minDistance() <= 0.0D || got.minDistance() > need.maxDistance())) {
            return false;
        }
        if (need.minHeight() > 0.0D && got.minHeight() < need.minHeight()) {
            return false;
        }
        if (need.maxHeight() > 0.0D
                && (got.minHeight() <= 0.0D || got.minHeight() > need.maxHeight())) {
            return false;
        }
        return sideSatisfies(need.attacker(), got.attacker())
                && sideSatisfies(need.victim(), got.victim());
    }

    /** 目标匹配：{@code entity:} 比精确 id，{@code mob_type:} 比记录下来的归类。 */
    private static boolean targetSatisfies(@Nullable String required, @Nullable String witnessed,
                                           @Nullable String witnessedMobType) {
        if (required == null) {
            return true;
        }
        if (required.equals(witnessed)) {
            return true;
        }
        return witnessedMobType != null
                && required.equals(TARGET_MOB_TYPE + witnessedMobType);
    }

    private static boolean sideSatisfies(@Nullable XlEventCondition.Side need,
                                         @Nullable XlEventCondition.Side got) {
        if (need == null) {
            return true;
        }
        if (got == null) {
            return false;
        }
        for (ResourceLocation effect : need.effects()) {
            if (!got.effects().contains(effect)) {
                return false;
            }
        }
        if (need.positiveMin() > 0 && got.positiveMin() < need.positiveMin()) {
            return false;
        }
        if (need.negativeMin() > 0 && got.negativeMin() < need.negativeMin()) {
            return false;
        }
        if (need.healthMax() > 0.0D
                && (got.healthMax() <= 0.0D || got.healthMax() > need.healthMax())) {
            return false;
        }
        if (need.healthMin() > 0.0D
                && (got.healthMin() <= 0.0D || got.healthMin() < need.healthMin())) {
            return false;
        }
        return flag(need.sneaking(), got.sneaking())
                && flag(need.mounted(), got.mounted())
                && flag(need.airborne(), got.airborne())
                && flag(need.inWater(), got.inWater())
                && flag(need.inRain(), got.inRain())
                && flag(need.fullHealth(), got.fullHealth());
    }

    private static boolean flag(@Nullable Boolean need, @Nullable Boolean got) {
        return need == null || need.equals(got);
    }

    /** 实体侧快照：效果、最大生命、当前生命。移动状态不记（记了会把饰品锁死在某个姿态上）。 */
    private static CompoundTag sideOf(LivingEntity entity) {
        CompoundTag tag = new CompoundTag();
        ListTag effects = new ListTag();
        for (MobEffectInstance instance : entity.getActiveEffects()) {
            ResourceLocation id = BuiltInRegistries.MOB_EFFECT.getKey(instance.getEffect().value());
            if (id != null) {
                effects.add(StringTag.valueOf(id.toString()));
            }
        }
        if (!effects.isEmpty()) {
            tag.put("effects", effects);
        }
        tag.putFloat("healthMax", entity.getMaxHealth());
        tag.putFloat("healthMin", entity.getHealth());
        return tag;
    }

    private static CompoundTag bounds(double value) {
        CompoundTag tag = new CompoundTag();
        tag.put("min", FloatTag.valueOf((float) value));
        return tag;
    }

    private static double round(double value) {
        return Math.round(value * 10.0D) / 10.0D;
    }

    // ---------------------------------------------------------------- 人类可读描述

    /**
     * 把一段条件 NBT 说成玩家能看懂的话，例如「枪械：狙击枪、目标：末影龙、距离≥100」。
     *
     * <p>祭坛诊断用它替代直接打印 {@code eventCond={...}} 原始 SNBT。</p>
     */
    public static Component describe(@Nullable CompoundTag cond) {
        if (cond == null || cond.isEmpty()) {
            return Component.translatable("message.xlvergilbaubles.cond.none");
        }
        MutableComponent out = Component.empty();
        ListTag guns = cond.getList("gunTypes", Tag.TAG_STRING);
        if (!guns.isEmpty()) {
            MutableComponent list = Component.empty();
            for (int i = 0; i < guns.size(); i++) {
                if (i > 0) {
                    list.append(" / ");
                }
                list.append(EventCharm.gunTypeName(guns.getString(i)));
            }
            part(out, Component.translatable("message.xlvergilbaubles.cond.guns", list));
        }
        String target = cond.getString("target");
        if (!target.isEmpty()) {
            part(out, Component.translatable("message.xlvergilbaubles.cond.target",
                    EventCharm.targetName(target)));
        }
        String dimension = cond.getString("dimension");
        if (!dimension.isEmpty()) {
            ResourceLocation id = ResourceLocation.tryParse(dimension);
            part(out, Component.translatable("message.xlvergilbaubles.cond.dimension",
                    id == null ? Component.literal(dimension) : EventCharm.dimensionName(id)));
        }
        double distance = numOf(cond.getCompound("distance"), "min");
        if (distance > 0.0D) {
            part(out, Component.translatable("message.xlvergilbaubles.cond.distance", number(distance)));
        }
        double height = numOf(cond.getCompound("height"), "min");
        if (height > 0.0D) {
            part(out, Component.translatable("message.xlvergilbaubles.cond.height", number(height)));
        }
        CompoundTag victim = cond.getCompound("victim");
        double victimHealth = numOf(victim, "healthMax");
        if (victimHealth > 0.0D) {
            part(out, Component.translatable("message.xlvergilbaubles.cond.victim_health", number(victimHealth)));
        }
        CompoundTag attacker = cond.getCompound("attacker");
        double attackerHealth = numOf(attacker, "healthMin");
        if (attackerHealth > 0.0D) {
            part(out, Component.translatable("message.xlvergilbaubles.cond.attacker_health", number(attackerHealth)));
        }
        MutableComponent effects = effectsOf(attacker, victim);
        if (effects != null) {
            part(out, Component.translatable("message.xlvergilbaubles.cond.effects", effects));
        }
        return out.getString().isEmpty()
                ? Component.translatable("message.xlvergilbaubles.cond.other")
                : out;
    }

    private static void part(MutableComponent out, Component part) {
        if (part.getString().isEmpty()) {
            return;
        }
        if (out.getString().length() > 0) {
            out.append("、");
        }
        out.append(part);
    }

    private static double numOf(CompoundTag box, String key) {
        return ItemReq.numericValue(box.get(key));
    }

    private static Component number(double value) {
        return Component.literal(value == Math.rint(value)
                ? String.valueOf((long) value)
                : String.valueOf(value));
    }

    @Nullable
    private static MutableComponent effectsOf(CompoundTag attacker, CompoundTag victim) {
        MutableComponent out = Component.empty();
        appendEffects(out, attacker.getList("effects", Tag.TAG_STRING));
        appendEffects(out, victim.getList("effects", Tag.TAG_STRING));
        return out.getString().isEmpty() ? null : out;
    }

    private static void appendEffects(MutableComponent out, ListTag effects) {
        for (int i = 0; i < effects.size(); i++) {
            ResourceLocation id = ResourceLocation.tryParse(effects.getString(i));
            if (id == null) {
                continue;
            }
            if (out.getString().length() > 0) {
                out.append("/");
            }
            out.append(Component.translatable("effect." + id.getNamespace() + "." + id.getPath()));
        }
    }
}
