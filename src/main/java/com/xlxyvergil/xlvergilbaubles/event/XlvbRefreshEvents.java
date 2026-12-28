package com.xlxyvergil.xlvergilbaubles.event;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import com.xlxyvergil.xlvlib.weapon.WeaponMods;
import com.xlxyvergil.xlvlib.weapon.api.InstalledWeaponMod;
import com.xlxyvergil.xlvlib.weapon.api.InstalledWeaponMods;
import com.xlxyvergil.xlvlib.weapon.api.WeaponModProfile;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.items.XlBoundModItem;
import com.xlxyvergil.xlvergilbaubles.items.ZhenWo;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEquipmentChangeEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/**
 * 主手切换后的服务端临时属性刷新：先按固定 UUID 移除上一把主手上由本模组施加的全部 transient 修饰符，
 * 再按当前使用者此刻的属性声明并施加当前主手已安装件的动态修饰符。刷新推迟到本 tick END（原生装备属性
 * 更新之后）执行一次；持有期间不监听属性、药水效果或 NBT 变化，也不做结构指纹比较。
 * 伤害与触发功能在各事件当下直接读取当前主手与使用者属性，不读取本类的激活簿记，也没有主手数值缓存。
 */
public final class XlvbRefreshEvents {

    /** 当前实体主手生效的 xlvb 改装件副本。WeakHashMap 避免离线实体常驻内存。 */
    private static final WeakHashMap<LivingEntity, List<ActiveMod>> ACTIVE = new WeakHashMap<>();

    /** 副手白名单功能件（目前仅 Xiora 的气息遮蔽）。只驱动周期 tick，绝不声明属性。 */
    private static final WeakHashMap<LivingEntity, List<ActiveMod>> OFFHAND_FUNCTIONAL = new WeakHashMap<>();

    /** 待在本 tick END 重算主手的实体（主手切换事件、登录/重生/换维）。 */
    private static final Set<LivingEntity> PENDING_MAIN = Collections.newSetFromMap(new IdentityHashMap<>());

    /** 待在本 tick END 只重建副手功能白名单的实体；绝不影响主手。 */
    private static final Set<LivingEntity> PENDING_OFFHAND = Collections.newSetFromMap(new IdentityHashMap<>());

    /** 内部计数写回后的预期装备内容：仅用于识别同一把武器的 NBT 刷新，不触发重新声明。 */
    private static final WeakHashMap<LivingEntity, Map<EquipmentSlot, ItemStack>> INTERNAL_REFRESH = new WeakHashMap<>();

    private XlvbRefreshEvents() {
    }

    private record ActiveMod(XlBoundModItem item, ItemStack stack) {
    }

    /**
     * 登记一次「同一把武器的内部计数写回」。下一次该槽位的装备事件若新栈与这里记录的内容完全一致，
     * 说明只是一次数据刷新（如 survival_time 每秒落盘、梅比乌斯击杀计数写回），不是换装，跳过重算。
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

    /** 排程一次主手重算（本 tick END 执行；一实体一 tick 至多一次）。 */
    public static void requestMainSync(LivingEntity entity) {
        if (entity == null || entity.level().isClientSide()) {
            return;
        }
        PENDING_MAIN.add(entity);
    }

    /** 排程一次仅副手功能白名单重建；不触碰主手动态属性。 */
    public static void requestOffhandSync(LivingEntity entity) {
        if (entity == null || entity.level().isClientSide()) {
            return;
        }
        PENDING_OFFHAND.add(entity);
    }

