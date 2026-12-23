package com.xlxyvergil.xlvergilbaubles.client.fx;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;

/**
 * 客户端特效命令：{@code /xlvb fx reload}。
 *
 * <p>调用祭坛自有 FX 重载：停掉本模块的祭坛宿主，并按当前自有定义表重建、重新发布祭坛效果定义
 * （不全局重载、不重置工作台模块）；下一拍 clientTick 用新定义重建。命令仍位于客户端命令总线，
 * 不加载外置 {@code .fx} 资源包，也不需要外部编辑器。</p>
 *
 * <p><b>1.21.1 迁移点</b>：{@code RegisterClientCommandsEvent} 在
 * {@code net.neoforged.neoforge.client.event}，走 GAME 总线；
 * {@code @Mod.EventBusSubscriber} 换成 {@code @EventBusSubscriber}。</p>
 */
@EventBusSubscriber(modid = Xlvergilbaubles.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.GAME)
public final class XlvbFxCommands {

    private XlvbFxCommands() {}

    @SubscribeEvent
    public static void onRegisterClientCommands(RegisterClientCommandsEvent event) {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("xlvb")
                .then(Commands.literal("fx")
                        .then(Commands.literal("reload").executes(ctx -> {
                            int reloaded = AltarFxEffects.reload();
                            ctx.getSource().sendSuccess(() -> Component.literal(
                                    "已重载 " + reloaded + " 条祭坛 FX 定义；祭坛效果下一拍重建。"), true);
                            return reloaded;
                        })));
        event.getDispatcher().register(root);
    }
}
