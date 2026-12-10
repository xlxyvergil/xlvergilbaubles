package com.xlxyvergil.xlvergilbaubles.client.fx;

import com.lowdragmc.lowdraglib.LDLib;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.AddPackFindersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 把 {@code ldlib/} 目录以本模组命名空间注册成内置资源包。
 *
 * <h3>为什么需要它</h3>
 * <p>LDLib 自己注入的 {@code CustomResourcePack} 只服务 {@code ldlib} 命名空间
 * （{@code MultiPackResourceManager} 按 {@code getNamespaces()} 分桶，
 * 而它的 {@code getResource} 对非本包命名空间直接返回 null）。
 * 我们的 .fx 放在 {@code ldlib/assets/xlvergilbaubles/fx/}，不注册这个包的话
 * {@code FXHelper.getFX(xlvergilbaubles:...)} 永远读不到 —— 日志刷「祭坛特效资源缺失」。</p>
 *
 * <p>注册成 {@code Pack.Position.TOP} + {@code required=true}：始终启用、优先级最高，
 * 玩家仍可用外部资源包覆盖（外部包在 TOP 之上）。pack.mcmeta 由
 * {@link PathPackResources} 的父类逻辑兜底（ldlib 目录没有 mcmeta 时
 * {@code Pack.readMetaAndCreate} 会失败，所以这里用 {@link Pack#create} 显式给 Info）。</p>
 */
@Mod.EventBusSubscriber(modid = Xlvergilbaubles.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class XlvbFxPack {

    private static final String PACK_ID = "xlvergilbaubles_fx";

    private XlvbFxPack() {
    }

    @SubscribeEvent
    public static void onAddPackFinders(AddPackFindersEvent event) {
        if (event.getPackType() != PackType.CLIENT_RESOURCES) {
            return;
        }
        event.addRepositorySource(consumer -> {
            var dir = LDLib.getLDLibDir().toPath();
            Pack pack = Pack.create(
                    PACK_ID,
                    Component.literal("XlvergilBaubles FX"),
                    true, // required：始终启用，不出现在可关闭列表
                    id -> new PathPackResources(id, dir, false),
                    new Pack.Info(Component.literal("祭坛 Photon 特效资源（ldlib/assets/xlvergilbaubles）"),
                            net.minecraft.SharedConstants.getCurrentVersion().getPackVersion(PackType.CLIENT_RESOURCES),
                            net.minecraft.world.flag.FeatureFlags.VANILLA_SET),
                    PackType.CLIENT_RESOURCES,
                    Pack.Position.TOP,
                    false,
                    PackSource.BUILT_IN);
            if (pack != null) {
                consumer.accept(pack);
            }
        });
    }
}