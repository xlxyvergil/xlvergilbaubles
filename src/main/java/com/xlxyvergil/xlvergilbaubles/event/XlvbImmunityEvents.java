package com.xlxyvergil.xlvergilbaubles.event;

import net.neoforged.neoforge.common.NeoForge;
import java.util.EnumSet;
import java.util.Set;

import com.xlxyvergil.tcclib.compat.maid.MaidCompat;
import com.xlxyvergil.tcclib.util.CurioSearchHelper;
import com.xlxyvergil.tcclib.variant.VariantNbt;
import com.xlxyvergil.xlvergilbaubles.core.XlDamageSources;
import com.xlxyvergil.xlvergilbaubles.items.Eden;
import com.xlxyvergil.xlvergilbaubles.items.Kosma;
import com.xlxyvergil.xlvergilbaubles.items.Su;
import com.xlxyvergil.xlvergilbaubles.items.SummerBeach;
import com.xlxyvergil.xlvergilbaubles.items.ZhenWo;

import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.EntityHitResult;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;

/**
 * 伤害免疫 / 保护分派器（P0）：把旧工程 TaczCurios 的 4 个免疫处理器整族移植过来。
 *
 * <p><b>为什么单独成类</b>：这 4 族免疫在旧工程里是 4 个互不相干的 {@code LivingAttackEvent}
 * 监听器（素系 / 真我 / 伊甸系 / 火焰系），语义是「佩戴者常驻硬免疫」，与本工程的
 * {@code LivingIncomingDamageEvent} 数值改写组（{@link XlvbMeleeEvents} 的 {@code retainFactor} 比例减伤）
 * 是<b>两件事</b>：免疫走 {@code LivingAttackEvent#setCanceled}，在伤害结算之前整条掐断；
 * 比例减伤走 {@code LivingIncomingDamageEvent#setAmount}。混进 {@link XlvbMeleeEvents} 会让「免疫」
 * 退化成「减伤 100%」——仍然吃击退、吃火焰点燃、吃弹射物命中特效。</p>
 *
 * <p><b>旧工程 → 新工程的身份搬迁</b>：旧工程是「一件饰品一个物品类」，新工程是
 * 「1 宿主物品 + N 变体 NBT」，所以判定必须<b>按变体 id</b>，不能按物品类：</p>
 * <ul>
 *   <li>旧 {@code Su} / {@code Juezhe} / {@code Tianhui} → {@link Su} 的变体
 *       {@code su} / {@code juezhe} / {@code tianhui}；</li>
 *   <li>旧 {@code ZhenWo} → {@link ZhenWo} 的单变体 {@link ZhenWo#VARIANT_ID}；</li>
 *   <li>旧 {@code Eden} / {@code CuiyaoZhiGe} / {@code Huangjin} → {@link Eden} 的变体
 *       {@code eden} / {@code cuiyao_zhi_ge} / {@code huangjin}；</li>
 *   <li>旧 {@code SummerBeach} / {@code BrahmaBeasts} / {@code Salvation} → {@link SummerBeach}
 *       的变体 {@code summer_beach} / {@code brahma_beasts} / {@code salvation}；</li>
 *   <li>旧 {@code Kosma} / {@code LimingZhiShao} / {@code Xuguang} → {@link Kosma} 的变体
 *       {@code kosma} / {@code liming_zhi_shao} / {@code xuguang}。</li>
 * </ul>
 *
 * <p>变体常量在各自 item 类里是 {@code private}（宿主不对外暴露档位表），这里按变体 id
 * 字面量写死并在注释里标出宿主出处——与 {@code XlvbMeleeEvents} 按 {@code retainFactor}
 * 分流的口径一致。</p>
 *
 * <p><b>覆盖范围与旧工程完全一致</b>：只对「玩家 + 女仆（TLM）」生效，走
 * {@link MaidCompat#isPlayerOrMaid}，不扩大到其它生物，也不缩小（女仆在旧工程里同样吃这 4 族免疫）。</p>
 *
 * <p><b>优先级占位</b>见 {@link XlvbEvents} 的类注释：本类新增
 * {@code LivingAttackEvent/HIGHEST}、{@code ProjectileImpactEvent/LOWEST}、
 * {@code LivingEvent.LivingTickEvent/NORMAL} 三个组合，与既有订阅全部错开。</p>
 */
public final class XlvbImmunityEvents {

