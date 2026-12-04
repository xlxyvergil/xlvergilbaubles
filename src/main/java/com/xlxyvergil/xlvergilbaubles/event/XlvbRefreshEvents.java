package com.xlxyvergil.xlvergilbaubles.event;

import com.xlxyvergil.tcclib.compat.maid.MaidCompat;
import com.xlxyvergil.tcclib.util.CurioEffectRefresher;
import com.xlxyvergil.tcclib.util.CurioSearchHelper;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingEquipmentChangeEvent;
import net.minecraftforge.event.entity.living.MobEffectEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import top.theillusivec4.curios.api.event.CurioChangeEvent;
import top.theillusivec4.curios.api.event.CurioEquipEvent;
import top.theillusivec4.curios.api.event.CurioUnequipEvent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

/**
 * 派生属性重算的接线层：把「底层属性被改写」的时机映射到
 * {@link CurioEffectRefresher} 的三个入口。
 *
 * <p><b>为什么需要这一层</b>：五个宿主饰品（{@code Griseo} 抗性→幸运、{@code Hua} 抗性→护甲、
 * {@code Imer} 抗性→攻伤/吸血、{@code Kalpas} 抗性→最大生命值、{@code QianjieYicheng}
 * 幸运→暴击）都是「读别的属性再写自己的修饰符」。它们的读值只在
 * {@code dependsOnOtherAttributes()} 为真、且有人显式调
 * {@link CurioEffectRefresher#refreshDerivedAttributes(LivingEntity)} 时才重算。
 * 库里另外两个入口（{@code refreshAll}）只由切枪与数据包 reload 触发，
 * 所以饰品槽变更、装备槽变更、药水效果增减这三条路径此前完全没人接线——
 * 本类就是补上它们。</p>
 *
 * <p><b>节流策略（两层，共同保证「同一实体同一 tick 最多重算一次」）</b>：</p>
 * <ol>
 *   <li><b>脏标记 + tick 末统一冲销</b>：事件处理器只把实体登记进 {@link #PENDING_REBUILD}
 *       / {@link #PENDING_DERIVED} 两个 {@link IdentityHashMap} 支撑的集合，真正的重算在
 *       {@code ServerTickEvent(END)} 一次性做。选择理由：
 *       <ul>
 *         <li>同一 tick 里装两件饰品、喝一瓶药水，只会重算一次，不需要额外去重逻辑；</li>
 *         <li>{@code MobEffectEvent.Added} 与「属性修饰符真正生效」的先后顺序在 Forge 里不作保证
 *             （必要时 {@code Added} 早于 {@code LivingEntity#addAttributeModifiers}），
 *             立刻重算会读到还没加上的修饰符，读到旧值后又被声明缓存记住。放到 tick 末再算，
 *             无论谁先谁后都读得到本 tick 结算后的最终值；</li>
 *         <li>tick 末 flush 仍然发生在同一 tick 内，玩家感知上无延迟（不需要每秒轮询）。</li>
 *       </ul>
 *   </li>
 *   <li><b>值真的变了才写</b>：重算链最终落到
 *       {@code AttributeHelper#applyModifier}，它对新旧 UUID 的 amount / operation 做相等判断，
 *       相同就直接 return（不 remove/add，不触发属性重算与客户端同步）。
 *       所以「每 tick 扫一遍」的成本只是几次属性读，不会每 tick 写属性。</li>
 * </ol>
 *
 * <p><b>为什么不在 LivingHurt / LivingDeath 上再挂一次派生重算</b>：旧工程的
 * {@code LivingDeathEvent → refreshDerivedAttributes} 是为了击杀给虚数抗性成长计数；
 * 新工程的抗性成长已舍弃（{@code ImaginaryResistanceHelper#getExtraResistanceFromProgress}
 * 恒返回 0），击杀不再改变任何派生源属性，重算没有意义。{@code LivingHurt} 上真正需要的是
 * 剑之者的「按源属性当前值对齐联动规则」——那走 {@code KongbaiZhijian#recalculate}，
 * 挂在 {@link XlvbKongbaiSyncEvents} 里（同样只在佩戴剑之者、且值真的不同时才写）。</p>
 */
public final class XlvbRefreshEvents {

    /** 需要「事件驱动饰品整体重建 + 派生重算」的实体（饰品槽 / 装备槽变化）。 */
    private static final Set<LivingEntity> PENDING_REBUILD = newIdentitySet();

    /** 只需「派生重算」的实体（药水效果增减导致底层属性变化）。 */
    private static final Set<LivingEntity> PENDING_DERIVED = newIdentitySet();

    private XlvbRefreshEvents() {
    }

    /** 用 {@link IdentityHashMap} 支撑：实体按引用去重，不依赖 {@code equals}（{@code LivingEntity} 未覆写）。 */
    private static Set<LivingEntity> newIdentitySet() {
        return Collections.newSetFromMap(new IdentityHashMap<>());
    }

    // ================================================================== 饰品槽变化

