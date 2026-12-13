package com.xlxyvergil.xlvergilbaubles.items;

import java.util.List;

import com.xlxyvergil.tcclib.util.ItemNbtHelper;
import com.xlxyvergil.xlvergilbaubles.event.XlEventWitness;
import com.xlxyvergil.xlvergilbaubles.fragment.RecordFragmentRegistry;

import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import org.jetbrains.annotations.Nullable;

/**
 * 记录残片：往事件饰品上「盖条件」的消耗品。
 *
 * <p>一件物品承载全部残片，具体是哪一片由自定义 NBT 的 {@link #TAG_FRAGMENT} 决定 ——
 * 与 {@code event_charm} + {@code tcc_variant} 同一套思路，避免为 20 多种条件的排列组合
 * 各注册一个物品 id。</p>
 *
 * <p>用法：铁砧左槽事件饰品 + 右槽残片，产物是<b>带上这段条件</b>的同一件饰品。
 * 合并规则见 {@link com.xlxyvergil.xlvergilbaubles.event.RecordFragmentAnvilHandler}：
 * 数值取更严、等值字段后者覆盖前者。</p>
 *
 * <p><b>1.21.1 迁移点</b>：{@code ItemStack#getTag/setTag} 已删除，自定义 NBT 一律经
 * tcclib 的 {@link ItemNbtHelper}（底层是 {@code minecraft:custom_data} 组件）；
 * {@code appendHoverText} 的第二参由 {@code Level} 换成 {@link Item.TooltipContext}。</p>
 */
public class RecordFragment extends Item {

    /** 残片 id 键；值必须是 {@link RecordFragmentRegistry#of(String)} 认得的 id。 */
    public static final String TAG_FRAGMENT = "xlvb_fragment";

    public RecordFragment(Properties properties) {
        super(properties);
    }

    /** 栈上的残片 id；不是残片或没有 NBT 时返回 {@code null}。 */
    @Nullable
    public static String fragmentId(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        CompoundTag tag = ItemNbtHelper.getTag(stack);
        if (tag == null || !tag.contains(TAG_FRAGMENT)) {
            return null;
        }
        String id = tag.getString(TAG_FRAGMENT);
        return id.isBlank() ? null : id;
    }

    /** 无 NBT 的残片（创造页/掉落用）显示成通用名，带 id 的显示数据包给的名字。 */
    @Override
    public Component getName(ItemStack stack) {
        String id = fragmentId(stack);
        RecordFragmentRegistry.Fragment fragment = RecordFragmentRegistry.of(id);
        if (fragment != null) {
            return Component.translatable(fragment.nameKey());
        }
        return super.getName(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip,
                                TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        String id = fragmentId(stack);
        RecordFragmentRegistry.Fragment fragment = RecordFragmentRegistry.of(id);
        if (fragment == null) {
            return;
        }
        // 直接复用祭坛诊断那套中文渲染，残片上看到的就是「写入后会追加什么」。
        // 条件行用红色（和事件饰品的「限定…」一致），副标题保持灰阶。
        tooltip.add(Component.translatable("tooltip.xlvergilbaubles.fragment.writes",
                XlEventWitness.describe(fragment.condition().toNbt())).withStyle(ChatFormatting.RED));
        tooltip.add(Component.translatable("tooltip.xlvergilbaubles.fragment.usage")
                .withStyle(ChatFormatting.GRAY));
    }
}
