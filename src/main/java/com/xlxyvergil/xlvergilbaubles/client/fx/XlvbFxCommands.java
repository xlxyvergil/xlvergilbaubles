package com.xlxyvergil.xlvergilbaubles.client.fx;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import net.minecraft.client.Minecraft;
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
 * <p>清 {@code FXHelper} 的 .fx 缓存并停掉全部活动祭坛效果 —— 下一拍 clientTick
 * 会用新资源重建。配合 {@code /photon_editor} 调参导出后使用，改参数不用重启游戏。</p>
 *
 * <p>恢复某个效果的默认参数：删掉 {@code ldlib2/assets/xlvergilbaubles/fx/<name>.fx}
 * 与 {@code ldlib2/projects/fxproj/<name>.fxproj}，再 reload（启动时会自动补生成）。</p>
 *
 * <p><b>1.21.1 迁移点</b>：{@code RegisterClientCommandsEvent} 在
 * {@code net.neoforged.neoforge.client.event}，走 GAME 总线；
 * {@code @Mod.EventBusSubscriber} 换成 {@code @EventBusSubscriber}。</p>
 */
@EventBusSubscriber(modid = Xlvergilbaubles.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.GAME)
public final class XlvbFxCommands {

    private XlvbFxCommands() {
    }

    @SubscribeEvent
    public static void onRegisterClientCommands(RegisterClientCommandsEvent event) {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("xlvb")
                .then(Commands.literal("fx")
                        .then(Commands.literal("reload").executes(ctx -> {
                            int cleared = AltarPhotonEffects.reload();
                            // 资源管理器也要重载：.fx 走 ResourceManager.open，
                            // 不重载的话读到的还是旧文件内容（F3+T 同理但会卡一下）。
                            Minecraft.getInstance().reloadResourcePacks();
                            ctx.getSource().sendSuccess(() -> Component.literal(
                                    "已清空 " + cleared + " 条 FX 缓存并重载资源；祭坛效果下一拍重建。"), true);
                            return cleared;
                        })));
        event.getDispatcher().register(root);
    }
}