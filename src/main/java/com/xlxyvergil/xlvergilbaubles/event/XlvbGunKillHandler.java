package com.xlxyvergil.xlvergilbaubles.event;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import javax.annotation.Nullable;

import com.tacz.guns.entity.EntityKineticBullet;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

/**
 * 枪械击杀计数：{@code gunkill}。
 *
 * <p>入口是 {@link LivingDeathEvent}，
 * <b>不是</b> TACZ 的 {@code EntityKillByGunEvent}：原版末影龙在飞行阶段被打到 0 血时，
 * {@code EnderDragon#hurt(DragonPart, …)} 会在同一次调用里 {@code setHealth(1.0F)}
 * 并切到 DYING，TACZ 结算完再判 {@code isDeadOrDying()} 得 false，击杀事件永远不发 ——
 * 依赖它会让「击杀末影龙」类条件在飞行阶段永远打不到。死亡事件不受这个影响。</p>
 *
 * <p>枪 id 从致死伤害的直接实体反查（{@link EntityKineticBullet#getGunId()}），
 * 不查伤害类型 tag：三阶神之键会把子弹伤害转成虚数伤害，tag 会变，直接实体不会。</p>
 *
 * <p>本类与 {@link XlvbLivingDeathHandler} 各自持有去重表，同一次死亡在两边都能计一次，
 * 互不干扰。爆头单独由 {@code XlvbEventCurioEvents#onGunHeadshot} 处理 ——
 * 那一路必须挂 TACZ 的击杀事件，因为只有它带 {@code isHeadShot()} 标记。</p>
 *
 * <p><b>1.21.1 迁移点</b>：1.20.1 的 {@code LivingDeathEvent}（Forge 的 {@code event.entity.living} 包）
 * → {@code net.neoforged.neoforge.event.entity.living.LivingDeathEvent}；{@code @SubscribeEvent} /
 * {@code EventPriority} 改由 {@code net.neoforged.bus.api} 提供，取值与语义不变。</p>
 */
public final class XlvbGunKillHandler {

    /** 同一被击杀实体的重复死亡去重。本类独占一个实例。 */
    private static final long DEDUP_WINDOW_TICKS = 40L;
    private static final int DEDUP_SWEEP_EVERY = 256;
    private static final Map<UUID, Long> RECENT_DEATHS = new ConcurrentHashMap<>();
    private static int sweepCounter;

    private XlvbGunKillHandler() {
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onLivingDeath(LivingDeathEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide) {
            return;
        }

        // 致死伤害的直接实体是 TACZ 的子弹；枪手由 getEntity() 给出（子弹的发射者）。
        if (!(event.getSource().getDirectEntity() instanceof EntityKineticBullet bullet)) {
            return;
        }
        ResourceLocation gunId = bullet.getGunId();
        if (gunId == null) {
            return;
        }

        Entity shooter = event.getSource().getEntity();
        if (shooter == null) {
            shooter = victim.getKillCredit();
        }
        if (!(shooter instanceof LivingEntity attacker) || attacker == victim) {
            return;
        }
        if (isDuplicate(victim)) {
            return;
        }

        String gunType = gunTypeOf(gunId);
        // 限定（枪械类型等）来自饰品出厂 NBT 的 eventCond，这里只判定、不写快照。
        XlvbEventCounter.addFiltered(attacker, XlvbEventCurioEvents.EVENT_GUNKILL, 1,
                (def, tag) -> XlvbEventCurioEvents.matchesTarget(def.effectiveTarget(tag), victim)
                        && def.effectiveCondition(tag).matches(attacker, victim, gunType),
                stack -> gunMatches(stack, gunId));
    }

    /** 候选主手武器必须是同一把注册枪械 id 的 TACZ 枪；类型限制之外再核对实际致死子弹。 */
    public static boolean gunMatches(ItemStack stack, ResourceLocation gunId) {
        com.tacz.guns.api.item.IGun gun = com.tacz.guns.api.item.IGun.getIGunOrNull(stack);
        return gun != null && gunId.equals(gun.getGunId(stack));
    }

    /**
     * 读枪械注册 id 的类型字符串，保留 TACZ 原始类型（8 种，见
     * {@link XlvbEventCurioEvents#EVENT_GUN_TYPES}）。
     *
     * <p><b>不做 dmr → rifle 归一</b>：那是 tcclib「手持生效」的口径；事件饰品的出厂限定
     * 要能单独限定「射手步枪」，所以这里原样返回 {@code CommonGunIndex#getType}。</p>
     *
     * @param gunId 枪械注册 id；为 {@code null} 或索引里查不到时返回 {@code null}
     */
    @Nullable
    static String gunTypeOf(@Nullable ResourceLocation gunId) {
        if (gunId == null) {
            return null;
        }
        return com.tacz.guns.api.TimelessAPI.getCommonGunIndex(gunId)
                .map(com.tacz.guns.resource.index.CommonGunIndex::getType)
                .orElse(null);
    }

    private static boolean isDuplicate(LivingEntity victim) {
        long gameTime = victim.level().getGameTime();
        UUID id = victim.getUUID();
        Long previous = RECENT_DEATHS.put(id, gameTime);
        if (previous != null && gameTime - previous <= DEDUP_WINDOW_TICKS) {
            return true;
        }
        if (++sweepCounter % DEDUP_SWEEP_EVERY == 0) {
            RECENT_DEATHS.entrySet().removeIf(entry -> gameTime - entry.getValue() > DEDUP_WINDOW_TICKS);
        }
        return false;
    }
}
