package com.xlxyvergil.xlvergilbaubles.config;

import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

/**
 * 本 mod 的 COMMON 配置。
 *
 * <p><b>S9 会扩展本类，勿在此之外新建第二个 spec</b>：旧工程 {@code TaczCuriosConfig} 的 374 个键
 * 按 {@code WORKBREAKDOWN.md} §11 逐键切分后全部并入这一个 {@link ForgeConfigSpec}，段名与键名
 * 一律照抄旧 {@code snake_case}，保证旧 {@code tcc_curios-common.toml} 可以按键名 1:1 迁移。
 * 新建第二个 spec 会导致同一个 mod 出现两份 common 配置、迁移脚本与 S9 的键数校验（374）全部失效。</p>
 *
 * <p>本切片（S3 虚数运行时）只建三段：{@code imaginary_infection_by_tier}、
 * {@code imaginary_infection}、{@code imaginary_collapse}。数值与旧工程逐字一致。</p>
 */
public final class XlvbConfig {

    public static final ForgeConfigSpec SPEC;

    // ---------------------------------------------------------- imaginary_infection_by_tier

    /** 一档神之键可把虚数侵染堆到几层。 */
    public static final ForgeConfigSpec.IntValue TIER1_MAX_LEVEL;
    /** 二档神之键可把虚数侵染堆到几层。 */
    public static final ForgeConfigSpec.IntValue TIER2_MAX_LEVEL;
    /** 三档神之键可把虚数侵染堆到几层。 */
    public static final ForgeConfigSpec.IntValue TIER3_MAX_LEVEL;
    /** 特殊阶（终章两件：黑渊白花、真我·神恩结界）可把虚数侵染堆到几层。 */
    public static final ForgeConfigSpec.IntValue SPECIAL_MAX_LEVEL;

    // ---------------------------------------------------------- imaginary_infection

    /** 虚数侵染的最大等级上限。 */
    public static final ForgeConfigSpec.IntValue INFECTION_MAX_LEVEL;
    /** 虚数侵染 / 虚数崩解的持续时间（秒）。旧工程两个效果共用这一个键。 */
    public static final ForgeConfigSpec.IntValue INFECTION_DURATION;

    // ---------------------------------------------------------- imaginary_collapse

    /** 虚数崩解每级每秒造成 目标最大生命 × 本值 的虚数伤害。 */
    public static final ForgeConfigSpec.DoubleValue COLLAPSE_PERCENT_PER_LEVEL;

    // ---------------------------------------------------------- curio_removable_by_tier
    //
    // 档位由 key_tiers.json 决定（xlvb 私有数据），tcclib 不认识档位，所以这四个开关只能在本 mod。
    // 段名/键名/默认值全部照抄旧工程 TaczCuriosConfig，保证旧 toml 可按键名迁移。

    /** 一档饰品是否可直接卸下（true 则无需崩坏结晶）。 */
    public static final ForgeConfigSpec.BooleanValue TIER1_CURIO_REMOVABLE;
    /** 二档饰品是否可直接卸下。 */
    public static final ForgeConfigSpec.BooleanValue TIER2_CURIO_REMOVABLE;
    /** 三档饰品是否可直接卸下。 */
    public static final ForgeConfigSpec.BooleanValue TIER3_CURIO_REMOVABLE;
    /** 特殊阶（终章）饰品是否可直接卸下。 */
    public static final ForgeConfigSpec.BooleanValue SPECIAL_CURIO_REMOVABLE;

    // ---------------------------------------------------------- raven 系列（T1 xiora / T2 raven / T3 island_boom_raven）
    //
    // 三个变体共用一套语义，只差数值，所以按变体分段而不是沿用旧工程那个把所有物品塞进
    // 一个巨型 vill_v 段的写法。键名沿用本工程既有的 camelCase 风格。

    /** T1「希奥拉」护甲乘数。 */
    public static final ForgeConfigSpec.DoubleValue XIORA_ARMOR_MULTIPLIER;
    /** T1「希奥拉」移速乘数。 */
    public static final ForgeConfigSpec.DoubleValue XIORA_SPEED_MULTIPLIER;
    /** T1「希奥拉」气息遮蔽刷新间隔（tick）。 */
    public static final ForgeConfigSpec.IntValue XIORA_INVIS_REFRESH_INTERVAL;
    /** T1「希奥拉」气息遮蔽持续时间（tick）。 */
    public static final ForgeConfigSpec.IntValue XIORA_INVIS_DURATION;

