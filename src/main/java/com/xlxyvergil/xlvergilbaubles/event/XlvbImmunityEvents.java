package com.xlxyvergil.xlvergilbaubles.event;

import java.util.EnumSet;
import java.util.Set;

import com.xlxyvergil.tcclib.compat.maid.MaidCompat;
import com.xlxyvergil.xlvergilbaubles.util.XlvbModLookup;
import com.xlxyvergil.xlvergilbaubles.util.XlvbVariantNbt;
import com.xlxyvergil.xlvergilbaubles.core.XlDamageSources;
import com.xlxyvergil.xlvergilbaubles.items.Eden;
import com.xlxyvergil.xlvergilbaubles.items.Kosma;
import com.xlxyvergil.xlvergilbaubles.items.Su;
import com.xlxyvergil.xlvergilbaubles.items.SummerBeach;
import com.xlxyvergil.xlvergilbaubles.items.ZhenWo;
import com.xlxyvergil.xlvergilbaubles.util.ItemVariantKey;

import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/**
 * 伤害免疫分派器（P0）：四族免疫走 {@code LivingAttackEvent#setCanceled}，在伤害结算前整条掐断，
 * 与 {@link XlvbMeleeEvents} 走 {@code LivingHurtEvent#setAmount} 的比例减伤互不重叠。
 * 判定按<b>变体 id</b>而非物品类（一个宿主物品承载多档），只对玩家与非玩家持有者生效。
 */
public final class XlvbImmunityEvents {

    /**
     * 免疫类别：一族改装件映射到一组类别，判定时按类别查表。
     */
    private enum ImmuneType {
        /** 弹射物伤害（箭、三叉戟、火球、TACZ 子弹等）。 */
        PROJECTILE,
        /** 火焰 / 岩浆类伤害。 */
        FIRE,
        /** 窒息（卡方块）。 */
        SUFFOCATION,
        /** 溺水。 */
        DROWNING,
        /** 实体挤压。 */
        CRAMMING
    }

    /** 素系（素 / 觉者 / 天慧）：只免弹射物。 */
    private static final Set<ImmuneType> SU_IMMUNITIES = Set.of(ImmuneType.PROJECTILE);

    /** 真我：弹射物 + 火 + 窒息 + 溺水 + 挤压（旧实现的五类全给）。 */
    private static final Set<ImmuneType> ZHEN_WO_IMMUNITIES = Set.of(
            ImmuneType.PROJECTILE, ImmuneType.FIRE, ImmuneType.SUFFOCATION,
            ImmuneType.DROWNING, ImmuneType.CRAMMING);

    /** 伊甸系（伊甸 / 璀耀之歌 / 黄金）：窒息 + 溺水 + 挤压（<b>不含</b>弹射物与火）。 */
    private static final Set<ImmuneType> EDEN_IMMUNITIES = Set.of(
            ImmuneType.SUFFOCATION, ImmuneType.DROWNING, ImmuneType.CRAMMING);

    /** 火焰系：只免火 / 岩浆。 */
    private static final Set<ImmuneType> FIRE_IMMUNITIES = Set.of(ImmuneType.FIRE);

    /** {@link Su} 的三档变体 id（宿主内常量 {@code VARIANT_SU/JUEZHE/TIANHUI}，均为 private）。 */
    private static final Set<String> SU_VARIANTS = Set.of("su", "juezhe", "tianhui");

    /** {@link Eden} 的三档变体 id（宿主内常量 {@code VARIANT_EDEN/CUIYAO_ZHI_GE/HUANGJIN}）。 */
    private static final Set<String> EDEN_VARIANTS = Set.of("eden", "cuiyao_zhi_ge", "huangjin");

    /** {@link SummerBeach} 的三档变体 id（宿主内常量 {@code VARIANT_SUMMER_BEACH/BRAHMA_BEASTS/SALVATION}）。 */
    private static final Set<String> SUMMER_BEACH_VARIANTS = Set.of("summer_beach", "brahma_beasts", "salvation");

    /** {@link Kosma} 的三档变体 id（宿主内常量 {@code VARIANT_KOSMA/LIMING_ZHI_SHAO/XUGUANG}）。 */
    private static final Set<String> KOSMA_VARIANTS = Set.of("kosma", "liming_zhi_shao", "xuguang");

    private XlvbImmunityEvents() {
    }

    // ------------------------------------------------------------------
    // 订阅方法
    // ------------------------------------------------------------------

