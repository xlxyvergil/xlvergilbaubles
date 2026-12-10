package com.xlxyvergil.xlvergilbaubles.client.block;

import com.github.mcmodderanchor.simplebedrockmodel.v1.common.model.BedrockModel;
import com.github.mcmodderanchor.simplebedrockmodel.v1.event.RegisterBedrockModelEvent;
import com.github.mcmodderanchor.simplebedrockmodel.v1.event.RegisterBedrockModelReloadListenerEvent;
import com.github.mcmodderanchor.simplebedrockmodel.v1.resource.BedrockModelResourceSet;
import com.github.mcmodderanchor.simplebedrockmodel.v1.resource.RawResourceLoaders;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;

/**
 * 祭坛的基岩版几何模型：注册给 SimpleBedrockModel 库，并从它那里取回已加载的实例。
 *
 * <h3>为什么不再自带一套解析器</h3>
 * <p>此前 {@code client.bedrock} 包里那份实现是从 TouhouLittleMaid 抄来的，抄的时候漏掉了
 * Sodium 快路径与加载管理器，还得自己写静态缓存（失败会每帧重试）。改用官方库后：
 * 解析、坐标系转换（Bedrock 左手系 → MC 右手系）、资源重载、失败处理全由库负责，
 * 本模组只剩下「声明模型 ID」这一件事。</p>
 *
 * <h3>加载时机</h3>
 * <p>库自己监听 {@code RegisterClientReloadListenersEvent}，在里面 post
 * {@link RegisterBedrockModelEvent}。我们在这个事件里登记「模型 ID → 加载器」，
 * 库随后在自己的资源重载监听器里把文件读出来、解析成 {@link BedrockModel}。
 * 资源重载（F3+T）时整批重新加载，所以改模型文件不用重启游戏。</p>
 *
 * <h3>模型文件路径</h3>
 * <p>库的路径约定是 {@code assets/<命名空间>/models/bedrock/<ID 的 path>.json}。
 * 因此 ID 写 {@code xlvergilbaubles:altar.geo}，对应
 * {@code assets/xlvergilbaubles/models/bedrock/altar.geo.json} —— 与既有资源位置一致，
 * 文件本身不用挪、不用改名。</p>
 */
@OnlyIn(Dist.CLIENT)
@Mod.EventBusSubscriber(modid = Xlvergilbaubles.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class AltarBedrockModels {

    /**
     * 祭坛模型 ID。
     *
     * <p>末尾的 {@code .geo} 是库的命名习惯（示例用 {@code defender.geo}），
     * 它会被拼成 {@code models/bedrock/altar.geo.json}。改成别的名字就必须同步改文件名。</p>
     */
    public static final ResourceLocation ALTAR =
            new ResourceLocation(Xlvergilbaubles.MODID, "altar.geo");

    private AltarBedrockModels() {
    }

    /**
     * 把祭坛模型登记给库。
     *
     * <p>用 {@code COMMON_LOADER}（两端都能读的那套加载器）：单机时集成服与客户端都会走这条路径，
     * 用客户端专用加载器会在服务端侧留下「未登记」的空档。库本身已按 {@code Dist} 分两次 post，
     * 这里不再重复判断 —— 两次登记同一 ID 是幂等的（写进同一个 map）。</p>
     */
    @SubscribeEvent
    public static void onRegisterModel(RegisterBedrockModelEvent event) {
        event.register(ALTAR, RawResourceLoaders.COMMON_LOADER);
    }

    /**
     * 模型加载完成回调：确认祭坛模型真的进了库的模型表。
     *
     * <p>库的 {@code prepare()} 在成功分支上不打日志，所以「日志里没有 Loading」并不能说明失败；
     * 反过来，缺了这条回调时「事件到底有没有收到」也无从判断 —— 1.0.5 的 1.20.1 就是因为
     * 注解默认挂了 game bus（{@code Bus bus() default Bus.FORGE}）、压根没收到 mod bus 事件，
     * 而全程没有任何日志能看出来。现在重载收尾会明确报出结果。</p>
     */
    @SubscribeEvent
    public static void onModelLoaded(RegisterBedrockModelReloadListenerEvent event) {
        event.register(models -> {
            boolean loaded = models.containsKey(ALTAR);
            Xlvergilbaubles.LOGGER.info("[altar-model] reload done: altar loaded={}, modelCount={}",
                    loaded, models.size());
            if (!loaded) {
                Xlvergilbaubles.LOGGER.warn("[altar-model] 祭坛模型未进入模型表，祭坛将不会渲染。"
                        + " 检查 assets/xlvergilbaubles/models/bedrock/altar.geo.json 是否存在且可解析。");
            }
        });
    }

    /**
     * 取已加载的祭坛模型；尚未加载完成（或加载失败）时返回 {@code null}。
     *
     * <p>调用方必须判空：资源重载的那一瞬间、以及模型文件被删掉时都会拿到 {@code null}。</p>
     */
    @Nullable
    public static BedrockModel get() {
        BedrockModelResourceSet set = BedrockModelResourceSet.getInstance();
        return set == null ? null : set.getModel(ALTAR);
    }
}