    /**
     * 免疫类别（旧 {@code ImmunityHelper.Type} 的一对一移植）。
     *
     * <p>保留「类别」这一层是因为旧实现的语义就是「某族饰品 → 一组类别」，直接搬过来
     * 可逐条对照，不需要反推。</p>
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

    /**
     * 免伤的唯一裁决点：{@code LivingAttackEvent} 在伤害结算<b>之前</b>触发，取消后不进入
     * {@code LivingIncomingDamageEvent}，因此连击退、护甲损耗、受击特效一并消失——这正是旧工程的行为。
     *
     * <p>取 {@code HIGHEST}：免疫是硬否决，必须先于任何「加伤 / 减伤 / 转伤」监听器落地；
     * 若排在后面，别人的监听器已经按「会受伤」算完一遍，取消反而产生副作用（例如
     * {@code XlvbMeleeEvents} 的虚数加成观察组已经记账）。</p>
     */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingAttack(LivingIncomingDamageEvent event) {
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
        // 旧 ImmunityHelper.cancelDamage 的同款副作用：吃到火伤时顺手把身上的火清掉，
        // 否则「免了这次伤害」之后玩家仍然处于燃烧状态，下一个 tick 又是一次伤害判定。
        if (immunities.contains(ImmuneType.FIRE) && isFire(source)) {
            entity.clearFire();
        }
        event.setCanceled(true);
    }

    /**
     * 弹射物穿透：除了取消伤害，还要让弹射物<b>不命中</b>本体。
     *
     * <p>{@code LivingAttackEvent} 的取消只能拦住伤害，弹射物自身仍会插在身上/触发命中
     * 判定（着火箭点燃、末影珍珠、投掷物破碎音效）。旧实现用
     * {@code ImpactResult.SKIP_ENTITY} 让弹射物直接穿过——对应 tooltip 的
     * 「免疫弹射物（弹射物无法命中）」。</p>
     *
     * <p>取 {@code LOWEST}：{@code ImpactResult} 是「最后一个说话的人说了算」，
     * Apotheosis / TACZ 之类会改写命中结果，本族免疫要当最终裁决，所以排在最后。</p>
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
            // 1.21.1 的 ProjectileImpactEvent 可取消，等效于旧的 ImpactResult.SKIP_ENTITY
            event.setCanceled(true);
        }
    }

    /**
     * 持续灭火：真我（五类全给）与火焰系（SummerBeach 三档 / Kosma 三档）佩戴者身上不留火。
     *
     * <p><b>不做全服遍历</b>：{@code LivingTickEvent} 对每个 living 实体每 tick 都触发，
     * 因此这里按「最便宜的门槛→最贵的查询」逐级早退：</p>
     * <ol>
     *   <li>{@code isOnFire()} 为假直接返回（绝大多数实体绝大多数 tick 都走这条）；</li>
     *   <li>{@code MaidCompat.isPlayerOrMaid} 为假返回（女仆兼容未安装时连类都不碰）；</li>
     *   <li>最后才查佩戴——{@link CurioSearchHelper} 内部按 {@code tickCount} 做每实体每 tick
     *       快照，同一 tick 内多次查询只算一次槽位扫描。</li>
     * </ol>
     */
    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onLivingTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof LivingEntity entity)) {
            return;
        }
        if (entity.level().isClientSide()) {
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
    // 佩戴判定
    // ------------------------------------------------------------------

    /**
     * 旧工程所有免疫处理器的共同前置条件：只对玩家与女仆生效，且客户端不处理
     * （{@code LivingAttackEvent} 与 {@code ProjectileImpactEvent} 在客户端也会触发，
     * 旧实现在两端各自判定，这里统一在同一处过闸）。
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
        for (ItemStack stack : CurioSearchHelper.equippedStacks(entity)) {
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

    /** 佩戴者是否属于「每 tick 需要灭火」的两族（真我 / 火焰系）。 */
    private static boolean extinguishesFire(LivingEntity entity) {
        for (ItemStack stack : CurioSearchHelper.equippedStacks(entity)) {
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
        VariantNbt variantNbt = VariantNbt.read(stack);
        String variantId = variantNbt == null ? null : variantNbt.variantId().toString();
        if (variantId == null || variantId.isBlank()) {
            return true;
        }
        String bare = variantId.trim();
        int colon = bare.indexOf(':');
        return variants.contains(colon >= 0 ? bare.substring(colon + 1) : bare);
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

    /**
     * 弹射物：标签优先，其次看直接来源实体是不是 {@link Projectile}，最后补 TACZ 子弹。
     *
     * <p><b>与旧实现的唯一有意偏差</b>：旧 {@code ImmunityHelper} 的兜底是
     * 「伤害类型不在 {@code minecraft} 命名空间就算弹射物」。那条兜底的真实目的是把
     * <b>TACZ 子弹</b>（模组自定义伤害类型，既不在 {@code IS_PROJECTILE} 标签里、直接来源实体
     * 也不一定是 {@link Projectile}）纳进弹射物免疫，tooltip 的「免疫弹射物」才对枪械成立；
     * 但它的副作用是「其它模组的一切自定义伤害（法术、魔法、真伤）也一并免疫」，属于过宽。
     * 本工程已有精确入口 {@link XlDamageSources#isTaczBulletSource}（先查 {@code tacz:bullets}
     * 标签、再退回四个旧子弹键），因此这里改用精确判定：<b>tooltip 承诺的「弹射物 + 子弹」
     * 一条不少，只是不再误免其它模组的非弹射物伤害</b>。</p>
     */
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
