package com.xlxyvergil.xlvergilbaubles.config;

import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

import java.util.List;

/**
 * 本 mod 的 COMMON 配置。
 *
 * <p><b>只承载 xlvb（神之键 / 虚数机制）自己的配置</b>：共 80 个段、237 个键，集中在这一个配置 spec。
 * 枪械、祝福、商店、方块、融合、Riven 等配置归 TCC，不在本类。
 * 段名使用叶子段名，不带宽前缀；键名统一为短驼峰（如 {@code xiora.armorMultiplier}）。</p>
 *
 * <p><b>不要在本类之外新建第二个 spec</b>：同一 mod 出现两份 common 配置会让配置同步与键数校验失效。</p>
 *
 * <p><b>兼容键</b>：{@code kikaku_ichijin} 与 {@code pado_door_easter_egg} 两段共 6 个键（类型、默认值、
 * 上下界、注释与原配置一致）目前没有 Java 读取点，但属于对外承诺的 TOML 契约，请勿当成死键删除。</p>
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
    /** 虚数侵染 / 虚数崩解的持续时间（秒）。虚数侵染与虚数崩解共用这一个键。 */
    public static final ForgeConfigSpec.IntValue INFECTION_DURATION;

    // ---------------------------------------------------------- imaginary_collapse

    /** 虚数崩解每级每秒造成 目标最大生命 × 本值 的虚数伤害。 */
    public static final ForgeConfigSpec.DoubleValue COLLAPSE_PERCENT_PER_LEVEL;

    // ---------------------------------------------------------- raven 系列（T1 xiora / T2 raven / T3 island_boom_raven）
    //
    // 三个变体共用一套语义，只差数值，所以按变体分段而不是沿用旧工程那个把所有物品塞进
    // 一个巨型 vill_v 段的写法。键名沿用本工程既有的 camelCase 风格。

    /** raven_3rd（樱）全系列（T1/T2/T3 共用）提供的基础虚数抗性点数；默认 58.0。 */
    public static final ForgeConfigSpec.DoubleValue XIORA_IMAGINARY_RESISTANCE;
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

    /** 真我提供的虚数抗性点数（独立配置，默认 80.0）。 */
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
    /** 装配时的减伤：保留 (1 - 本值) 的伤害。 */
    public static final ForgeConfigSpec.DoubleValue ZHEN_WO_DAMAGE_TAKEN_FACTOR;
    /** 抗性提升效果等级（4 = 抗性 V）。 */
    public static final ForgeConfigSpec.IntValue ZHEN_WO_RESISTANCE_LEVEL;
    /** 伤害吸收（黄心）保底值，2 点 = 1 颗黄心。 */
    public static final ForgeConfigSpec.DoubleValue ZHEN_WO_ABSORPTION_AMOUNT;
    /** 伤害吸收补充间隔（秒）。 */
    public static final ForgeConfigSpec.IntValue ZHEN_WO_ABSORPTION_INTERVAL;

    // ---------------------------------------------------------- su_3rd 系列（T1 su / T2 juezhe / T3 tianhui）
    //
    // 三个变体共用「最大生命值惩罚 + 虚数抗性 + 抗性提升」一套语义，只差数值与
    // T3 的「按抗性折算减伤」算法。默认值与上下界沿用既有数值，键名用短驼峰。

    /** su_3rd（苏）全系列（T1/T2/T3 共用）提供的基础虚数抗性点数；默认 70.0。 */
    public static final ForgeConfigSpec.DoubleValue SU_IMAGINARY_RESISTANCE;
    /** T1「苏」的最大生命值乘数（负数 = 惩罚）。 */
    public static final ForgeConfigSpec.DoubleValue SU_MAX_HEALTH_REDUCTION;
    /** T1「苏」的伤害承受比例：保留 (1 - 本值)。 */
    public static final ForgeConfigSpec.DoubleValue SU_DAMAGE_TAKEN_FACTOR;
    /** T1「苏」抗性提升效果等级。 */
    public static final ForgeConfigSpec.IntValue SU_RESISTANCE_LEVEL;

    /** T2「觉醒」的最大生命值乘数（负数 = 惩罚）。 */
    public static final ForgeConfigSpec.DoubleValue JUEZHE_MAX_HEALTH_REDUCTION;
    /** T2「觉醒」的伤害承受比例：保留 (1 - 本值)。 */
    public static final ForgeConfigSpec.DoubleValue JUEZHE_DAMAGE_TAKEN_FACTOR;
    /** T2「觉醒」抗性提升效果等级。 */
    public static final ForgeConfigSpec.IntValue JUEZHE_RESISTANCE_LEVEL;

    /** T3「天慧」的最大生命值乘数（负数 = 惩罚，仅手持步枪时生效）。 */
    public static final ForgeConfigSpec.DoubleValue TIANHUI_MAX_HEALTH_REDUCTION;
    /** T3「天慧」每点虚数抗性折算的减伤比例。 */
    public static final ForgeConfigSpec.DoubleValue TIANHUI_RESISTANCE_SCALE;
    /** T3「天慧」的伤害保留比例下限。 */
    public static final ForgeConfigSpec.DoubleValue TIANHUI_MIN_DAMAGE_FACTOR;
    /** T3「天慧」抗性提升效果等级。 */
    public static final ForgeConfigSpec.IntValue TIANHUI_RESISTANCE_LEVEL;

    // ---------------------------------------------------------- griseo_3rd 系列（T1 griseo / T2 huishi_zhijuan / T3 fanxing）

    /** griseo_3rd（格蕾修）全系列提供的基础虚数抗性点数；默认 52.0。 */
    public static final ForgeConfigSpec.DoubleValue GRISEO_IMAGINARY_RESISTANCE;
    /** T1「格蕾修」的受击冷却（tick）。 */
    public static final ForgeConfigSpec.IntValue GRISEO_HURT_COOLDOWN_TICKS;

    /** T2「绘世之卷」基础受击冷却（tick）。 */
    public static final ForgeConfigSpec.IntValue HUISHI_ZHIJUAN_BASE_COOLDOWN;
    /** T2「绘世之卷」每 2 点幸运值增加的冷却（tick）。 */
    public static final ForgeConfigSpec.IntValue HUISHI_ZHIJUAN_LUCK_PER_TICK;
    /** T2「绘世之卷」受击冷却上限（tick）。 */
    public static final ForgeConfigSpec.IntValue HUISHI_ZHIJUAN_MAX_COOLDOWN;

    /** T3「繁星」基础受击冷却（tick）。 */
    public static final ForgeConfigSpec.IntValue FANXING_BASE_COOLDOWN;
    /** T3「繁星」每 2 点幸运值增加的冷却（tick）。 */
    public static final ForgeConfigSpec.IntValue FANXING_LUCK_PER_TICK;
    /** T3「繁星」受击冷却上限（tick）。 */
    public static final ForgeConfigSpec.IntValue FANXING_MAX_COOLDOWN;
    /** T3「繁星」每点虚数抗性折算的幸运值。 */
    public static final ForgeConfigSpec.DoubleValue FANXING_LUCK_PER_RESISTANCE;

    // ---------------------------------------------------------- heaven_fire_3rd 系列（T1 summer_beach / T2 brahma_beasts / T3 salvation）
    //
    // 既有键只覆盖 T3 的减伤/抗性提升；新增的系列共享基础虚数抗性挂在 T1 的 summer_beach 段。

    /** heaven_fire_3rd（凯文）全系列提供的基础虚数抗性点数；默认 75.0。 */
    public static final ForgeConfigSpec.DoubleValue SUMMER_BEACH_IMAGINARY_RESISTANCE;
    /** T3「救世」的伤害承受比例：保留 (1 - 本值)。 */
    public static final ForgeConfigSpec.DoubleValue SALVATION_DAMAGE_REDUCTION;
    /** T3「救世」抗性提升效果等级。 */
    public static final ForgeConfigSpec.IntValue SALVATION_RESISTANCE_LEVEL;

    // ---------------------------------------------------------- aponia_3rd 系列（T1 aponia / T2 shenzui_zhijian / T3 jielv）
    //
    // 三档同一套语义（旧 Aponia / Jielv / ShenzuiZhijian 逐行同构），只有数值不同。

    /** aponia_3rd（阿波尼亚）全系列提供的基础虚数抗性点数；默认 68.0。 */
    public static final ForgeConfigSpec.DoubleValue APONIA_IMAGINARY_RESISTANCE;
    /** T1「阿波尼亚」：枪击命中后触发负面效果的几率。 */
    public static final ForgeConfigSpec.DoubleValue APONIA_DEBUFF_CHANCE;
    /** T1「阿波尼亚」：负面效果持续秒数。 */
    public static final ForgeConfigSpec.IntValue APONIA_DEBUFF_DURATION_SECONDS;
    /** T1「阿波尼亚」：一次触发施加几个随机负面效果。 */
    public static final ForgeConfigSpec.IntValue APONIA_DEBUFF_COUNT;

    /** T2「沉醉之键」：枪击命中后触发负面效果的几率。 */
    public static final ForgeConfigSpec.DoubleValue SHENZUI_ZHIJIAN_DEBUFF_CHANCE;
    /** T2「沉醉之键」：负面效果持续秒数。 */
    public static final ForgeConfigSpec.IntValue SHENZUI_ZHIJIAN_DEBUFF_DURATION_SECONDS;
    /** T2「沉醉之键」：一次触发施加几个随机负面效果。 */
    public static final ForgeConfigSpec.IntValue SHENZUI_ZHIJIAN_DEBUFF_COUNT;

    /** T3「戒律」：枪击命中后触发负面效果的几率。 */
    public static final ForgeConfigSpec.DoubleValue JIELV_DEBUFF_CHANCE;
    /** T3「戒律」：负面效果持续秒数。 */
    public static final ForgeConfigSpec.IntValue JIELV_DEBUFF_DURATION_SECONDS;
    /** T3「戒律」：一次触发施加几个随机负面效果。 */
    public static final ForgeConfigSpec.IntValue JIELV_DEBUFF_COUNT;

    // ---------------------------------------------------------- kalpas_3rd 系列（T1 kalpas / T2 huajie_zhiyan / T3 aomie）

    /** kalpas_3rd（千劫）全系列提供的基础虚数抗性点数；默认 72.0。 */
    public static final ForgeConfigSpec.DoubleValue KALPAS_IMAGINARY_RESISTANCE;
    /** T1「千劫」：每层适应性减伤比例。 */
    public static final ForgeConfigSpec.DoubleValue KALPAS_ADAPT_FACTOR;
    /** T1「千劫」：适应性的保留秒数（超时清空记忆）。 */
    public static final ForgeConfigSpec.IntValue KALPAS_DECAY_SECONDS;

    /** T2「花解之焰」：每层适应性减伤比例。 */
    public static final ForgeConfigSpec.DoubleValue HUAJIE_ZHIYAN_ADAPT_FACTOR;
    /** T2「花解之焰」：适应性的保留秒数。 */
    public static final ForgeConfigSpec.IntValue HUAJIE_ZHIYAN_DECAY_SECONDS;
    /** T2「花解之焰」：每点虚数抗性换算的最大生命值。 */
    public static final ForgeConfigSpec.DoubleValue HUAJIE_ZHIYAN_HEALTH_PER_RESISTANCE;

    /** T3「鏖灭」：每层适应性减伤比例。 */
    public static final ForgeConfigSpec.DoubleValue AOMIE_ADAPT_FACTOR;
    /** T3「鏖灭」：适应性的保留秒数。 */
    public static final ForgeConfigSpec.IntValue AOMIE_DECAY_SECONDS;
    /** T3「鏖灭」：每点虚数抗性换算的最大生命值。 */
    public static final ForgeConfigSpec.DoubleValue AOMIE_HEALTH_PER_RESISTANCE;

    /**
     * 适应性减伤的全局上限（旧 {@code adaptation.maxCount}）。
     *
     * <p>S4 只登记配置键：适应性本身由 S5 的伤害分派器维护，见
     * {@code items/Kalpas.java} 里留给 S5 的 {@code adaptFactor} 纯函数。</p>
     */
    public static final ForgeConfigSpec.IntValue ADAPTATION_MAX_COUNT;

    // ---------------------------------------------------------- kosma_3rd 系列（T1 kosma / T2 liming_zhi_shao / T3 xuguang）

    /** kosma_3rd（科斯魔）全系列提供的基础虚数抗性点数；默认 56.0。 */
    public static final ForgeConfigSpec.DoubleValue KOSMA_IMAGINARY_RESISTANCE;
    /** T1「科斯摩」：手持近战武器时的攻速加成。 */
    public static final ForgeConfigSpec.DoubleValue KOSMA_ATTACK_SPEED_PERCENT;
    /** T1「科斯摩」：手持近战武器时的攻击力加成。 */
    public static final ForgeConfigSpec.DoubleValue KOSMA_ATTACK_DAMAGE_PERCENT;

    /** T2「黎明之矛」：手持近战武器时的攻速加成。 */
    public static final ForgeConfigSpec.DoubleValue LIMING_ZHI_SHAO_ATTACK_SPEED_PERCENT;
    /** T2「黎明之矛」：手持近战武器时的攻击力加成。 */
    public static final ForgeConfigSpec.DoubleValue LIMING_ZHI_SHAO_ATTACK_DAMAGE_PERCENT;
    /** T2「黎明之矛」：暴击几率加成；为 0 时不声明暴击属性。 */
    public static final ForgeConfigSpec.DoubleValue LIMING_ZHI_SHAO_CRIT_CHANCE_PERCENT;

    /** T3「旭光」：手持近战武器时的攻速加成。 */
    public static final ForgeConfigSpec.DoubleValue XUGUANG_ATTACK_SPEED_PERCENT;
    /** T3「旭光」：手持近战武器时的攻击力加成。 */
    public static final ForgeConfigSpec.DoubleValue XUGUANG_ATTACK_DAMAGE_PERCENT;
    /** T3「旭光」：暴击伤害加成；为 0 时不声明暴击属性。 */
    public static final ForgeConfigSpec.DoubleValue XUGUANG_CRIT_DAMAGE_PERCENT;

    // ---------------------------------------------------------- eden_3rd 系列（T1 eden / T2 cuiyao_zhi_ge / T3 huangjin）

    /** eden_3rd（伊甸）全系列提供的基础虚数抗性点数；默认 66.0。 */
    public static final ForgeConfigSpec.DoubleValue EDEN_IMAGINARY_RESISTANCE;
    /** T1「伊甸」：光环作用半径（格）。 */
    public static final ForgeConfigSpec.DoubleValue EDEN_AURA_RANGE;
    /** T1「伊甸」：技能冷却秒数（按键发动后进入冷却）。 */
    public static final ForgeConfigSpec.IntValue EDEN_COOLDOWN_SECONDS;
    /** T1「伊甸」：正面效果持续秒数。 */
    public static final ForgeConfigSpec.IntValue EDEN_BUFF_DURATION_SECONDS;
    /** T1「伊甸」：正面效果等级（0 = I 级）。 */
    public static final ForgeConfigSpec.IntValue EDEN_BUFF_AMPLIFIER;
    /** T1「伊甸」：枪械伤害倍率比例（负值 = 削弱）。 */
    public static final ForgeConfigSpec.DoubleValue EDEN_GUN_DAMAGE_PERCENT;

    /** T2「璀耀之歌」：光环作用半径（格）。 */
    public static final ForgeConfigSpec.DoubleValue CUIYAO_ZHI_GE_AURA_RANGE;
    /** T2「璀耀之歌」：技能冷却秒数。 */
    public static final ForgeConfigSpec.IntValue CUIYAO_ZHI_GE_COOLDOWN_SECONDS;
    /** T2「璀耀之歌」：正面效果持续秒数。 */
    public static final ForgeConfigSpec.IntValue CUIYAO_ZHI_GE_BUFF_DURATION_SECONDS;
    /** T2「璀耀之歌」：正面效果等级（0 = I 级）。 */
    public static final ForgeConfigSpec.IntValue CUIYAO_ZHI_GE_BUFF_AMPLIFIER;
    /** T2「璀耀之歌」：枪械伤害倍率比例（负值 = 削弱）。 */
    public static final ForgeConfigSpec.DoubleValue CUIYAO_ZHI_GE_GUN_DAMAGE_PERCENT;

    /** T3「黄金」：光环作用半径（格）。 */
    public static final ForgeConfigSpec.DoubleValue HUANGJIN_AURA_RANGE;
    /** T3「黄金」：技能冷却秒数。 */
    public static final ForgeConfigSpec.IntValue HUANGJIN_COOLDOWN_SECONDS;
    /** T3「黄金」：正面效果持续秒数。 */
    public static final ForgeConfigSpec.IntValue HUANGJIN_BUFF_DURATION_SECONDS;
    /** T3「黄金」：正面效果等级（0 = I 级）。 */
    public static final ForgeConfigSpec.IntValue HUANGJIN_BUFF_AMPLIFIER;
    /** T3「黄金」：枪械伤害倍率比例（负值 = 削弱）。 */
    public static final ForgeConfigSpec.DoubleValue HUANGJIN_GUN_DAMAGE_PERCENT;

    // ---------------------------------------------------------- hua_3rd 系列（T1 hua / T2 duchen_zhi_yu / T3 fusheng）

    /** hua_3rd（华）全系列提供的基础虚数抗性点数；默认 66.0。 */
    public static final ForgeConfigSpec.DoubleValue HUA_IMAGINARY_RESISTANCE;
    /** T1「华」：手持近战武器时的护甲/韧性加成比例。 */
    public static final ForgeConfigSpec.DoubleValue HUA_ARMOR_PERCENT;
    /** T2「渡尘之羽」：手持近战武器时的护甲/韧性加成比例。 */
    public static final ForgeConfigSpec.DoubleValue DUCHEN_ZHI_YU_ARMOR_PERCENT;
    // T3「浮生」无独立配置键：护甲/韧性加成比例由持有者的实击虚数抗性推导（旧实现同口径）。

    // ---------------------------------------------------------- mebius_3rd 系列（T1 mebius / T2 shijie_zhi_she / T3 wuxian）

    /** mebius_3rd（梅比乌斯）全系列提供的基础虚数抗性点数；默认 54.0。 */
    public static final ForgeConfigSpec.DoubleValue MEBIUS_IMAGINARY_RESISTANCE;
    /** T1「梅比乌斯」：每击杀一种实体类型的全属性乘算加成比例。 */
    public static final ForgeConfigSpec.DoubleValue MEBIUS_PER_TYPE_BONUS;
    /** T1「梅比乌斯」：实体类型记录上限（NBT 键数量上限）。 */
    public static final ForgeConfigSpec.IntValue MEBIUS_KILL_TYPE_RECORD_LIMIT;
    /** T2「噬界之蛇」：每击杀一种实体类型的全属性乘算加成比例。 */
    public static final ForgeConfigSpec.DoubleValue SHIJIE_ZHI_SHE_PER_TYPE_BONUS;
    /** T2「噬界之蛇」：实体类型记录上限。 */
    public static final ForgeConfigSpec.IntValue SHIJIE_ZHI_SHE_KILL_TYPE_RECORD_LIMIT;
    /** T3「无限」：每击杀一种实体类型的全属性乘算加成比例。 */
    public static final ForgeConfigSpec.DoubleValue WUXIAN_PER_TYPE_BONUS;
    /** T3「无限」：实体类型记录上限。 */
    public static final ForgeConfigSpec.IntValue WUXIAN_KILL_TYPE_RECORD_LIMIT;

    // ---------------------------------------------------------- pado_3rd 系列（T1 pado_philipis / T2 lueji_zhi_shou / T3 kongmeng）

    /** pado_3rd（帕朵菲利斯）全系列提供的基础虚数抗性点数；默认 50.0。 */
    public static final ForgeConfigSpec.DoubleValue PADO_PHILIPIS_IMAGINARY_RESISTANCE;
    /** T1「帕朵菲利斯」：钓到下界之星/龙蛋的概率（比例）。 */
    public static final ForgeConfigSpec.DoubleValue PADO_PHILIPIS_SPECIAL_FISH_CHANCE;
    /** T2「掠集之兽」：钓到下界之星/龙蛋的概率（比例）。 */
    public static final ForgeConfigSpec.DoubleValue LUEJI_ZHI_SHOU_SPECIAL_FISH_CHANCE;
    /** T3「空梦」：钓到下界之星/龙蛋的概率（比例）。 */
    public static final ForgeConfigSpec.DoubleValue KONGMENG_SPECIAL_FISH_CHANCE;

    // ---------------------------------------------------------- pado_door_easter_egg（帕朵系列门形彩蛋，纯事件逻辑）

    /** 是否启用「门/活板门/栅栏门开关时惊吓持有者」彩蛋。 */
    public static final ForgeConfigSpec.BooleanValue PADO_DOOR_EASTER_EGG_ENABLED;
    /** 每次开关对附近每名持有者独立判定致死的概率（比例）。 */
    public static final ForgeConfigSpec.DoubleValue PADO_DOOR_EASTER_EGG_CHANCE;
    /** 判定半径（格，以门方块位置为中心）。 */
    public static final ForgeConfigSpec.DoubleValue PADO_DOOR_EASTER_EGG_RADIUS;

    // ---------------------------------------------------------- kikaku_ichijin（掎角一阵，宿主类尚未迁入）

    /** 伤害倍率，基于祭品总血量的比例。 */
    public static final ForgeConfigSpec.DoubleValue KIKAKU_ICHIJIN_HEALTH_MULTIPLIER;
    /** 是否破坏不可破坏方块（如基岩）。 */
    public static final ForgeConfigSpec.BooleanValue KIKAKU_ICHIJIN_DESTROY_UNBREAKABLE_BLOCKS;
    /** 是否破坏普通方块。 */
    public static final ForgeConfigSpec.BooleanValue KIKAKU_ICHIJIN_DESTROY_NORMAL_BLOCKS;

    // ---------------------------------------------------------- vill_v_3rd 系列（T1 vill_v / T2 yuxi_zhixia / T3 luoxuan）

    /** vill_v_3rd（薇尔薇）全系列提供的基础虚数抗性点数；默认 64.0。 */
    public static final ForgeConfigSpec.DoubleValue VILL_V_IMAGINARY_RESISTANCE;
    /** T1「维尔薇」：黄心吸收量（1 点 = 1 颗黄心的血量）。 */
    public static final ForgeConfigSpec.IntValue VILL_V_ABSORPTION_AMOUNT;
    /** T1「维尔薇」：黄心补满间隔（秒）。 */
    public static final ForgeConfigSpec.IntValue VILL_V_ABSORPTION_INTERVAL_SECONDS;
    /** T2「愚戏之匣」：黄心吸收量。 */
    public static final ForgeConfigSpec.IntValue YUXI_ZHIXIA_ABSORPTION_AMOUNT;
    /** T2「愚戏之匣」：黄心补满间隔（秒）。 */
    public static final ForgeConfigSpec.IntValue YUXI_ZHIXIA_ABSORPTION_INTERVAL_SECONDS;
    /** T3「螺旋」：黄心吸收量。 */
    public static final ForgeConfigSpec.IntValue LUOXUAN_ABSORPTION_AMOUNT;
    /** T3「螺旋」：黄心补满间隔（秒）。 */
    public static final ForgeConfigSpec.IntValue LUOXUAN_ABSORPTION_INTERVAL_SECONDS;

    // ---------------------------------------------------------- dizang_tdk 系列（T1 dizang_yuhun / T2 qinshi_zhijian / T3 yuhun_shixian）

    /** T1「地藏御魂」：近战命中削去目标当前护甲/韧性的比例（比例，0.05 = 5%）。 */
    public static final ForgeConfigSpec.DoubleValue DIZANG_YUHUN_ARMOR_STRIP_PERCENT;
    /** T2「侵蚀之键」：近战命中削去目标当前护甲/韧性的比例（比例，0.10 = 10%）。 */
    public static final ForgeConfigSpec.DoubleValue QINSHI_ZHIJIAN_ARMOR_STRIP_PERCENT;

    // ---------------------------------------------------------- qianjie_tdk 系列（T1 qianjie_yicheng / T2 yongjie_zhijian / T3 shijie_fanyan）

    /** T1「潜界遗城」：手持冲锋枪时的幸运值（绝对值）。 */
    public static final ForgeConfigSpec.IntValue QIANJIE_YICHENG_LUCK;
    /** T2「永劫之键」：手持冲锋枪时的幸运值（绝对值，暴击由幸运派生）。 */
    public static final ForgeConfigSpec.IntValue YONGJIE_ZHIJIAN_LUCK;
    /** T2「永劫之键」：每 1 点幸运提供的暴击率（比例，0.01 = 1%）。 */
    public static final ForgeConfigSpec.DoubleValue YONGJIE_ZHIJIAN_CRIT_CHANCE_PER_LUCK;
    /** T2「永劫之键」：每 1 点幸运提供的暴击伤害（比例，0.02 = 2%）。 */
    public static final ForgeConfigSpec.DoubleValue YONGJIE_ZHIJIAN_CRIT_DAMAGE_PER_LUCK;
    /** T3「始解返演」：手持枪械时的幸运值（绝对值）。 */
    public static final ForgeConfigSpec.IntValue SHIJIE_FANYAN_LUCK;
    /** T3「始解返演」：每 1 点幸运提供的暴击率（比例）。 */
    public static final ForgeConfigSpec.DoubleValue SHIJIE_FANYAN_CRIT_CHANCE_PER_LUCK;
    /** T3「始解返演」：每 1 点幸运提供的暴击伤害（比例）。 */
    public static final ForgeConfigSpec.DoubleValue SHIJIE_FANYAN_CRIT_DAMAGE_PER_LUCK;
    /** T3「始解返演」：命中后触发崩解的基础概率（比例，0.05 = 5%）。 */
    public static final ForgeConfigSpec.DoubleValue SHIJIE_FANYAN_COLLAPSE_BASE_CHANCE;
    /** T3「始解返演」：每 10 点幸运追加的崩解概率（比例，0.01 = 1%）。 */
    public static final ForgeConfigSpec.DoubleValue SHIJIE_FANYAN_COLLAPSE_PER_LUCK;

    // ---------------------------------------------------------- wanwu_tdk 系列（T1 wanwu_xiumian / T2 tingzhi_zhijian / T3 yinguo_zhuanlun）

    /** T1「万物休眠」：溢疗上限（比例，0.3 = 30%）。 */
    public static final ForgeConfigSpec.DoubleValue WANWU_XIUMIAN_OVERHEAL;
    /** T1「万物休眠」：每 20 tick 的弹药回补比例（比例，0.05 = 5%，至少 1 发）。 */
    public static final ForgeConfigSpec.DoubleValue WANWU_XIUMIAN_AMMO_REGEN_PERCENT;
    /** T2「停滞之键」：溢疗上限（比例）。 */
    public static final ForgeConfigSpec.DoubleValue TINGZHI_ZHIJIAN_OVERHEAL;
    /** T2「停滞之键」：弹药回补的基础比例（比例，0.1 = 10%）。 */
    public static final ForgeConfigSpec.DoubleValue TINGZHI_ZHIJIAN_AMMO_BASE_PERCENT;
    /** T2「停滞之键」：虚数抗性换算成回补比例的系数（每点抗性）。 */
    public static final ForgeConfigSpec.DoubleValue TINGZHI_ZHIJIAN_AMMO_RESISTANCE_SCALE;
    /** T3「因果转轮」：溢疗上限（比例）。 */
    public static final ForgeConfigSpec.DoubleValue YINGUO_ZHUANLUN_OVERHEAL;
    /** T3「因果转轮」：虚数抗性换算成回补比例的系数（每点抗性）。 */
    public static final ForgeConfigSpec.DoubleValue YINGUO_ZHUANLUN_AMMO_RESISTANCE_SCALE;
    /** T3「因果转轮」：命中附加虚数伤害的倍数（伤害 = 枪械基础伤害 × 抗性 × 该倍数）。 */
    public static final ForgeConfigSpec.DoubleValue YINGUO_ZHUANLUN_IMAGINARY_DAMAGE_SCALE;

    // ---------------------------------------------------------- xukong_tdk 系列（T1 xukong_wancang / T2 qishi_zhijian / T3 xukong_wancang_yzth）

    /** T1「虚空万藏」：命中附加的虚数伤害（绝对值）。 */
    public static final ForgeConfigSpec.DoubleValue XUKONG_WANCANG_IMAGINARY_DAMAGE;
    /** T1「虚空万藏」：每 20 tick 的弹药回补比例（比例）。 */
    public static final ForgeConfigSpec.DoubleValue XUKONG_WANCANG_AMMO_REGEN_PERCENT;
    /** T1「虚空万藏」：热量上限乘数（MULTIPLY_BASE，0.5 = +50%）。 */
    public static final ForgeConfigSpec.DoubleValue XUKONG_WANCANG_HEAT_MAX;
    /** T1「虚空万藏」：散热速度乘数（MULTIPLY_BASE，0.2 = +20%）。 */
    public static final ForgeConfigSpec.DoubleValue XUKONG_WANCANG_HEAT_COOLING;
    /** T2「启示之键」：命中附加的虚数伤害（绝对值）。 */
    public static final ForgeConfigSpec.DoubleValue QISHI_ZHIJIAN_IMAGINARY_DAMAGE;
    /** T2「启示之键」：每 20 tick 的弹药回补比例（比例）。 */
    public static final ForgeConfigSpec.DoubleValue QISHI_ZHIJIAN_AMMO_REGEN_PERCENT;
    /** T2「启示之键」：热量上限乘数（MULTIPLY_BASE）。 */
    public static final ForgeConfigSpec.DoubleValue QISHI_ZHIJIAN_HEAT_MAX;
    /** T2「启示之键」：散热速度乘数（MULTIPLY_BASE）。 */
    public static final ForgeConfigSpec.DoubleValue QISHI_ZHIJIAN_HEAT_COOLING;
    /** T3「虚空万藏·终」：命中附加虚数伤害的倍数（伤害 = 枪械基础伤害 × 抗性 × 该倍数）。 */
    public static final ForgeConfigSpec.DoubleValue XUKONG_WANCANG_YZTH_IMAGINARY_DAMAGE_SCALE;
    /** T3「虚空万藏·终」：每 20 tick 的弹药回补比例（比例）。 */
    public static final ForgeConfigSpec.DoubleValue XUKONG_WANCANG_YZTH_AMMO_REGEN_PERCENT;
    /** T3「虚空万藏·终」：热量上限乘数（MULTIPLY_BASE）。 */
    public static final ForgeConfigSpec.DoubleValue XUKONG_WANCANG_YZTH_HEAT_MAX;
    /** T3「虚空万藏·终」：散热速度乘数（MULTIPLY_BASE）。 */
    public static final ForgeConfigSpec.DoubleValue XUKONG_WANCANG_YZTH_HEAT_COOLING;
    /**
     * T3「虚空万藏·终」：枪伤转虚数后命中施加的侵染持续秒数。
     *
     * <p>这一条是**该变体专属**的（默认 10 秒），与全局 {@link #INFECTION_DURATION}（默认 15 秒）分开：
     * 其余转虚数改装件仍用全局值。</p>
     */
    public static final ForgeConfigSpec.IntValue XUKONG_WANCANG_YZTH_INFECTION_DURATION;

    // ---------------------------------------------------------- seven_thunders_tdk 系列（第 6 批）
    //
    // 七雷三档：T1「七雷」/ T2「雷鸣见」/ T3「裁决之键」。三档共用「狙击爆头 + 开镜蓄力」语义，
    // 只差数值。所有百分比类键一律存**比例**（0.2 = 20%），直接进 MULTIPLY_BASE / 直接参与运算，
    // 只有 tooltip 才 ×100（走 TooltipBuilder.modifierPercent）。

    /** T1「七雷」：爆头倍率加成（ADDITION）。 */
    public static final ForgeConfigSpec.DoubleValue SEVEN_THUNDERS_HEADSHOT_MULTIPLIER;
    /** T1「七雷」：暴击率（MULTIPLY_BASE，比例）。 */
    public static final ForgeConfigSpec.DoubleValue SEVEN_THUNDERS_CRIT_CHANCE;
    /** T1「七雷」：暴击伤害（MULTIPLY_BASE，比例）。 */
    public static final ForgeConfigSpec.DoubleValue SEVEN_THUNDERS_CRIT_DAMAGE;
    /** T1「七雷」：开镜蓄力达到满增幅所需的秒数。 */
    public static final ForgeConfigSpec.DoubleValue SEVEN_THUNDERS_AIM_TIME_TO_MAX;
    /** T1「七雷」：开镜满蓄力时的伤害增幅（比例，1.0 = +100%）。 */
    public static final ForgeConfigSpec.DoubleValue SEVEN_THUNDERS_AIM_MAX_AMP;

    /** T2「雷鸣见」：爆头倍率加成（ADDITION）。 */
    public static final ForgeConfigSpec.DoubleValue SEVEN_THUNDERS_THUNDER_SEEN_HEADSHOT_MULTIPLIER;
    /** T2「雷鸣见」：暴击率（MULTIPLY_BASE，比例）。 */
    public static final ForgeConfigSpec.DoubleValue SEVEN_THUNDERS_THUNDER_SEEN_CRIT_CHANCE;
    /** T2「雷鸣见」：暴击伤害（MULTIPLY_BASE，比例）。 */
    public static final ForgeConfigSpec.DoubleValue SEVEN_THUNDERS_THUNDER_SEEN_CRIT_DAMAGE;
    /** T2「雷鸣见」：爆头命中触发额外生命值比例伤害的概率（比例）。 */
    public static final ForgeConfigSpec.DoubleValue SEVEN_THUNDERS_THUNDER_SEEN_PROC_CHANCE;
    /** T2「雷鸣见」：额外伤害取目标最大生命值的比例（比例）。 */
    public static final ForgeConfigSpec.DoubleValue SEVEN_THUNDERS_THUNDER_SEEN_EXTRA_HP_DAMAGE;
    /** T2「雷鸣见」：开镜蓄力达到满增幅所需的秒数。 */
    public static final ForgeConfigSpec.DoubleValue SEVEN_THUNDERS_THUNDER_SEEN_AIM_TIME_TO_MAX;
    /** T2「雷鸣见」：开镜满蓄力时的伤害增幅（比例）。 */
    public static final ForgeConfigSpec.DoubleValue SEVEN_THUNDERS_THUNDER_SEEN_AIM_MAX_AMP;
    /** T2「雷鸣见」：溅射半径（格）。 */
    public static final ForgeConfigSpec.DoubleValue SEVEN_THUNDERS_THUNDER_SEEN_SPLASH_RADIUS;

    /** T3「裁决之键」：暴击率（MULTIPLY_BASE，比例）。 */
    public static final ForgeConfigSpec.DoubleValue JUDGEMENT_KEY_CRIT_CHANCE;
    /** T3「裁决之键」：暴击伤害（MULTIPLY_BASE，比例）。 */
    public static final ForgeConfigSpec.DoubleValue JUDGEMENT_KEY_CRIT_DAMAGE;
    /** T3「裁决之键」：开镜蓄力达到满增幅所需的秒数。 */
    public static final ForgeConfigSpec.DoubleValue JUDGEMENT_KEY_AIM_TIME_TO_MAX;
    /** T3「裁决之键」：开镜满蓄力时的伤害增幅（比例）。 */
    public static final ForgeConfigSpec.DoubleValue JUDGEMENT_KEY_AIM_MAX_AMP;
    /** T3「裁决之键」：溅射半径（格）。 */
    public static final ForgeConfigSpec.DoubleValue JUDGEMENT_KEY_SPLASH_RADIUS;
    /** T3「裁决之键」：爆头命中触发范围溅射的概率（比例）。 */
    public static final ForgeConfigSpec.DoubleValue JUDGEMENT_KEY_PROC_CHANCE;
    /** T3「裁决之键」：溅射伤害占「爆头后单发伤害」的比例（比例）。 */
    public static final ForgeConfigSpec.DoubleValue JUDGEMENT_KEY_DIRECT_DAMAGE_PERCENT;
    /** T3「裁决之键」：爆头命中触发虚数崩解的概率（比例）。 */
    public static final ForgeConfigSpec.DoubleValue JUDGEMENT_KEY_COLLAPSE_PROC_CHANCE;

    // ---------------------------------------------------------- sheying_tdk 系列（第 6 批）
    //
    // 蛇影三档：T1「往事·蛇影」/ T2「四支翼」/ T3「舍沙」。三档都靠枪击命中：
    // 概率移除目标一个有益效果 + 以受击者为中心的范围魔法溅射（溅射本体在 S5 的 SplashMagic）。

    /** T1「往事·蛇影」：命中时移除目标一个有益效果的概率（比例）。 */
    public static final ForgeConfigSpec.DoubleValue WANGSHI_DE_SHEYING_REMOVE_CHANCE;
    /** T1「往事·蛇影」：溅射半径（格）。 */
    public static final ForgeConfigSpec.DoubleValue WANGSHI_DE_SHEYING_SPLASH_RADIUS;
    /** T1「往事·蛇影」：溅射伤害占狙击面板伤害的比例（比例）。 */
    public static final ForgeConfigSpec.DoubleValue WANGSHI_DE_SHEYING_SPLASH_PERCENT;

    /** T2「四支翼」：命中时移除目标一个有益效果的概率（比例）。 */
    public static final ForgeConfigSpec.DoubleValue SI_ZHI_YI_REMOVE_CHANCE;
    /** T2「四支翼」：溅射半径（格）。 */
    public static final ForgeConfigSpec.DoubleValue SI_ZHI_YI_SPLASH_RADIUS;
    /** T2「四支翼」：溅射伤害占狙击面板伤害的比例（比例）。 */
    public static final ForgeConfigSpec.DoubleValue SI_ZHI_YI_SPLASH_PERCENT;

    /** T3「舍沙」：每 1 点虚数抗性换算的移除有益效果概率（比例）。 */
    public static final ForgeConfigSpec.DoubleValue SHESHA_BUFF_REMOVAL_FACTOR;
    /** T3「舍沙」：溅射半径（格）。 */
    public static final ForgeConfigSpec.DoubleValue SHESHA_SPLASH_RADIUS;
    /** T3「舍沙」：溅射伤害占狙击面板伤害的比例（比例）。 */
    public static final ForgeConfigSpec.DoubleValue SHESHA_SPLASH_PERCENT;

    // ---------------------------------------------------------- yuduchen_tdk 系列（第 6 批）
    //
    // 羽渡尘三档：T1「羽渡尘」/ T2「凡尘难度」/ T3「不是事物」。近战命中时定身 + 按自身护甲追加虚数伤害。

    /** T1「羽渡尘」：命中时定身目标的概率（比例）。 */
    public static final ForgeConfigSpec.DoubleValue YUDUCHEN_STOP_CHANCE;
    /** T1「羽渡尘」：虚数伤害 = 自身护甲 × 本比例。 */
    public static final ForgeConfigSpec.DoubleValue YUDUCHEN_ARMOR_IMAGINARY_SCALE;
    /** T1「羽渡尘」：定身用的缓慢等级（0~9，越大越接近定身）。 */
    public static final ForgeConfigSpec.IntValue YUDUCHEN_STOP_SLOWNESS_AMPLIFIER;
    /** T1「羽渡尘」：定身持续时间（tick）。 */
    public static final ForgeConfigSpec.IntValue YUDUCHEN_STOP_SLOWNESS_DURATION_TICKS;

    /** T2「凡尘难度」：命中时定身目标的概率（比例）。 */
    public static final ForgeConfigSpec.DoubleValue FANCHEN_NANDU_STOP_CHANCE;
    /** T2「凡尘难度」：虚数伤害 = 自身护甲 × 本比例。 */
    public static final ForgeConfigSpec.DoubleValue FANCHEN_NANDU_ARMOR_IMAGINARY_SCALE;
    /** T2「凡尘难度」：定身用的缓慢等级（0~9）。 */
    public static final ForgeConfigSpec.IntValue FANCHEN_NANDU_STOP_SLOWNESS_AMPLIFIER;
    /** T2「凡尘难度」：定身持续时间（tick）。 */
    public static final ForgeConfigSpec.IntValue FANCHEN_NANDU_STOP_SLOWNESS_DURATION_TICKS;

    /** T3「不是事物」：虚数伤害 = 自身护甲 × 虚数抗性比例 × 本比例。 */
    public static final ForgeConfigSpec.DoubleValue BUSHI_SHIWU_ARMOR_IMAGINARY_SCALE;
    /** T3「不是事物」：定身用的缓慢等级（0~9，越大越接近定身）。 */
    public static final ForgeConfigSpec.IntValue BUSHI_SHIWU_STOP_SLOWNESS_AMPLIFIER;
    /** T3「不是事物」：定身持续时间（tick）。 */
    public static final ForgeConfigSpec.IntValue BUSHI_SHIWU_STOP_SLOWNESS_DURATION_TICKS;

    // ---------------------------------------------------------- huanmeng_tdk 系列（第 6 批）
    //
    // 幻梦三档：T1「往事·幻梦」/ T2「叶之瞳」/ T3「蜡之焰」。霰弹限制，命中按虚数抗性概率放大整次伤害。

    /** T1「往事·幻梦」：触发时的伤害倍率。 */
    public static final ForgeConfigSpec.DoubleValue WANGSHI_DE_HUANMENG_DAMAGE_MULTIPLIER;
    /** T2「叶之瞳」：触发时的伤害倍率。 */
    public static final ForgeConfigSpec.DoubleValue YE_ZHI_TONG_DAMAGE_MULTIPLIER;
    /** T3「蜡之焰」：触发时的伤害倍率。 */
    public static final ForgeConfigSpec.DoubleValue LA_ZHI_YAN_DAMAGE_MULTIPLIER;

    // ---------------------------------------------------------- eden_tdk 系列（第 7 批）
    //
    // 伊甸之星三档：T1「伊甸之星」/ T2「吞天之键」/ T3「起点·重构」。手枪限制；
    // 半径内存在持有者时封锁非玩家实体的传送，T3 额外把枪伤转虚数。

    /** T1「伊甸之星」：传送封锁半径（格）。 */
    public static final ForgeConfigSpec.DoubleValue EDEN_STAR_TELEPORT_RANGE;
    /** T2「吞天之键」：传送封锁半径（格）。 */
    public static final ForgeConfigSpec.DoubleValue TUNTIAN_ZHIJIAN_TELEPORT_RANGE;
    /** T3「起点·重构」：传送封锁半径（格）。 */
    public static final ForgeConfigSpec.DoubleValue QIDIAN_CHONGGOU_TELEPORT_RANGE;

    // ---------------------------------------------------------- imer_tdk 系列（第 7 批）
    //
    // 伊默三档：T1「伊默」/ T2「支配之键」/ T3「元形态」。近战限制；
    // T1 是比例攻伤，T2/T3 由虚数抗性换算攻伤，T3 还有生命偷取与侵染。

    /** T1「伊默」：手持近战武器时的攻击伤害比例加成（0.1 = +10%，MULTIPLY_BASE）。 */
    public static final ForgeConfigSpec.DoubleValue IMER_ATTACK_DAMAGE_BONUS;
    /** T2「支配之键」：每点虚数抗性换算的攻击伤害点数（旧实现硬编码 0.5）。 */
    public static final ForgeConfigSpec.DoubleValue DOMINANCE_KEY_ATTACK_DAMAGE_PER_RESISTANCE;
    /** T3「元形态」：每点虚数抗性换算的生命偷取点数。 */
    public static final ForgeConfigSpec.DoubleValue META_MORPH_LIFE_STEAL_PER_RESISTANCE;
    /** T3「元形态」：追加虚数伤害的倍率（虚数抗性比例 × 攻伤 × 本倍率）。 */
    public static final ForgeConfigSpec.DoubleValue META_MORPH_IMAGINARY_DAMAGE_SCALE;

    // ---------------------------------------------------------- kuqiu_tdk 系列（第 7 批）
    //
    // 往事·哭泣三档（无 T3）：T1「往事·哭泣」/ T2「往事·哭泣·冥志器」/ special「神恩结界」。
    // 霰弹限制；每 20 tick 给半径内敌对生物施加一次虚数侵染，special 额外把枪伤转虚数。

    /** T1「往事·哭泣」：侵染光环半径（格）。 */
    public static final ForgeConfigSpec.DoubleValue WANGSHI_DE_KUQIU_AURA_RADIUS;
    /** T1「往事·哭泣」：施加的虚数侵染层数（1 级 = amplifier 0）。 */
    public static final ForgeConfigSpec.IntValue WANGSHI_DE_KUQIU_INFECTION_LEVEL;
    /** T1「往事·哭泣」：侵染持续时间（秒）。 */
    public static final ForgeConfigSpec.IntValue WANGSHI_DE_KUQIU_INFECTION_DURATION_SECONDS;

    /** T2「往事·哭泣·冥志器」：侵染光环半径（格）。 */
    public static final ForgeConfigSpec.DoubleValue WANGSHI_DE_KUQIU_MINGZHIQI_AURA_RADIUS;
    /** T2「往事·哭泣·冥志器」：施加的虚数侵染层数。 */
    public static final ForgeConfigSpec.IntValue WANGSHI_DE_KUQIU_MINGZHIQI_INFECTION_LEVEL;
    /** T2「往事·哭泣·冥志器」：侵染持续时间（秒）。 */
    public static final ForgeConfigSpec.IntValue WANGSHI_DE_KUQIU_MINGZHIQI_INFECTION_DURATION_SECONDS;

    /** special「神恩结界」：侵染光环半径（格）。 */
    public static final ForgeConfigSpec.DoubleValue SHENEN_JIEJIE_AURA_RADIUS;
    /** special「神恩结界」：施加的虚数侵染层数。 */
    public static final ForgeConfigSpec.IntValue SHENEN_JIEJIE_INFECTION_LEVEL;
    /** special「神恩结界」：侵染持续时间（秒）。 */
    public static final ForgeConfigSpec.IntValue SHENEN_JIEJIE_INFECTION_DURATION_SECONDS;

    /** T1「天火·裁决」：枪械伤害加成（比例）。 */
    public static final ForgeConfigSpec.DoubleValue HEAVEN_FIRE_JUDGMENT_DAMAGE_BOOST;
    /** T1「天火·裁决」：开火后扣除的当前生命值比例（负数为扣血）。 */
    public static final ForgeConfigSpec.DoubleValue HEAVEN_FIRE_JUDGMENT_HEALTH_COST;
    /** T1「天火·裁决」：开火后自身流血持续时间（秒）。 */
    public static final ForgeConfigSpec.IntValue HEAVEN_FIRE_JUDGMENT_BLEEDING_DURATION_SECONDS;
    /** 天火系列（`heaven_fire_tdk` 段，三档共用）：目标处于燃烧状态时的枪伤加成（比例）。 */
    public static final ForgeConfigSpec.DoubleValue HEAVEN_FIRE_BURNING_DAMAGE_BONUS;

    /** T2「天火·天启」：枪械伤害加成（比例）。 */
    public static final ForgeConfigSpec.DoubleValue HEAVEN_FIRE_APOCALYPSE_DAMAGE_BOOST;
    /** T2「天火·天启」：爆炸伤害加成（比例）。 */
    public static final ForgeConfigSpec.DoubleValue HEAVEN_FIRE_APOCALYPSE_EXPLOSION_DAMAGE;
    /** T2「天火·天启」：开火后扣除的最大生命值比例（负数为扣血）。 */
    public static final ForgeConfigSpec.DoubleValue HEAVEN_FIRE_APOCALYPSE_HEALTH_COST;
    /** T2「天火·天启」：装配梵天百兽时扣血比例的减免量。 */
    public static final ForgeConfigSpec.DoubleValue HEAVEN_FIRE_APOCALYPSE_BRAHMA_BEASTS_HEALTH_COST_REDUCTION;
    /** T2「天火·天启」：天启延迟效果持续时间（秒）。 */
    public static final ForgeConfigSpec.IntValue HEAVEN_FIRE_APOCALYPSE_DELAY_SECONDS;
    /** T2「天火·天启」：近周增益半径（格）。 */
    public static final ForgeConfigSpec.DoubleValue HEAVEN_FIRE_APOCALYPSE_NEARBY_RADIUS;
    /** T2「天火·天启」：近周增益等级（0 = I 级）。 */
    public static final ForgeConfigSpec.IntValue HEAVEN_FIRE_APOCALYPSE_NEARBY_POTION_AMPLIFIER;
    /** T2「天火·天启」：近周增益持续时间（秒）。 */
    public static final ForgeConfigSpec.IntValue HEAVEN_FIRE_APOCALYPSE_NEARBY_DURATION_SECONDS;

    /** special「天火·天启·无尽」：枪械伤害加成（比例）。 */
    public static final ForgeConfigSpec.DoubleValue HEAVEN_FIRE_ENDLESS_DAMAGE_BOOST;
    /** special「天火·天启·无尽」：爆炸伤害加成（比例）。 */
    public static final ForgeConfigSpec.DoubleValue HEAVEN_FIRE_ENDLESS_EXPLOSION_DAMAGE;
    /** special「天火·天启·无尽」：每点虚数抗性转换的枪伤加成（比例）。 */
    public static final ForgeConfigSpec.DoubleValue HEAVEN_FIRE_ENDLESS_IMAGINARY_RESISTANCE_DAMAGE_PER_POINT;
    /** special「天火·天启·无尽」：近周增益半径（格）。 */
    public static final ForgeConfigSpec.DoubleValue HEAVEN_FIRE_ENDLESS_NEARBY_RADIUS;
    /** special「天火·天启·无尽」：近周增益等级（0 = I 级）。 */
    public static final ForgeConfigSpec.IntValue HEAVEN_FIRE_ENDLESS_NEARBY_POTION_AMPLIFIER;
    /** special「天火·天启·无尽」：近周增益持续时间（秒）。 */
    public static final ForgeConfigSpec.IntValue HEAVEN_FIRE_ENDLESS_NEARBY_DURATION_SECONDS;

    /** special「黑渊白花」：生命削减倍率，保留旧配置键。 */
    public static final ForgeConfigSpec.DoubleValue HEIYUAN_BAIHUA_IMAGINARY_DAMAGE_SCALE;

    /** {@code fish_food_tags.tags}：判定为「鱼类」的物品标签。 */
    private static final ForgeConfigSpec.ConfigValue<List<? extends String>> FISH_FOOD_TAGS;
    /** {@code fish_food_items.items}：补充的「鱼类」物品注册名（标签覆盖不到的那些）。 */
    private static final ForgeConfigSpec.ConfigValue<List<? extends String>> FISH_FOOD_ITEMS;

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

        // ------------------------------------------------------ raven_3rd 系列（三档同一套语义）

        builder.comment("T1「希奥拉」（xiora）—— 手持狙击枪时生效的护甲/移速，以及气息遮蔽")
                .push("xiora");
        XIORA_IMAGINARY_RESISTANCE = builder
                .comment("raven_3rd（樱）全系列（T1/T2/T3 共用）提供的基础虚数抗性点数（默认: 58.0）")
                .defineInRange("imaginaryResistance", 58.0D, -100.0D, 100.0D);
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
                .comment("生命恢复等级 (默认: 1 = 再生 II；主手持有安装该改装件的武器时生效，每 200 tick = 10 秒刷新一次，时长 2400 tick = 2 分钟)")
                .defineInRange("regenAmplifier", 1, 0, 10);
        builder.pop();

        builder.comment("特殊阶「真我」（zhen_wo）—— 结界与减伤")
                .push("zhen_wo");
        ZHEN_WO_IMAGINARY_RESISTANCE = builder
                .comment("虚数抗性点数 (默认: 80.0)")
                .defineInRange("imaginaryResistance", 80.0D, -100.0D, 100.0D);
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
                .comment("主手持有安装真我的武器时的伤害承受比例 (默认: 0.8 = 减伤20%)")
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

        // ------------------------------------------------------ su_3rd 系列

        builder.comment("T1「苏」（su）—— 最大生命值惩罚与虚数抗性")
                .push("su");
        SU_IMAGINARY_RESISTANCE = builder
                .comment("su_3rd（苏）全系列（T1/T2/T3 共用）提供的基础虚数抗性点数（默认: 70.0）")
                .defineInRange("imaginaryResistance", 70.0D, -100.0D, 100.0D);
        SU_MAX_HEALTH_REDUCTION = builder
                .comment("最大生命值乘数 (默认: -0.3 = 最大生命降低30%)")
                .defineInRange("maxHealthReduction", -0.3D, -1.0D, 0.0D);
        SU_DAMAGE_TAKEN_FACTOR = builder
                .comment("手持步枪时的伤害承受比例 (默认: 0.1 = 减伤90%)")
                .defineInRange("damageTakenFactor", 0.1D, 0.0D, 1.0D);
        SU_RESISTANCE_LEVEL = builder
                .comment("抗性提升效果等级 (默认: 0 = 抗性I；每 200 tick 续期一次)")
                .defineInRange("resistanceLevel", 0, 0, 10);
        builder.pop();

        builder.comment("T2「觉醒」（juezhe）—— 与苏同语义，仅数值不同")
                .push("juezhe");
        JUEZHE_MAX_HEALTH_REDUCTION = builder
                .comment("最大生命值乘数 (默认: -0.4 = 最大生命降低40%)")
                .defineInRange("maxHealthReduction", -0.4D, -1.0D, 0.0D);
        JUEZHE_DAMAGE_TAKEN_FACTOR = builder
                .comment("手持步枪时的伤害承受比例 (默认: 0.3 = 减伤70%)")
                .defineInRange("damageTakenFactor", 0.3D, 0.0D, 1.0D);
        JUEZHE_RESISTANCE_LEVEL = builder
                .comment("抗性提升效果等级 (默认: 2 = 抗性III)")
                .defineInRange("resistanceLevel", 2, 0, 10);
        builder.pop();

        builder.comment("T3「天慧」（tianhui）—— 最大生命惩罚仅手持步枪生效，减伤按虚数抗性折算")
                .push("tianhui");
        TIANHUI_MAX_HEALTH_REDUCTION = builder
                .comment("最大生命值乘数 (默认: -0.5 = 最大生命降低50%；仅手持步枪时生效)")
                .defineInRange("maxHealthReduction", -0.5D, -1.0D, 0.0D);
        TIANHUI_RESISTANCE_SCALE = builder
                .comment("每点虚数抗性折算的减伤比例 (默认: 0.01)")
                .defineInRange("resistanceScale", 0.01D, 0.0D, 1.0D);
        TIANHUI_MIN_DAMAGE_FACTOR = builder
                .comment("伤害保留比例下限 (默认: 0.1 = 最多减伤90%)")
                .defineInRange("minDamageFactor", 0.1D, 0.0D, 1.0D);
        TIANHUI_RESISTANCE_LEVEL = builder
                .comment("抗性提升效果等级 (默认: 1 = 抗性II)")
                .defineInRange("resistanceLevel", 1, 0, 10);
        builder.pop();

        // ------------------------------------------------------ griseo_3rd 系列

        builder.comment("T1「格蕾修」（griseo）—— 受击冷却")
                .push("griseo");
        GRISEO_IMAGINARY_RESISTANCE = builder
                .comment("griseo_3rd（格蕾修）全系列（T1/T2/T3 共用）提供的基础虚数抗性点数（默认: 52.0）")
                .defineInRange("imaginaryResistance", 52.0D, -100.0D, 100.0D);
        GRISEO_HURT_COOLDOWN_TICKS = builder
                .comment("手持枪械时的受击冷却 (tick, 默认: 10)")
                .defineInRange("hurtCooldownTicks", 10, 1, 12000);
        builder.pop();

        builder.comment("T2「绘世之卷」（huishi_zhijuan）—— 受击冷却随幸运值增长")
                .push("huishi_zhijuan");
        HUISHI_ZHIJUAN_BASE_COOLDOWN = builder
                .comment("基础受击冷却 (tick, 默认: 10)")
                .defineInRange("baseCooldown", 10, 1, 12000);
        HUISHI_ZHIJUAN_LUCK_PER_TICK = builder
                .comment("每 2 点幸运值增加的冷却 (tick, 默认: 1)")
                .defineInRange("luckPerTick", 1, 0, 100);
        HUISHI_ZHIJUAN_MAX_COOLDOWN = builder
                .comment("受击冷却上限 (tick, 默认: 40)")
                .defineInRange("maxCooldown", 40, 1, 12000);
        builder.pop();

        builder.comment("T3「繁星」（fanxing）—— 受击冷却随幸运值增长，且虚数抗性折算幸运值")
                .push("fanxing");
        FANXING_BASE_COOLDOWN = builder
                .comment("基础受击冷却 (tick, 默认: 20)")
                .defineInRange("baseCooldown", 20, 1, 12000);
        FANXING_LUCK_PER_TICK = builder
                .comment("每 2 点幸运值增加的冷却 (tick, 默认: 1)")
                .defineInRange("luckPerTick", 1, 0, 100);
        FANXING_MAX_COOLDOWN = builder
                .comment("受击冷却上限 (tick, 默认: 120)")
                .defineInRange("maxCooldown", 120, 1, 12000);
        FANXING_LUCK_PER_RESISTANCE = builder
                .comment("每点虚数抗性折算的幸运值 (默认: 1.0)")
                .defineInRange("luckPerResistance", 1.0D, 0.0D, 100.0D);
        builder.pop();

        // ------------------------------------------------------ heaven_fire_3rd 系列

        builder.comment("T1「夏日海滩」（summer_beach）/ T2「梵天百兽」—— 与 T3「救世」共用同一份逐火之蛾系列基础虚数抗性")
                .push("summer_beach");
        SUMMER_BEACH_IMAGINARY_RESISTANCE = builder
                .comment("heaven_fire_3rd（凯文）全系列（T1/T2/T3 共用）提供的基础虚数抗性点数（默认: 75.0）")
                .defineInRange("imaginaryResistance", 75.0D, -100.0D, 100.0D);
        builder.pop();

        builder.comment("T3「救世」（salvation）—— 击退抗性、抗性提升与减伤")
                .push("salvation");
        SALVATION_DAMAGE_REDUCTION = builder
                .comment("手持手枪时的伤害承受比例 (默认: 0.5 = 减伤50%)")
                .defineInRange("damageReduction", 0.5D, 0.0D, 1.0D);
        SALVATION_RESISTANCE_LEVEL = builder
                .comment("抗性提升效果等级 (默认: 2 = 抗性III)")
                .defineInRange("resistanceLevel", 2, 0, 10);
        builder.pop();

        // ------------------------------------------------------ aponia_3rd 系列（三档同一套键）

        builder.comment("T1「阿波尼亚」（aponia）—— 枪击命中后按几率施加随机负面效果")
                .push("aponia");
        APONIA_IMAGINARY_RESISTANCE = builder
                .comment("aponia_3rd（阿波尼亚）全系列（T1/T2/T3 共用）提供的基础虚数抗性点数（默认: 68.0）")
                .defineInRange("imaginaryResistance", 68.0D, -100.0D, 100.0D);
        APONIA_DEBUFF_CHANCE = builder
                .comment("触发几率 (默认: 0.05)")
                .defineInRange("debuffChance", 0.05D, 0.0D, 1.0D);
        APONIA_DEBUFF_DURATION_SECONDS = builder
                .comment("负面效果持续秒数 (默认: 3)")
                .defineInRange("debuffDurationSeconds", 3, 1, 3600);
        APONIA_DEBUFF_COUNT = builder
                .comment("一次触发施加的负面效果个数 (默认: 1)")
                .defineInRange("debuffCount", 1, 1, 100);
        builder.pop();

        builder.comment("T2「沉醉之键」（shenzui_zhijian）—— 枪击命中后按几率施加随机负面效果")
                .push("shenzui_zhijian");
        SHENZUI_ZHIJIAN_DEBUFF_CHANCE = builder
                .comment("触发几率 (默认: 0.1)")
                .defineInRange("debuffChance", 0.1D, 0.0D, 1.0D);
        SHENZUI_ZHIJIAN_DEBUFF_DURATION_SECONDS = builder
                .comment("负面效果持续秒数 (默认: 3)")
                .defineInRange("debuffDurationSeconds", 3, 1, 3600);
        SHENZUI_ZHIJIAN_DEBUFF_COUNT = builder
                .comment("一次触发施加的负面效果个数 (默认: 1)")
                .defineInRange("debuffCount", 1, 1, 100);
        builder.pop();

        builder.comment("T3「戒律」（jielv）—— 枪击命中后按几率施加随机负面效果")
                .push("jielv");
        JIELV_DEBUFF_CHANCE = builder
                .comment("触发几率 (默认: 0.15)")
                .defineInRange("debuffChance", 0.15D, 0.0D, 1.0D);
        JIELV_DEBUFF_DURATION_SECONDS = builder
                .comment("负面效果持续秒数 (默认: 3)")
                .defineInRange("debuffDurationSeconds", 3, 1, 3600);
        JIELV_DEBUFF_COUNT = builder
                .comment("一次触发施加的负面效果个数 (默认: 1)")
                .defineInRange("debuffCount", 1, 1, 100);
        builder.pop();

        // ------------------------------------------------------ kalpas_3rd 系列

        builder.comment("T1「千劫」（kalpas）—— 近战武器的适应性减伤")
                .push("kalpas");
        KALPAS_IMAGINARY_RESISTANCE = builder
                .comment("kalpas_3rd（千劫）全系列（T1/T2/T3 共用）提供的基础虚数抗性点数（默认: 72.0）")
                .defineInRange("imaginaryResistance", 72.0D, -100.0D, 100.0D);
        KALPAS_ADAPT_FACTOR = builder
                .comment("每层适应性减伤比例 (默认: 0.2)")
                .defineInRange("adaptFactor", 0.2D, 0.0D, 1.0D);
        KALPAS_DECAY_SECONDS = builder
                .comment("适应性保留秒数 (默认: 20)")
                .defineInRange("decaySeconds", 20, 1, 3600);
        builder.pop();

        builder.comment("T2「花解之焰」（huajie_zhiyan）—— 适应性减伤 + 按虚数抗性换最大生命值")
                .push("huajie_zhiyan");
        HUAJIE_ZHIYAN_ADAPT_FACTOR = builder
                .comment("每层适应性减伤比例 (默认: 0.3)")
                .defineInRange("adaptFactor", 0.3D, 0.0D, 1.0D);
        HUAJIE_ZHIYAN_DECAY_SECONDS = builder
                .comment("适应性保留秒数 (默认: 20)")
                .defineInRange("decaySeconds", 20, 1, 3600);
        HUAJIE_ZHIYAN_HEALTH_PER_RESISTANCE = builder
                .comment("每点虚数抗性换算的最大生命值 (默认: 1.0)")
                .defineInRange("healthPerResistance", 1.0D, 0.0D, 1000.0D);
        builder.pop();

        builder.comment("T3「鏖灭」（aomie）—— 适应性减伤 + 按虚数抗性换最大生命值")
                .push("aomie");
        AOMIE_ADAPT_FACTOR = builder
                .comment("每层适应性减伤比例 (默认: 0.5)")
                .defineInRange("adaptFactor", 0.5D, 0.0D, 1.0D);
        AOMIE_DECAY_SECONDS = builder
                .comment("适应性保留秒数 (默认: 20)")
                .defineInRange("decaySeconds", 20, 1, 3600);
        AOMIE_HEALTH_PER_RESISTANCE = builder
                .comment("每点虚数抗性换算的最大生命值 (默认: 2.0)")
                .defineInRange("healthPerResistance", 2.0D, 0.0D, 1000.0D);
        builder.pop();

        builder.comment("适应性减伤（被 S5 伤害分派器使用）").push("adaptation");
        ADAPTATION_MAX_COUNT = builder
                .comment("同一种伤害类型最多叠几层适应 (默认: 4)")
                .defineInRange("maxCount", 4, 1, 1000);
        builder.pop();

        // ------------------------------------------------------ kosma_3rd 系列

        builder.comment("T1「科斯摩」（kosma）—— 手持近战武器时的攻速 / 攻击力加成")
                .push("kosma");
        KOSMA_IMAGINARY_RESISTANCE = builder
                .comment("kosma_3rd（科斯魔）全系列（T1/T2/T3 共用）提供的基础虚数抗性点数（默认: 56.0）")
                .defineInRange("imaginaryResistance", 56.0D, -100.0D, 100.0D);
        KOSMA_ATTACK_SPEED_PERCENT = builder
                .comment("攻速加成百分数 (0.08 = +8%, 默认: 0.08)")
                .defineInRange("attackSpeedPercent", 0.08D, -10.0D, 100.0D);
        KOSMA_ATTACK_DAMAGE_PERCENT = builder
                .comment("攻击力加成百分数 (0.05 = +5%, 默认: 0.05)")
                .defineInRange("attackDamagePercent", 0.05D, -10.0D, 100.0D);
        builder.pop();

        builder.comment("T2「黎明之矛」（liming_zhi_shao）—— 攻速 / 攻击力 / 暴击几率")
                .push("liming_zhi_shao");
        LIMING_ZHI_SHAO_ATTACK_SPEED_PERCENT = builder
                .comment("攻速加成百分数 (默认: 0.15)")
                .defineInRange("attackSpeedPercent", 0.15D, -10.0D, 100.0D);
        LIMING_ZHI_SHAO_ATTACK_DAMAGE_PERCENT = builder
                .comment("攻击力加成百分数 (默认: 0.1)")
                .defineInRange("attackDamagePercent", 0.1D, -10.0D, 100.0D);
        LIMING_ZHI_SHAO_CRIT_CHANCE_PERCENT = builder
                .comment("暴击几率加成百分数 (默认: 0.05；0 = 不声明该属性)")
                .defineInRange("critChancePercent", 0.05D, -10.0D, 100.0D);
        builder.pop();

        builder.comment("T3「旭光」（xuguang）—— 攻速 / 攻击力 / 暴击伤害")
                .push("xuguang");
        XUGUANG_ATTACK_SPEED_PERCENT = builder
                .comment("攻速加成百分数 (默认: 0.25)")
                .defineInRange("attackSpeedPercent", 0.25D, -10.0D, 100.0D);
        XUGUANG_ATTACK_DAMAGE_PERCENT = builder
                .comment("攻击力加成百分数 (默认: 0.2)")
                .defineInRange("attackDamagePercent", 0.2D, -10.0D, 100.0D);
        XUGUANG_CRIT_DAMAGE_PERCENT = builder
                .comment("暴击伤害加成百分数 (默认: 0.3；0 = 不声明该属性)")
                .defineInRange("critDamagePercent", 0.3D, -10.0D, 100.0D);
        builder.pop();

        // ------------------------------------------------------ eden_3rd 系列

        builder.comment("T1「伊甸」（eden）—— 手枪限制；周期光环给附近玩家与女仆随机正面效果")
                .push("eden");
        EDEN_IMAGINARY_RESISTANCE = builder
                .comment("eden_3rd（伊甸）全系列（T1/T2/T3 共用）提供的基础虚数抗性点数（默认: 66.0）")
                .defineInRange("imaginaryResistance", 66.0D, -100.0D, 100.0D);
        EDEN_AURA_RANGE = builder
                .comment("光环作用半径（格，默认: 36）")
                .defineInRange("auraRange", 36.0D, 1.0D, 512.0D);
        EDEN_COOLDOWN_SECONDS = builder
                .comment("技能冷却秒数（默认: 15）")
                .defineInRange("cooldownSeconds", 15, 1, 3600);
        EDEN_BUFF_DURATION_SECONDS = builder
                .comment("正面效果持续秒数（默认: 30）")
                .defineInRange("buffDurationSeconds", 30, 1, 3600);
        EDEN_BUFF_AMPLIFIER = builder
                .comment("正面效果等级，0 = I 级（默认: 0）")
                .defineInRange("buffAmplifier", 0, 0, 255);
        EDEN_GUN_DAMAGE_PERCENT = builder
                .comment("枪械伤害倍率比例，基乘算法，负值为削弱（默认: -0.8 = 降低 80%）")
                .defineInRange("gunDamagePercent", -0.8D, -1.0D, 0.0D);
        builder.pop();

        builder.comment("T2「璀耀之歌」（cuiyao_zhi_ge）—— 同系列枪械限制与光环，效果等级更高")
                .push("cuiyao_zhi_ge");
        CUIYAO_ZHI_GE_AURA_RANGE = builder
                .comment("光环作用半径（格，默认: 36）")
                .defineInRange("auraRange", 36.0D, 1.0D, 512.0D);
        CUIYAO_ZHI_GE_COOLDOWN_SECONDS = builder
                .comment("技能冷却秒数（默认: 15）")
                .defineInRange("cooldownSeconds", 15, 1, 3600);
        CUIYAO_ZHI_GE_BUFF_DURATION_SECONDS = builder
                .comment("正面效果持续秒数（默认: 30）")
                .defineInRange("buffDurationSeconds", 30, 1, 3600);
        CUIYAO_ZHI_GE_BUFF_AMPLIFIER = builder
                .comment("正面效果等级，0 = I 级（默认: 1 = II 级）")
                .defineInRange("buffAmplifier", 1, 0, 255);
        CUIYAO_ZHI_GE_GUN_DAMAGE_PERCENT = builder
                .comment("枪械伤害倍率比例，基乘算法，负值为削弱（默认: -0.8 = 降低 80%）")
                .defineInRange("gunDamagePercent", -0.8D, -1.0D, 0.0D);
        builder.pop();

        builder.comment("T3「黄金」（huangjin）—— 同系列枪械限制与光环，效果等级最高")
                .push("huangjin");
        HUANGJIN_AURA_RANGE = builder
                .comment("光环作用半径（格，默认: 36）")
                .defineInRange("auraRange", 36.0D, 1.0D, 512.0D);
        HUANGJIN_COOLDOWN_SECONDS = builder
                .comment("技能冷却秒数（默认: 15）")
                .defineInRange("cooldownSeconds", 15, 1, 3600);
        HUANGJIN_BUFF_DURATION_SECONDS = builder
                .comment("正面效果持续秒数（默认: 30）")
                .defineInRange("buffDurationSeconds", 30, 1, 3600);
        HUANGJIN_BUFF_AMPLIFIER = builder
                .comment("正面效果等级，0 = I 级（默认: 2 = III 级）")
                .defineInRange("buffAmplifier", 2, 0, 255);
        HUANGJIN_GUN_DAMAGE_PERCENT = builder
                .comment("枪械伤害倍率比例，基乘算法，负值为削弱（默认: -0.8 = 降低 80%）")
                .defineInRange("gunDamagePercent", -0.8D, -1.0D, 0.0D);
        builder.pop();

        // ------------------------------------------------------ hua_3rd 系列

        builder.comment("T1「华」（hua）—— 近战限制；手持近战武器时按比例提升护甲与护甲韧性")
                .push("hua");
        HUA_IMAGINARY_RESISTANCE = builder
                .comment("hua_3rd（华）全系列（T1/T2/T3 共用）提供的基础虚数抗性点数（默认: 66.0）")
                .defineInRange("imaginaryResistance", 66.0D, -100.0D, 100.0D);
        HUA_ARMOR_PERCENT = builder
                .comment("护甲/韧性加成比例，总乘算法（默认: 0.20 = 提升 20%）")
                .defineInRange("armorPercent", 0.20D, -10.0D, 100.0D);
        builder.pop();

        builder.comment("T2「渡尘之羽」（duchen_zhi_yu）—— 近战限制；护甲/韧性加成比例高于 T1")
                .push("duchen_zhi_yu");
        DUCHEN_ZHI_YU_ARMOR_PERCENT = builder
                .comment("护甲/韧性加成比例，总乘算法（默认: 0.50 = 提升 50%）")
                .defineInRange("armorPercent", 0.50D, -10.0D, 100.0D);
        builder.pop();

        // ------------------------------------------------------ mebius_3rd 系列

        builder.comment("T1「梅比乌斯」（mebius）—— 狙击限制；按击杀过的实体类型数量累加全属性")
                .push("mebius");
        MEBIUS_IMAGINARY_RESISTANCE = builder
                .comment("mebius_3rd（梅比乌斯）全系列（T1/T2/T3 共用）提供的基础虚数抗性点数（默认: 54.0）")
                .defineInRange("imaginaryResistance", 54.0D, -100.0D, 100.0D);
        MEBIUS_PER_TYPE_BONUS = builder
                .comment("每击杀一种实体类型的全属性乘算加成比例（默认: 0.001 = 0.1%）")
                .defineInRange("perTypeBonus", 0.001D, 0.0D, 100.0D);
        MEBIUS_KILL_TYPE_RECORD_LIMIT = builder
                .comment("可记录的实体类型上限（默认: 100）")
                .defineInRange("killTypeRecordLimit", 100, 1, 10000);
        builder.pop();

        builder.comment("T2「噬界之蛇」（shijie_zhi_she）—— 狙击限制；单类型加成高于 T1")
                .push("shijie_zhi_she");
        SHIJIE_ZHI_SHE_PER_TYPE_BONUS = builder
                .comment("每击杀一种实体类型的全属性乘算加成比例（默认: 0.005 = 0.5%）")
                .defineInRange("perTypeBonus", 0.005D, 0.0D, 100.0D);
        SHIJIE_ZHI_SHE_KILL_TYPE_RECORD_LIMIT = builder
                .comment("可记录的实体类型上限（默认: 100）")
                .defineInRange("killTypeRecordLimit", 100, 1, 10000);
        builder.pop();

        builder.comment("T3「无限」（wuxian）—— 狙击限制；单类型加成最高")
                .push("wuxian");
        WUXIAN_PER_TYPE_BONUS = builder
                .comment("每击杀一种实体类型的全属性乘算加成比例（默认: 0.01 = 1%）")
                .defineInRange("perTypeBonus", 0.01D, 0.0D, 100.0D);
        WUXIAN_KILL_TYPE_RECORD_LIMIT = builder
                .comment("可记录的实体类型上限（默认: 100）")
                .defineInRange("killTypeRecordLimit", 100, 1, 10000);
        builder.pop();

        // ------------------------------------------------------ pado_3rd 系列

        builder.comment("T1「帕朵菲利斯」（pado_philipis）—— 霰弹枪限制；钓鱼出特殊鱼获、抗性触发掉落翻倍")
                .push("pado_philipis");
        PADO_PHILIPIS_IMAGINARY_RESISTANCE = builder
                .comment("pado_3rd（帕朵菲利斯）全系列（T1/T2/T3 共用）提供的基础虚数抗性点数（默认: 50.0）")
                .defineInRange("imaginaryResistance", 50.0D, -100.0D, 100.0D);
        PADO_PHILIPIS_SPECIAL_FISH_CHANCE = builder
                .comment("钓到下界之星/龙蛋的概率（比例，默认: 0.0001 = 0.01%）")
                .defineInRange("specialFishChance", 0.0001D, 0.0D, 1.0D);
        builder.pop();

        builder.comment("T2「掠集之兽」（lueji_zhi_shou）—— 霰弹枪限制；同系列鱼获与掉落翻倍")
                .push("lueji_zhi_shou");
        LUEJI_ZHI_SHOU_SPECIAL_FISH_CHANCE = builder
                .comment("钓到下界之星/龙蛋的概率（比例，默认: 0.0001 = 0.01%）")
                .defineInRange("specialFishChance", 0.0001D, 0.0D, 1.0D);
        builder.pop();

        builder.comment("T3「空梦」（kongmeng）—— 霰弹枪限制；同系列鱼获与掉落翻倍")
                .push("kongmeng");
        KONGMENG_SPECIAL_FISH_CHANCE = builder
                .comment("钓到下界之星/龙蛋的概率（比例，默认: 0.0001 = 0.01%）")
                .defineInRange("specialFishChance", 0.0001D, 0.0D, 1.0D);
        builder.pop();

        // ------------------------------------------------------ pado_door_easter_egg（帕朵系列门形彩蛋）

        builder.comment("帕朵菲利斯系列彩蛋：门/活板门/栅栏门开关时惊吓主手持有者 (帕朵菲利斯 / 掠集之兽 / 空梦)")
                .push("pado_door_easter_egg");
        PADO_DOOR_EASTER_EGG_ENABLED = builder
                .comment("是否启用该彩蛋 (默认: true)")
                .define("enabled", true);
        PADO_DOOR_EASTER_EGG_CHANCE = builder
                .comment("每次开关对附近每名主手持有者独立判定致死的概率 (默认: 0.1 = 10%)")
                .defineInRange("chance", 0.1D, 0.0D, 1.0D);
        PADO_DOOR_EASTER_EGG_RADIUS = builder
                .comment("判定半径（格，以门方块位置为中心） (默认: 10.0)")
                .defineInRange("radius", 10.0D, 0.0D, 128.0D);
        builder.pop();

        // ------------------------------------------------------ kikaku_ichijin（掎角一阵，宿主类尚未迁入）

        builder.comment("掎角一阵武器改装件配置")
                .push("kikaku_ichijin");
        KIKAKU_ICHIJIN_HEALTH_MULTIPLIER = builder
                .comment("伤害倍率，基于祭品总血量的比例 (默认: 0.2 = 20%，范围: 0.2-1.0)")
                .defineInRange("healthMultiplier", 0.2D, 0.2D, 1.0D);
        KIKAKU_ICHIJIN_DESTROY_UNBREAKABLE_BLOCKS = builder
                .comment("是否破坏不可破坏方块（如基岩） (默认: false)")
                .define("destroyUnbreakableBlocks", false);
        KIKAKU_ICHIJIN_DESTROY_NORMAL_BLOCKS = builder
                .comment("是否破坏普通方块 (默认: false)")
                .define("destroyNormalBlocks", false);
        builder.pop();

        // ------------------------------------------------------ vill_v_3rd 系列

        builder.comment("T1「维尔薇」（vill_v）—— 重武器限制；周期性补满黄心")
                .push("vill_v");
        VILL_V_IMAGINARY_RESISTANCE = builder
                .comment("vill_v_3rd（薇尔薇）全系列（T1/T2/T3 共用）提供的基础虚数抗性点数（默认: 64.0）")
                .defineInRange("imaginaryResistance", 64.0D, -100.0D, 100.0D);
        VILL_V_ABSORPTION_AMOUNT = builder
                .comment("黄心吸收量（1 点 = 1 颗黄心的血量，默认: 100）")
                .defineInRange("absorptionAmount", 100, 1, 100000);
        VILL_V_ABSORPTION_INTERVAL_SECONDS = builder
                .comment("黄心补满间隔秒数（默认: 15）")
                .defineInRange("absorptionIntervalSeconds", 15, 1, 3600);
        builder.pop();

        builder.comment("T2「愚戏之匣」（yuxi_zhixia）—— 重武器限制；黄心上限更高")
                .push("yuxi_zhixia");
        YUXI_ZHIXIA_ABSORPTION_AMOUNT = builder
                .comment("黄心吸收量（1 点 = 1 颗黄心的血量，默认: 200）")
                .defineInRange("absorptionAmount", 200, 1, 100000);
        YUXI_ZHIXIA_ABSORPTION_INTERVAL_SECONDS = builder
                .comment("黄心补满间隔秒数（默认: 15）")
                .defineInRange("absorptionIntervalSeconds", 15, 1, 3600);
        builder.pop();

        builder.comment("T3「螺旋」（luoxuan）—— 重武器限制；黄心上限最高、补满最快")
                .push("luoxuan");
        LUOXUAN_ABSORPTION_AMOUNT = builder
                .comment("黄心吸收量（1 点 = 1 颗黄心的血量，默认: 400）")
                .defineInRange("absorptionAmount", 400, 1, 100000);
        LUOXUAN_ABSORPTION_INTERVAL_SECONDS = builder
                .comment("黄心补满间隔秒数（默认: 5）")
                .defineInRange("absorptionIntervalSeconds", 5, 1, 3600);
        builder.pop();

        // ------------------------------------------------------ dizang_tdk 系列

        builder.comment("T1「地藏御魂」（dizang_yuhun）—— 近战限制；命中削去目标当前护甲与韧性")
                .push("dizang_yuhun");
        DIZANG_YUHUN_ARMOR_STRIP_PERCENT = builder
                .comment("每次近战命中削去的护甲/韧性比例（比例值，0.05 = 5%，默认: 0.05）")
                .defineInRange("armorStripPercent", 0.05D, 0.0D, 1.0D);
        builder.pop();

        builder.comment("T2「侵蚀之键」（qinshi_zhijian）—— 近战限制；削甲比例更高")
                .push("qinshi_zhijian");
        QINSHI_ZHIJIAN_ARMOR_STRIP_PERCENT = builder
                .comment("每次近战命中削去的护甲/韧性比例（比例值，0.10 = 10%，默认: 0.10）")
                .defineInRange("armorStripPercent", 0.10D, 0.0D, 1.0D);
        builder.pop();

        // ------------------------------------------------------ qianjie_tdk 系列

        builder.comment("T1「潜界遗城」（qianjie_yicheng）—— 冲锋枪限制；提供幸运")
                .push("qianjie_yicheng");
        QIANJIE_YICHENG_LUCK = builder
                .comment("手持冲锋枪时提供的幸运值（绝对值，默认: 20）")
                .defineInRange("luck", 20, 0, 1000);
        builder.pop();

        builder.comment("T2「永劫之键」（yongjie_zhijian）—— 冲锋枪限制；幸运派生出暴击率与暴击伤害")
                .push("yongjie_zhijian");
        YONGJIE_ZHIJIAN_LUCK = builder
                .comment("手持冲锋枪时提供的幸运值（绝对值，默认: 20）")
                .defineInRange("luck", 20, 0, 1000);
        YONGJIE_ZHIJIAN_CRIT_CHANCE_PER_LUCK = builder
                .comment("每 1 点幸运提供的暴击率（比例值，0.01 = 1%，默认: 0.01）")
                .defineInRange("critChancePerLuck", 0.01D, 0.0D, 100.0D);
        YONGJIE_ZHIJIAN_CRIT_DAMAGE_PER_LUCK = builder
                .comment("每 1 点幸运提供的暴击伤害（比例值，0.02 = 2%，默认: 0.02）")
                .defineInRange("critDamagePerLuck", 0.02D, 0.0D, 100.0D);
        builder.pop();

        builder.comment("T3「始解返演」（shijie_fanyan）—— 任意枪械限制；枪械伤害转虚数、幸运输送崩解概率")
                .push("shijie_fanyan");
        SHIJIE_FANYAN_LUCK = builder
                .comment("手持枪械时提供的幸运值（绝对值，默认: 40）")
                .defineInRange("luck", 40, 0, 1000);
        SHIJIE_FANYAN_CRIT_CHANCE_PER_LUCK = builder
                .comment("每 1 点幸运提供的暴击率（比例值，默认: 0.01）")
                .defineInRange("critChancePerLuck", 0.01D, 0.0D, 100.0D);
        SHIJIE_FANYAN_CRIT_DAMAGE_PER_LUCK = builder
                .comment("每 1 点幸运提供的暴击伤害（比例值，默认: 0.02）")
                .defineInRange("critDamagePerLuck", 0.02D, 0.0D, 100.0D);
        SHIJIE_FANYAN_COLLAPSE_BASE_CHANCE = builder
                .comment("命中后触发崩解的基础概率（比例值，0.05 = 5%，默认: 0.05）")
                .defineInRange("collapseBaseChance", 0.05D, 0.0D, 1.0D);
        SHIJIE_FANYAN_COLLAPSE_PER_LUCK = builder
                .comment("每 10 点幸运追加的崩解概率（比例值，0.01 = 1%，默认: 0.01）")
                .defineInRange("collapsePerLuck", 0.01D, 0.0D, 1.0D);
        builder.pop();

        // ------------------------------------------------------ wanwu_tdk 系列

        builder.comment("T1「万物休眠」（wanwu_xiumian）—— 步枪限制；溢疗 + 周期补弹")
                .push("wanwu_xiumian");
        WANWU_XIUMIAN_OVERHEAL = builder
                .comment("溢疗上限（比例值，0.3 = 30%，默认: 0.3）")
                .defineInRange("overheal", 0.3D, 0.0D, 10.0D);
        WANWU_XIUMIAN_AMMO_REGEN_PERCENT = builder
                .comment("每 20 tick 的弹药回补比例（比例值，0.05 = 5%，至少 1 发，默认: 0.05）")
                .defineInRange("ammoRegenPercent", 0.05D, 0.0D, 1.0D);
        builder.pop();

        builder.comment("T2「停滞之键」（tingzhi_zhijian）—— 步枪限制；溢疗更高，补弹受虚数抗性加成")
                .push("tingzhi_zhijian");
        TINGZHI_ZHIJIAN_OVERHEAL = builder
                .comment("溢疗上限（比例值，0.5 = 50%，默认: 0.5）")
                .defineInRange("overheal", 0.5D, 0.0D, 10.0D);
        TINGZHI_ZHIJIAN_AMMO_BASE_PERCENT = builder
                .comment("弹药回补的基础比例（比例值，0.1 = 10%，默认: 0.1）")
                .defineInRange("ammoBasePercent", 0.1D, 0.0D, 1.0D);
        TINGZHI_ZHIJIAN_AMMO_RESISTANCE_SCALE = builder
                .comment("每 1 点虚数抗性追加的回补比例（比例值，0.005 = 0.5%，默认: 0.005）")
                .defineInRange("ammoResistanceScale", 0.005D, 0.0D, 1.0D);
        builder.pop();

        builder.comment("T3「因果转轮」（yinguo_zhuanlun）—— 步枪限制；溢疗最高，补弹纯抗性驱动，命中附加虚数伤害")
                .push("yinguo_zhuanlun");
        YINGUO_ZHUANLUN_OVERHEAL = builder
                .comment("溢疗上限（比例值，1.0 = 100%，默认: 1.0）")
                .defineInRange("overheal", 1.0D, 0.0D, 10.0D);
        YINGUO_ZHUANLUN_AMMO_RESISTANCE_SCALE = builder
                .comment("每 1 点虚数抗性换算的回补比例（比例值，0.01 = 1%，默认: 0.01）")
                .defineInRange("ammoResistanceScale", 0.01D, 0.0D, 1.0D);
        YINGUO_ZHUANLUN_IMAGINARY_DAMAGE_SCALE = builder
                .comment("命中附加虚数伤害的倍数（伤害 = 枪械基础伤害 × 抗性/100 × 该倍数，默认: 1.0）")
                .defineInRange("imaginaryDamageScale", 1.0D, 0.0D, 1000.0D);
        builder.pop();

        // ------------------------------------------------------ xukong_tdk 系列

        builder.comment("T1「虚空万藏」（xukong_wancang）—— 重武器限制；提升热量上限与散热，命中附加虚数伤害")
                .push("xukong_wancang");
        XUKONG_WANCANG_IMAGINARY_DAMAGE = builder
                .comment("命中附加的虚数伤害（绝对值，默认: 10.0）")
                .defineInRange("imaginaryDamage", 10.0D, 0.0D, 10000.0D);
        XUKONG_WANCANG_AMMO_REGEN_PERCENT = builder
                .comment("每 20 tick 的弹药回补比例（比例值，0.05 = 5%，默认: 0.05）")
                .defineInRange("ammoRegenPercent", 0.05D, 0.0D, 1.0D);
        XUKONG_WANCANG_HEAT_MAX = builder
                .comment("热量上限乘数（MULTIPLY_BASE，0.5 = +50%，默认: 0.5）")
                .defineInRange("heatMax", 0.5D, 0.01D, 1024.0D);
        XUKONG_WANCANG_HEAT_COOLING = builder
                .comment("散热速度乘数（MULTIPLY_BASE，0.2 = +20%，默认: 0.2）")
                .defineInRange("heatCooling", 0.2D, 0.01D, 1024.0D);
        builder.pop();

        builder.comment("T2「启示之键」（qishi_zhijian）—— 重武器限制；热量与补弹更强")
                .push("qishi_zhijian");
        QISHI_ZHIJIAN_IMAGINARY_DAMAGE = builder
                .comment("命中附加的虚数伤害（绝对值，默认: 20.0）")
                .defineInRange("imaginaryDamage", 20.0D, 0.0D, 10000.0D);
        QISHI_ZHIJIAN_AMMO_REGEN_PERCENT = builder
                .comment("每 20 tick 的弹药回补比例（比例值，0.1 = 10%，默认: 0.1）")
                .defineInRange("ammoRegenPercent", 0.1D, 0.0D, 1.0D);
        QISHI_ZHIJIAN_HEAT_MAX = builder
                .comment("热量上限乘数（MULTIPLY_BASE，0.9 = +90%，默认: 0.9）")
                .defineInRange("heatMax", 0.9D, 0.01D, 1024.0D);
        QISHI_ZHIJIAN_HEAT_COOLING = builder
                .comment("散热速度乘数（MULTIPLY_BASE，0.4 = +40%，默认: 0.4）")
                .defineInRange("heatCooling", 0.4D, 0.01D, 1024.0D);
        builder.pop();

        builder.comment("T3「虚空万藏·终」（xukong_wancang_yzth）—— 重武器限制；枪械伤害转虚数，命中按抗性追加虚数伤害")
                .push("xukong_wancang_yzth");
        XUKONG_WANCANG_YZTH_IMAGINARY_DAMAGE_SCALE = builder
                .comment("命中附加虚数伤害的倍数（伤害 = 枪械基础伤害 × 抗性/100 × 该倍数，默认: 1.0）")
                .defineInRange("imaginaryDamageScale", 1.0D, 0.0D, 1000.0D);
        XUKONG_WANCANG_YZTH_AMMO_REGEN_PERCENT = builder
                .comment("每 20 tick 的弹药回补比例（比例值，0.2 = 20%，默认: 0.2）")
                .defineInRange("ammoRegenPercent", 0.2D, 0.0D, 1.0D);
        XUKONG_WANCANG_YZTH_HEAT_MAX = builder
                .comment("热量上限乘数（MULTIPLY_BASE，1.5 = +150%，默认: 1.5）")
                .defineInRange("heatMax", 1.5D, 0.01D, 1024.0D);
        XUKONG_WANCANG_YZTH_HEAT_COOLING = builder
                .comment("散热速度乘数（MULTIPLY_BASE，0.8 = +80%，默认: 0.8）")
                .defineInRange("heatCooling", 0.8D, 0.01D, 1024.0D);
        XUKONG_WANCANG_YZTH_INFECTION_DURATION = builder
                .comment("本档命中施加的虚数侵染持续秒数（旧 xukong_wancang_yzth.infectionDuration，默认: 10）")
                .defineInRange("infectionDuration", 10, 1, 600);
        builder.pop();

        // ------------------------------------------------------ seven_thunders_tdk 系列

        builder.comment("T1「七雷」（seven_thunders）—— 狙击限制；爆头倍率 + 暴击，开镜蓄力增幅")
                .push("seven_thunders");
        SEVEN_THUNDERS_HEADSHOT_MULTIPLIER = builder
                .comment("爆头倍率加成（ADDITION，2.0 = +200%，默认: 2.0）")
                .defineInRange("headshotMultiplier", 2.0D, -1.0D, 100.0D);
        SEVEN_THUNDERS_CRIT_CHANCE = builder
                .comment("暴击率（比例值，0.2 = 20%，默认: 0.2）")
                .defineInRange("critChance", 0.2D, -1.0D, 100.0D);
        SEVEN_THUNDERS_CRIT_DAMAGE = builder
                .comment("暴击伤害（比例值，0.5 = 50%，默认: 0.5）")
                .defineInRange("critDamage", 0.5D, -1.0D, 100.0D);
        SEVEN_THUNDERS_AIM_TIME_TO_MAX = builder
                .comment("开镜蓄力达到满增幅所需秒数（默认: 8.0）")
                .defineInRange("aimTimeToMax", 8.0D, 0.0D, 60.0D);
        SEVEN_THUNDERS_AIM_MAX_AMP = builder
                .comment("开镜满蓄力时的伤害增幅（比例值，1.0 = +100%，默认: 1.0）")
                .defineInRange("aimMaxAmp", 1.0D, 0.0D, 100.0D);
        builder.pop();

        builder.comment("T2「雷鸣见」（seven_thunders_thunder_seen）—— 狙击限制；爆头概率追加生命值比例溅射")
                .push("seven_thunders_thunder_seen");
        SEVEN_THUNDERS_THUNDER_SEEN_HEADSHOT_MULTIPLIER = builder
                .comment("爆头倍率加成（ADDITION，默认: 2.0）")
                .defineInRange("headshotMultiplier", 2.0D, -1.0D, 100.0D);
        SEVEN_THUNDERS_THUNDER_SEEN_CRIT_CHANCE = builder
                .comment("暴击率（比例值，默认: 0.5）")
                .defineInRange("critChance", 0.5D, -1.0D, 100.0D);
        SEVEN_THUNDERS_THUNDER_SEEN_CRIT_DAMAGE = builder
                .comment("暴击伤害（比例值，默认: 1.0）")
                .defineInRange("critDamage", 1.0D, -1.0D, 100.0D);
        SEVEN_THUNDERS_THUNDER_SEEN_PROC_CHANCE = builder
                .comment("爆头触发额外伤害的概率（比例值，默认: 0.3）")
                .defineInRange("procChance", 0.3D, 0.0D, 1.0D);
        SEVEN_THUNDERS_THUNDER_SEEN_EXTRA_HP_DAMAGE = builder
                .comment("额外伤害取目标最大生命值的比例（比例值，0.05 = 5%，默认: 0.05）")
                .defineInRange("extraHpDamage", 0.05D, 0.0D, 1.0D);
        SEVEN_THUNDERS_THUNDER_SEEN_AIM_TIME_TO_MAX = builder
                .comment("开镜蓄力达到满增幅所需秒数（默认: 8.0）")
                .defineInRange("aimTimeToMax", 8.0D, 0.0D, 60.0D);
        SEVEN_THUNDERS_THUNDER_SEEN_AIM_MAX_AMP = builder
                .comment("开镜满蓄力时的伤害增幅（比例值，默认: 1.5）")
                .defineInRange("aimMaxAmp", 1.5D, 0.0D, 100.0D);
        SEVEN_THUNDERS_THUNDER_SEEN_SPLASH_RADIUS = builder
                .comment("溅射半径（格，默认: 10.0）")
                .defineInRange("splashRadius", 10.0D, 0.0D, 64.0D);
        builder.pop();

        builder.comment("T3「裁决之键」（judgement_key）—— 狙击限制；枪伤转虚数，爆头概率范围溅射 + 概率崩解")
                .push("judgement_key");
        JUDGEMENT_KEY_CRIT_CHANCE = builder
                .comment("暴击率（比例值，默认: 1.0）")
                .defineInRange("critChance", 1.0D, -1.0D, 100.0D);
        JUDGEMENT_KEY_CRIT_DAMAGE = builder
                .comment("暴击伤害（比例值，默认: 1.5）")
                .defineInRange("critDamage", 1.5D, -1.0D, 100.0D);
        JUDGEMENT_KEY_AIM_TIME_TO_MAX = builder
                .comment("开镜蓄力达到满增幅所需秒数（默认: 5.0）")
                .defineInRange("aimTimeToMax", 5.0D, 0.0D, 60.0D);
        JUDGEMENT_KEY_AIM_MAX_AMP = builder
                .comment("开镜满蓄力时的伤害增幅（比例值，默认: 3.0）")
                .defineInRange("aimMaxAmp", 3.0D, 0.0D, 100.0D);
        JUDGEMENT_KEY_SPLASH_RADIUS = builder
                .comment("溅射半径（格，默认: 20.0）")
                .defineInRange("splashRadius", 20.0D, 0.0D, 64.0D);
        JUDGEMENT_KEY_PROC_CHANCE = builder
                .comment("爆头触发范围溅射的概率（比例值，默认: 0.1）")
                .defineInRange("procChance", 0.1D, 0.0D, 1.0D);
        JUDGEMENT_KEY_DIRECT_DAMAGE_PERCENT = builder
                .comment("溅射伤害占爆头后单发伤害的比例（比例值，0.3 = 30%，默认: 0.3）")
                .defineInRange("directDamagePercent", 0.3D, 0.0D, 1.0D);
        JUDGEMENT_KEY_COLLAPSE_PROC_CHANCE = builder
                .comment("爆头触发虚数崩解的概率（比例值，默认: 0.1）")
                .defineInRange("collapseProcChance", 0.1D, 0.0D, 1.0D);
        builder.pop();

        // ------------------------------------------------------ sheying_tdk 系列

        builder.comment("T1「往事·蛇影」（wangshi_de_sheying）—— 狙击限制；命中概率移除有益效果，范围魔法溅射")
                .push("wangshi_de_sheying");
        WANGSHI_DE_SHEYING_REMOVE_CHANCE = builder
                .comment("命中时移除目标一个有益效果的概率（比例值，默认: 0.01）")
                .defineInRange("removeChance", 0.01D, 0.0D, 1.0D);
        WANGSHI_DE_SHEYING_SPLASH_RADIUS = builder
                .comment("溅射半径（格，默认: 10.0）")
                .defineInRange("splashRadius", 10.0D, 0.0D, 64.0D);
        WANGSHI_DE_SHEYING_SPLASH_PERCENT = builder
                .comment("溅射伤害占狙击面板伤害的比例（比例值，默认: 0.10）")
                .defineInRange("splashPercent", 0.10D, 0.0D, 1.0D);
        builder.pop();

        builder.comment("T2「四支翼」（si_zhi_yi）—— 狙击限制；移除概率与溅射更强")
                .push("si_zhi_yi");
        SI_ZHI_YI_REMOVE_CHANCE = builder
                .comment("命中时移除目标一个有益效果的概率（比例值，默认: 0.05）")
                .defineInRange("removeChance", 0.05D, 0.0D, 1.0D);
        SI_ZHI_YI_SPLASH_RADIUS = builder
                .comment("溅射半径（格，默认: 15.0）")
                .defineInRange("splashRadius", 15.0D, 0.0D, 64.0D);
        SI_ZHI_YI_SPLASH_PERCENT = builder
                .comment("溅射伤害占狙击面板伤害的比例（比例值，默认: 0.20）")
                .defineInRange("splashPercent", 0.20D, 0.0D, 1.0D);
        builder.pop();

        builder.comment("T3「舍沙」（shesha）—— 狙击限制；枪伤转虚数，命中必附崩解，移除概率由虚数抗性驱动")
                .push("shesha");
        SHESHA_BUFF_REMOVAL_FACTOR = builder
                .comment("每 1 点虚数抗性换算的移除有益效果概率（比例值，默认: 0.01）")
                .defineInRange("buffRemovalFactor", 0.01D, 0.0D, 1.0D);
        SHESHA_SPLASH_RADIUS = builder
                .comment("溅射半径（格，默认: 20.0）")
                .defineInRange("splashRadius", 20.0D, 0.0D, 64.0D);
        SHESHA_SPLASH_PERCENT = builder
                .comment("溅射伤害占狙击面板伤害的比例（比例值，默认: 0.30）")
                .defineInRange("splashPercent", 0.30D, 0.0D, 1.0D);
        builder.pop();

        // ------------------------------------------------------ yuduchen_tdk 系列

        builder.comment("T1「羽渡尘」（yuduchen）—— 近战限制；概率定身，按自身护甲追加虚数伤害")
                .push("yuduchen");
        YUDUCHEN_STOP_CHANCE = builder
                .comment("命中时定身目标的概率（比例值，默认: 0.05）")
                .defineInRange("stopChance", 0.05D, 0.0D, 1.0D);
        YUDUCHEN_ARMOR_IMAGINARY_SCALE = builder
                .comment("虚数伤害倍数（伤害 = 自身护甲 × 该值，默认: 0.30）")
                .defineInRange("armorImaginaryScale", 0.30D, 0.0D, 100.0D);
        YUDUCHEN_STOP_SLOWNESS_AMPLIFIER = builder
                .comment("定身用的缓慢等级（0~9，越大越接近定身，默认: 6）")
                .defineInRange("stopSlownessAmplifier", 6, 0, 9);
        YUDUCHEN_STOP_SLOWNESS_DURATION_TICKS = builder
                .comment("定身持续时间（tick，默认: 100）")
                .defineInRange("stopSlownessDurationTicks", 100, 1, 1200);
        builder.pop();

        builder.comment("T2「凡尘难度」（fanchen_nandu）—— 近战限制；定身概率与虚数伤害更高")
                .push("fanchen_nandu");
        FANCHEN_NANDU_STOP_CHANCE = builder
                .comment("命中时定身目标的概率（比例值，默认: 0.15）")
                .defineInRange("stopChance", 0.15D, 0.0D, 1.0D);
        FANCHEN_NANDU_ARMOR_IMAGINARY_SCALE = builder
                .comment("虚数伤害倍数（伤害 = 自身护甲 × 该值，默认: 0.50）")
                .defineInRange("armorImaginaryScale", 0.50D, 0.0D, 100.0D);
        FANCHEN_NANDU_STOP_SLOWNESS_AMPLIFIER = builder
                .comment("定身用的缓慢等级（0~9，默认: 6）")
                .defineInRange("stopSlownessAmplifier", 6, 0, 9);
        FANCHEN_NANDU_STOP_SLOWNESS_DURATION_TICKS = builder
                .comment("定身持续时间（tick，默认: 100）")
                .defineInRange("stopSlownessDurationTicks", 100, 1, 1200);
        builder.pop();

        builder.comment("T3「不是事物」（bushi_shiwu）—— 近战限制；定身概率由虚数抗性驱动，命中附加侵染")
                .push("bushi_shiwu");
        BUSHI_SHIWU_ARMOR_IMAGINARY_SCALE = builder
                .comment("虚数伤害倍数（伤害 = 自身护甲 × 虚数抗性比例 × 该值，默认: 1.0）")
                .defineInRange("armorImaginaryScale", 1.0D, 0.0D, 100.0D);
        BUSHI_SHIWU_STOP_SLOWNESS_AMPLIFIER = builder
                .comment("定身用的缓慢等级（0~9，默认: 6）")
                .defineInRange("stopSlownessAmplifier", 6, 0, 9);
        BUSHI_SHIWU_STOP_SLOWNESS_DURATION_TICKS = builder
                .comment("定身持续时间（tick，默认: 100）")
                .defineInRange("stopSlownessDurationTicks", 100, 1, 1200);
        builder.pop();

        // ------------------------------------------------------ huanmeng_tdk 系列

        builder.comment("T1「往事·幻梦」（wangshi_de_huanmeng）—— 霰弹限制；按虚数抗性概率放大整次伤害")
                .push("wangshi_de_huanmeng");
        WANGSHI_DE_HUANMENG_DAMAGE_MULTIPLIER = builder
                .comment("触发时的伤害倍率（倍，默认: 1.5）")
                .defineInRange("damageMultiplier", 1.5D, 0.1D, 100.0D);
        builder.pop();

        builder.comment("T2「叶之瞳」（ye_zhi_tong）—— 霰弹限制；倍率更高")
                .push("ye_zhi_tong");
        YE_ZHI_TONG_DAMAGE_MULTIPLIER = builder
                .comment("触发时的伤害倍率（倍，默认: 1.8）")
                .defineInRange("damageMultiplier", 1.8D, 0.1D, 100.0D);
        builder.pop();

        builder.comment("T3「蜡之焰」（la_zhi_yan）—— 霰弹限制；倍率最高，枪伤转虚数，枪击命中附崩解")
                .push("la_zhi_yan");
        LA_ZHI_YAN_DAMAGE_MULTIPLIER = builder
                .comment("触发时的伤害倍率（倍，默认: 2.0）")
                .defineInRange("damageMultiplier", 2.0D, 0.1D, 100.0D);
        builder.pop();

        // ------------------------------------------------------ eden_tdk 系列

        builder.comment("T1「伊甸之星」（eden_star）—— 手枪限制；封锁半径内非玩家/非女仆实体的传送")
                .push("eden_star");
        EDEN_STAR_TELEPORT_RANGE = builder
                .comment("传送封锁半径（格，默认: 16）")
                .defineInRange("teleportRange", 16.0D, 1.0D, 512.0D);
        builder.pop();

        builder.comment("T2「吞天之键」（tuntian_zhijian）—— 手枪限制；封锁半径更大")
                .push("tuntian_zhijian");
        TUNTIAN_ZHIJIAN_TELEPORT_RANGE = builder
                .comment("传送封锁半径（格，默认: 32）")
                .defineInRange("teleportRange", 32.0D, 1.0D, 512.0D);
        builder.pop();

        builder.comment("T3「起点·重构」（qidian_chonggou）—— 手枪限制；封锁半径最大，枪伤转虚数")
                .push("qidian_chonggou");
        QIDIAN_CHONGGOU_TELEPORT_RANGE = builder
                .comment("传送封锁半径（格，默认: 64）")
                .defineInRange("teleportRange", 64.0D, 1.0D, 512.0D);
        builder.pop();

        // ------------------------------------------------------ imer_tdk 系列

        builder.comment("T1「伊默」（imer）—— 近战限制；手持近战武器时按比例提升攻击伤害")
                .push("imer");
        IMER_ATTACK_DAMAGE_BONUS = builder
                .comment("攻击伤害比例加成（比例，0.1 = +10%，默认: 0.1）")
                .defineInRange("attackDamageBonus", 0.1D, 0.0D, 10.0D);
        builder.pop();

        builder.comment("T2「支配之键」（dominance_key）—— 近战限制；攻伤由虚数抗性换算，命中追加虚数伤害")
                .push("dominance_key");
        DOMINANCE_KEY_ATTACK_DAMAGE_PER_RESISTANCE = builder
                .comment("每点虚数抗性换算的攻击伤害点数（倍，默认: 0.5，旧实现硬编码）")
                .defineInRange("attackDamagePerResistance", 0.5D, 0.0D, 100.0D);
        builder.pop();

        builder.comment("T3「元形态」（meta_morph）—— 近战限制；攻伤 1:1 抗性，另有生命偷取与侵染")
                .push("meta_morph");
        META_MORPH_LIFE_STEAL_PER_RESISTANCE = builder
                .comment("每点虚数抗性换算的生命偷取点数（倍，默认: 0.01）")
                .defineInRange("lifeStealPerResistance", 0.01D, 0.0D, 1.0D);
        META_MORPH_IMAGINARY_DAMAGE_SCALE = builder
                .comment("追加虚数伤害倍率（虚数抗性比例 × 攻伤 × 本倍率，默认: 1.0）")
                .defineInRange("imaginaryDamageScale", 1.0D, 0.0D, 1000.0D);
        builder.pop();

        // ------------------------------------------------------ kuqiu_tdk 系列

        builder.comment("T1「往事·哭泣」（wangshi_de_kuqiu）—— 霰弹限制；每 20 tick 施放虚数侵染光环")
                .push("wangshi_de_kuqiu");
        WANGSHI_DE_KUQIU_AURA_RADIUS = builder
                .comment("侵染光环半径（格，默认: 64）")
                .defineInRange("auraRadius", 64.0D, 1.0D, 512.0D);
        WANGSHI_DE_KUQIU_INFECTION_LEVEL = builder
                .comment("施加的虚数侵染层数（1 级 = amplifier 0，默认: 3）")
                .defineInRange("infectionLevel", 3, 1, 99);
        WANGSHI_DE_KUQIU_INFECTION_DURATION_SECONDS = builder
                .comment("侵染持续时间（秒，默认: 15）")
                .defineInRange("infectionDurationSeconds", 15, 1, 3600);
        builder.pop();

        builder.comment("T2「往事·哭泣·冥志器」（wangshi_de_kuqiu_mingzhiqi）—— 霰弹限制；侵染层数更高")
                .push("wangshi_de_kuqiu_mingzhiqi");
        WANGSHI_DE_KUQIU_MINGZHIQI_AURA_RADIUS = builder
                .comment("侵染光环半径（格，默认: 64）")
                .defineInRange("auraRadius", 64.0D, 1.0D, 512.0D);
        WANGSHI_DE_KUQIU_MINGZHIQI_INFECTION_LEVEL = builder
                .comment("施加的虚数侵染层数（默认: 6）")
                .defineInRange("infectionLevel", 6, 1, 99);
        WANGSHI_DE_KUQIU_MINGZHIQI_INFECTION_DURATION_SECONDS = builder
                .comment("侵染持续时间（秒，默认: 15）")
                .defineInRange("infectionDurationSeconds", 15, 1, 3600);
        builder.pop();

        builder.comment("special「神恩结界」（shenen_jiejie）—— 霰弹限制；侵染层数最高，枪伤转虚数")
                .push("shenen_jiejie");
        SHENEN_JIEJIE_AURA_RADIUS = builder
                .comment("侵染光环半径（格，默认: 64）")
                .defineInRange("auraRadius", 64.0D, 1.0D, 512.0D);
        SHENEN_JIEJIE_INFECTION_LEVEL = builder
                .comment("施加的虚数侵染层数（默认: 9）")
                .defineInRange("infectionLevel", 9, 1, 99);
        SHENEN_JIEJIE_INFECTION_DURATION_SECONDS = builder
                .comment("侵染持续时间（秒，默认: 15）")
                .defineInRange("infectionDurationSeconds", 15, 1, 3600);
        builder.pop();

        // 系列级键放在系列段里：它不属于任何单档，若挂在 T1 段下，改 T2/T3 的手感也要去 T1 段找，是误导。
        builder.comment("天火系列（tcc_tdk）共用 —— 「裁决」「天启」「无尽」三档按同一份生效，同时只算一次，不叠加")
                .push("heaven_fire_tdk");
        HEAVEN_FIRE_BURNING_DAMAGE_BONUS = builder
                .comment("目标命中前已处于燃烧状态时的枪伤加成（比例，默认: 0.5 = +50%）")
                .defineInRange("burningDamageBonus", 0.5D, 0.0D, 1000.0D);
        builder.pop();

        builder.comment("T1「天火·裁决」（heaven_fire_judgment）—— 手枪限制；满血 40% 以上才生效，开火自伤并自流血")
                .push("heaven_fire_judgment");
        HEAVEN_FIRE_JUDGMENT_DAMAGE_BOOST = builder
                .comment("枪械伤害加成（比例，默认: 0.5 = +50%）")
                .defineInRange("damageBoost", 0.5D, 0.0D, 1000.0D);
        HEAVEN_FIRE_JUDGMENT_HEALTH_COST = builder
                .comment("开火后扣除的当前生命值比例（负数=扣血，默认: -0.3 = 扣当前生命 30%）")
                .defineInRange("healthCost", -0.3D, -1.0D, 1.0D);
        HEAVEN_FIRE_JUDGMENT_BLEEDING_DURATION_SECONDS = builder
                .comment("开火后施加在自身的天火流血持续时间（秒，默认: 5）")
                .defineInRange("bleedingDurationSeconds", 5, 1, 600);
        builder.pop();

        builder.comment("T2「天火·天启」（heaven_fire_apocalypse）—— 手枪限制；满血才生效，开火透支生命并给近周玩家增益")
                .push("heaven_fire_apocalypse");
        HEAVEN_FIRE_APOCALYPSE_DAMAGE_BOOST = builder
                .comment("枪械伤害加成（比例，默认: 1.0 = +100%）")
                .defineInRange("damageBoost", 1.0D, 0.0D, 1000.0D);
        HEAVEN_FIRE_APOCALYPSE_EXPLOSION_DAMAGE = builder
                .comment("爆炸伤害加成（比例，默认: 1.0 = +100%）")
                .defineInRange("explosionDamage", 1.0D, 0.0D, 1000.0D);
        HEAVEN_FIRE_APOCALYPSE_HEALTH_COST = builder
                .comment("开火后扣除的最大生命值比例（负数=扣血，默认: -1.0 = 只留 1%，最少留 1 点）")
                .defineInRange("healthCost", -1.0D, -1.0D, 1.0D);
        HEAVEN_FIRE_APOCALYPSE_BRAHMA_BEASTS_HEALTH_COST_REDUCTION = builder
                .comment("主手持有梵天百兽改装件时的扣血比例减免量（比例，默认: 0.6；与原 -1.0 叠加后为 -0.4）")
                .defineInRange("brahmaBeastsHealthCostReduction", 0.6D, 0.0D, 1.0D);
        HEAVEN_FIRE_APOCALYPSE_DELAY_SECONDS = builder
                .comment("开火后施加的天启延迟效果持续时间（秒，默认: 3）")
                .defineInRange("delaySeconds", 3, 1, 60);
        HEAVEN_FIRE_APOCALYPSE_NEARBY_RADIUS = builder
                .comment("近周增益的半径（格，默认: 32；含主手持有者自己，与旧实现一致）")
                .defineInRange("nearbyRadius", 32.0D, 1.0D, 512.0D);
        HEAVEN_FIRE_APOCALYPSE_NEARBY_POTION_AMPLIFIER = builder
                .comment("近周增益的等级（0 = I 级，默认: 0）")
                .defineInRange("nearbyPotionAmplifier", 0, 0, 99);
        HEAVEN_FIRE_APOCALYPSE_NEARBY_DURATION_SECONDS = builder
                .comment("近周增益的持续时间（秒，默认: 15）")
                .defineInRange("nearbyDurationSeconds", 15, 1, 3600);
        builder.pop();

        builder.comment("special「天火·天启·无尽」（heaven_fire_apocalypse_endless）—— 手枪限制；枪伤转虚数、必定崩解")
                .push("heaven_fire_apocalypse_endless");
        HEAVEN_FIRE_ENDLESS_DAMAGE_BOOST = builder
                .comment("枪械伤害加成（比例，默认: 1.0 = +100%）")
                .defineInRange("damageBoost", 1.0D, 0.0D, 1000.0D);
        HEAVEN_FIRE_ENDLESS_EXPLOSION_DAMAGE = builder
                .comment("爆炸伤害加成（比例，默认: 1.0 = +100%）")
                .defineInRange("explosionDamage", 1.0D, 0.0D, 1000.0D);
        HEAVEN_FIRE_ENDLESS_IMAGINARY_RESISTANCE_DAMAGE_PER_POINT = builder
                .comment("每点虚数抗性转换的枪伤加成（比例，默认: 1.0 = 抗性 1 点换 +1%）")
                .defineInRange("imaginaryResistanceDamagePerPoint", 1.0D, 0.0D, 1000.0D);
        HEAVEN_FIRE_ENDLESS_NEARBY_RADIUS = builder
                .comment("近周增益的半径（格，默认: 32；含主手持有者自己，与旧实现一致）")
                .defineInRange("nearbyRadius", 32.0D, 1.0D, 512.0D);
        HEAVEN_FIRE_ENDLESS_NEARBY_POTION_AMPLIFIER = builder
                .comment("近周增益的等级（0 = I 级，默认: 2 = III 级）")
                .defineInRange("nearbyPotionAmplifier", 2, 0, 99);
        HEAVEN_FIRE_ENDLESS_NEARBY_DURATION_SECONDS = builder
                .comment("近周增益的持续时间（秒，默认: 15）")
                .defineInRange("nearbyDurationSeconds", 15, 1, 3600);
        builder.pop();

        builder.comment("special「黑渊白花」（heiyuan_baihua）—— 终章件；手持时直接攻击或投射物每段造成生命损失后追加一次生命削减，不含状态伤害")
                .push("heiyuan_baihua");
        HEIYUAN_BAIHUA_IMAGINARY_DAMAGE_SCALE = builder
                .comment("生命削减倍率（默认: 1.0；削减量 = 命中时攻击者当前最大生命值 × 本倍率）")
                .defineInRange("imaginaryDamageScale", 1.0D, 0.0D, 1000.0D);
        builder.pop();

        // 鱼类判定：默认值沿用既有配置（标签 7 条、物品 64 条）
        builder.comment("统计为「食用鱼类」的判定：吃到命中「鱼类标签」或「鱼类物品列表」的食物后 fish_food_eaten +1",
                        "标签优先；未安装对应模组时该标签解析为空集，不报错，也不影响物品列表判定",
                        "默认只把标签覆盖不到的物品（各类鱼料理、贝类与头足类食材）留在物品列表里")
                .push("fish_food_tags");
        FISH_FOOD_TAGS = builder
                .comment("鱼类物品标签列表。")
                .defineListAllowEmpty(List.of("tags"), List.of(
                        "minecraft:fishes",
                        "forge:raw_fishes", "forge:cooked_fishes",
                        "crabbersdelight:raw_seafood", "crabbersdelight:cooked_seafood",
                        "crabbersdelight:raw_squid", "crabbersdelight:cooked_squid"
                ), o -> o instanceof String);
        builder.pop();

        builder.comment("统计为食用鱼类的物品注册名列表（如 minecraft:cod），吃到该列表中的物品后 fish_food_eaten +1",
                        "这里只补标签覆盖不到的物品；已被 fish_food_tags 覆盖的不要再重复加",
                        "Aquaculture 的 jellyfish / box_turtle / arrau_turtle / starshell_turtle 不可食用，已从默认列表移除")
                .push("fish_food_items");
        FISH_FOOD_ITEMS = builder
                .comment("鱼类物品注册名列表：Miner's Delight / Crabber's Delight 料理 / Farmer's Delight 料理 / Youkai's Feasts")
                .defineListAllowEmpty(List.of("items"), List.of(
                        "miners_delight:squid", "miners_delight:glow_squid",
                        "miners_delight:tentacles", "miners_delight:baked_squid",
                        "miners_delight:baked_tentacles", "miners_delight:squid_sandwich",
                        "miners_delight:takoyaki", "miners_delight:tentacles_on_a_stick",
                        "miners_delight:bowl_of_stuffed_squid", "miners_delight:glow_ink_pasta",
                        "miners_delight:fish_stew_cup", "miners_delight:baked_cod_stew_cup",
                        "crabbersdelight:clam", "crabbersdelight:squid_kebab",
                        "crabbersdelight:fish_stick", "crabbersdelight:shrimp_skewer",
                        "crabbersdelight:crab_cakes", "crabbersdelight:crab_legs",
                        "crabbersdelight:clam_bake", "crabbersdelight:clam_chowder",
                        "crabbersdelight:bisque", "crabbersdelight:seafood_gumbo",
                        "crabbersdelight:surf_and_turf", "crabbersdelight:shrimp_fried_rice",
                        "crabbersdelight:stuffed_nautilus_shell",
                        "farmersdelight:fish_stew", "farmersdelight:baked_cod_stew",
                        "farmersdelight:grilled_salmon", "farmersdelight:squid_ink_pasta",
                        "farmersdelight:salmon_roll", "farmersdelight:cod_roll",
                        "youkaisfeasts:raw_lamprey", "youkaisfeasts:raw_lamprey_fillet",
                        "youkaisfeasts:roasted_lamprey", "youkaisfeasts:roasted_lamprey_fillet",
                        "youkaisfeasts:raw_tuna", "youkaisfeasts:raw_tuna_slice",
                        "youkaisfeasts:seared_tuna", "youkaisfeasts:seared_tuna_slice",
                        "youkaisfeasts:otoro", "youkaisfeasts:roe",
                        "youkaisfeasts:lamprey_skewer", "youkaisfeasts:kabayaki",
                        "youkaisfeasts:grilled_eel_over_rice", "youkaisfeasts:tuna_nigiri",
                        "youkaisfeasts:otoro_nigiri", "youkaisfeasts:tobiko_gunkan",
                        "youkaisfeasts:tuscan_salmon", "youkaisfeasts:salmon_futomaki",
                        "youkaisfeasts:salmon_futomaki_slice", "youkaisfeasts:salmon_lover_roll",
                        "youkaisfeasts:salmon_lover_roll_slice", "youkaisfeasts:tekka_maki",
                        "youkaisfeasts:tekka_maki_slice", "youkaisfeasts:california_roll",
                        "youkaisfeasts:california_roll_slice", "youkaisfeasts:rainbow_roll",
                        "youkaisfeasts:rainbow_roll_slice", "youkaisfeasts:rainbow_futomaki",
                        "youkaisfeasts:rainbow_futomaki_slice", "youkaisfeasts:volcano_roll",
                        "youkaisfeasts:volcano_roll_slice", "youkaisfeasts:roe_california_roll",
                        "youkaisfeasts:roe_california_roll_slice"
                ), o -> o instanceof String);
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

    /**
     * 配置键 {@code fish_food_tags.tags} 的当前值：判定为「鱼类」的物品标签。
     *
     * <p>消费方 {@code util/XlvbFishFood} 用 {@code ItemStack#is(TagKey)} 逐个判断，标签解析为空集时
     * 该条目自然不命中（未装对应模组不报错）。配置在 mod 构造期登记、进世界前必定已载入，
     * 未载入分支只是防御性兜底。</p>
     */
    public static List<String> fishFoodTagIds() {
        if (!SPEC.isLoaded()) {
            return List.of();
        }
        List<? extends String> raw = FISH_FOOD_TAGS.get();
        return raw == null ? List.of() : List.copyOf(raw);
    }

    /**
     * 配置键 {@code fish_food_items.items} 的当前值：补充的「鱼类」物品注册名。
     *
     * <p>只补标签覆盖不到的物品（各类鱼料理、贝类与头足类食材），与 {@link #fishFoodTagIds()}
     * 是「或」的关系。条目写物品注册名，解析失败的条目被跳过。</p>
     */
    public static List<String> fishFoodItemIds() {
        if (!SPEC.isLoaded()) {
            return List.of();
        }
        List<? extends String> raw = FISH_FOOD_ITEMS.get();
        return raw == null ? List.of() : List.copyOf(raw);
    }
}
