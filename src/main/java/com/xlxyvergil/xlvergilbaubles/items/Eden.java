package com.xlxyvergil.xlvergilbaubles.items;

import java.util.List;
import java.util.function.DoubleSupplier;
import java.util.function.IntSupplier;

import javax.annotation.Nullable;

import com.xlxyvergil.xlvergilbaubles.client.TooltipBuilder;
import com.xlxyvergil.xlvlib.compat.maid.MaidCompat;
import com.xlxyvergil.xlvlib.util.AttributeHelper;
import com.xlxyvergil.xlvergilbaubles.util.XlvbModLookup;
import com.xlxyvergil.xlvlib.util.ItemNbtHelper;
import com.xlxyvergil.xlvlib.util.MobEffectPoolHelper;
import com.xlxyvergil.xlvlib.variant.plain.ItemVariantDefinition;
import com.xlxyvergil.xlvlib.weapon.api.ModifierSink;
import com.xlxyvergil.xlvergilbaubles.attribute.XlAttributes;
import com.xlxyvergil.xlvergilbaubles.config.XlvbConfig;
import com.xlxyvergil.xlvergilbaubles.util.XlvbFlameMothResonance;
import com.xlxyvergil.xlvergilbaubles.util.ImaginaryResistanceHelper;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Set;

/**
 * 神之键「伊甸」系列（第四个系列，{@link #SERIES} = {@code eden_3rd}）的三档合一物品类。
 *
 * <p>旧工程里这是三个独立的类（{@code Eden} / {@code CuiyaoZhiGe} / {@code Huangjin}），
 * 三者逐行同构 —— 差别只有「配置段名 + 效果等级 + tooltip 文本」，
 * 所以折叠成一个物品类、按 {@code definitionOf(stack).id().getPath()} 分派：
 * <b>一个物品 id 对应的系列宿主 + 变体 NBT 才是档位</b>（{@code eden} / {@code cuiyao_zhi_ge} /
 * {@code huangjin}，按变体 JSON 的 {@code tier} 字段分别对应 T1 / T2 / T3）。</p>
 *
 * <p><b>属性 UUID 一律由变体 id 派生</b>（{@link #uuidFor}，RFC 4122 v3）：本工程不兼容旧存档，
 * 唯一要求是「同一 (变体, 属性) 永远算出同一个 UUID」。旧实现里的 {@code UUID.fromString}
 * 字面量（旧 {@code Eden.java:32-33}）曾因非法十六进制触发运行期崩溃，本类不再出现任何字面量 UUID。</p>
 *
 * <p><b>行为要点</b>：虚数抗性常驻（点数取本系列独立配置 {@link XlvbFlameMothResonance.Series#EDEN}）；枪械伤害按配置比例削弱（基乘算法，
 * 默认 -80%）；手枪限制下可用 {@link #applyAura} 给半径内玩家与女仆刷一层随机正面效果 ——
 * 旧 {@code Eden}（141 行）<b>没有 {@code tickWeaponMod}</b>，光环只由按键处理器
 * {@code event/EdenSeriesSkillHandler} 触发；本工程沿用这条唯一路径（{@code EdenSeriesSkillC2SPacket}
 * → {@link #applyAura}），本类只暴露静态入口 {@link #applyAura} 与冷却 {@link #auraCooldownTicks}，
 * <b>不加任何静态监听器，也不挂 tick 自动施放</b>。</p>
 */
public class Eden extends XlBoundModItem {

    /** 系列 id，与 {@code data/xlvergilbaubles/weapon_mods/*.json} 的 series 一致。 */
    public static final String SERIES = "eden_3rd";

    private static final String VARIANT_EDEN = "eden";
    private static final String VARIANT_CUIYAO_ZHI_GE = "cuiyao_zhi_ge";
    private static final String VARIANT_HUANGJIN = "huangjin";

    // ------------------------------------------------------------------ 每变体一份档案

    /**
     * 一个档位的全部差异点。
     *
     * <p>用 {@link DoubleSupplier}/{@link IntSupplier} 而不是直接取值：配置值可以在
     * {@code ModConfigEvent} 重载后变化，档案只持有取用入口，每次用到时现读。</p>
     *
     * @param auraRange            光环作用半径（格）
     * @param cooldownSeconds      技能冷却秒数（由 S5 分派器用作节奏）
     * @param buffDurationSeconds  正面效果持续秒数（下发时 ×20 转 tick）
     * @param buffAmplifier        正面效果等级（0 = I 级）
     * @param gunDamagePercent     枪械伤害倍率比例（负值 = 削弱）
     */
    private record Profile(String variantId,
                           DoubleSupplier auraRange,
                           IntSupplier cooldownSeconds,
                           IntSupplier buffDurationSeconds,
                           IntSupplier buffAmplifier,
                           DoubleSupplier gunDamagePercent,
                           ChatFormatting tooltipStyle) {
    }