    /** 在 {@code LivingAttackEvent} 取消匹配的伤害，不负责撤销已发生的命中效果。 */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingAttack(LivingAttackEvent event) {
        LivingEntity entity = event.getEntity();
        if (!eligible(entity)) {
            return;
        }
        DamageSource source = event.getSource();
        if (source == null) {
            return;
        }
        Set<ImmuneType> immunities = immunitiesOf(entity);
        if (immunities.isEmpty()) {
            return;
        }
        if (!matches(immunities, source)) {
            return;
        }
        // 免掉火伤时顺手清火，否则免伤之后仍处于燃烧状态，下一个 tick 又判一次伤害。
        if (immunities.contains(ImmuneType.FIRE) && isFire(source)) {
            entity.clearFire();
        }
        event.setCanceled(true);
    }

    /**
     * 仅处理命中受保护实体的标准碰撞事件，不保证自定义射线也经过这里。
     * 跳过已取消事件；当前会将已有的非默认碰撞结果也改写为 SKIP_ENTITY。
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onProjectileImpact(ProjectileImpactEvent event) {
        if (event.isCanceled()) {
            return;
        }
        if (!(event.getRayTraceResult() instanceof EntityHitResult hit)) {
            return;
        }
        if (!(hit.getEntity() instanceof LivingEntity target)) {
            return;
        }
        if (!eligible(target)) {
            return;
        }
        if (immunitiesOf(target).contains(ImmuneType.PROJECTILE)) {
            event.setImpactResult(ProjectileImpactEvent.ImpactResult.SKIP_ENTITY);
        }
    }

    /**
     * 持续灭火：真我（五类全给）与火焰系（SummerBeach 三档 / Kosma 三档）持有者身上不留火。
     *
     * <p><b>不做全服遍历</b>：{@code LivingTickEvent} 对每个 living 实体每 tick 都触发，
     * 因此这里按「最便宜的门槛→最贵的查询」逐级早退：</p>
     * <ol>
     *   <li>{@code isOnFire()} 为假直接返回（绝大多数实体绝大多数 tick 都走这条）；</li>
     *   <li>{@code MaidCompat.isPlayerOrMaid} 为假返回（软依赖未安装时连类都不碰）；</li>
     *   <li>最后通过 {@link XlvbModLookup} 查询主手武器的安装列表。</li>
     * </ol>
     */
    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onLivingTick(LivingEvent.LivingTickEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity == null || entity.level().isClientSide()) {
            return;
        }
        if (!entity.isOnFire()) {
            return;
        }
        if (!MaidCompat.isPlayerOrMaid(entity)) {
            return;
        }
        if (extinguishesFire(entity)) {
            entity.clearFire();
        }
    }

    // ------------------------------------------------------------------
    // 装配判定
    // ------------------------------------------------------------------

    /**
     * 共同前置条件：非客户端、玩家或女仆。{@code LivingAttackEvent} 与
     * {@code ProjectileImpactEvent} 在客户端也会触发，两端统一在这一处过闸。
     */
    private static boolean eligible(LivingEntity entity) {
        if (entity == null) {
            return false;
        }
        if (entity.level().isClientSide()) {
            return false;
        }
        return MaidCompat.isPlayerOrMaid(entity);
    }

    /** 该实体当前实际拥有的免疫类别（一次槽位扫描取并集，四族各自叠加）。 */
    private static Set<ImmuneType> immunitiesOf(LivingEntity entity) {
        Set<ImmuneType> types = EnumSet.noneOf(ImmuneType.class);
        for (ItemStack stack : XlvbModLookup.equippedStacks(entity)) {
            if (isSuSeries(stack)) {
                types.addAll(SU_IMMUNITIES);
            }
            if (isZhenWo(stack)) {
                types.addAll(ZHEN_WO_IMMUNITIES);
            }
            if (isEdenSeries(stack)) {
                types.addAll(EDEN_IMMUNITIES);
            }
            if (isFireImmuneSeries(stack)) {
                types.addAll(FIRE_IMMUNITIES);
            }
        }
        return types;
    }

    /** 持有者是否属于「每 tick 需要灭火」的两族（真我 / 火焰系）。 */
    private static boolean extinguishesFire(LivingEntity entity) {
        for (ItemStack stack : XlvbModLookup.equippedStacks(entity)) {
            if (isZhenWo(stack) || isFireImmuneSeries(stack)) {
                return true;
            }
        }
        return false;
    }

    /** 素系：{@link Su} 的 {@code su} / {@code juezhe} / {@code tianhui} 三档。 */
    private static boolean isSuSeries(ItemStack stack) {
        return matchesVariant(stack, Su.class, SU_VARIANTS);
    }

    /** 真我：单变体宿主，没有档位差异，按物品判定即可（与旧 {@code ZhenWo.isEquipped} 等价）。 */
    private static boolean isZhenWo(ItemStack stack) {
        return !stack.isEmpty() && stack.getItem() instanceof ZhenWo;
    }

    /** 伊甸系：{@link Eden} 的 {@code eden} / {@code cuiyao_zhi_ge} / {@code huangjin} 三档。 */
    private static boolean isEdenSeries(ItemStack stack) {
        return matchesVariant(stack, Eden.class, EDEN_VARIANTS);
    }

    /**
     * 火焰系：{@link SummerBeach} 三档（凯文 / 无烬之剑 / 救世）+ {@link Kosma} 三档。
     *
     * <p>旧工程注释写明：凯文 / 无烬之剑 / 救世「不判断手持武器」常驻生效；科斯魔系列的
     * 3 件因持有岩浆行走（{@code IFluidWalk}）一并纳入，以便真的站上岩浆表面。</p>
     */
    private static boolean isFireImmuneSeries(ItemStack stack) {
        return matchesVariant(stack, SummerBeach.class, SUMMER_BEACH_VARIANTS)
                || matchesVariant(stack, Kosma.class, KOSMA_VARIANTS);
    }

    /**
     * 「是不是该宿主的该变体」。
     *
     * <p>三层判定：宿主类型 → 变体 NBT → 白名单。变体 NBT 缺失的宿主物品按<b>基础档</b>
     * 放行（本类涉及的 4 个宿主，其基础变体 {@code su} / {@code eden} / {@code summer_beach} /
     * {@code kosma} 本来就在白名单里），这样才能与旧工程「按物品类判定」的行为对齐——
     * 命令给到手、NBT 被清掉的残缺 stack 不应该反而变成免疫失效。</p>
     */
    private static boolean matchesVariant(ItemStack stack, Class<?> host, Set<String> variants) {
        if (stack == null || stack.isEmpty() || !host.isInstance(stack.getItem())) {
            return false;
        }
        XlvbVariantNbt variantNbt = XlvbVariantNbt.read(stack);
        String variantId = variantNbt == null ? null : variantNbt.variantId().toString();
        if (variantId == null || variantId.isBlank()) {
            return true;
        }
        return variants.contains(ItemVariantKey.normalize(variantId.trim()));
    }

    // ------------------------------------------------------------------
    // 伤害源判定（全部走 DamageSource，不字符串匹配伤害类型名）
    // ------------------------------------------------------------------

    /** 实体的免疫集合里是否有一项能覆盖这次伤害。 */
    private static boolean matches(Set<ImmuneType> immunities, DamageSource source) {
        for (ImmuneType type : immunities) {
            if (matches(type, source)) {
                return true;
            }
        }
        return false;
    }

    private static boolean matches(ImmuneType type, DamageSource source) {
        switch (type) {
            case PROJECTILE:
                return isProjectile(source);
            case FIRE:
                return isFire(source);
            case SUFFOCATION:
                // 窒息 = 卡在方块里（旧 ImmunityHelper 用的就是 IN_WALL，不是 IN_WALL 之外的推断）。
                return source.is(DamageTypes.IN_WALL);
            case DROWNING:
                // DROWN 是原版溺水；IS_DROWNING 标签把模组加的溺水类伤害也纳进来（与旧实现同口径）。
                return source.is(DamageTypes.DROWN) || source.is(DamageTypeTags.IS_DROWNING);
            case CRAMMING:
                return source.is(DamageTypes.CRAMMING);
            default:
                return false;
        }
    }

    /** 火焰 / 岩浆：显式列出三条主类型，再用 IS_FIRE 标签兜住营火、岩浆块、火焰附加等。 */
    private static boolean isFire(DamageSource source) {
        return source.is(DamageTypes.IN_FIRE)
                || source.is(DamageTypes.ON_FIRE)
                || source.is(DamageTypes.LAVA)
                || source.is(DamageTypeTags.IS_FIRE);
    }

    /** 依次检查伤害标签、直接来源实体和 TaCZ 子弹标签或伤害键；不按命名空间猜测。 */
    private static boolean isProjectile(DamageSource source) {
        if (source.is(DamageTypeTags.IS_PROJECTILE)) {
            return true;
        }
        if (source.getDirectEntity() instanceof Projectile) {
            return true;
        }
        return XlDamageSources.isTaczBulletSource(source);
    }
}
