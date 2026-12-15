package com.xlxyvergil.xlvergilbaubles.compat.kubejs;

import dev.latvian.mods.kubejs.item.OutputItem;
import net.minecraft.nbt.CompoundTag;
import org.jetbrains.annotations.Nullable;

/**
 * 祭坛配方 result 的 KubeJS 侧载体：静态产物或 copy_target 动态产物。
 *
 * <p>为什么不用 {@code OutputItem} 直接当 RESULT 键的类型：KubeJS 内置 OUTPUT 组件只会写
 * {@code {item, count, nbt}}，表达不了 {@code {"type":"xlvergilbaubles:copy_target"}} ——
 * 动态产物的物品由目标槽决定，JSON 里根本没有 item 可写。</p>
 *
 * <p>两种形态：</p>
 * <ul>
 *   <li><b>静态</b>：{@link #output()} 非空，携带完整 ItemStack（含 NBT / 数量），
 *       回写 JSON 走 KubeJS 原生的 {@code RecipeJS#writeOutputItem}，与旧脚本完全一致；</li>
 *   <li><b>动态</b>：{@link #copyTarget()} 为 true，只有可选的 {@link #count()}（默认 1）
 *       与 {@link #nbt()}（附魔等显式覆盖），回写成
 *       {@code {"type":"xlvergilbaubles:copy_target", count?, nbt?}}，
 *       与 {@code AltarRecipe.Serializer#fromJson} 的动态分支逐键对齐。</li>
 * </ul>
 */
public final class AltarResult {

    /** 动态产物在 result JSON 里的 type 值，与 AltarRecipe.fromJson 认的字面量一致。 */
    public static final String COPY_TARGET_TYPE = "xlvergilbaubles:copy_target";

    @Nullable
    private final OutputItem output;
    private final boolean copyTarget;
    private final int count;
    @Nullable
    private final CompoundTag nbt;

    private AltarResult(@Nullable OutputItem output, boolean copyTarget, int count, @Nullable CompoundTag nbt) {
        this.output = output;
        this.copyTarget = copyTarget;
        this.count = count;
        this.nbt = nbt;
    }

    /** 静态产物：包装 KubeJS 的 OutputItem（Item.of(...) / 'id' / 带 NBT 的栈都归它）。 */
    public static AltarResult ofStatic(OutputItem output) {
        if (output.isEmpty()) {
            throw new IllegalArgumentException("祭坛产物不能是空物品");
        }
        return new AltarResult(output, false, output.getCount(), null);
    }

    /** 动态产物：产出 = 实际投入的目标物本身；count 默认 1，nbt 是显式覆盖（附魔等）。 */
    public static AltarResult ofCopyTarget(int count, @Nullable CompoundTag nbt) {
        if (count < 1) {
            throw new IllegalArgumentException("copy_target 的 count 必须 ≥ 1：" + count);
        }
        return new AltarResult(null, true, count, nbt == null || nbt.isEmpty() ? null : nbt.copy());
    }

    public boolean copyTarget() {
        return copyTarget;
    }

    /** 静态形态的 OutputItem；动态形态恒为 null。 */
    @Nullable
    public OutputItem output() {
        return output;
    }

    public int count() {
        return count;
    }

    @Nullable
    public CompoundTag nbt() {
        return nbt;
    }
}