    // ================================================================== 主手切换 / 登录

    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onEquipmentChange(LivingEquipmentChangeEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity == null || entity.level().isClientSide()) {
            return;
        }
        EquipmentSlot slot = event.getSlot();
        if (slot == EquipmentSlot.MAINHAND) {
            if (consumeInternalRefresh(entity, EquipmentSlot.MAINHAND, event.getTo())) {
                return;
            }
            // 从未激活且新主手没有任何已安装改装件：没有需要清理或赋予的动态属性。
            if (!ACTIVE.containsKey(entity) && !PENDING_MAIN.contains(entity)
                    && InstalledWeaponMods.installedOn(event.getTo()).isEmpty()) {
                return;
            }
            requestMainSync(entity);
        } else if (slot == EquipmentSlot.OFFHAND) {
            if (consumeInternalRefresh(entity, EquipmentSlot.OFFHAND, event.getTo())) {
                return;
            }
            if (!OFFHAND_FUNCTIONAL.containsKey(entity) && !PENDING_OFFHAND.contains(entity)
                    && InstalledWeaponMods.installedOn(event.getTo()).isEmpty()) {
                return;
            }
            requestOffhandSync(entity);
        }
    }

    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        requestMainSync(event.getEntity());
        if (event.getEntity() instanceof net.minecraft.server.level.ServerPlayer player) {
            XlvbEventCounter.recordDimension(player);
        }
    }

    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        requestMainSync(event.getEntity());
        if (event.getEntity() instanceof net.minecraft.server.level.ServerPlayer player) {
            XlvbEventCounter.recordTransition(player);
        }
    }

    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        requestMainSync(event.getEntity());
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
        if (entity != null && !entity.level().isClientSide()) {
            clear(entity);
        }
    }

    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onServerStopped(ServerStoppedEvent event) {
        ZhenWo.clearBarriers();
        // 尽力按实体摘除本轮 transient 修饰符与逐件清理；随后无条件清空全部簿记。
        Set<LivingEntity> tracked = Collections.newSetFromMap(new IdentityHashMap<>());
        tracked.addAll(ACTIVE.keySet());
        tracked.addAll(OFFHAND_FUNCTIONAL.keySet());
        tracked.addAll(PENDING_MAIN);
        tracked.addAll(PENDING_OFFHAND);
        for (LivingEntity entity : tracked) {
            try {
                clear(entity);
            } catch (RuntimeException exception) {
                Xlvergilbaubles.LOGGER.warn("[XLVB] clear on server stop failed for {}", entity, exception);
            }
        }
        ACTIVE.clear();
        OFFHAND_FUNCTIONAL.clear();
        PENDING_MAIN.clear();
        PENDING_OFFHAND.clear();
        INTERNAL_REFRESH.clear();
    }

    // ================================================================== 每 tick 周期回调（不做结构指纹检测）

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

        // 首次补同步：只处理「从未建立过状态」的实体（生成/读档已持武器且装备事件尚未到达）；
        // 不比较改装件或属性的任何变化，主手不变绝不重算已生效状态。
        if (active == null && !PENDING_MAIN.contains(entity)) {
            ItemStack mainStack = entity.getMainHandItem();
            if (WeaponMods.hasModsKey(mainStack) && !InstalledWeaponMods.installedOn(mainStack).isEmpty()) {
                requestMainSync(entity);
            }
        }
        if (offhand == null && !PENDING_OFFHAND.contains(entity)) {
            ItemStack offStack = entity.getOffhandItem();
            if (offStack != entity.getMainHandItem() && WeaponMods.hasModsKey(offStack)
                    && !InstalledWeaponMods.installedOn(offStack).isEmpty()) {
                requestOffhandSync(entity);
            }
        }

        active = ACTIVE.get(entity);
        offhand = OFFHAND_FUNCTIONAL.get(entity);
        if (active != null && !PENDING_MAIN.contains(entity)) {
            for (ActiveMod mod : active) {
                mod.item().tickWeaponMod(entity, mod.stack());
            }
        }
        if (offhand != null && !PENDING_OFFHAND.contains(entity)) {
            for (ActiveMod mod : offhand) {
                mod.item().tickOffhandWeaponMod(entity, mod.stack());
            }
        }
    }

    /** ServerTick END：所有实体本 tick 的装备事件与原生属性写入完成后，统一冲刷 pending。 */
    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        flushPending();
    }

    private static void flushPending() {
        if (PENDING_MAIN.isEmpty() && PENDING_OFFHAND.isEmpty()) {
            return;
        }
        if (!PENDING_MAIN.isEmpty()) {
            List<LivingEntity> batch = new ArrayList<>(PENDING_MAIN);
            PENDING_MAIN.clear();
            for (LivingEntity entity : batch) {
                if (entity == null) {
                    continue;
                }
                if (entity.level().isClientSide() || entity.isDeadOrDying() || entity.isRemoved()
                        || !entity.isAlive()) {
                    clear(entity);
                    continue;
                }
                try {
                    resyncNow(entity);
                } catch (RuntimeException exception) {
                    Xlvergilbaubles.LOGGER.warn("[XLVB] main-hand activation failed for {}", entity, exception);
                }
            }
        }
        if (!PENDING_OFFHAND.isEmpty()) {
            List<LivingEntity> batch = new ArrayList<>(PENDING_OFFHAND);
            PENDING_OFFHAND.clear();
            for (LivingEntity entity : batch) {
                if (entity == null) {
                    continue;
                }
                if (entity.level().isClientSide() || entity.isDeadOrDying() || entity.isRemoved()
                        || !entity.isAlive()) {
                    clear(entity);
                    continue;
                }
                try {
                    rebuildOffhandFunctional(entity);
                } catch (RuntimeException exception) {
                    Xlvergilbaubles.LOGGER.warn("[XLVB] offhand functional rebuild failed for {}", entity, exception);
                }
            }
        }
    }

    // ================================================================== 核心同步

    /**
     * 外部入口（梅比乌斯击杀计数写回后调用）。
     *
     * <p>主手未变时<b>不重算</b>任何动态属性：登记当前主手的内部刷新内容（使紧随其后的计数写回装备事件
     * 被识别为同一把武器的数据刷新，而不是换装），并原样返回当前生效列表。梅比乌斯成长走 XLVLib 原生
     * 物品属性通道，每次收集都从改装件 NBT 现算，不依赖这里重新施加。若尚未建立主手激活，仅排程一次
     * END 激活并返回空列表。</p>
     *
     * @return 当前生效的改装件列表（只读）
     */
    public static List<ActiveMod> resync(LivingEntity entity) {
        if (entity == null || entity.level().isClientSide()) {
            return List.of();
        }
        List<ActiveMod> current = ACTIVE.get(entity);
        ItemStack main = entity.getMainHandItem();
        if (current == null) {
            if (!main.isEmpty() && !InstalledWeaponMods.installedOn(main).isEmpty()) {
                requestMainSync(entity);
            }
            return List.of();
        }
        if (!PENDING_MAIN.contains(entity) && !main.isEmpty()) {
            markInternalRefresh(entity, main);
        }
        // 主手不变：不重算动态属性，也不重建副手。
        return current;
    }

    /**
     * 单次激活（ServerTick END 执行）：按固定 UUID 移除旧主手全部 transient 修饰符 → 清空声明暂存 →
     * 读取实体当前主手的已安装改装件 → 逐件声明（在实体当前属性上收集本轮修饰符）→ 统一施加 transient
     * 修饰符 → 一次性激活钩子 → 重建副手功能白名单。不保存任何临时效果数值，不做结构指纹；此后直到
     * 下一次主手切换前不再重算这些动态属性。
     */
    private static List<ActiveMod> resyncNow(LivingEntity entity) {
        PENDING_MAIN.remove(entity);
        PENDING_OFFHAND.remove(entity);
        if (entity == null || entity.level().isClientSide()) {
            return List.of();
        }

        // 先撤销旧改装件的固定 UUID 修饰符，再计算新主手效果。
        List<ActiveMod> previous = ACTIVE.remove(entity);
        if (previous != null) {
            for (ActiveMod mod : previous) {
                try {
                    mod.item().removeModifiers(entity);
                } catch (RuntimeException exception) {
                    Xlvergilbaubles.LOGGER.warn("[XLVB] removeModifiers failed for {} on {}", mod.item(), entity,
                            exception);
                }
            }
        }
        XlBoundModItem.invalidateDeclarationCache(entity);

        // 读取实体当前主手已安装的 xlvb 改装件（保持槽位顺序）。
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
            active.add(new ActiveMod(item, stack));
        }
        List<ActiveMod> view = List.copyOf(active);

        ACTIVE.put(entity, view);

        // 第一遍只做声明收集：全部修饰符都基于本轮施加前实体此刻的属性计算，避免同轮输出互相影响输入。
        for (ActiveMod mod : view) {
            mod.item().declaredEffects(entity, mod.stack());
        }
        for (ActiveMod mod : view) {
            try {
                mod.item().applyDeclaredEffects(entity, mod.stack());
            } catch (RuntimeException exception) {
                Xlvergilbaubles.LOGGER.warn("[XLVB] applyDeclaredEffects failed for {} on {}", mod.item(), entity,
                        exception);
            }
        }
        for (ActiveMod mod : view) {
            try {
                mod.item().onWeaponModActivated(entity, mod.stack());
            } catch (RuntimeException exception) {
                Xlvergilbaubles.LOGGER.warn("[XLVB] onWeaponModActivated failed for {} on {}", mod.item(), entity,
                        exception);
            }
        }

        // 副手功能白名单独立重建（原有 Xiora 等行为）。
        rebuildOffhandFunctional(entity);
        return view;
    }

    /** 副手白名单重扫：只重建 OFFHAND_FUNCTIONAL；不触碰主手状态、主手属性或动态声明。 */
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

    /** 仅副手变化：立即只更新副手功能白名单，不重新应用主手属性或主手 onEquip。 */
    public static void resyncOffhand(LivingEntity entity) {
        if (entity == null || entity.level().isClientSide()) {
            return;
        }
        PENDING_OFFHAND.remove(entity);
        rebuildOffhandFunctional(entity);
    }

    /** 撤销主手生效件、清空主手激活簿记；不触碰副手功能列表。 */
    private static void clearMain(LivingEntity entity) {
        if (entity == null) {
            return;
        }
        PENDING_MAIN.remove(entity);
        List<ActiveMod> previous = ACTIVE.remove(entity);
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

    /** 撤销实体身上全部 xlvb 主手 transient 修饰符与副手功能件，并清掉所有跟踪状态（登出、死亡、移除）。 */
    public static void clear(LivingEntity entity) {
        if (entity == null) {
            return;
        }
        clearMain(entity);
        INTERNAL_REFRESH.remove(entity);
        PENDING_MAIN.remove(entity);
        PENDING_OFFHAND.remove(entity);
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