    /** T2「渡鸦」护甲乘数。 */
    public static final ForgeConfigSpec.DoubleValue RAVEN_ARMOR_MULTIPLIER;
    /** T2「渡鸦」移速乘数。 */
    public static final ForgeConfigSpec.DoubleValue RAVEN_SPEED_MULTIPLIER;
    /** T2「渡鸦」气息遮蔽刷新间隔（tick）。 */
    public static final ForgeConfigSpec.IntValue RAVEN_INVIS_REFRESH_INTERVAL;
    /** T2「渡鸦」气息遮蔽持续时间（tick）。 */
    public static final ForgeConfigSpec.IntValue RAVEN_INVIS_DURATION;

    /** T3「岛爆渡鸦」护甲乘数。 */
    public static final ForgeConfigSpec.DoubleValue ISLAND_BOOM_RAVEN_ARMOR_MULTIPLIER;
    /** T3「岛爆渡鸦」移速乘数。 */
    public static final ForgeConfigSpec.DoubleValue ISLAND_BOOM_RAVEN_SPEED_MULTIPLIER;
    /** T3「岛爆渡鸦」气息遮蔽刷新间隔（tick）。 */
    public static final ForgeConfigSpec.IntValue ISLAND_BOOM_RAVEN_INVIS_REFRESH_INTERVAL;
    /** T3「岛爆渡鸦」气息遮蔽持续时间（tick）。 */
    public static final ForgeConfigSpec.IntValue ISLAND_BOOM_RAVEN_INVIS_DURATION;
    /** T3「岛爆渡鸦」再生效果等级（0 = 再生 I）。 */
    public static final ForgeConfigSpec.IntValue ISLAND_BOOM_RAVEN_REGEN_AMPLIFIER;

    // ---------------------------------------------------------- zhen_wo（真我，特殊阶单变体）

    /** 真我提供的虚数抗性点数。 */
    public static final ForgeConfigSpec.DoubleValue ZHEN_WO_IMAGINARY_RESISTANCE;
    /** 真我提供的全属性提升比例（乘法，0.5 = +50%）。 */
    public static final ForgeConfigSpec.DoubleValue ZHEN_WO_ALL_ATTRIBUTES_PERCENT;
    /** 真我结界半径（格）。 */
    public static final ForgeConfigSpec.DoubleValue ZHEN_WO_BARRIER_RADIUS;
    /** 结界内敌对目标被施加的缓慢等级（0 = 缓慢 I）。 */
    public static final ForgeConfigSpec.IntValue ZHEN_WO_SLOWNESS_AMPLIFIER;
    /** 结界缓慢效果的持续时间（秒）。 */
    public static final ForgeConfigSpec.IntValue ZHEN_WO_SLOWNESS_DURATION_SECONDS;
    /** 结界持续时间（秒），到点自动结束，期间按键不会续期。 */
    public static final ForgeConfigSpec.IntValue ZHEN_WO_BARRIER_DURATION_SECONDS;
    /** 佩戴时的减伤：保留 (1 - 本值) 的伤害。 */
    public static final ForgeConfigSpec.DoubleValue ZHEN_WO_DAMAGE_TAKEN_FACTOR;
    /** 抗性提升效果等级（4 = 抗性 V）。 */
    public static final ForgeConfigSpec.IntValue ZHEN_WO_RESISTANCE_LEVEL;
    /** 伤害吸收（黄心）保底值，2 点 = 1 颗黄心。 */
    public static final ForgeConfigSpec.DoubleValue ZHEN_WO_ABSORPTION_AMOUNT;
    /** 伤害吸收补充间隔（秒）。 */
    public static final ForgeConfigSpec.IntValue ZHEN_WO_ABSORPTION_INTERVAL;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();

        builder.comment("虚数侵染按神之键阶位决定的堆叠上限").push("imaginary_infection_by_tier");
        TIER1_MAX_LEVEL = builder
                .comment("一档神之键施加虚数侵染时的最大层数")
                .defineInRange("tier1MaxLevel", 2, 1, 99);
        TIER2_MAX_LEVEL = builder
                .comment("二档神之键施加虚数侵染时的最大层数")
                .defineInRange("tier2MaxLevel", 4, 1, 99);
        TIER3_MAX_LEVEL = builder
                .comment("三档神之键施加虚数侵染时的最大层数")
                .defineInRange("tier3MaxLevel", 6, 1, 99);
        SPECIAL_MAX_LEVEL = builder
                .comment("特殊阶（终章两件）施加虚数侵染时的最大层数")
                .defineInRange("specialMaxLevel", 9, 1, 99);
        builder.pop();