    private static final Profile EDEN = new Profile(VARIANT_EDEN,
            () -> XlvbConfig.EDEN_AURA_RANGE.get(),
            () -> XlvbConfig.EDEN_COOLDOWN_SECONDS.get(),
            () -> XlvbConfig.EDEN_BUFF_DURATION_SECONDS.get(),
            () -> XlvbConfig.EDEN_BUFF_AMPLIFIER.get(),
            () -> XlvbConfig.EDEN_GUN_DAMAGE_PERCENT.get(),
            ChatFormatting.GOLD);

    private static final Profile CUIYAO_ZHI_GE = new Profile(VARIANT_CUIYAO_ZHI_GE,
            () -> XlvbConfig.CUIYAO_ZHI_GE_AURA_RANGE.get(),
            () -> XlvbConfig.CUIYAO_ZHI_GE_COOLDOWN_SECONDS.get(),
            () -> XlvbConfig.CUIYAO_ZHI_GE_BUFF_DURATION_SECONDS.get(),
            () -> XlvbConfig.CUIYAO_ZHI_GE_BUFF_AMPLIFIER.get(),
            () -> XlvbConfig.CUIYAO_ZHI_GE_GUN_DAMAGE_PERCENT.get(),
            ChatFormatting.WHITE);

    private static final Profile HUANGJIN = new Profile(VARIANT_HUANGJIN,
            () -> XlvbConfig.HUANGJIN_AURA_RANGE.get(),
            () -> XlvbConfig.HUANGJIN_COOLDOWN_SECONDS.get(),
            () -> XlvbConfig.HUANGJIN_BUFF_DURATION_SECONDS.get(),
            () -> XlvbConfig.HUANGJIN_BUFF_AMPLIFIER.get(),
            () -> XlvbConfig.HUANGJIN_GUN_DAMAGE_PERCENT.get(),
            ChatFormatting.RED);

    private static final List<Profile> PROFILES = List.of(EDEN, CUIYAO_ZHI_GE, HUANGJIN);

    public Eden() {
        super("cuiyao_zhi_ge", "eden", "huangjin");
    }

