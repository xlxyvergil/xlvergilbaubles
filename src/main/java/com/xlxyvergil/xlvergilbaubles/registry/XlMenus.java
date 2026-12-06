package com.xlxyvergil.xlvergilbaubles.registry;

import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.shop.XlShopMenu;

import net.minecraft.world.inventory.MenuType;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * 菜单注册。
 *
 * <p>只有泰辛商店一个菜单（{@code xlvergilbaubles:counting_bench}）。</p>
 *
 * <p><b>为什么必须是 {@link IForgeMenuType}</b>：开屏走
 * {@code NetworkHooks.openScreen(player, provider, writer)} 时，1.20.1 只接受
 * {@code IContainerFactory}（即 {@code (windowId, inv, buf) -> menu}）这一种工厂，
 * 原版 {@code MenuType} 的三参构造走的是 {@code create(int, Inventory)}，读不到
 * 方块坐标与商店目录。所以这里用 {@code IForgeMenuType.create(XlShopMenu::new)}，
 * 由 {@code XlShopMenu} 自己从 {@link net.minecraft.network.FriendlyByteBuf} 里解。</p>
 */
public final class XlMenus {

    /** 菜单类型注册器。 */
    public static final DeferredRegister<MenuType<?>> MENU_TYPES =
            DeferredRegister.create(ForgeRegistries.MENU_TYPES, Xlvergilbaubles.MODID);

    /** 泰辛商店菜单。 */
    public static final RegistryObject<MenuType<XlShopMenu>> COUNTING_BENCH =
            MENU_TYPES.register("counting_bench", () -> IForgeMenuType.create(XlShopMenu::new));

    private XlMenus() {
    }

    /** 挂 mod 总线；由 {@code Xlvergilbaubles} 构造器调用。 */
    public static void register(IEventBus modBus) {
        MENU_TYPES.register(modBus);
    }
}
