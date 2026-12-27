package com.xlxyvergil.xlvergilbaubles.event;

import javax.annotation.Nullable;

import com.xlxyvergil.xlvergilbaubles.altar.ItemReq;
import com.xlxyvergil.xlvergilbaubles.items.EventCharm;
import com.xlxyvergil.xlvergilbaubles.variant.XlEventCondition;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;

/**
 * 事件改装件的「出厂限定」与配方门槛的满足关系。
 *
 * <p><b>限定来自商店，不来自事件</b>：商店造货时把变体 JSON 的 {@code eventCond} 序列化写进
 * 改装件自身的 NBT 键 {@code eventCond}（见 {@code XlShopEntry#stack}），这枚改装件从买到的那一刻
 * 就只按这套限定计数。旧的「首杀快照」机制已移除 —— 不再在第一次计数时把事件上下文写进物品。</p>
 *
 * <p>物品上的 {@code eventCond} 与配方 {@code eventCond} 的 JSON 同构
 * （{@link XlEventCondition#fromNbt}），但匹配不能按等值比：配方写的是「门槛」
 * （距离 ≥100、目标亡灵类），出厂限定可能更具体（距离 ≥150、目标僵尸），
 * 所以要按 {@link #satisfies} 的满足关系判定 —— 出厂限定落在配方门槛之内即算数。</p>
 */
public final class XlEventWitness {

    /** 改装件 NBT 上的条件键，与配方 {@code eventCond} 同名同构。 */
    public static final String TAG_EVENT_COND = "eventCond";

    private XlEventWitness() {
    }

    /**
     * 出厂限定是否满足配方要求。
     *
     * @param required 配方 {@code eventCond} 的 NBT
     * @param actual   改装件出厂写入的 {@code eventCond}；{@code null} 视为空（= 不限定）
     */
    public static boolean satisfies(@Nullable CompoundTag required, @Nullable CompoundTag actual) {
        if (required == null || required.isEmpty()) {
            return true;
        }
        XlEventCondition need = XlEventCondition.fromNbt(required);
        XlEventCondition got = actual == null ? XlEventCondition.EMPTY : XlEventCondition.fromNbt(actual);
        return satisfies(need, got);
    }

    /** 条件之间的满足关系：出厂限定落在配方门槛之内即算数。 */
    private static boolean satisfies(XlEventCondition need, XlEventCondition got) {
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
        if (need.target() != null && !need.target().equals(got.target())) {
            return false;
        }
        if (need.dimension() != null && !need.dimension().equals(got.dimension())) {
            return false;
        }
        if (need.minDistance() > 0.0D && got.minDistance() < need.minDistance()) {
            return false;
        }
        if (need.maxDistance() > 0.0D
                && (got.maxDistance() <= 0.0D || got.maxDistance() > need.maxDistance())) {
            return false;
        }
        if (need.minHeight() > 0.0D && got.minHeight() < need.minHeight()) {
            return false;
        }
        if (need.maxHeight() > 0.0D
                && (got.maxHeight() <= 0.0D || got.maxHeight() > need.maxHeight())) {
            return false;
        }
        return sideSatisfies(need.attacker(), got.attacker())
                && sideSatisfies(need.victim(), got.victim());
    }

    private static boolean sideSatisfies(@Nullable XlEventCondition.Side need,
                                         @Nullable XlEventCondition.Side got) {
        if (need == null || need.isEmpty()) {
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
            out.append("；");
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
            // 走 EventCharm 的统一解析：本模组用到的效果优先读自建词条，
            // 避免整合包改写原版 effect.minecraft.* 后这里显示空白。
            out.append(com.xlxyvergil.xlvergilbaubles.items.EventCharm.effectName(id));
        }
    }
}
