package com.xlxyvergil.xlvergilbaubles.event;

import net.neoforged.neoforge.common.NeoForge;
import net.minecraft.world.entity.ai.attributes.Attribute;
import com.tacz.guns.api.event.common.EntityHurtByGunEvent;
import com.xlxyvergil.xlvergilbaubles.items.KongbaiZhijian;
import com.xlxyvergil.tcclib.compat.maid.MaidCompat;

import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.LogicalSide;

/**
 * 空白之键的「出手即对齐」接线（旧 {@code DerivedAttributeEventHandler} 两个 Kongbai 处理器的等价实现）。
 *
 * <p><b>为什么不放进 {@link XlvbRefreshEvents}</b>：那边处理的是「派生饰品重算」，冲销点在 tick 末；
 * 这里处理的是「联动规则的源属性当前值对齐」，必须在伤害结算<b>之前、同一刻</b>生效，
 * 否则这一击会用旧倍率结算。两者语义与时序都不同，分文件更不容易被后来者合并错。</p>
 *
 * <p><b>节流</b>：不按 tick 去重，也不用快照比对——{@link KongbaiZhijian#recalculate} 只遍历
 * 规则表（默认几条），写入走 {@code AttributeHelper#applyModifier} 的「(amount, operation) 相同即跳过」，
 * 值没变就只是几次属性读，不触发属性重算、不产生网络同步。旧工程同样在每次出手无条件跑一遍，
 * 实测口径一致，所以这里保持「值真的变了才写」而不是「每 tick 最多一次」——
 * 后者会让同一 tick 内先出手后喝药的情形读到过期倍率。</p>
 *
 * <p><b>优先级</b>：两个处理器都是 NORMAL，与旧工程的默认优先级一致；
 * 枪械 Pre 上的 HIGH（虚数转换）与 LOW（枪伤加成）都排在它之后，近战 LivingHurt 的
 * HIGH（虚数伤害观察）也排在它之前，所以这一层不会改变任何现有的伤害流水线次序。</p>
 */
public final class XlvbKongbaiSyncEvents {

    private XlvbKongbaiSyncEvents() {
    }

    /** 近战 / 直接伤害：旧 {@code onLivingHurtKongbaiRecalc}。 */
    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onLivingHurt(LivingIncomingDamageEvent event) {
        LivingEntity target = event.getEntity();
        if (target == null || target.level().isClientSide) {
            return;
        }
        if (event.getSource().getEntity() instanceof LivingEntity attacker
                && !attacker.level().isClientSide
                && MaidCompat.isPlayerOrMaid(attacker)) {
            KongbaiZhijian.recalculate(attacker);
        }
    }

    /** 枪械命中：旧 {@code onGunHurtKongbaiRecalc}（{@code EntityHurtByGunEvent.Pre}）。 */
    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onGunHurt(EntityHurtByGunEvent.Pre event) {
        if (event.getLogicalSide() != LogicalSide.SERVER) {
            return;
        }
        LivingEntity attacker = event.getAttacker();
        if (attacker == null || attacker.level().isClientSide || !MaidCompat.isPlayerOrMaid(attacker)) {
            return;
        }
        KongbaiZhijian.recalculate(attacker);
    }
}
