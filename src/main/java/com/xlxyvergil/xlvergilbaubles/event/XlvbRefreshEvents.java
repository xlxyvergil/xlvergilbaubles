package com.xlxyvergil.xlvergilbaubles.event;

import com.xlxyvergil.xlvergilbaubles.items.ZhenWo;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import com.xlxyvergil.tcclib.weapon.api.InstalledWeaponMod;
import com.xlxyvergil.tcclib.weapon.api.InstalledWeaponMods;
import com.xlxyvergil.tcclib.weapon.api.WeaponModProfile;
import com.xlxyvergil.xlvergilbaubles.items.XlBoundModItem;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEquipmentChangeEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.MobEffectEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/**
 * xlvb 武器改装件的功能型属性分派器。
 *
 * <p>旧的饰品属性声明由 tcclib 负责「佩戴 → 声明/移除」；0.3.0 去除饰品框架后，
 * 逐火之蛾/神之键的成长型属性（真我固定 +50% 全属性、梅比乌斯按击杀类型成长等）改由
 * 本类按<b>主手武器的已安装改装件</b>施加：</p>
 * <ul>
 *   <li>主手切换（LivingEquipmentChangeEvent）是唯一常规触发点；</li>
 *   <li>登录/重生/换维度主动同步一次，覆盖主手未变化的场景；</li>
 *   <li>服务端按生物的持有状态驱动改装件，生成或读档时补一次同步，
 *       并为已激活改装件执行周期效果（旧周期回调）；</li>
 *   <li>死亡/退出/移除时撤销全部 xlvb 修饰符，避免残留；</li>
 *   <li>药水效果增减只对当前确有生效件的实体在 tick 末重建一次属性。</li>
 * </ul>
 *
 * <p>属性挂在真实持有者的 transient 修饰符上；卸载后仍由各宿主既有的
 * {@code removeVariantModifiers} 清理。安装/卸下/升级只发生在工作台界面，这时主手不是该武器，
 * 因此不需要额外的改装事件回调。</p>
 */
public final class XlvbRefreshEvents {

    /** 当前实体主手生效的 xlvb 改装件副本。WeakHashMap 避免离线实体常驻内存。 */
    private static final WeakHashMap<LivingEntity, List<ActiveMod>> ACTIVE = new WeakHashMap<>();

    /** 副手白名单功能件（目前仅 Xiora 的气息遮蔽）。只驱动周期 tick，绝不声明属性。 */
    private static final WeakHashMap<LivingEntity, List<ActiveMod>> OFFHAND_FUNCTIONAL = new WeakHashMap<>();

    /** 药水效果导致派生源属性变化、待 tick 末重建的实体。 */
    private static final Set<LivingEntity> PENDING_DERIVED = Collections.newSetFromMap(new IdentityHashMap<>());

    /** 内部计数写回后的预期装备快照：用于区分同一把武器的 NBT 更新与真正的换装。 */
    private static final WeakHashMap<LivingEntity, Map<EquipmentSlot, ItemStack>> INTERNAL_REFRESH = new WeakHashMap<>();

    private XlvbRefreshEvents() {
    }

    private record ActiveMod(XlBoundModItem item, ItemStack stack) {
    }

    /**
     * 登记一次「同一把武器的内部计数写回」。下一次该槽位的装备事件若新栈与快照完全一致，
     * 说明只是一次数据刷新（如 survival_time 每秒落盘），不是换装，跳过 resync 以免打断主手效果。
     */
    public static void markInternalRefresh(LivingEntity entity, ItemStack weapon) {
        if (entity == null || weapon == null || weapon.isEmpty() || entity.level().isClientSide()) {
            return;
        }
        EquipmentSlot slot;
        if (weapon == entity.getMainHandItem()) {
            slot = EquipmentSlot.MAINHAND;
        } else if (weapon == entity.getOffhandItem()) {
            slot = EquipmentSlot.OFFHAND;
        } else {
            return;
        }
        INTERNAL_REFRESH.computeIfAbsent(entity, key -> new EnumMap<>(EquipmentSlot.class))
                .put(slot, weapon.copy());
    }

    private static boolean consumeInternalRefresh(LivingEntity entity, EquipmentSlot slot, ItemStack to) {
        Map<EquipmentSlot, ItemStack> expected = INTERNAL_REFRESH.get(entity);
        if (expected == null) {
            return false;
        }
        ItemStack snapshot = expected.remove(slot);
        if (expected.isEmpty()) {
            INTERNAL_REFRESH.remove(entity);
        }
        return snapshot != null && ItemStack.matches(snapshot, to);
    }

