package com.xlxyvergil.xlvergilbaubles.client;

import java.util.List;
import java.util.function.Consumer;

import javax.annotation.Nullable;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/**
 * xlvb 自持的 tooltip 链式构造器（旧 tcclib 0.1.7 的 {@code client.TooltipBuilder} 等价实现）。
 *
 * <p>tcclib 0.3.0 已彻底移除 Curios 相关的旧 client 工具，但 26 个武器改装件宿主的
 * {@code appendVariantTooltip} 仍沿用这套链式写法。这里只保留 xlvb 实际用到的能力，
 * 格式化仍走 tcclib 保留的 {@code tooltip.tcclib.modifier.plus/take} 语言键。</p>
 */
public final class TooltipBuilder {

    public static final ChatFormatting DEFAULT_MODIFIER_COLOR = ChatFormatting.GOLD;
    public static final ChatFormatting DEFAULT_SECTION_COLOR = ChatFormatting.GRAY;

    private final ItemStack stack;
    private final List<Component> target;
    private boolean done;

    private TooltipBuilder(ItemStack stack, List<Component> target) {
        this.stack = stack;
        this.target = target;
    }

    public static TooltipBuilder of(ItemStack stack, List<Component> target) {
        return new TooltipBuilder(stack, target);
    }

    public TooltipBuilder blank() {
        if (!isDone()) {
            target.add(Component.literal(""));
        }
        return this;
    }

    public TooltipBuilder line(@Nullable Component line) {
        if (!isDone() && line != null) {
            target.add(line);
        }
        return this;
    }

    public TooltipBuilder line(String langKey) {
        if (!isDone() && langKey != null && langExists(langKey)) {
            target.add(Component.translatable(langKey));
        }
        return this;
    }

    public TooltipBuilder gold(@Nullable Component line) {
        return gold(line, DEFAULT_MODIFIER_COLOR);
    }

    public TooltipBuilder gold(@Nullable Component line, ChatFormatting color) {
        if (!isDone() && line != null) {
            target.add(color == null ? line.copy() : line.copy().withStyle(color));
        }
        return this;
    }

    public TooltipBuilder gold(String langKey) {
        if (!isDone() && langKey != null && langExists(langKey)) {
            target.add(Component.translatable(langKey).withStyle(DEFAULT_MODIFIER_COLOR));
        }
        return this;
    }

    public TooltipBuilder section(String langKey) {
        return section(langKey, DEFAULT_SECTION_COLOR);
    }

    public TooltipBuilder section(String langKey, ChatFormatting color) {
        if (isDone() || langKey == null || !langExists(langKey)) {
            return this;
        }
        target.add(Component.literal(""));
        target.add(color == null ? Component.translatable(langKey)
                : Component.translatable(langKey).withStyle(color));
        return this;
    }

    /** 稀有度整行；未登记或缺语言键时什么都不加。 */
    public TooltipBuilder rarity(ResourceLocation rarityId) {
        if (!isDone() && rarityId != null) {
            List<Component> lines = com.xlxyvergil.tcclib.registry.LibRarities.lines(rarityId);
            if (lines != null) {
                target.addAll(lines);
            }
        }
        return this;
    }

    public TooltipBuilder modifier(double value, String valueFormat, String attributeLangKey) {
        return modifier(value, valueFormat, attributeLangKey, DEFAULT_MODIFIER_COLOR);
    }

    public TooltipBuilder modifier(double value, String valueFormat, String attributeLangKey,
                                   @Nullable ChatFormatting color) {
        if (isDone() || valueFormat == null || attributeLangKey == null) {
            return this;
        }
        target.add(format(value, valueFormat, attributeLangKey, color));
        return this;
    }

    public TooltipBuilder modifierPercent(double value, String valueFormat, String attributeLangKey) {
        return modifier(value * 100.0D, valueFormat, attributeLangKey);
    }

    public TooltipBuilder modifierPercent(double value, String valueFormat, String attributeLangKey,
                                          @Nullable ChatFormatting color) {
        return modifier(value * 100.0D, valueFormat, attributeLangKey, color);
    }

    public TooltipBuilder onlyIf(boolean condition, Consumer<TooltipBuilder> branch) {
        if (!isDone() && condition && branch != null) {
            branch.accept(this);
        }
        return this;
    }

    public List<Component> done() {
        this.done = true;
        return target;
    }

    public boolean isDone() {
        return done;
    }

    public ItemStack stack() {
        return stack;
    }

    public List<Component> target() {
        return target;
    }

    /** 与 tcclib 0.1.7 {@code BaseCurioItem#formatModifierTooltip} 输出逐字节一致。 */
    private static Component format(double value, String valueFormat, String attributeLangKey,
                                    @Nullable ChatFormatting color) {
        String formatted = String.format(valueFormat, value >= 0 ? value : -value);
        String key = value >= 0 ? "tooltip.tcclib.modifier.plus" : "tooltip.tcclib.modifier.take";
        MutableComponent base = Component.translatable(key, formatted, Component.translatable(attributeLangKey));
        return color == null ? base : base.withStyle(color);
    }

    private static boolean langExists(String langKey) {
        return net.minecraft.locale.Language.getInstance().has(langKey);
    }
}