    public static boolean is(ItemStack stack) {
        return matchesAny(stack, "cuiyao_zhi_ge", "eden", "huangjin");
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

    // ================================================================== 属性（声明通道）

    /**
     * 声明虚数抗性与枪械伤害。真正写入由父类 {@code applyDeclaredEffects} 统一完成。
     *
     * <p>两条属性都是「无条件生效」（旧 {@code Eden.java:59-73} 同样不看武器类型），
     * 所以没有条件性属性需要补 0.0 兜底；但 <b>负值 0 也要照常声明</b> —— 父类只增改、
     * 从不删除本次未声明的 UUID，一旦某档把值配成 0.0 而未声明，上一档的修饰符就会残留。</p>
     */
        @Override
    protected void collectNativeModifiers(ItemStack self, ItemVariantDefinition definition, ModifierSink sink) {
        Profile profile = xlProfileOf(self);
        if (profile == null) {
            return;
        }
        CompoundTag tag = ItemNbtHelper.getTag(self);
        double resistance = XlvbFlameMothResonance.Series.EDEN.serverValue();
        sink.add(XlAttributes.imaginaryDamageResistance(), AttributeModifier.Operation.ADD_VALUE,
                resistance, "imaginary_resistance");
        sink.add(AttributeHelper.BULLET_GUNDAMAGE, AttributeModifier.Operation.ADD_MULTIPLIED_BASE,
                profile.gunDamagePercent().getAsDouble(), "gun_damage");
    }

    @Override
    protected void declareVariantModifiers(LivingEntity entity, ItemStack stack, ItemVariantDefinition definition) {
        // 虚数抗性与枪械伤害都是常驻属性，已由原生通道输出。
    }

    /** 卸载：三个变体的两条属性 UUID 全摘（多摘不存在的 UUID 是空操作）。 */
    @Override
    protected void removeVariantModifiers(LivingEntity entity) {
        for (Profile profile : PROFILES) {
            AttributeHelper.removeModifier(entity, XlAttributes.imaginaryDamageResistance(),
                    uuidFor(profile.variantId(), XlAttributes.imaginaryDamageResistance()));
            AttributeHelper.removeModifier(entity, AttributeHelper.BULLET_GUNDAMAGE,
                    uuidFor(profile.variantId(), AttributeHelper.BULLET_GUNDAMAGE));
        }
    }

    /** 修饰符名只用于调试面板显示，带上变体 id 便于排错。 */
    private static String nameOf(Profile profile, String suffix) {
        return "xlvergilbaubles." + profile.variantId() + "." + suffix;
    }

    // ================================================================== 光环（S5 分派用）

    /**
     * 给半径内的玩家与女仆施加<b>同一个</b>随机正面效果，返回实际受益者数量（0 = 没触发/没装配）。
     *
     * <p>纯静态入口，<b>唯一调用点是按键路径</b>（{@code network/EdenSeriesSkillC2SPacket#activate}）；
     * tick 侧不再自动调用 —— 旧 {@code Eden} 没有 {@code tickWeaponMod}，光环只由旧
     * {@code event/EdenSeriesSkillHandler} 按键触发，也没有「装配瞬间白送一次」的语义，
     * 所以本工程不保留任何自动首放。判定顺序与旧 {@code Eden.applyAura}（旧类:96-116）逐条一致：</p>
     * <ol>
     *   <li>持有者的主手武器装有本系列某一档；</li>
     *   <li>持有者主手或副手至少持有手枪（双持枪型检查）；改装件本身也按主手优先、副手次之查找；</li>
     *   <li>取一个随机正面效果（一次取、全程共用，旧实现同口径）；</li>
     *   <li>{@code getBoundingBox().inflate(range)} 取候选，再按 {@code distanceToSqr > range²} 二次筛除。</li>
     * </ol>
     */
    public static int applyAura(ServerLevel level, LivingEntity wearer) {
        if (level == null || wearer == null) {
            return 0;
        }
        ItemStack stack = XlvbModLookup.findFirstHeldStack(wearer, s -> Eden.is(s));
        if (stack.isEmpty()) {
            return 0;
        }
        Profile profile = xlProfileOf(stack);
        if (profile == null) {
            return 0;
        }
        MobEffect effect = MobEffectPoolHelper.randomBeneficial(wearer.getRandom());
        if (effect == null) {
            return 0;
        }
        double range = profile.auraRange().getAsDouble();
        int durationTicks = profile.buffDurationSeconds().getAsInt() * 20;
        int amplifier = profile.buffAmplifier().getAsInt();
        AABB box = wearer.getBoundingBox().inflate(range);
        List<LivingEntity> candidates = level.getEntitiesOfClass(LivingEntity.class, box,
                e -> e.isAlive() && MaidCompat.isPlayerOrMaid(e));
        int applied = 0;
        for (LivingEntity target : candidates) {
            if (wearer.distanceToSqr(target) > range * range) {
                continue;
            }
            MobEffectPoolHelper.applyEffect(target, effect, durationTicks, amplifier, wearer);
            applied++;
        }
        return applied;
    }

    /**
     * 冷却 tick 数（配置秒 × 20）：按键路径把它写进玩家 persistentData 的
     * {@code xlvergilbaubles_eden_skill_next}，这是<b>唯一</b>一把冷却键；无效变体返回 0。
     */
    public static int auraCooldownTicks(ItemStack stack) {
        Profile profile = xlProfileOf(stack);
        return profile == null ? 0 : Math.max(1, profile.cooldownSeconds().getAsInt() * 20);
    }

    @Override
    public List<String> getWeaponTypeRestriction() {
        return List.of("pistol");
    }

    // ================================================================== 矿物牵引（V 键）

    /** 矿物牵引的作用半径（格，以玩家为球心的球体）。 */
    public static final int MINERAL_RADIUS = 32;

    /** 一次最多牵引的方块数；超出按原距离由近到远截断，避免极端地形下长列爆表。 */
    private static final int MINERAL_MAX_COUNT = 2048;

    /** 单个方位最多向玩家外侧延伸多少格（越过这个距离的矿物会被丢弃）。 */
    private static final int MINERAL_MAX_OFFSET = 8;

    /**
     * 矿石标签：NeoForge 1.21 的通用标签是 {@code c:ores}
     * （Forge 1.20.1 是 {@code forge:ores}，两分支各用自己的命名空间）。
     */
    private static final TagKey<Block> ORE_TAG =
            TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath("c", "ores"));

