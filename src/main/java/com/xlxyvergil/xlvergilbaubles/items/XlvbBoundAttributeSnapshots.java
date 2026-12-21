package com.xlxyvergil.xlvergilbaubles.items;

import javax.annotation.Nullable;

import com.xlxyvergil.tcclib.util.ItemNbtHelper;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/**
 * xlvb 所有「由玩家其它属性换算的安装件属性」的统一快照入口。
 *
 * <p>这些数值不是配置常量：格里修（格蕾修）的幸运由虚数抗性换算；华的浮生护甲/韧性由虚数抗性换算；
 * 伊默尔 T2/T3 的攻伤与生命偷取由虚数抗性换算；千劫的最大生命由虚数抗性换算；千界一乘的暴击率/暴击伤害
 * 由幸运换算。它们<b>只在安装/重装时读取改装件所绑定玩家</b>的当前属性，换算后写进改装件根 NBT，
 * 随后全部走原生物品属性通道，不再按当前持有者实时重算。工具显示也读取同一份快照。</p>
 */
public final class XlvbBoundAttributeSnapshots {

    public static final String TAG_PREFIX = "xlvb_bound_";
    public static final String TAG_LUCK = TAG_PREFIX + "luck";
    public static final String TAG_ARMOR_RATIO = TAG_PREFIX + "armor_ratio";
    public static final String TAG_ATTACK_DAMAGE = TAG_PREFIX + "attack_damage";
    public static final String TAG_LIFE_STEAL = TAG_PREFIX + "life_steal";
    public static final String TAG_MAX_HEALTH = TAG_PREFIX + "max_health";
    public static final String TAG_CRIT_CHANCE = TAG_PREFIX + "crit_chance";
    public static final String TAG_CRIT_DAMAGE = TAG_PREFIX + "crit_damage";
    public static final String TAG_INPUT_RESISTANCE = TAG_PREFIX + "input_resistance";
    public static final String TAG_INPUT_ARMOR = TAG_PREFIX + "input_armor";
    public static final String TAG_INPUT_LUCK = TAG_PREFIX + "input_luck";
    public static final String TAG_INPUT_ATTACK_DAMAGE = TAG_PREFIX + "input_attack_damage";
    public static final String TAG_INPUT_MAX_HEALTH = TAG_PREFIX + "input_max_health";

    private XlvbBoundAttributeSnapshots() {
    }

    /** 该改装件是否有安装时换算的属性快照。 */
    public static boolean hasDynamicAttributes(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        return stack.getItem() instanceof Griseo
                || stack.getItem() instanceof Imer
                || stack.getItem() instanceof Kalpas
                || stack.getItem() instanceof QianjieYicheng
                || stack.getItem() instanceof Yuduchen
                || stack.getItem() instanceof DizangYuhun
                || stack.getItem() instanceof HeavenFireJudgment
                || stack.getItem() instanceof HeiyuanBaihua
                || stack.getItem() instanceof PadoPhilipis
                || stack.getItem() instanceof Su
                || stack.getItem() instanceof WangshiDeHuanmeng
                || stack.getItem() instanceof WangshiDeSheying
                || stack.getItem() instanceof WanwuXiumian
                || stack.getItem() instanceof XukongWancang
                || stack.getItem() instanceof ZhenWo
                || (stack.getItem() instanceof Hua && Hua.usesBoundResistanceSnapshot(stack));
    }

