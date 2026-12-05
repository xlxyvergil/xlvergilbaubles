package com.xlxyvergil.xlvergilbaubles.items;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;

/**
 * 纠缠之缘：复制饰品的消耗品（旧工程 {@code tcc:jiu_chan_zhi_yuan}）。
 *
 * <p><b>行为照抄旧工程</b>：堆叠上限 64、稀有度 RARE；tooltip 追加
 * {@code item.xlvergilbaubles.jiu_chan_zhi_yuan.usage}（旧键 {@code item.tcc.jiu_chan_zhi_yuan.usage}）。
 * 用法本身不在物品里，而在 {@code JiuChanZhiYuanCraftRecipe}——「1 个纠缠之缘 + 1 件可复制饰品
 * → 该饰品的完整副本（保留 NBT）」。</p>
 *
 * <p><b>不带任何 NBT 语义</b>：没有变体键、没有进度键，因此也不参与变体谓词与创造页宿主列表。</p>
 */
public class JiuChanZhiYuan extends Item {

    public JiuChanZhiYuan(Properties properties) {
        super(properties
                .stacksTo(64)
                .rarity(Rarity.RARE));
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        tooltip.add(Component.translatable("item.xlvergilbaubles.jiu_chan_zhi_yuan.usage"));
    }
}