        builder.comment("虚数侵染").push("imaginary_infection");
        INFECTION_MAX_LEVEL = builder
                .comment("虚数侵染的最大等级上限")
                .defineInRange("maxLevel", 99, 1, 99);
        INFECTION_DURATION = builder
                .comment("虚数侵染的持续时间（秒）；虚数崩解共用此值")
                .defineInRange("duration", 15, 1, 300);
        builder.pop();

        builder.comment("虚数崩解").push("imaginary_collapse");
        COLLAPSE_PERCENT_PER_LEVEL = builder
                .comment("虚数崩解每级每秒造成 目标最大生命 × 本值 的虚数伤害（0.025 = 2.5%）")
                .defineInRange("percentPerLevel", 0.025D, 0.0D, 1.0D);
        builder.pop();

        builder.comment("按阶位控制神之键/逐火之蛾饰品能否直接卸下"
                        + "（阶位由 data/xlvergilbaubles/key_tiers.json 决定；"
                        + "true = 可直接卸下且不消耗崩坏结晶，false = 维持原限制）")
                .push("curio_removable_by_tier");
        TIER1_CURIO_REMOVABLE = builder
                .comment("1阶饰品是否可直接卸下 (默认: true)")
                .define("tier1", true);
        TIER2_CURIO_REMOVABLE = builder
                .comment("2阶饰品是否可直接卸下 (默认: true)")
                .define("tier2", true);
        TIER3_CURIO_REMOVABLE = builder
                .comment("3阶饰品是否可直接卸下 (默认: false)")
                .define("tier3", false);
        SPECIAL_CURIO_REMOVABLE = builder
                .comment("特殊饰品(黑渊白花/天火劫灭·无烬终焉/神恩结界/真我)是否可直接卸下 (默认: false)")
                .define("special", false);
        builder.pop();

        // ------------------------------------------------------ raven_3rd 系列（三档同一套语义）

        builder.comment("T1「希奥拉」（xiora）—— 手持狙击枪时生效的护甲/移速，以及气息遮蔽")
                .push("xiora");
        XIORA_ARMOR_MULTIPLIER = builder
                .comment("护甲乘数 (默认: -0.2 = 护甲降低20%)")
                .defineInRange("armorMultiplier", -0.2D, -1.0D, 100.0D);
        XIORA_SPEED_MULTIPLIER = builder
                .comment("移速乘数 (默认: 0.5 = +50%)")
                .defineInRange("speedMultiplier", 0.5D, -1.0D, 100.0D);
        XIORA_INVIS_REFRESH_INTERVAL = builder
                .comment("气息遮蔽刷新间隔 (tick, 默认: 580 = 29秒)")
                .defineInRange("invisRefreshInterval", 580, 20, 72000);
        XIORA_INVIS_DURATION = builder
                .comment("气息遮蔽持续时间 (tick, 默认: 600 = 30秒)")
                .defineInRange("invisDuration", 600, 20, 72000);
        builder.pop();

        builder.comment("T2「渡鸦」（raven）—— 与希奥拉同语义，仅数值不同")
                .push("raven");
        RAVEN_ARMOR_MULTIPLIER = builder
                .comment("护甲乘数 (默认: -0.4 = 护甲降低40%)")
                .defineInRange("armorMultiplier", -0.4D, -1.0D, 100.0D);
        RAVEN_SPEED_MULTIPLIER = builder
                .comment("移速乘数 (默认: 1.0 = +100%)")
                .defineInRange("speedMultiplier", 1.0D, -1.0D, 100.0D);
        RAVEN_INVIS_REFRESH_INTERVAL = builder
                .comment("气息遮蔽刷新间隔 (tick, 默认: 480 = 24秒)")
                .defineInRange("invisRefreshInterval", 480, 1, 12000);
        RAVEN_INVIS_DURATION = builder
                .comment("气息遮蔽持续时间 (tick, 默认: 600 = 30秒)")
                .defineInRange("invisDuration", 600, 1, 12000);
        builder.pop();

