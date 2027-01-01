package com.xlxyvergil.xlvergilbaubles.items;

import java.util.List;
import java.util.function.DoubleSupplier;

import javax.annotation.Nullable;

import com.xlxyvergil.xlvergilbaubles.client.TooltipBuilder;
import com.xlxyvergil.xlvlib.util.AttributeHelper;
import com.xlxyvergil.xlvergilbaubles.util.XlvbModLookup;
import com.xlxyvergil.xlvlib.util.ItemNbtHelper;
import com.xlxyvergil.xlvlib.variant.plain.ItemVariantDefinition;
import com.xlxyvergil.xlvlib.weapon.api.ModifierSink;
import com.xlxyvergil.xlvergilbaubles.attribute.XlAttributes;
import com.xlxyvergil.xlvergilbaubles.compat.lootr.LootrCompat;
import com.xlxyvergil.xlvergilbaubles.config.XlvbConfig;
import com.xlxyvergil.xlvergilbaubles.util.XlvbFlameMothResonance;

import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * 神之键「帕朵菲利斯」系列（第七个系列，{@link #SERIES} = {@code pado_3rd}）的三档合一物品类。
 *
 * <p>旧工程里这是三个独立的类（{@code PadoPhilipis} / {@code LuejiZhiShou} / {@code Kongmeng}），
 * 三者逐行同构 —— 差别只有「配置段名 + tooltip 文本与颜色」，
 * 折叠成一个物品类、按 {@code definitionOf(stack).id().getPath()} 分派：{@code pado_philipis} /
 * {@code lueji_zhi_shou} / {@code kongmeng}，按变体 JSON 的 {@code tier} 字段分别对应 T1 / T2 / T3。</p>
 *
 * <p><b>行为要点</b>：虚数抗性常驻（三档唯一的属性）；把货物「翻倍」的两条被动 ——
 * 钓鱼时按几率额外给下界之星/龙蛋（{@link #rollFishingBonus}），
 * 以及击杀掉落时按<b>实击虚数抗性概率</b>翻倍（{@link #applyDropDoubling}）。
 * 旧实现是 {@code ItemFishedEvent}/{@code LivingDropsEvent} 静态监听器，本轮折叠成静态入口，
 * 由 S5 的分派器调用，<b>本类不加任何静态监听器</b>。</p>
 *
 * <p><b>属性 UUID 一律由变体 id 派生</b>（{@link #uuidFor}，RFC 4122 v3）；旧实现的
 * {@code UUID.fromString} 字面量（旧 {@code PadoPhilipis.java:33}）不再出现。</p>
 */
public class PadoPhilipis extends XlBoundModItem {

    /** 系列 id，与 {@code data/xlvergilbaubles/weapon_mods/*.json} 的 series 一致。 */
    public static final String SERIES = "pado_3rd";

    private static final String VARIANT_PADO_PHILIPIS = "pado_philipis";
    private static final String VARIANT_LUEJI_ZHI_SHOU = "lueji_zhi_shou";
    private static final String VARIANT_KONGMENG = "kongmeng";

    // ------------------------------------------------------------------ 每变体一份档案

    /**
     * 一个档位的全部差异点。
     *
     * @param specialFishChance 钓鱼额外给特殊鱼获的概率（比例，0.0001 = 0.01%）
     */
    private record Profile(String variantId,
                           DoubleSupplier specialFishChance,
                           ChatFormatting tooltipStyle) {
    }

    private static final Profile PADO_PHILIPIS = new Profile(VARIANT_PADO_PHILIPIS,
            () -> XlvbConfig.PADO_PHILIPIS_SPECIAL_FISH_CHANCE.get(),
            ChatFormatting.GOLD);

    private static final Profile LUEJI_ZHI_SHOU = new Profile(VARIANT_LUEJI_ZHI_SHOU,
            () -> XlvbConfig.LUEJI_ZHI_SHOU_SPECIAL_FISH_CHANCE.get(),
            ChatFormatting.WHITE);

    private static final Profile KONGMENG = new Profile(VARIANT_KONGMENG,
            () -> XlvbConfig.KONGMENG_SPECIAL_FISH_CHANCE.get(),
            ChatFormatting.RED);

    private static final List<Profile> PROFILES = List.of(PADO_PHILIPIS, LUEJI_ZHI_SHOU, KONGMENG);

    public PadoPhilipis() {
        super("kongmeng", "lueji_zhi_shou", "pado_philipis");
    }

    public static boolean is(ItemStack stack) {
        return matchesAny(stack, "kongmeng", "lueji_zhi_shou", "pado_philipis");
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
     * 声明虚数抗性。真正写入由父类 {@code applyDeclaredEffects} 统一完成。
     *
     * <p>三档都只有这一条属性，且不依赖武器类型，所以没有条件性属性需要补 0.0 兜底；
     * 若后续给某档加条件属性，必须在中性状态下声明 0.0 —— 父类只增改、从不删除。</p>
     */
        @Override
    protected void collectNativeModifiers(ItemStack self, ItemVariantDefinition definition, ModifierSink sink) {
        Profile profile = xlProfileOf(self);
        if (profile == null) {
            return;
        }
        CompoundTag tag = ItemNbtHelper.getTag(self);
        double resistance = XlvbFlameMothResonance.Series.PADO_PHILIPIS.serverValue();
        sink.add(XlAttributes.imaginaryDamageResistance(), AttributeModifier.Operation.ADD_VALUE,
                resistance, "imaginary_resistance");
    }

    @Override
    protected void declareVariantModifiers(LivingEntity entity, ItemStack stack, ItemVariantDefinition definition) {
        // 虚数抗性已交给原生常驻属性通道。
    }

    /** 卸载：三个变体的虚数抗性 UUID 全摘（多摘不存在的 UUID 是空操作）。 */
    @Override
    protected void removeVariantModifiers(LivingEntity entity) {
        for (Profile profile : PROFILES) {
            AttributeHelper.removeModifier(entity, XlAttributes.imaginaryDamageResistance(),
                    uuidFor(profile.variantId(), XlAttributes.imaginaryDamageResistance()));
        }
    }

    /** 修饰符名只用于调试面板显示，带上变体 id 便于排错。 */
    private static String nameOf(Profile profile, String suffix) {
        return "xlvergilbaubles." + profile.variantId() + "." + suffix;
    }

    @Override
    public List<String> getWeaponTypeRestriction() {
        return List.of("shotgun");
    }

    // ================================================================== 鱼获加成（S5 分派用）

    /**
     * 钓到东西时的额外奖励，返回<b>额外给出的那一份</b>（{@link ItemStack#EMPTY} = 没触发/没装配）。
     *
     * <p>旧的 {@code ItemFishedEvent} 监听器已折叠成纯静态入口，由 S5 在钓鱼结算时调用。
     * 判定顺序与旧 {@code PadoPhilipis.onItemFished}（78-94 行）逐条一致：</p>
     * <ol>
     *   <li>钓鱼者是服务端玩家；</li>
     *   <li>该玩家的武器装有本系列某一档；</li>
     *   <li>{@code random.nextDouble() < specialFishChance}；</li>
     *   <li>等概率给下界之星或龙蛋一份（物品直接塞进背包，旧实现同口径）。</li>
     * </ol>
     */
    public static ItemStack rollFishingBonus(ServerPlayer player) {
        if (player == null) {
            return ItemStack.EMPTY;
        }
        ItemStack equipped = XlvbModLookup.findFirstEquippedStack(player,
                s -> PadoPhilipis.is(s));
        if (equipped.isEmpty()) {
            return ItemStack.EMPTY;
        }
        Profile profile = xlProfileOf(equipped);
        if (profile == null) {
            return ItemStack.EMPTY;
        }
        if (player.getRandom().nextDouble() >= profile.specialFishChance().getAsDouble()) {
            return ItemStack.EMPTY;
        }
        ItemStack special = player.getRandom().nextBoolean()
                ? new ItemStack(Items.NETHER_STAR)
                : new ItemStack(Items.DRAGON_EGG);
        player.addItem(special);
        return special;
    }

    /**
     * 击杀掉落翻倍，返回<b>被翻倍的堆数</b>（0 = 没触发/没装配）。
     *
     * <p>旧的 {@code LivingDropsEvent} 监听器已折叠成纯静态入口，由 S5 在掉落结算时调用，
     * 直接把 {@code LivingDropsEvent#getDrops()} 传进来即可。判定顺序与旧实现（96-119 行）一致：</p>
     * <ol>
     *   <li>击杀者是服务端生物（旧实现就是直接取 {@code getSource().getEntity()}，
     *       <b>不</b>经 {@code MaidCompat.resolveOwnerPlayer} —— 女仆代杀不享受翻倍，此处照旧）；</li>
     *   <li>该生物的武器装有本系列某一档，且主手是霰弹枪；</li>
     *   <li>几率门槛 = 该生物的实击虚数抗性概率：{@code random.nextDouble() >= 概率} 则放弃；</li>
     *   <li>逐堆 {@code stack.grow(count)} —— 原地翻倍，不改动掉落实体本身。</li>
     * </ol>
     */
    public static int applyDropDoubling(LivingEntity attacker, List<ItemEntity> drops) {
        if (attacker == null || drops == null || drops.isEmpty() || attacker.level().isClientSide()) {
            return 0;
        }
        ItemStack equipped = XlvbModLookup.findFirstEquippedStack(attacker,
                s -> PadoPhilipis.is(s));
        if (equipped.isEmpty() || xlProfileOf(equipped) == null) {
            return 0;
        }
        // 逐火之蛾自身效果：击杀掉落结算当下现读击杀者主手实际安装的本件自身声明的虚数抗性（负值按 0），
        // 不读玩家总属性 / NBT 快照 / 缓存。
        double chance = Math.max(0.0D, Math.min(1.0D,
                XlvbFlameMothResonance.declaredHostResistance(equipped).orElse(0.0D) / 100.0D));
        if (attacker.getRandom().nextDouble() >= chance) {
            return 0;
        }
        int doubled = 0;
        for (ItemEntity drop : drops) {
            if (drop == null || drop.isRemoved()) {
                continue;
            }
            ItemStack stack = drop.getItem();
            if (stack.isEmpty()) {
                continue;
            }
            stack.grow(stack.getCount());
            doubled++;
        }
        return doubled;
    }

    // ================================================================== tooltip

    /**
     * tooltip：空行 → 虚数抗性 → 鱼获说明 → 掉落翻倍说明 → 受虚数抗性影响 → 绑定提示。
     *
     * <p>旧实现的 {@code fall_immunity} / {@code fishing_speed} / Lootr 与刷怪笼高亮行，对应机制在本工程
     * 都已存在，只是不由本类的 tooltip 渲染：摔落免疫在 {@code XlvbMiscEvents#onLivingFall}
     * （{@code LivingFallEvent}），钓鱼加速在 {@code XlvbMiscEvents#onPlayerTickFishing}
     * （{@code TickEvent.PlayerTickEvent}），Lootr 与刷怪笼高亮在 {@code client.HighlightOutlineRenderer}
     * 与 {@code compat.lootr.LootrCompat}（数据由对应的 S2C 包下发）。本类只渲染上一段列出的行。</p>
     */
    @Override
    public void appendTooltip(ItemStack stack, @Nullable Level level, List<Component> tooltip,
                                        TooltipFlag flag, ItemVariantDefinition definition) {
        Profile profile = xlProfileOf(stack);
        if (profile != null) {
            CompoundTag tag = ItemNbtHelper.getTag(stack);
            double resistance = XlvbFlameMothResonance.Series.PADO_PHILIPIS.tooltipValue();
            ChatFormatting style = profile.tooltipStyle();
            String prefix = "tooltip.xlvergilbaubles." + profile.variantId();

            TooltipBuilder builder = TooltipBuilder.of(stack, tooltip);
            builder.blank();
            builder.modifier(resistance, "%.0f",
                    XlAttributes.imaginaryDamageResistance().value().getDescriptionId(), style);
            builder.line(Component.translatable(prefix + ".fish").withStyle(style));
            builder.line(Component.translatable(prefix + ".loot").withStyle(style));
            builder.line(Component.translatable("tooltip.xlvergilbaubles.pado.fall_immunity").withStyle(style));
            builder.line(Component.translatable("tooltip.xlvergilbaubles.pado.fishing_speed").withStyle(style));
            builder.line(Component.translatable("tooltip.xlvergilbaubles.pado.spawner_highlight").withStyle(style));
            // Lootr 高亮只在装 Lootr 时才有意义（旧 tcc 同样 if (LootrCompat.isLoaded())）。
            if (LootrCompat.isLoaded()) {
                builder.line(Component.translatable("tooltip.xlvergilbaubles.pado.lootr_highlight").withStyle(style));
            }
            builder.line(Component.translatable("tooltip.xlvergilbaubles.affected_by_imaginary_resistance")
                    .withStyle(ChatFormatting.LIGHT_PURPLE));
        }
        // 父类负责「绑定后可卸性」那行（需要崩坏结晶时才加），必须放在最后
        super.appendTooltip(stack, level, tooltip, flag, definition);
    }
}
