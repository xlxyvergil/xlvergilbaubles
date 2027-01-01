package com.xlxyvergil.xlvergilbaubles.items;

import com.xlxyvergil.xlvergilbaubles.altar.multiblock.IMultiBlock;
import com.xlxyvergil.xlvergilbaubles.altar.multiblock.MultiBlockManager;
import com.xlxyvergil.xlvergilbaubles.block.AltarStructureBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 祭坛设计图：把搭好的祭坛激活成多方块，再对着成型后的祭坛点一次则解散。
 *
 * <p>成型全部在 {@link #useOn} 里完成：遍历 {@link MultiBlockManager} 找能认领点击方块的结构，
 * 校验通过就比对模板逐格建造，全程不碰方块实体。判定只用 {@code getBlockState(pos).is(...)}，
 * 一旦掺进 {@code getBlockEntity(...) instanceof ...}，未成型时必然拿到 null，整条链路就断了。</p>
 *
 * <p>建造成型后每一格都变成 {@code altar_structure}，仪式状态挂在<b>渲染宿主</b>格上 ——
 * 它是核心格正下方一格，玩家点不到，所以解散必须先把点到的这一格解析回宿主。</p>
 */
public class AltarBlueprintItem extends Item implements com.xlxyvergil.xlvlib.modding.LibTooltipItem {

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

        // ① 未成型：遍历注册表，找能认领这个核心方块的多方块结构
        for (IMultiBlock multiBlock : MultiBlockManager.getMultiBlockList()) {
            if (!multiBlock.isCoreBlock(level.getBlockState(clicked))) {
                continue;
            }
            if (level.isClientSide) {
                return InteractionResult.SUCCESS;
            }
            if (!multiBlock.isMatch(level, clicked)) {
                return InteractionResult.FAIL;
            }
            if (!(level instanceof ServerLevel server)) {
                return InteractionResult.FAIL;
            }
            multiBlock.build(server, clicked);
            return InteractionResult.SUCCESS;
        }

        // ② 已成型：创建时是把「已成型」记在渲染宿主格上的，而玩家点到的是核心格或其它占位格，
        // 所以先用这一格 BE 里存的 hostPos 反查宿主，再判成型，否则右键解散永远不触发。
        // 客户端不同步 HostPos（纯服务端字段），hostOf 在客户端必然拿不到宿主；
        // 只要点到的确实是占位方块就返回 SUCCESS，与服务端 disband 的结果保持一致。
        if (level.isClientSide && level.getBlockEntity(clicked) instanceof AltarStructureBlockEntity) {
            return InteractionResult.SUCCESS;
        }
        AltarStructureBlockEntity host = hostOf(level, clicked);
        if (host != null && host.isRenderModel() && host.isFormed()) {
            if (level.isClientSide) {
                return InteractionResult.SUCCESS;
            }
            host.disband();
            return InteractionResult.SUCCESS;
        }

        // ③ 其它方块：什么都不做
        return InteractionResult.PASS;
    }

    /** 把任意一格占位方块解析回持有仪式状态的渲染宿主；点到的不是占位方块时返回 {@code null}。 */
    @Nullable
    private static AltarStructureBlockEntity hostOf(Level level, BlockPos clicked) {
        if (!(level.getBlockEntity(clicked) instanceof AltarStructureBlockEntity be)) {
            return null;
        }
        if (be.isRenderModel()) {
            return be;
        }
        return level.getBlockEntity(be.getHostPos()) instanceof AltarStructureBlockEntity host ? host : null;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip,
                                TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.xlvergilbaubles.blueprint.usage"));
    }
}