        builder.comment("T3「岛爆渡鸦」（island_boom_raven）—— 额外每 200 tick 给一次再生")
                .push("island_boom_raven");
        ISLAND_BOOM_RAVEN_ARMOR_MULTIPLIER = builder
                .comment("护甲乘数 (默认: -0.4 = 护甲降低40%)")
                .defineInRange("armorMultiplier", -0.4D, -1.0D, 100.0D);
        ISLAND_BOOM_RAVEN_SPEED_MULTIPLIER = builder
                .comment("移速乘数 (默认: 1.0 = +100%)")
                .defineInRange("speedMultiplier", 1.0D, -1.0D, 100.0D);
        ISLAND_BOOM_RAVEN_INVIS_REFRESH_INTERVAL = builder
                .comment("气息遮蔽刷新间隔 (tick, 默认: 380 = 19秒)")
                .defineInRange("invisRefreshInterval", 380, 1, 12000);
        ISLAND_BOOM_RAVEN_INVIS_DURATION = builder
                .comment("气息遮蔽持续时间 (tick, 默认: 600 = 30秒)")
                .defineInRange("invisDuration", 600, 1, 12000);
        ISLAND_BOOM_RAVEN_REGEN_AMPLIFIER = builder
                .comment("生命恢复等级 (默认: 1 = 再生 II；佩戴即生效，每 200 tick = 10 秒刷新一次，时长 2400 tick = 2 分钟)")
                .defineInRange("regenAmplifier", 1, 0, 10);
        builder.pop();

        builder.comment("特殊阶「真我」（zhen_wo）—— 结界与减伤")
                .push("zhen_wo");
        ZHEN_WO_IMAGINARY_RESISTANCE = builder
                .comment("虚数抗性点数 (默认: 60.0)")
                .defineInRange("imaginaryResistance", 60.0D, -100.0D, 100.0D);
        ZHEN_WO_ALL_ATTRIBUTES_PERCENT = builder
                .comment("全属性提升比例（乘法）(默认: 0.5 = +50%)")
                .defineInRange("allAttributesPercent", 0.5D, -1.0D, 100.0D);
        ZHEN_WO_BARRIER_RADIUS = builder
                .comment("结界半径 (格, 默认: 64.0)")
                .defineInRange("barrierRadius", 64.0D, 1.0D, 512.0D);
        ZHEN_WO_SLOWNESS_AMPLIFIER = builder
                .comment("结界内缓慢等级 (0=缓慢I，默认 8 = 缓慢IX)")
                .defineInRange("slownessAmplifier", 8, 0, 255);
        ZHEN_WO_SLOWNESS_DURATION_SECONDS = builder
                .comment("缓慢持续时间 (秒, 默认: 60)")
                .defineInRange("slownessDurationSeconds", 60, 1, 600);
        ZHEN_WO_BARRIER_DURATION_SECONDS = builder
                .comment("结界持续时间 (秒, 默认: 30；到点自动结束，持续期间按技能键不会续期)")
                .defineInRange("barrierDurationSeconds", 30, 1, 600);
        ZHEN_WO_DAMAGE_TAKEN_FACTOR = builder
                .comment("佩戴时的伤害承受比例 (默认: 0.8 = 减伤20%)")
                .defineInRange("damageTakenFactor", 0.8D, 0.0D, 1.0D);
        ZHEN_WO_RESISTANCE_LEVEL = builder
                .comment("抗性提升效果等级 (默认: 4 = 抗性V)")
                .defineInRange("resistanceLevel", 4, 0, 10);
        ZHEN_WO_ABSORPTION_AMOUNT = builder
                .comment("伤害吸收保底值 (默认: 600，2 点 = 1 颗黄心)")
                .defineInRange("absorptionAmount", 600.0D, 1.0D, 100000.0D);
        ZHEN_WO_ABSORPTION_INTERVAL = builder
                .comment("伤害吸收补充间隔 (秒, 默认: 5)")
                .defineInRange("absorptionInterval", 5, 1, 3600);
        builder.pop();

        SPEC = builder.build();
    }

    private XlvbConfig() {
    }

    /**
     * 注册 COMMON 配置。必须由主类在构造期调用（{@code ModConfig} 只允许在 mod 加载阶段登记）。
     * 文件落在 {@code config/xlvergilbaubles-common.toml}。
     */
    public static void register(FMLJavaModLoadingContext context) {
        context.registerConfig(ModConfig.Type.COMMON, SPEC);
    }
}
