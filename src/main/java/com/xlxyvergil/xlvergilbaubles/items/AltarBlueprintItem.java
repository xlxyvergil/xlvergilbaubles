package com.xlxyvergil.xlvergilbaubles.items;

import com.xlxyvergil.xlvergilbaubles.altar.AltarPattern;
import com.xlxyvergil.xlvergilbaubles.block.AltarStructureBlockEntity;
import com.xlxyvergil.xlvergilbaubles.registry.XlBlocks;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * 祭坛设计图：把搭好的祭坛激活成多方块。
 *
 * <p>成型全部在 {@code useOn} 里完成：遍历 {@code MultiBlockManager} 找能认领点击方块的结构，
 * 校验通过就比对模板逐格建造，全程不碰方块实体。判定只用 {@code getBlockState(pos).is(...)}，
 * 一旦掺进 {@code getBlockEntity(...) instanceof ...}，未成型时必然拿到 null，整条链路就断了。</p>
 *
 * <h3>两种状态的核心格</h3>
 * <ul>
 *   <li>未成型：方块是 {@code altar}（纯方块，无 BE）→ 校验通过就 {@code formAt}</li>
 *   <li>已成型：整座换成 {@code altar_structure}，核心格 {@code renderModel = true} → 右键解散</li>
 * </ul>
 */
public class AltarBlueprintItem extends Item {

    public AltarBlueprintItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        // 只认主手：useOn 会被主手和副手各调一次
        if (context.getHand() != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        Level level = context.getLevel();
        BlockPos clicked = context.getClickedPos();
        Player player = context.getPlayer();

        // ① 未成型：遍历注册表，找能认领这个核心方块的多方块结构
        for (com.xlxyvergil.xlvergilbaubles.altar.multiblock.IMultiBlock multiBlock
                : com.xlxyvergil.xlvergilbaubles.altar.multiblock.MultiBlockManager.getMultiBlockList()) {
            if (!multiBlock.isCoreBlock(level.getBlockState(clicked))) {
                continue;
            }
            if (level.isClientSide) {
                return InteractionResult.SUCCESS;
            }
            if (!multiBlock.isMatch(level, clicked)) {
                message(player, true, ChatFormatting.RED,
                        Component.translatable("message.xlvergilbaubles.altar.form.failed"));
                return InteractionResult.FAIL;
            }
            if (!(level instanceof ServerLevel server)) {
                return InteractionResult.FAIL;
            }
            multiBlock.build(server, clicked);
            message(player, true, ChatFormatting.GOLD,
                    Component.translatable("message.xlvergilbaubles.altar.form.formed"));
            return InteractionResult.SUCCESS;
        }

        // ② 已成型：核心格是 altar_structure 且是模型宿主 —— 右键解散
        if (level.getBlockEntity(clicked) instanceof AltarStructureBlockEntity altar
                && altar.isRenderModel() && altar.isFormed()) {
            if (level.isClientSide) {
                return InteractionResult.SUCCESS;
            }
            altar.disband();
            message(player, true, ChatFormatting.YELLOW,
                    Component.translatable("message.xlvergilbaubles.altar.form.disbanded"));
            return InteractionResult.SUCCESS;
        }

        // ③ 其它方块：什么都不做
        return InteractionResult.PASS;
    }


    /**
     * 统一的提示出口。
     *
     * <p>{@code actionBar} 区分「一句话就能读完的」和「需要看坐标的」：缺结构时要看坐标，
     * 走聊天栏；成型/解散走动作栏，不刷屏。</p>
     */
    private static void message(Player player, boolean actionBar, ChatFormatting color,
                                Component text) {
        if (player != null) {
            player.displayClientMessage(text.copy().withStyle(color), actionBar);
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.xlvergilbaubles.blueprint.usage"));
    }
}