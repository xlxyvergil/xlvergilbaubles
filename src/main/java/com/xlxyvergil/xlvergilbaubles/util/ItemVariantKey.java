package com.xlxyvergil.xlvergilbaubles.util;

import javax.annotation.Nullable;

import com.xlxyvergil.xlvergilbaubles.util.XlvbVariantNbt;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * 「一个 stack 的身份键」的<b>唯一</b>取法：有变体 NBT 就是变体 id，没有就是物品注册名。
 *
 * <p><b>为什么需要它</b>：本工程是「26 个宿主物品 + NBT 变体」的模型（例如
 * {@code xiora} 与 {@code raven} 共用宿主物品 {@code xlvergilbaubles:xiora}）。成就定义、
 * 进化链、{@code equippedCurios}、JEI 展示里写的都是<b>变体 id</b>（旧工程的物品 id 空间），
 * 而 {@code ForgeRegistries.ITEMS.getKey(stack.getItem())} 只能拿到宿主物品 id ——
 * 拿它去查成就表，同宿主的所有变体会命中同一份索引（现场缺陷：希奥拉与渡鸦显示同一段
 * 「夜袭强敌 0/10」）。因此凡是「按 id 认出这件饰品是谁」的地方都必须走本类。</p>
 *
 * <p><b>回落是有意的</b>：{@code kongbai_zhijian} / {@code collapse_crystal} /
 * {@code altar_blueprint} 这类没有变体定义的物品，变体 NBT 不存在，其身份就是物品注册名；
 * 给它们造特殊分支只会让调用方到处写 {@code if (是变体物品)}。两种情形在这里统一。</p>
 *
 * <p><b>返回值一律带命名空间</b>：变体 NBT 里可能存的是裸路径（{@code raven}），而
 * 成就表、{@code BY_ITEM}、{@code EVOLVE_SOURCES} 的键都是 {@code xlvergilbaubles:raven}；
 * 裸路径统一补本模组命名空间（与 {@link #normalize(String)} 同口径），
 * 全 id 与已解析的 {@link ResourceLocation} 原样返回，不改变既有行为。</p>
 *
 * <p><b>客户端/服务端都可用</b>：本类只依赖注册表与 tcclib 的变体读取，不碰任何
 * {@code @OnlyIn(Dist.CLIENT)} 类型，因此 tooltip 渲染与服务端判定可以共用同一个入口。</p>
 */
public final class ItemVariantKey {

    /** 取不到任何身份时的返回值语义由调用方决定（{@code null}）。 */
    private ItemVariantKey() {
    }

    /**
     * 取该 stack 的身份键。
     *
     * @param stack 目标 stack（可为 {@code null} / 空）
     * @return 变体 id → 物品注册名 → {@code null}（空栈或物品未注册）
     */
    @Nullable
    public static String of(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        String variant = rawVariantId(stack);
        if (variant != null) {
            return qualify(variant);
        }
        ResourceLocation itemId = ForgeRegistries.ITEMS.getKey(stack.getItem());
        return itemId == null ? null : itemId.toString();
    }

    /**
     * 是否携带变体 NBT（即「是不是变体物品」）。
     *
     * <p>只读 NBT、不查数据包：数据包缺失时 NBT 仍在，调用方仍能按变体 id 记账。</p>
     */
    public static boolean hasVariant(@Nullable ItemStack stack) {
        return rawVariantId(stack) != null;
    }

    /**
     * 去掉命名空间后的裸路径（「变体 id 归一化」的唯一入口）。
     *
     * <p><b>来源</b>：逐字搬自已删除的 {@code evolution.XlAchievementMatcher#normalize(String)}
     * ——语义是<b>剥掉命名空间</b>（{@code xlvergilbaubles:raven} → {@code raven}），
     * 不是补全命名空间；调用方都用它做「同一变体的宽松比对」，两种写法会收敛到同一个裸路径。</p>
     *
     * @param id 任意写法（裸路径 / 全 id / {@code null}）
     * @return 裸路径；{@code null} 视作空串
     */
    public static String normalize(@Nullable String id) {
        if (id == null) {
            return "";
        }
        int colon = id.indexOf(':');
        return colon >= 0 ? id.substring(colon + 1) : id;
    }

    /** 变体 id 原始值（不做命名空间补全）；没有变体返回 {@code null}。 */
    @Nullable
    private static String rawVariantId(@Nullable ItemStack stack) {
        XlvbVariantNbt variantNbt = XlvbVariantNbt.read(stack);
        if (variantNbt == null) {
            return null;
        }
        String id = variantNbt.variantId().toString();
        if (id == null || id.isBlank()) {
            return null;
        }
        return id.trim();
    }

    /** 裸路径补本模组命名空间；非法 id 原样返回（由调用方按「查不到」处理，不在这里吞成 null）。 */
    private static String qualify(String id) {
        if (id.indexOf(':') >= 0) {
            ResourceLocation parsed = ResourceLocation.tryParse(id);
            return parsed == null ? id : parsed.toString();
        }
        return Xlvergilbaubles.MODID + ":" + id;
    }
}
