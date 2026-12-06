package com.xlxyvergil.xlvergilbaubles.items;

import com.xlxyvergil.xlvergilbaubles.block.AltarBlockEntity;
import com.xlxyvergil.xlvergilbaubles.client.BlueprintState;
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
 * 祭坛设计图：右键祭坛即可标出这座祭坛需要的基座格点。
 *
 * <p>祭坛的规则不是「摆什么都行」，而是 12 个基座严格卡在固定的 12 个格点。光看文档很难
 * 一次摆对，一格之差就搜不到基座，玩家会以为配方坏了。所以做成道具：右键祭坛，客户端把
 * 12 个基座位置画成线框虚影，玩家照着填就行。</p>
 *
 * <p>服务端只负责回一句提示，位置记录与渲染都在客户端。这样做不需要网络包：虚影只影响
 * 本机画面，别的玩家看不见也无所谓。</p>
 *
 * <p><b>为什么这里只碰 {@link BlueprintState}、不碰 {@code AltarBlueprintClient}：</b>
 * 本类在通用侧。渲染类必然引用 {@code Minecraft} / {@code ClientLevel}，一旦本类的字节码
 * 里出现对它的调用，专用服务器加载这个物品时就会顺着方法体把客户端类也载入，Forge 的
 * {@code RuntimeDistCleaner} 会直接抛
 * {@code Attempted to load class net/minecraft/client/multiplayer/ClientLevel for invalid dist}。
 * 坐标暂存与「找祭坛」这类不碰客户端类型的逻辑因此拆到了 {@link BlueprintState}。</p>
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

        // 点到祭坛本体：记位置，之后拿着这张图就会一直显示它的虚影
        if (level.getBlockEntity(pos) instanceof AltarBlockEntity) {
            if (level.isClientSide) {
                BlueprintState.setTarget(pos);
            } else if (player != null) {
                player.displayClientMessage(Component.translatable(
                        "message.xlvergilbaubles.blueprint.marked"), true);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        // 点到基座：顺着往上找祭坛，找不到就是点错了
        if (level.isClientSide) {
            BlockPos altar = BlueprintState.findAltarAbove(level, pos);
            if (altar == null) {
                return InteractionResult.PASS;
            }
            BlueprintState.setTarget(altar);
            return InteractionResult.SUCCESS;
        }
        if (player != null) {
            player.displayClientMessage(Component.translatable(
                    "message.xlvergilbaubles.blueprint.not_altar"), true);
        }
        return InteractionResult.FAIL;
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.xlvergilbaubles.blueprint.usage"));
    }
}
