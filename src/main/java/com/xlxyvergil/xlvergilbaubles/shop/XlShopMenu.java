package com.xlxyvergil.xlvergilbaubles.shop;

import com.xlxyvergil.xlvergilbaubles.registry.XlBlocks;
import com.xlxyvergil.xlvergilbaubles.registry.XlMenus;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * 泰辛商店菜单。
 *
 * <p>结构照抄参考工程 {@code com.xlxyvergil.tcc.shop.TccShopMenu}：只带一个方块坐标，
 * 不带目录。目录走 {@code SyncShopCatalogS2CPacket} 单独下发、存在客户端
 * {@link XlShopClientCatalog} 里；服务端结算时直接读 {@link XlShopCatalog#snapshot()}
 * 这份权威快照。菜单不再是「目录的第二份拷贝」，两端也就不可能出现目录不一致。</p>
 *
 * <p><b>1.21.1 迁移点</b>：{@code IForgeMenuType.create} → {@code IMenuTypeExtension.create}，
 * 其 {@code IContainerFactory} 第三参自 1.20.5 起是 {@link RegistryFriendlyByteBuf}
 * （而不是 1.20.1 的 {@code FriendlyByteBuf}），所以开屏包构造必须用这个类型。</p>
 *
 * <p><b>为什么玩家背包槽全放在 {@code (-10000, -10000)}</b>：这些槽只为让原版的背包同步
 * （拖拽、丢弃、物品变化）照常工作，屏幕上不画它们 —— 界面由 {@code XlCountingShopScreen}
 * 自己用 {@code GuiGraphics} 画，不用槽位摆位。放屏幕外是原版容器（比如村民交易）也用过的做法。</p>
 *
 * <p><b>为什么带 BlockPos</b>：{@link #stillValid} 要校验玩家没走远、且方块还在。</p>
 */
public class XlShopMenu extends AbstractContainerMenu {

    /** stillValid 的距离平方：4 格的平方（与参考工程一致）。 */
    private static final double MAX_DISTANCE_SQR = 16.0D;

    private final BlockPos pos;

    /** 开屏包构造：先读方块坐标。由 {@code XlMenus.COUNTING_BENCH} 的工厂调用。 */
    public XlShopMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        this(containerId, playerInventory, extraData.readBlockPos());
    }

    public XlShopMenu(int containerId, Inventory playerInventory, BlockPos pos) {
        super(XlMenus.COUNTING_BENCH.get(), containerId);
        this.pos = pos;
        // 只为同步背包内容，位置放到屏幕外
        for (int i = 0; i < playerInventory.getContainerSize(); i++) {
            this.addSlot(new Slot(playerInventory, i, -10000, -10000));
        }
    }

    /** 方块坐标；界面用它校验方块是否还在。 */
    public BlockPos getPos() {
        return this.pos;
    }

    /**
     * 恒返回 {@link ItemStack#EMPTY}，等价于「禁止 shift 移动」：本菜单根本没有商品槽，
     * 商品是画出来的、购买走网络包。防止玩家把背包物品 shift 进看不见的离屏槽里。
     */
    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        return player.distanceToSqr(Vec3.atCenterOf(this.pos)) <= MAX_DISTANCE_SQR
                && player.level().getBlockState(this.pos).is(XlBlocks.COUNTING_BENCH.get());
    }
}