    /** 安装/重装完成后调用：按改装件自己的绑定玩家当前属性重新换算并覆盖全部快照字段。 */
    public static void capture(ItemStack installedMod, @Nullable LivingEntity boundOwner) {
        if (installedMod == null || installedMod.isEmpty() || boundOwner == null) {
            return;
        }
        // 通用输入快照：供属性换算与战斗触发效果/tooltip 共用，避免各类再去读当前持有者。
        putDouble(installedMod, TAG_INPUT_RESISTANCE,
                Math.max(0.0D, boundOwner.getAttributeValue(com.xlxyvergil.xlvergilbaubles.attribute.XlAttributes.imaginaryDamageResistance())));
        putDouble(installedMod, TAG_INPUT_ARMOR,
                Math.max(0.0D, boundOwner.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR)));
        putDouble(installedMod, TAG_INPUT_LUCK,
                Math.max(0.0D, boundOwner.getAttributeValue(com.xlxyvergil.tcclib.util.AttributeHelper.LUCK)));
        putDouble(installedMod, TAG_INPUT_ATTACK_DAMAGE,
                boundOwner.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE));
        putDouble(installedMod, TAG_INPUT_MAX_HEALTH,
                boundOwner.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH));
        if (installedMod.getItem() instanceof Griseo) {
            Griseo.captureBoundLuck(installedMod, boundOwner);
        } else if (installedMod.getItem() instanceof Imer) {
            Imer.captureBoundModifiers(installedMod, boundOwner);
        } else if (installedMod.getItem() instanceof Kalpas) {
            Kalpas.captureBoundHealth(installedMod, boundOwner);
        } else if (installedMod.getItem() instanceof QianjieYicheng) {
            QianjieYicheng.captureBoundCrit(installedMod, boundOwner);
        } else if (installedMod.getItem() instanceof Hua && Hua.usesBoundResistanceSnapshot(installedMod)) {
            Hua.captureBoundArmorRatio(installedMod, boundOwner);
        }
    }

    public static void putDouble(ItemStack stack, String key, double value) {
        ItemNbtHelper.updateTag(stack, tag -> tag.putDouble(key, value));
    }

    public static void putInt(ItemStack stack, String key, int value) {
        ItemNbtHelper.updateTag(stack, tag -> tag.putInt(key, value));
    }

    public static double getDouble(ItemStack stack, String key) {
        CompoundTag tag = stack == null || stack.isEmpty() ? null : ItemNbtHelper.getTag(stack);
        return tag == null ? 0.0D : tag.getDouble(key);
    }

    public static int getInt(ItemStack stack, String key) {
        CompoundTag tag = stack == null || stack.isEmpty() ? null : ItemNbtHelper.getTag(stack);
        return tag == null ? 0 : tag.getInt(key);
    }

    public static double inputResistance(ItemStack stack) {
        return getDouble(stack, TAG_INPUT_RESISTANCE);
    }

    public static double inputArmor(ItemStack stack) {
        return getDouble(stack, TAG_INPUT_ARMOR);
    }

    public static double inputLuck(ItemStack stack) {
        return getDouble(stack, TAG_INPUT_LUCK);
    }

    public static double inputAttackDamage(ItemStack stack) {
        return getDouble(stack, TAG_INPUT_ATTACK_DAMAGE);
    }

    public static double inputMaxHealth(ItemStack stack) {
        return getDouble(stack, TAG_INPUT_MAX_HEALTH);
    }

    /** 找到实体当前装备武器里指定宿主物品的已安装改装件栈（含根 NBT 快照）；找不到返回空栈。 */
    public static ItemStack findEquippedBoundStack(LivingEntity holder, Class<?> itemType) {
        if (holder == null || itemType == null) {
            return ItemStack.EMPTY;
        }
        return com.xlxyvergil.xlvergilbaubles.util.XlvbModLookup.findFirstEquippedStack(holder,
                s -> s != null && !s.isEmpty() && itemType.isInstance(s.getItem()));
    }

    public static double equippedResistance(LivingEntity holder, Class<?> itemType) {
        return inputResistance(findEquippedBoundStack(holder, itemType));
    }

    public static double equippedArmor(LivingEntity holder, Class<?> itemType) {
        return inputArmor(findEquippedBoundStack(holder, itemType));
    }

    public static double equippedLuck(LivingEntity holder, Class<?> itemType) {
        return inputLuck(findEquippedBoundStack(holder, itemType));
    }

    public static double equippedAttackDamage(LivingEntity holder, Class<?> itemType) {
        return inputAttackDamage(findEquippedBoundStack(holder, itemType));
    }
}