    /** 深板岩系矿石（决定原地回填深板岩还是石头）。 */
    private static final TagKey<Block> ORE_IN_DEEPSLATE =
            TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath("c", "ores_in_ground/deepslate"));

    /** 下界岩系矿石（决定原地回填下界岩）。 */
    private static final TagKey<Block> ORE_IN_NETHERRACK =
            TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath("c", "ores_in_ground/netherrack"));

    /** 扫描到的一个矿物方块。 */
    private record Ore(BlockPos pos, BlockState state, double distSq) {
    }

    /**
     * 把玩家周围球体半径 {@link #MINERAL_RADIUS} 内的矿石搬到身边，返回实际搬运的方块数。
     *
     * <p>按原距离由近到远逐块寻找落点。找到后才回填原位并放置矿石，
     * 两次写入均使用 UPDATE_CLIENTS；没有落点时保留原矿。</p>
     */
    public static int gatherOres(ServerLevel level, Player player) {
        return gatherOresAndDrain(level, player).moved();
    }

    public record MineralResult(int moved, int cleared) {}

    public static MineralResult gatherOresAndDrain(ServerLevel level, Player player) {
        if (level == null || player == null) {
            return new MineralResult(0, 0);
        }
        int cleared = 0;
        BlockPos center = player.blockPosition();
        double maxDistSq = (double) MINERAL_RADIUS * MINERAL_RADIUS;

        List<Ore> ores = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(
                center.offset(-MINERAL_RADIUS, -MINERAL_RADIUS, -MINERAL_RADIUS),
                center.offset(MINERAL_RADIUS, MINERAL_RADIUS, MINERAL_RADIUS))) {
            double distSq = center.distSqr(pos);
            if (distSq > maxDistSq) {
                continue;
            }
            BlockState state = level.getBlockState(pos);
            // 仅清除独立流体方块，不删除含水方块。同步客户端，跳过邻居通知和形状更新。
            if (state.getBlock() instanceof LiquidBlock) {
                if (level.setBlock(pos.immutable(), Blocks.AIR.defaultBlockState(),
                        Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE)) {
                    cleared++;
                }
                continue;
            }
            if (!state.is(ORE_TAG)) {
                continue;
            }
            // 带方块实体的矿石不搬，避免把容器等内容物搬成空壳
            if (level.getBlockEntity(pos) != null) {
                continue;
            }
            ores.add(new Ore(pos.immutable(), state, distSq));
        }
        if (ores.isEmpty()) {
            return new MineralResult(0, cleared);
        }
        // 近的矿物先落位（占住玩家身边 1 格），远的沿同方向继续向外
        ores.sort(Comparator.comparingDouble(Ore::distSq));
        if (ores.size() > MINERAL_MAX_COUNT) {
            ores = new ArrayList<>(ores.subList(0, MINERAL_MAX_COUNT));
        }

        // 先保留所有原矿位置，搬走后才允许后续矿石占用。
        Set<BlockPos> reserved = new HashSet<>();
        for (Ore ore : ores) {
            reserved.add(ore.pos());
        }
        BlockPos feet = player.blockPosition();
        BlockPos head = feet.above();
        Vec3 origin = Vec3.atCenterOf(feet);
        int placedCount = 0;
        for (Ore ore : ores) {
            if (placeOre(level, origin, ore, feet, head, reserved)) {
                placedCount++;
            }
        }
        return new MineralResult(placedCount, cleared);
    }

    /**
     * 把一块矿沿「它原来相对玩家」的方向放到玩家附近（1~{@link #MINERAL_MAX_OFFSET} 格）。
     *
     * <p>直接替换落点方块；<b>基岩不破坏</b>（遇到基岩就继续往同方向外找）。
     * 玩家自身占据的脚部/头部两格、世界外、本次已占用的位置都跳过。
     * 返回是否真的放下——计数只统计成功放置的，避免「提示搬了 N 个但周围找不到」。</p>
     */
    private static boolean placeOre(ServerLevel level, Vec3 origin, Ore ore,
                                    BlockPos feet, BlockPos head, Set<BlockPos> reserved) {
        Vec3 dir = new Vec3(ore.pos().getX() + 0.5D - origin.x,
                ore.pos().getY() + 0.5D - origin.y,
                ore.pos().getZ() + 0.5D - origin.z);
        if (dir.lengthSqr() < 1.0E-4D) {
            dir = new Vec3(0.0D, 1.0D, 0.0D);
        }
        dir = dir.normalize();
        for (int step = 1; step <= MINERAL_MAX_OFFSET; step++) {
            BlockPos target = BlockPos.containing(origin.x + dir.x * step,
                    origin.y + dir.y * step, origin.z + dir.z * step);
            if (target.equals(feet) || target.equals(head) || level.isOutsideBuildHeight(target)) {
                continue;
            }
            if (target.equals(ore.pos())) {
                return false; // 已在最近落点，不推远也不重复计数
            }
            if (reserved.contains(target) || level.getBlockState(target).is(Blocks.BEDROCK)) {
                continue;
            }
            if (level.getBlockState(ore.pos()) != ore.state()
                    || !level.setBlock(ore.pos(), groundFor(ore.state()), Block.UPDATE_CLIENTS)) {
                return false;
            }
            if (!level.setBlock(target, ore.state(), Block.UPDATE_CLIENTS)) {
                level.setBlock(ore.pos(), ore.state(), Block.UPDATE_CLIENTS);
                return false;
            }
            reserved.remove(ore.pos());
            reserved.add(target);
            return true;
        }
        return false;
    }

    /** 矿石被搬走后的回填方块：深板岩矿→深板岩、下界岩矿→下界岩、其余→石头。 */
    private static BlockState groundFor(BlockState ore) {
        if (ore.is(ORE_IN_DEEPSLATE)) {
            return Blocks.DEEPSLATE.defaultBlockState();
        }
        if (ore.is(ORE_IN_NETHERRACK)) {
            return Blocks.NETHERRACK.defaultBlockState();
        }
        return Blocks.STONE.defaultBlockState();
    }

    // ================================================================== tooltip

    /**
     * tooltip：空行 → 虚数抗性 → 枪械伤害（负值走「减少」键）→ 技能说明 → 绑定提示。
     *
     * <p>技能说明只有一行 {@code tooltip.xlvergilbaubles.<变体>.aura}，参数是「半径、等级」；
     * 文案是按键语义（「按下技能键，为…格内的友方施加…级随机增益效果」）。
     * <b>不要再把它写成「每 N 秒…」的周期光环</b>：旧文案的第二参数其实传的是效果等级，
     * 结果渲染成「每1秒」，与实际「按键发动」的行为完全对不上。</p>
     */
    @Override
    public void appendTooltip(ItemStack stack, @Nullable Level level, List<Component> tooltip,
                                        TooltipFlag flag, ItemVariantDefinition definition) {
        Profile profile = xlProfileOf(stack);
        if (profile != null) {
            CompoundTag tag = ItemNbtHelper.getTag(stack);
            double resistance = XlvbFlameMothResonance.Series.EDEN.tooltipValue();
            ChatFormatting style = profile.tooltipStyle();
            String prefix = "tooltip.xlvergilbaubles." + profile.variantId();

            TooltipBuilder builder = TooltipBuilder.of(stack, tooltip);
            builder.blank();
            builder.modifier(resistance, "%.0f",
                    XlAttributes.imaginaryDamageResistance().value().getDescriptionId(), style);
            // 比例直接交给 modifierPercent（内部 ×100），配置里不再乘 100
            builder.modifierPercent(profile.gunDamagePercent().getAsDouble(), "%.0f%%",
                    AttributeHelper.BULLET_GUNDAMAGE.value().getDescriptionId(), style);
            builder.line(Component.translatable(prefix + ".aura",
                    profile.auraRange().getAsDouble(),
                    profile.buffAmplifier().getAsInt() + 1).withStyle(style));
            // 矿物牵引是独立的按键技能（默认 V），必须单独说明，否则玩家不知道有这条效果
            builder.line(Component.translatable("tooltip.xlvergilbaubles.eden_mineral_skill",
                    MINERAL_RADIUS).withStyle(style));
            // 不显示「技能冷却：N 秒」——冷却只影响按键节奏，战斗中没人会开背包看静态数字；
            // 真的按早了由 EdenSeriesSkillC2SPacket 在动作栏提示还剩多少秒。
        }
        // 父类负责「绑定后可卸性」那行（需要崩坏结晶时才加），必须放在最后
        super.appendTooltip(stack, level, tooltip, flag, definition);
    }
}
