package com.xlxyvergil.xlvergilbaubles.client;

import com.xlxyvergil.xlvergilbaubles.client.LibClientTooltip;
import com.xlxyvergil.xlvergilbaubles.client.TooltipBuilder;
import com.xlxyvergil.xlvergilbaubles.items.Eden;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/**
 * 挂在 tcclib tooltip 扩展点上的补充行。
 *
 * <p>现在只负责伊甸三档的<b>免疫项</b>（窒息 / 溺水 / 挤压）。</p>
 *
 * <p><b>不要在这里加「服务端同步：…」这类配置回显行</b>：物品自带的 tooltip 已经显示了
 * 半径、持续、增伤等数值，再抄一遍是重复；真要给服务端配置做可视化，应做在专门的配置界面里，
 * 而不是塞进物品描述。</p>
 *
 * <p>注册入口是 {@link LibClientTooltip#registerExtension}; tcclib 的
 * {@code CurioTooltipHandler} 会在每个本库饰品的 tooltip 末尾回调这里，
 * 单个扩展抛异常只记日志，不会让整个 tooltip 消失。</p>
 */
@OnlyIn(Dist.CLIENT)
public final class XlvbTooltipExtension implements LibClientTooltip.TooltipExtension {

    /** 已注册标记：{@code registerExtension} 本身幂等，这里再加一层避免持有两个实例。 */
    private static boolean registered;

    private XlvbTooltipExtension() {
    }

    /** 由 {@code XlClientInit} 在客户端初始化阶段调用一次。 */
    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        LibClientTooltip.registerExtension(new XlvbTooltipExtension());
    }

    @Override
    public void append(ItemStack stack, TooltipBuilder builder) {
        if (stack == null || stack.isEmpty()) {
            return;
        }
        if (stack.getItem() instanceof Eden) {
            appendEden(builder);
        }
    }

    private static void appendEden(TooltipBuilder builder) {
        builder.blank();
        builder.line(Component.translatable("tooltip.xlvergilbaubles.eden.immunity_suffocation")
                .withStyle(ChatFormatting.GRAY));
        builder.line(Component.translatable("tooltip.xlvergilbaubles.eden.immunity_drowning")
                .withStyle(ChatFormatting.GRAY));
        builder.line(Component.translatable("tooltip.xlvergilbaubles.eden.immunity_cramming")
                .withStyle(ChatFormatting.GRAY));
    }
}
