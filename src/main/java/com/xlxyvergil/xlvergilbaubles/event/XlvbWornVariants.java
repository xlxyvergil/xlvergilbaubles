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
 * <p><b>为什么单独一个类</b>：旧工程每个变体一个类，{@code Kalpas.isEquipped} /
 * {@code Xiora.isEquipped} 这类静态入口天然带「哪一档」的信息。当前模型是「通用载体 + NBT 变体 +
 * 行为对象」（见 {@code items/Kalpas.java}），因此事件层按<b>变体 id</b> 分辨档位 ——
 * 按物品 id 判会把共用载体的各档全部糊成同一件事。</p>
 *
 * <p><b>身份键的唯一取法</b>：{@link ItemVariantKey#of}（变体 id → 物品注册名回落）。
 * 三个集合里写的都是「裸变体路径」，与旧工程物品 id 的尾部一致：</p>
 * <ul>
 *   <li>千劫系（旧 {@code Kalpas} / {@code HuajieZhiyan} / {@code AoMie}）：
 *       {@code kalpas} / {@code huajie_zhiyan} / {@code aomie}；</li>
 *   <li>羽系（旧 {@code Xiora} / {@code Raven} / {@code IslandBoomRaven}）：
 *       {@code xiora} / {@code raven} / {@code island_boom_raven}；</li>
 *   <li>帕多系（旧 {@code PadoPhilipis} / {@code LuejiZhiShou} / {@code Kongmeng}）：
 *       {@code pado_philipis} / {@code lueji_zhi_shou} / {@code kongmeng}。</li>
 * </ul>
 *
 * <p><b>只认有效安装件与行为类型</b>：与 {@code XlvbImmunityEvents#matchesVariant} 同一口径 ——
 * 宿主判定按<b>行为类型</b>（{@code Kalpas.class} 这类行为类，不是旧物品类），经
 * {@link XlvbModLookup#hasBehavior} 解析变体 id 对应的行为对象；已安装列表只含通过
 * {@code profileOf} 的有效卡，无变体 NBT 的残件不会命中任何档位，不再按基础档放行。</p>
 *
 * <p><b>为什么不用旧成就匹配器的 hasEquipped</b>：那个入口只接受 {@link net.minecraft.world.entity.player.Player}，
 * 而本类的调用方里既有玩家也有女仆等任意 {@link LivingEntity}（击杀者、被摔者、振动源）。</p>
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
     * 该生物的主手武器是否装有 {@code host} 行为类型对应的、且变体 id 落在 {@code variantPaths} 里的某一档。
     *
     * @param entity       被检查的生物（玩家、女仆或任意 LivingEntity）
     * @param host         行为类型（{@code Kalpas.class} 之类，不是物品类）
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
     * @param entity       被检查的生物（玩家、女仆或任意 LivingEntity）
     * @param host         行为类型（{@code PadoPhilipis.class} 之类，不是物品类）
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

    /** 单个已安装改装件副本是否命中行为类型与变体集合（只认有效安装件）。 */
    private static boolean matchesVariant(ItemStack stack, Class<?> host, Set<String> variantPaths) {
        if (stack == null || stack.isEmpty() || !XlvbModLookup.hasBehavior(stack, host)) {
            return false;
        }
        String key = ItemVariantKey.of(stack);
        if (key == null) {
            return false;
        }
        String path = key.startsWith(NAMESPACE) ? key.substring(NAMESPACE.length()) : key;
        return variantPaths.contains(path);
    }
}