    // ================================================================== 主手切换 / 登录

    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onEquipmentChange(LivingEquipmentChangeEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity == null || entity.level().isClientSide()) {
            return;
        }
        EquipmentSlot slot = event.getSlot();
        if (slot != EquipmentSlot.MAINHAND && slot != EquipmentSlot.OFFHAND) {
            return;
        }
        // 已激活的持有者即使换成空手也要走卸载；普通生物换装不建立空缓存。
        if (!ACTIVE.containsKey(entity) && !OFFHAND_FUNCTIONAL.containsKey(entity)
                && InstalledWeaponMods.installedOn(event.getTo()).isEmpty()) {
            return;
        }
        if (consumeInternalRefresh(entity, slot, event.getTo())) {
            return;
        }
        if (slot == EquipmentSlot.MAINHAND) {
            resync(entity);
        } else {
            resyncOffhand(entity);
        }
    }

    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        resync(event.getEntity());
        if (event.getEntity() instanceof net.minecraft.server.level.ServerPlayer player) {
            XlvbEventCounter.recordDimension(player);
        }
    }

    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        resync(event.getEntity());
        if (event.getEntity() instanceof net.minecraft.server.level.ServerPlayer player) {
            XlvbEventCounter.recordTransition(player);
        }
    }

    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        resync(event.getEntity());
        if (event.getEntity() instanceof net.minecraft.server.level.ServerPlayer player) {
            XlvbEventCounter.recordTransition(player);
        }
    }

    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        ZhenWo.forgetBarrier(event.getEntity());
        clear(event.getEntity());
    }

    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onLivingDeath(LivingDeathEvent event) {
        LivingEntity entity = event.getEntity();
        if (!entity.level().isClientSide()) {
            clear(entity);
        }
    }

    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onServerStopped(ServerStoppedEvent event) {
        ZhenWo.clearBarriers();
        ACTIVE.clear();
        OFFHAND_FUNCTIONAL.clear();
        PENDING_DERIVED.clear();
        INTERNAL_REFRESH.clear();
    }

    // ================================================================== 每 tick 激活 / 周期 / 派生重建

    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onLivingTick(LivingEvent.LivingTickEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity == null || entity.level().isClientSide()) {
            return;
        }
        if (entity.isDeadOrDying() || entity.isRemoved()) {
            clear(entity);
            return;
        }
        List<ActiveMod> active = ACTIVE.get(entity);
        List<ActiveMod> offhand = OFFHAND_FUNCTIONAL.get(entity);
        if (active == null && offhand == null) {
            // 跳过空手生物；生成、读档或非装备事件取得武器时补同步。
            if (entity.getMainHandItem().isEmpty() && entity.getOffhandItem().isEmpty()) {
                return;
            }
            if (InstalledWeaponMods.installedOn(entity.getMainHandItem()).isEmpty()
                    && InstalledWeaponMods.installedOn(entity.getOffhandItem()).isEmpty()) {
                return;
            }
            resync(entity);
            active = ACTIVE.get(entity);
            offhand = OFFHAND_FUNCTIONAL.get(entity);
        }
        if (active != null) {
            for (ActiveMod mod : active) {
                mod.item().tickWeaponMod(entity, mod.stack());
            }
        }
        if (offhand != null) {
            for (ActiveMod mod : offhand) {
                mod.item().tickOffhandWeaponMod(entity, mod.stack());
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onEffectAdded(MobEffectEvent.Added event) {
        markDerived(event.getEntity());
    }

    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onEffectRemove(MobEffectEvent.Remove event) {
        markDerived(event.getEntity());
    }

    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onEffectExpired(MobEffectEvent.Expired event) {
        markDerived(event.getEntity());
    }

    private static void markDerived(LivingEntity entity) {
        if (entity == null || entity.level().isClientSide() || !ACTIVE.containsKey(entity)) {
            return;
        }
        PENDING_DERIVED.add(entity);
    }

    /** 在 ServerTick END（所有实体属性/效果本 tick 结算之后）统一重建派生属性。 */
    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        if (PENDING_DERIVED.isEmpty()) {
            return;
        }
        List<LivingEntity> batch = new ArrayList<>(PENDING_DERIVED);
        PENDING_DERIVED.clear();
        for (LivingEntity entity : batch) {
            if (entity == null || entity.level().isClientSide() || !entity.isAlive() || entity.isRemoved()) {
                continue;
            }
            List<ActiveMod> active = ACTIVE.get(entity);
            if (active == null || active.isEmpty()) {
                continue;
            }
            // 与旧周期刷新的派生属性重算等价：只重算依赖其它属性当前值的派生件，
            // 不做 removeModifiers，避免误触发卡路帕斯适应层数等清理副作用。
            XlBoundModItem.invalidateDeclarationCache(entity);
            for (ActiveMod mod : active) {
                if (mod.item().dependsOnOtherAttributes()) {
                    mod.item().reapplyEffects(entity, mod.stack());
                }
            }
        }
    }

    // ================================================================== 核心同步

    /**
     * 按实体当前主手武器重新同步：先撤销旧生效件的全部修饰符，再对主手武器里的每个
     * xlvb 改装件执行声明与激活钩子。可由梅比乌斯击杀计数写回后调用，刷新成长全属性。
     *
     * @return 当前生效的改装件列表（只读）
     */
    public static List<ActiveMod> resync(LivingEntity entity) {
        if (entity == null || entity.level().isClientSide()) {
            return List.of();
        }
        clearMain(entity);
        List<InstalledWeaponMod> installed = InstalledWeaponMods.installedOn(entity.getMainHandItem());
        List<ActiveMod> active = new ArrayList<>();
        for (InstalledWeaponMod mod : installed) {
            ItemStack stack = mod.stack();
            if (!(stack.getItem() instanceof XlBoundModItem item)) {
                continue;
            }
            WeaponModProfile profile = item.profileOf(stack);
            if (profile == null) {
                continue;
            }
            // 每个宿主自己的 declareVariantModifiers 已按 profile.variantId() 分支；
            // 副本栈只读，周期/重建复用同一副本即可（变体 NBT 不会变化）。
            XlBoundModItem.invalidateDeclarationCache(entity);
            item.applyDeclaredEffects(entity, stack);
            item.onWeaponModActivated(entity, stack);
            active.add(new ActiveMod(item, stack));
        }
        List<ActiveMod> view = List.copyOf(active);
        ACTIVE.put(entity, view);
        rebuildOffhandFunctional(entity);
        // 两遍声明（沿用旧周期刷新的做法）：
        // 第一遍已把各件静态/写方修饰符真正挂到实体上；清掉本 tick 声明缓存后，
        // 第二遍只重算 dependsOnOtherAttributes 的读方，让它们看到第一遍写入后的属性值。
        XlBoundModItem.invalidateDeclarationCache(entity);
        for (ActiveMod mod : view) {
            if (mod.item().dependsOnOtherAttributes()) {
                mod.item().reapplyEffects(entity, mod.stack());
            }
        }
        return view;
    }

    /** 副手白名单重扫：只重建 OFFHAND_FUNCTIONAL；不触碰主手 ACTIVE、不声明/移除任何原生属性。 */
    private static void rebuildOffhandFunctional(LivingEntity entity) {
        List<ActiveMod> previous = OFFHAND_FUNCTIONAL.remove(entity);
        List<ActiveMod> offhand = new ArrayList<>();
        ItemStack off = entity.getOffhandItem();
        if (!off.isEmpty() && off != entity.getMainHandItem()) {
            for (InstalledWeaponMod mod : InstalledWeaponMods.installedOn(off)) {
                ItemStack stack = mod.stack();
                if (stack.getItem() instanceof XlBoundModItem item
                        && item.supportsOffhandFunction()
                        && item.profileOf(stack) != null) {
                    item.onWeaponModActivated(entity, stack);
                    offhand.add(new ActiveMod(item, stack));
                }
            }
        }
        OFFHAND_FUNCTIONAL.put(entity, List.copyOf(offhand));
        if (previous != null) {
            for (ActiveMod old : previous) {
                boolean retained = false;
                for (ActiveMod current : offhand) {
                    if (current.item() == old.item()) {
                        retained = true;
                        break;
                    }
                }
                if (!retained) {
                    try {
                        old.item().onOffhandWeaponModDeactivated(entity);
                    } catch (RuntimeException ignored) {
                        // 单个副手功能件的清理异常不应阻止其余清理
                    }
                }
            }
        }
    }

    /** 仅副手变化：只更新副手功能白名单，不重新应用主手属性或主手 onEquip。 */
    public static void resyncOffhand(LivingEntity entity) {
        if (entity == null || entity.level().isClientSide()) {
            return;
        }
        rebuildOffhandFunctional(entity);
    }

    /** 撤销主手生效件、重置派生状态；不触碰副手列表（由 resync 随后按新副手重建）。 */
    private static void clearMain(LivingEntity entity) {
        if (entity == null) {
            return;
        }
        List<ActiveMod> previous = ACTIVE.remove(entity);
        PENDING_DERIVED.remove(entity);
        if (previous != null) {
            for (ActiveMod mod : previous) {
                try {
                    mod.item().removeModifiers(entity);
                } catch (RuntimeException ignored) {
                    // 单个宿主的清理异常不应阻止其余生效件撤销
                }
            }
        }
        XlBoundModItem.invalidateDeclarationCache(entity);
    }

    /** 撤销实体身上全部 xlvb 武器改装件属性并清掉跟踪状态（登出、死亡、实体移除）。 */
    public static void clear(LivingEntity entity) {
        if (entity == null) {
            return;
        }
        clearMain(entity);
        INTERNAL_REFRESH.remove(entity);
        List<ActiveMod> previousOffhand = OFFHAND_FUNCTIONAL.remove(entity);
        if (previousOffhand != null) {
            for (ActiveMod mod : previousOffhand) {
                try {
                    mod.item().onOffhandWeaponModDeactivated(entity);
                } catch (RuntimeException ignored) {
                    // 单个副手功能件的清理异常不应阻止其余清理
                }
            }
        }
    }
}