    /**
     * 饰品装/卸：旧 {@code CuriosItemEventHandler#onCurioChange} 的位置。
     *
     * <p>{@link CurioEquipEvent} / {@link CurioUnequipEvent} 是「预」事件（可以取消），
     * 而 {@link CurioChangeEvent} 是「已发生」，三个都挂是为了不依赖 Curios 内部
     * 具体在哪个钩子里发 who；同一 tick 内重复登记由集合天然去重，没有额外成本。</p>
     */
    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onCurioChange(CurioChangeEvent event) {
        markRebuild(event.getEntity());
    }

    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onCurioEquip(CurioEquipEvent event) {
        markRebuild(event.getEntity());
    }

    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onCurioUnequip(CurioUnequipEvent event) {
        markRebuild(event.getEntity());
    }

    // ================================================================== 装备槽变化

    /**
     * 主/副手与护甲槽变化：旧 {@code CuriosItemEventHandler#onLivingEquipmentChange} 的位置。
     *
     * <p>只处理玩家与女仆：这两个槽位决定「主手枪类型」（{@code Kosma} 的攻速/攻伤、
     * {@code Griseo} 的幸运看是否持近战）与护甲值（{@code Hua} 的护甲派生），
     * 其它生物不佩戴绑定饰品，跳过可省掉整条属性扫描。</p>
     */
    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onEquipmentChange(LivingEquipmentChangeEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity == null || entity.level().isClientSide || !MaidCompat.isPlayerOrMaid(entity)) {
            return;
        }
        markRebuild(entity);
    }

    // ================================================================== 药水效果增减

    /**
     * 效果被赋予（含等级提升后的重赋）：{@code ImaginaryInfectionEffect} 这类效果自带
     * 虚数抗性修饰符，效果一上身底层属性就变了。
     */
    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onEffectAdded(MobEffectEvent.Added event) {
        markDerived(event.getEntity());
    }

    /** 效果被主动移除（{@code /effect clear}、{@code LibEffectGuard} 批量移除、奶桶等）。 */
    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onEffectRemove(MobEffectEvent.Remove event) {
        markDerived(event.getEntity());
    }

    /** 效果自然到期：与移除同理，但 Forge 拆成了两个事件，两个都要挂。 */
    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onEffectExpired(MobEffectEvent.Expired event) {
        markDerived(event.getEntity());
    }

    // ================================================================== tick 末冲销

    /**
     * 冲销点：把本 tick 攒下的实体一次性重算。放在 {@code ServerTickEvent.END}，
     * 此时所有实体（含玩家与女仆）的 tick 与属性结算都已完成。
     */
    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        if (PENDING_REBUILD.isEmpty() && PENDING_DERIVED.isEmpty()) {
            return;
        }
        if (Boolean.getBoolean("xlvb.debug")) {
            Xlvergilbaubles.LOGGER.info("[XLVC][REFRESH] tick {} END rebuild={} derived={}",
                    event.getServer().getTickCount(), PENDING_REBUILD.size(), PENDING_DERIVED.size());
        }
        flush(PENDING_REBUILD, true);
        flush(PENDING_DERIVED, false);
    }

    /** 拷出再清空：重算过程里若又触发事件（例如 removeModifiers 的副作用），不会破坏当前遍历。 */
    private static void flush(Set<LivingEntity> pending, boolean rebuildAll) {
        List<LivingEntity> batch = new ArrayList<>(pending);
        pending.clear();
        boolean trace = Boolean.getBoolean("xlvb.debug");
        for (LivingEntity entity : batch) {
            if (rebuildAll) {
                // 整体重建已经包含 reapplyDerived，同一 tick 的派生标记可以直接消掉
                PENDING_DERIVED.remove(entity);
            }
            if (!isFlushable(entity)) {
                if (trace) {
                    Xlvergilbaubles.LOGGER.info("[XLVC][REFRESH] skip {} rebuild={} alive={} removed={}",
                            entity, rebuildAll, entity.isAlive(), entity.isRemoved());
                }
                continue;
            }
            // 快照按 (实体, tick) 记忆，内容刚变过必须先失效，否则本轮仍按旧槽位内容扫描
            CurioSearchHelper.invalidate(entity);
            if (rebuildAll) {
                CurioEffectRefresher.refreshEventDriven(entity);
            } else {
                CurioEffectRefresher.refreshDerivedAttributes(entity);
            }
            if (trace) {
                Xlvergilbaubles.LOGGER.info("[XLVC][REFRESH] flushed {} rebuild={}", entity, rebuildAll);
            }
        }
    }

    /** 已死/已移除/切维度的实体不重算：它们的属性没有继续维护的意义。 */
    private static boolean isFlushable(LivingEntity entity) {
        return entity != null && !entity.level().isClientSide && entity.isAlive() && !entity.isRemoved();
    }

    private static void markRebuild(LivingEntity entity) {
        if (entity == null || entity.level().isClientSide) {
            return;
        }
        PENDING_REBUILD.add(entity);
    }

    private static void markDerived(LivingEntity entity) {
        if (entity == null || entity.level().isClientSide) {
            return;
        }
        if (Boolean.getBoolean("xlvb.debug")) {
            Xlvergilbaubles.LOGGER.info("[XLVC][REFRESH] mark derived {} (gameTime {})",
                    entity, entity.level().getGameTime());
        }
        PENDING_DERIVED.add(entity);
    }
}
