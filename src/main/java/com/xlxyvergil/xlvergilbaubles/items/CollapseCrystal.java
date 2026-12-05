package com.xlxyvergil.xlvergilbaubles.items;

import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.util.CollapseCrystalData;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;

/**
 * 崩坏结晶：既是合成材料，也是「取下逐火之蛾 / 神之键 3 阶饰品」的消耗品
 * （消耗逻辑在 {@code items.XlBoundCurioItem#hasCollapseCrystal}，按物品 id 的 path 匹配，
 * 本物品注册为 {@code xlvergilbaubles:collapse_crystal} 即自动接上）。
 *
 * <p><b>为什么 stacksTo(1)：</b>进度记在单个 stack 的 NBT 上，允许堆叠就会出现「同 id 不同 NBT」
 * 的分堆与合并问题（合成一次后变成 1 个带进度的 stack，堆叠会把它和干净结晶混在一起）。
 * 旧工程允许叠 64，是因为它没有别的地方依赖「一个结晶一份进度」；本切片按规格收紧到 1。</p>
 *
 * <p><b>tooltip 跟随锁定组：</b>未锁定时显示两组进度 + 锁定提示（玩家还没选组，需要知道两种终章
 * 各自要什么）；锁定后只显示该组进度 —— 另一组永远记不进去，显示出来只会误导。</p>
 */
public class CollapseCrystal extends Item {

    private static final String KEY_PREFIX = "tooltip." + Xlvergilbaubles.MODID + ".collapse_crystal.";

    public CollapseCrystal(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip,
                                TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        // 无条件：这是一件「放在背包里才生效」的消耗品，不说明玩家不会知道要留着它
        tooltip.add(Component.translatable(KEY_PREFIX + "usage"));
        // 旧版在这里固定空一行，再出进度行。空行照旧保留 —— 去掉它整块 tooltip 的排版
        // 就与旧版对不上（玩家一眼就能看出「不一样」）。
        tooltip.add(Component.literal(""));

        // 进度行口径照旧版：未锁定时两组都显示（刚做出来的干净结晶是 0/12，不是「不显示」），
        // 锁定后只显示被锁的那一组 —— 另一组永远记不进去，显示出来只会误导。
        CollapseCrystalData.Group bound = CollapseCrystalData.getBoundGroup(stack);
        if (bound == null) {
            for (CollapseCrystalData.Group group : CollapseCrystalData.Group.values()) {
                tooltip.add(progressLine(stack, group));
            }
            tooltip.add(Component.translatable(KEY_PREFIX + "select_group")
                    .withStyle(ChatFormatting.GRAY));
        } else {
            tooltip.add(progressLine(stack, bound));
        }
    }

    /** 单组进度行，形如「逐火之蛾「真我」记录：3/12」。 */
    private static Component progressLine(ItemStack stack, CollapseCrystalData.Group group) {
        return Component.translatable(group.translationKey(),
                        CollapseCrystalData.getRecordedCount(stack, group),
                        CollapseCrystalData.REQUIRED_COUNT)
                .withStyle(ChatFormatting.LIGHT_PURPLE);
    }
}
