package com.xlxyvergil.xlvergilbaubles.event;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;

import com.xlxyvergil.tcclib.compat.maid.MaidCompat;
import com.xlxyvergil.tcclib.weapon.api.InstalledWeaponMod;
import com.xlxyvergil.tcclib.weapon.api.InstalledWeaponMods;
import com.xlxyvergil.tcclib.weapon.api.WeaponModProfile;
import com.xlxyvergil.xlvergilbaubles.items.XlBoundCurioItem;
import com.xlxyvergil.xlvergilbaubles.items.KongbaiZhijian;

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
 * <p>旧的 Curios 属性声明由 tcclib 负责「佩戴 → 声明/移除」；0.3.0 去 Curios 后，
 * 逐火之蛾/神之键的成长型属性（真我固定 +50% 全属性、梅比乌斯按击杀类型成长等）改由
 * 本类按<b>主手武器的已安装改装件</b>施加：</p>
 * <ul>
 *   <li>主手切换（LivingEquipmentChangeEvent）是唯一常规触发点；</li>
 *   <li>登录/重生/换维度主动同步一次，覆盖主手未变化的场景；</li>
 *   <li>服务器每 tick 只巡检「玩家或女仆」：首次见到（女仆新生成/读档）时补一次同步，
 *       并为已激活改装件执行周期效果（旧 curioTick）；</li>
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

    /** 药水效果导致派生源属性变化、待 tick 末重建的实体。 */
    private static final Set<LivingEntity> PENDING_DERIVED = Collections.newSetFromMap(new IdentityHashMap<>());

    private XlvbRefreshEvents() {
    }

    private record ActiveMod(XlBoundCurioItem item, ItemStack stack) {
    }

    // ================================================================== 主手切换 / 登录

    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onEquipmentChange(LivingEquipmentChangeEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity == null || entity.level().isClientSide() || !MaidCompat.isPlayerOrMaid(entity)) {
            return;
        }
        if (event.getSlot() == EquipmentSlot.MAINHAND) {
            resync(entity);
        }
        // 空白之键是主手武器里的改装件：换武器或换任意护甲/手持装备后，按当前实际装备重算联动规则。
        KongbaiZhijian.refreshOnEquipmentChange(entity);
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
        clear(event.getEntity());
    }

    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onLivingDeath(LivingDeathEvent event) {
        LivingEntity entity = event.getEntity();
        if (!entity.level().isClientSide() && MaidCompat.isPlayerOrMaid(entity)) {
            clear(entity);
        }
    }

    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onServerStopped(ServerStoppedEvent event) {
        ACTIVE.clear();
        PENDING_DERIVED.clear();
    }

    // ================================================================== 每 tick 激活 / 周期 / 派生重建

    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onLivingTick(LivingEvent.LivingTickEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity == null || entity.level().isClientSide() || !MaidCompat.isPlayerOrMaid(entity)) {
            return;
        }
        if (entity.isDeadOrDying() || entity.isRemoved()) {
            clear(entity);
            return;
        }
        List<ActiveMod> active = ACTIVE.get(entity);
        if (active == null) {
            // 女仆生成/读档、或玩家经非装备事件拿到武器时的兜底首次同步
            if (InstalledWeaponMods.installedOn(entity.getMainHandItem()).isEmpty()) {
                return;
            }
            active = resync(entity);
            if (active.isEmpty()) {
                // 主手武器可能有 TCC 改装件但没有 xlvb 件：缓存空列表，避免每 tick 重读安装数据；
                // 主手变化会经 LivingEquipmentChangeEvent -> resync -> clear 移除这个缓存。
                ACTIVE.put(entity, List.of());
                return;
            }
        }
        for (ActiveMod mod : active) {
            mod.item().tickWeaponMod(entity, mod.stack());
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
        if (event.phase != TickEvent.Phase.END || PENDING_DERIVED.isEmpty()) {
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
            // 与旧 CurioEffectRefresher#refreshDerivedAttributes 等价：只重算依赖其它属性当前值的派生件，
            // 不做 removeModifiers，避免误触发真我结界/卡路帕斯适应层数等清理副作用。
            XlBoundCurioItem.invalidateDeclarationCache(entity);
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
        clear(entity);
        List<InstalledWeaponMod> installed = InstalledWeaponMods.installedOn(entity.getMainHandItem());
        if (installed.isEmpty()) {
            return List.of();
        }
        List<ActiveMod> active = new ArrayList<>();
        for (InstalledWeaponMod mod : installed) {
            ItemStack stack = mod.stack();
            if (!(stack.getItem() instanceof XlBoundCurioItem item)) {
                continue;
            }
            WeaponModProfile profile = item.profileOf(stack);
            if (profile == null) {
                continue;
            }
            // 每个宿主自己的 declareVariantModifiers 已按 profile.variantId() 分支；
            // 副本栈只读，周期/重建复用同一副本即可（变体 NBT 不会变化）。
            XlBoundCurioItem.invalidateDeclarationCache(entity);
            item.applyDeclaredEffects(entity, stack);
            item.onWeaponModActivated(entity, stack);
            active.add(new ActiveMod(item, stack));
        }
        if (active.isEmpty()) {
            return List.of();
        }
        List<ActiveMod> view = List.copyOf(active);
        ACTIVE.put(entity, view);
        // 两遍声明（旧 CurioEffectRefresher#refreshEventDriven 同款）：
        // 第一遍已把各件静态/写方修饰符真正挂到实体上；清掉本 tick 声明缓存后，
        // 第二遍只重算 dependsOnOtherAttributes 的读方，让它们看到第一遍写入后的属性值。
        XlBoundCurioItem.invalidateDeclarationCache(entity);
        for (ActiveMod mod : view) {
            if (mod.item().dependsOnOtherAttributes()) {
                mod.item().reapplyEffects(entity, mod.stack());
            }
        }
        return view;
    }

    /** 撤销实体身上全部 xlvb 武器改装件属性并清掉跟踪状态。 */
    public static void clear(LivingEntity entity) {
        if (entity == null) {
            return;
        }
        List<ActiveMod> previous = ACTIVE.remove(entity);
        PENDING_DERIVED.remove(entity);
        if (previous == null) {
            return;
        }
        for (ActiveMod mod : previous) {
            try {
                mod.item().removeModifiers(entity);
            } catch (RuntimeException ignored) {
                // 单个宿主的清理异常不应阻止其余生效件撤销
            }
        }
        XlBoundCurioItem.invalidateDeclarationCache(entity);
    }
}
