package com.xlxyvergil.xlvergilbaubles.event;

import java.util.Set;

import com.xlxyvergil.xlvlib.weapon.api.InstalledWeaponMod;
import com.xlxyvergil.xlvlib.weapon.api.InstalledWeaponMods;
import com.xlxyvergil.xlvergilbaubles.util.XlvbModLookup;
import com.xlxyvergil.xlvergilbaubles.util.ItemVariantKey;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/**
 * 事件层专用的「装有哪一档变体」判定。
 *
 * <p><b>为什么单独一个类</b>：旧工程是一件饰品一个类，{@code Kalpas.isEquipped} /
 * {@code Xiora.isEquipped} 这类静态入口天然带「哪一档」的信息。新工程是「宿主物品 + NBT 变体」，
 * 三个旧类合成一个宿主类（见 {@code items/Kalpas.java} 的 {@code SERIES = kalpas_3rd}），
 * 因此事件层必须自己按<b>变体 id</b> 分辨档位 —— 按物品 id 判会把同宿主的三档全部糊成同一件事。</p>
 *
 * <p><b>身份键的唯一取法</b>：{@link ItemVariantKey#of}（变体 id → 物品注册名回落）。
 * 三个集合里写的都是「裸变体路径」，即物品 id 去掉命名空间后的尾部：</p>
 * <ul>
 *   <li>千劫系（{@code Kalpas} / {@code HuajieZhiyan} / {@code AoMie} 三档合并）：
 *       {@code kalpas} / {@code huajie_zhiyan} / {@code aomie}；</li>
 *   <li>羽系（{@code Xiora} / {@code Raven} / {@code IslandBoomRaven} 三档合并）：
 *       {@code xiora} / {@code raven} / {@code island_boom_raven}；</li>
 *   <li>帕多系（{@code PadoPhilipis} / {@code LuejiZhiShou} / {@code Kongmeng} 三档合并）：
 *       {@code pado_philipis} / {@code lueji_zhi_shou} / {@code kongmeng}。</li>
 * </ul>
 *
 * <p><b>NBT 缺失时放行基础档</b>：与 {@code XlvbImmunityEvents#matchesVariant} 同口径 ——
 * 变体 NBT 不存在的残缺 stack（{@code /give} 手搓、NBT 被别的模组洗过）按 T1 处理，
 * 否则「给到手就没有机制」比「按最低档生效」更容易被当成 bug。</p>
 *
 * <p><b>为什么不用 {@code XlAchievementMatcher.hasEquipped}</b>：那个入口只接受 {@link net.minecraft.world.entity.player.Player}，
 * 而本类的调用方里既有玩家也有非玩家持有者等任意 {@link LivingEntity}（击杀者、被摔者、振动源）。</p>
 */
public final class XlvbWornVariants {

    /** 本模组命名空间前缀（{@link ItemVariantKey#of} 的返回值一律带它）。 */
    private static final String NAMESPACE = "xlvergilbaubles:";

    /** 千劫系三档：旧 {@code Kalpas} / {@code HuajieZhiyan} / {@code AoMie}。 */
    public static final Set<String> KALPAS_SERIES = Set.of("kalpas", "huajie_zhiyan", "aomie");

    /** 羽系三档：旧 {@code Xiora} / {@code Raven} / {@code IslandBoomRaven}。 */
    public static final Set<String> RAVEN_SERIES = Set.of("xiora", "raven", "island_boom_raven");

    /** 帕多系三档：旧 {@code PadoPhilipis} / {@code LuejiZhiShou} / {@code Kongmeng}。 */
    public static final Set<String> PADO_SERIES = Set.of("pado_philipis", "lueji_zhi_shou", "kongmeng");

    private XlvbWornVariants() {
    }

    /**
     * 该生物的主手武器是否装有 {@code host} 宿主物品的、且变体 id 落在 {@code variantPaths} 里的某一档。
     *
     * @param entity       被检查的生物（玩家、非玩家持有者或任意 LivingEntity）
     * @param host         宿主物品类（{@code Kalpas.class} 之类）
     * @param variantPaths 裸变体路径集合（{@link #KALPAS_SERIES} 之类）
     */
    public static boolean wears(LivingEntity entity, Class<?> host, Set<String> variantPaths) {
        if (entity == null || host == null || variantPaths == null || variantPaths.isEmpty()) {
            return false;
        }
        for (ItemStack stack : XlvbModLookup.equippedStacks(entity)) {
            if (matchesVariant(stack, host, variantPaths)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 与 {@link #wears} 同一套宿主/变体判定，但同时检查<b>主手与副手</b>武器上已安装的改装件。
     *
     * <p>供明确声明「主副手均生效」的机制使用（当前为帕多系的钓鱼加速）：先判主手，未命中再判副手，
     * 任一手命中即返回 {@code true}。两手都装有同一件也只算一次命中，不会叠加；其余只声明主手生效的
     * 机制继续走 {@link #wears}，口径不变。</p>
     *
     * @param entity       被检查的生物（玩家、非玩家持有者或任意 LivingEntity）
     * @param host         宿主物品类（{@code PadoPhilipis.class} 之类）
     * @param variantPaths 裸变体路径集合（{@link #PADO_SERIES} 之类）
     */
    public static boolean wearsInEitherHand(LivingEntity entity, Class<?> host, Set<String> variantPaths) {
        if (entity == null || host == null || variantPaths == null || variantPaths.isEmpty()) {
            return false;
        }
        if (wears(entity, host, variantPaths)) {
            return true;
        }
        ItemStack offhand = entity.getOffhandItem();
        if (offhand.isEmpty() || offhand == entity.getMainHandItem()) {
            return false;
        }
        for (InstalledWeaponMod installed : InstalledWeaponMods.installedOn(offhand)) {
            if (matchesVariant(installed.stack(), host, variantPaths)) {
                return true;
            }
        }
        return false;
    }

    /** 单个已安装改装件副本是否命中宿主类与变体集合。 */
    private static boolean matchesVariant(ItemStack stack, Class<?> host, Set<String> variantPaths) {
        if (stack == null || stack.isEmpty() || !host.isInstance(stack.getItem())) {
            return false;
        }
        // 变体 NBT 缺失：按基础档（T1）放行，见类 javadoc 的说明
        if (!ItemVariantKey.hasVariant(stack)) {
            return true;
        }
        String key = ItemVariantKey.of(stack);
        if (key == null) {
            return false;
        }
        String path = key.startsWith(NAMESPACE) ? key.substring(NAMESPACE.length()) : key;
        return variantPaths.contains(path);
    }
}
