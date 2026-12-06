package com.xlxyvergil.xlvergilbaubles.items;

import com.xlxyvergil.xlvergilbaubles.altar.AltarLocator;
import com.xlxyvergil.xlvergilbaubles.altar.AltarPedestals;
import com.xlxyvergil.xlvergilbaubles.block.AltarBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * 祭坛设计图：右键祭坛（或它的任意一个基座）开启 / 关闭这座祭坛的虚影。
 *
 * <p>祭坛的规则不是「摆什么都行」，而是 12 个基座严格卡在固定的 12 个格点。光看文档很难
 * 一次摆对，一格之差就搜不到基座，玩家会以为配方坏了。所以做成道具：开启后，<b>祭坛自己</b>
 * 以自身坐标为锚点把 12 个基座格点画成线框虚影，玩家照着填就行。</p>
 *
 * <h3>为什么标记写在祭坛上，而不是写在客户端</h3>
 * <p>早期版本把「当前标记的祭坛」存在客户端静态字段里，再配合「玩家手持设计图、身边扫描
 * 祭坛」来兜底 —— 结果是虚影跟着玩家走、换视角就丢、多人/重进存档对不上。现在标记是
 * {@link AltarBlockEntity#isShowBlueprint()} 的一格布尔量，由服务端在场时写下并随方块实体
 * 存档、随数据包同步；客户端只读它来画，不持有任何目标坐标。</p>
 *
 * <h3>什么时候显示</h3>
 * <ul>
 *   <li>这座祭坛的开关是开的；</li>
 *   <li>12 个基座还没全部摆齐（摆齐了就不再挡视线）；</li>
 *   <li>玩家离祭坛 64 格以内。</li>
 * </ul>
 * <p>三条条件都在渲染侧判断（见 {@code AltarBlueprintClient}），本物品只管开关。</p>
 *
 * <p><b>dist 安全：</b>本类在通用侧，只碰 {@link AltarBlockEntity} 与 {@link AltarLocator}
 * （都不引用客户端类型），字节码里不会出现 {@code ClientLevel} 之类的类名，专用服务器
 * 加载时不会踩 Forge 的 {@code RuntimeDistCleaner}。</p>
 */
public class AltarBlueprintItem extends Item {

    public AltarBlueprintItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        Player player = context.getPlayer();

        // 客户端一律不做逻辑：开关由服务端写进祭坛方块实体，再同步回来。
        // 这样不会出现「客户端标记了、服务端不知道」或者双端各记一份的问题。
        if (level.isClientSide) {
            return InteractionResult.PASS;
        }

        // 点到祭坛本体直接命中；点到基座则反查它所属的祭坛
        BlockPos altarPos = AltarLocator.isAltar(level, pos)
                ? pos
                : AltarLocator.findAltarNear(level, pos);
        if (altarPos == null || !(level.getBlockEntity(altarPos) instanceof AltarBlockEntity altar)) {
            if (player != null) {
                player.displayClientMessage(Component.translatable(
                        "message.xlvergilbaubles.blueprint.not_altar"), true);
            }
            return InteractionResult.FAIL;
        }

        boolean enabled = altar.toggleShowBlueprint();
        if (player != null) {
            Component message;
            if (!enabled) {
                message = Component.translatable("message.xlvergilbaubles.blueprint.unmarked");
            } else if (AltarPedestals.allPlaced(level, altarPos)) {
                message = Component.translatable("message.xlvergilbaubles.blueprint.complete");
            } else {
                message = Component.translatable("message.xlvergilbaubles.blueprint.marked");
            }
            player.displayClientMessage(message, true);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.xlvergilbaubles.blueprint.usage"));
    }
}
