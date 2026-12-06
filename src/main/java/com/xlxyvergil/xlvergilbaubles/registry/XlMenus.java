package com.xlxyvergil.xlvergilbaubles.registry;

import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.shop.XlShopMenu;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 菜单类型注册（阶段 1 只搭骨架，泰辛商店菜单由阶段 3 填入）。
 *
 * <p><b>本阶段状态</b>：{@link #MENU_TYPES} 已建好并挂上 mod 总线，<b>没有任何条目</b>。
 * 阶段 3 补 {@code counting_bench}：{@code MenuType} 必须走
 * {@code IMenuTypeExtension.create(XlShopMenu::new)}（{@code net.neoforged.neoforge.common.extensions.IMenuTypeExtension}），
 * 因为开屏时服务端要把方块坐标与商店目录写进 extra data，原版 {@code MenuType} 的三参构造
 * 走 {@code create(int, Inventory)} 读不到这些字节。</p>
 *
 * <p>注册表 id 用 {@link Registries#MENU}（{@code minecraft:menu}），不是 1.20.1 的
 * {@code ForgeRegistries.MENU_TYPES}。</p>
 */
public final class XlMenus {

    /** 菜单类型注册器。 */
    public static final DeferredRegister<MenuType<?>> MENU_TYPES =
            DeferredRegister.create(Registries.MENU, Xlvergilbaubles.MODID);

    /**
     * 计数台商店菜单（{@code counting_bench}）。
     *
     * <p>必须走 {@link IMenuTypeExtension#create}：原版 {@code MenuType} 的三参工厂
     * 不读额外数据，而本菜单要从开屏包里读方块坐标（{@code RegistryFriendlyByteBuf#readBlockPos}）。</p>
     */
    public static final DeferredHolder<MenuType<?>, MenuType<XlShopMenu>> COUNTING_BENCH =
            MENU_TYPES.register("counting_bench", () -> IMenuTypeExtension.create(XlShopMenu::new));

    private XlMenus() {
    }

    /** 挂 mod 总线；由 {@code Xlvergilbaubles} 构造器调用。 */
    public static void register(IEventBus modBus) {
        MENU_TYPES.register(modBus);
    }
}
