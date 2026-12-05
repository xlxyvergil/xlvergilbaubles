package com.xlxyvergil.xlvergilbaubles.util;

import com.xlxyvergil.xlvergilbaubles.items.ZhenWo;

import net.minecraft.world.entity.LivingEntity;

/**
 * 「真我结界」的 mixin 安全入口（旧工程 {@code util\ZhenWoGuard} 的等价迁移）。
 *
 * <p><b>为什么不直接引用 {@link ZhenWo}</b>：mixin 类若在自己的 {@code static} 引用里
 * 直接写 {@code ZhenWo.xxx(...)}，Mixin 的类加载会顺着继承链加载 {@code Item} 及其
 * 平台类，触发 {@code ClassMetadataNotFoundException}。本类不继承任何原版类型，
 * 只持有一个静态方法，mixin 引用它是安全的。</p>
 *
 * <p>本阶段只做「结界判定」这一件事；光柱渲染、网络包、免疫监听都在 S5/S8，
 * 但它们要判「目标是否处于结界内」时一律走这里，别各自抄一份遍历逻辑。</p>
 */
public final class ZhenWoGuard {

    private ZhenWoGuard() {
    }

    /** 该实体是否站在某个激活中的真我结界内。 */
    public static boolean isInsideActiveBarrier(LivingEntity entity) {
        return ZhenWo.isInsideActiveBarrier(entity);
    }
}
