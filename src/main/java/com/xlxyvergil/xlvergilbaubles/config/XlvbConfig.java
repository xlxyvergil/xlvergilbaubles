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
