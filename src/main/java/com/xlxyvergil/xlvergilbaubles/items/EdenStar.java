package com.xlxyvergil.xlvergilbaubles.items;

import java.util.List;
import java.util.function.DoubleSupplier;

import javax.annotation.Nullable;

import com.tacz.guns.api.event.common.EntityHurtByGunEvent;
import com.xlxyvergil.xlvergilbaubles.client.TooltipBuilder;
import com.xlxyvergil.tcclib.compat.maid.MaidCompat;
import com.xlxyvergil.xlvergilbaubles.util.XlvbModLookup;
import com.xlxyvergil.tcclib.util.GunTypeChecker;
import com.xlxyvergil.tcclib.variant.plain.ItemVariantDefinition;
import com.xlxyvergil.xlvergilbaubles.config.XlvbConfig;
import com.xlxyvergil.xlvergilbaubles.util.ImaginaryConversionHelper;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * 神之键「伊甸之星」系列（{@link #SERIES} = {@code eden_tdk}）的三档合一物品类。
 *
 * <p>旧工程里是三档三个类：{@code EdenStar}（T1）、{@code TuntianZhijian}（T2）、
 * {@code QidianChonggou}（T3）。三档<b>都没有佩戴者属性</b>，差异只有两处：</p>
 * <ul>
 *   <li><b>范围传送封锁</b>（T1 16 格 / T2 32 格 / T3 64 格）：范围内有佩戴者时，
 *       非玩家、非女仆实体的末影珍珠 / 紫颂果 / {@code /tp} / {@code /spreadplayers} 传送全部取消。
 *       旧实现是每个类各写 5 个 {@code @SubscribeEvent}，本工程折叠成
 *       {@link #blocksTeleport(Entity)} 一个静态入口，由 S5 在 5 个 {@code EntityTeleportEvent}
 *       子类里统一调用。</li>
 *   <li><b>T3 额外的枪伤转虚数</b>（旧 {@code QidianChonggou.onGunHurtPre}），经
 *       {@link ImaginaryConversionHelper} 的转伤门登记。</li>
 * </ul>
 *
 * <p><b>关于「伊甸线的治疗 / 复生效果」</b>：旧 T1/T2/T3 三个类<b>完全没有</b>治疗、回血、
 * 复活或 {@code LivingDeathEvent} / {@code LivingDamageEvent} 逻辑，只有上面两条，
 * 所以本类不实现任何治疗或复生机制。</p>
 *
 * <p><b>属性</b>：三档都不声明修饰符（旧 {@code declareModifiers} / {@code removeModifiers} 全空）。
 * 将来若加属性，必须三档都声明（不生效写 {@code 0.0}），不能靠 {@code removeModifier}。</p>
 */
public class EdenStar extends XlBoundCurioItem {

    /** 系列 id，与 {@code data/xlvergilbaubles/curio_variants/*.json} 的 series 一致。 */
    public static final String SERIES = "eden_tdk";

    private static final String VARIANT_EDEN_STAR = "eden_star";
    private static final String VARIANT_TUNTIAN_ZHIJIAN = "tuntian_zhijian";
    private static final String VARIANT_QIDIAN_CHONGGOU = "qidian_chonggou";

    static {
        // 旧 QidianChonggou.onGunHurtPre：把手枪枪伤转成虚数伤害
        ImaginaryConversionHelper.registerConversionGate(EdenStar::shouldConvert);
    }

    // ------------------------------------------------------------------ 每变体一份档案

    /**
     * 一个档位的全部差异点。
     *
     * @param teleportRange     传送封锁半径（格，配置值）
     * @param convertsGunDamage 枪伤是否转虚数（仅 T3）
     */
    private record Profile(String variantId,
                           DoubleSupplier teleportRange,
                           boolean convertsGunDamage,
                           ChatFormatting tooltipStyle) {
    }

    private static final Profile EDEN_STAR = new Profile(VARIANT_EDEN_STAR,
            () -> XlvbConfig.EDEN_STAR_TELEPORT_RANGE.get(),
            false,
            ChatFormatting.GOLD);

    private static final Profile TUNTIAN_ZHIJIAN = new Profile(VARIANT_TUNTIAN_ZHIJIAN,
            () -> XlvbConfig.TUNTIAN_ZHIJIAN_TELEPORT_RANGE.get(),
            false,
            ChatFormatting.AQUA);

    private static final Profile QIDIAN_CHONGGOU = new Profile(VARIANT_QIDIAN_CHONGGOU,
            () -> XlvbConfig.QIDIAN_CHONGGOU_TELEPORT_RANGE.get(),
            true,
            ChatFormatting.RED);

    private static final List<Profile> PROFILES = List.of(EDEN_STAR, TUNTIAN_ZHIJIAN, QIDIAN_CHONGGOU);

    public EdenStar(Properties properties) {
        super(properties, "eden_star", "qidian_chonggou", "tuntian_zhijian");
    }

    /** 取栈对应的档位档案；无效变体（无 NBT / 无定义 / 别的系列）返回 {@code null}。 */
    @Nullable
    private static Profile xlProfileOf(ItemStack stack) {
        ItemVariantDefinition definition = definitionOf(stack);
        if (definition == null) {
            return null;
        }
        String path = definition.id().getPath();
        for (Profile profile : PROFILES) {
            if (profile.variantId().equals(path)) {
                return profile;
            }
        }
        return null;
    }

    /** 取佩戴者的档位档案；未佩戴本物品返回 {@code null}。 */
    @Nullable
    private static Profile profileOfWearer(@Nullable LivingEntity entity) {
        if (entity == null) {
            return null;
        }
        ItemStack worn = XlvbModLookup.findFirstEquippedStack(entity,
                stack -> stack.getItem() instanceof EdenStar);
        if (worn == null || worn.isEmpty()) {
            return null;
        }
        return xlProfileOf(worn);
    }

    /** 三档里最大的封锁半径（用于一次性收集候选女仆，避免逐档重复扫描）。 */
    private static double maxTeleportRange() {
        double max = 0.0D;
        for (Profile profile : PROFILES) {
            max = Math.max(max, profile.teleportRange().getAsDouble());
        }
        return max;
    }

    // ================================================================== 属性（声明通道）

    /**
     * 本系列三档在旧工程里都不带佩戴者属性（旧 {@code declareModifiers} 全空），因此这里不声明任何修饰符。
     */
    @Override
    protected void declareVariantModifiers(LivingEntity entity, ItemStack stack, ItemVariantDefinition definition) {
        // 无属性：三档都不声明任何修饰符
    }

    /** 卸载钩子：没有声明过属性，无 UUID 可摘。 */
    @Override
    protected void removeVariantModifiers(LivingEntity entity) {
        // 无属性：三档都没有声明过修饰符
    }

    @Override
    public List<String> getWeaponTypeRestriction() {
        return List.of("pistol");
    }

    @Override
    public boolean isEventDriven() {
        return true;
    }

    // ================================================================== 事件入口（S5 调用）

    /**
     * 传送封锁判定 —— 旧 {@code EdenStar.handleTeleport} / {@code TuntianZhijian.handleTeleport} /
     * {@code QidianChonggou.handleTeleport}（三者同构）。
     *
     * <p><b>(事件, 优先级, 触发条件)</b>：{@code EntityTeleportEvent} 的五个子类
     * —— {@code EntityTeleportEvent.EnderEntity} / {@code EnderPearl} / {@code ChorusFruit} /
     * {@code TeleportCommand} / {@code SpreadPlayersCommand}，优先级 {@code NORMAL}，
     * 由 S5 统一转调本方法，返回 {@code true} 时调用方执行 {@code event.setCanceled(true)}。</p>
     *
     * <p>命中条件：被传送实体<b>不是</b>玩家/女仆、服务端；附近（按每档各自的半径）存在
     * 佩戴本物品且手持手枪的玩家或女仆。</p>
     *
     * <p><b>有意偏离</b>：旧实现每个档位类各订阅 5 个事件、并且只认自己那个类；
     * 这里三档共用一次扫描（半径取三档最大值收集，再按实际档位半径判定），
     * 语义完全等价，玩家同时被多个佩戴者保护时同样取消。</p>
     */
    public static boolean blocksTeleport(@Nullable Entity entity) {
        if (entity == null) {
            return false;
        }
        Level level = entity.level();
        if (level.isClientSide() || !(level instanceof ServerLevel serverLevel)) {
            return false;
        }
        // 玩家与女仆自己的传送不受限制（保护对象是「它们」，不是它们自己的位移）
        if (entity instanceof Player || MaidCompat.isMaid(entity)) {
            return false;
        }
        double searchRadius = maxTeleportRange();
        if (searchRadius <= 0.0D) {
            return false;
        }
        // 玩家：服务端在线列表即可（旧实现就是遍历 serverLevel.players()）
        for (Player player : serverLevel.players()) {
            if (blocksFor(player, entity)) {
                return true;
            }
        }
        // 女仆：半径内扫描（女仆不是真实玩家，必须在世界里找）
        for (LivingEntity maid : MaidCompat.getMaidsNear(serverLevel, entity.blockPosition(), searchRadius)) {
            if (blocksFor(maid, entity)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 单个潜在保护者是否封锁这次传送。
     *
     * <p>旧实现逐条：{@code findFirstEquippedStack} → 非空 → {@code matchesRestriction} →
     * {@code distanceToSqr <= range²}。这里把 {@code matchesRestriction} 换成
     * {@link #profileOfWearer} + {@link GunTypeChecker#isHoldingPistol}，效果一致
     * （本系列 {@code getWeaponTypeRestriction()} 就是 {@code pistol}）。</p>
     */
    private static boolean blocksFor(@Nullable LivingEntity holder, Entity entity) {
        if (holder == null || holder == entity || holder.level() != entity.level()) {
            return false;
        }
        Profile profile = profileOfWearer(holder);
        if (profile == null || !GunTypeChecker.isHoldingPistol(holder)) {
            return false;
        }
        double range = Math.max(0.0D, profile.teleportRange().getAsDouble());
        return holder.distanceToSqr(entity) <= range * range;
    }

    /**
     * T3 的枪伤转虚数判定 —— 旧 {@code QidianChonggou.onGunHurtPre}。
     *
     * <p><b>事件, 优先级, 触发条件</b>：{@code EntityHurtByGunEvent.Pre}（HIGH，由
     * {@link ImaginaryConversionHelper} 的转伤门统一调用）—— 服务端、攻击者佩戴
     * {@code qidian_chonggou} 档。</p>
     *
     * <p><b>不判枪种</b>：旧 {@code QidianChonggou.onGunHurtPre} 只判「佩戴」，本实现一致 ——
     * 本方法里<b>没有</b>任何武器判定（{@code getWeaponTypeRestriction()} 只约束属性声明通道，
     * 不参与转伤门）。</p>
     */
    public static boolean shouldConvert(EntityHurtByGunEvent.Pre event) {
        if (event == null) {
            return false;
        }
        LivingEntity attacker = event.getAttacker();
        if (attacker == null || attacker.level().isClientSide()) {
            return false;
        }
        Profile profile = profileOfWearer(attacker);
        if (profile == null || !profile.convertsGunDamage()) {
            return false;
        }
        return true;
    }

    // ================================================================== tooltip

    /**
     * 效果文案对齐 TCC 1.5.7 的 {@code EdenStar} / {@code TuntianZhijian} / {@code QidianChonggou}：
     * 紧跟头部、不加前导空行；三档均为金色「范围内禁止瞬移」，仅 T3 奇点重构多一行金色
     * 「伤害转化为虚数伤害」。
     */
    @Override
    protected void appendVariantTooltip(ItemStack stack, @Nullable Level level, List<Component> tooltip,
                                        TooltipFlag flag, ItemVariantDefinition definition) {
        Profile profile = xlProfileOf(stack);
        if (profile != null) {
            TooltipBuilder builder = TooltipBuilder.of(stack, tooltip);
            builder.line(Component.translatable("item.xlvergilbaubles.golden.key_effect",
                    (int) profile.teleportRange().getAsDouble()).withStyle(ChatFormatting.GOLD));
            if (profile.convertsGunDamage()) {
                builder.line(Component.translatable("tooltip.xlvergilbaubles.gun_to_imaginary")
                        .withStyle(ChatFormatting.GOLD));
            }
            builder.blank();
        }
        // 父类负责「绑定后可卸性」那行（需要崩坏结晶时才加），必须放在最后
        super.appendVariantTooltip(stack, level, tooltip, flag, definition);
    }
}
