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
 * <h3>触发方式（照女仆 {@code ItemHakureiGohei} 的做法）</h3>
 * <p>女仆的成型完全在物品的 {@code useOn} 里，通过 {@code IMultiBlock#isCoreBlock(BlockState)}
 * 判断「点到的方块是不是核心方块」，再比对模板逐格建造 —— <b>全程不碰方块实体</b>：</p>
 *
 * <pre>{@code
 * // ItemHakureiGohei.useOn
 * for (IMultiBlock multiBlock : MultiBlockManager.getMultiBlockList()) {
 *     if (multiBlock.isCoreBlock(blockState)
 *         && multiBlock.directionIsSuitable(direction)
 *         && checkAndBuild(context, multiBlock, serverLevel, pos, direction)) { ... }
 * }
 * }</pre>
 *
 * <p>我们照搬这个结构：点到的方块是 {@code altar} 就校验 + 成型。祭坛方块本身是纯方块、
 * 没有方块实体，所以判定只能用 {@code getBlockState(pos).is(...)} —— 一旦掺进
 * {@code getBlockEntity(...) instanceof ...}，未成型时必然拿到 null，整条链路就断了。</p>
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

        // ① 未成型：遍历注册表，找能认领这个核心方块的多方块结构（照女仆 ItemHakureiGohei）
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