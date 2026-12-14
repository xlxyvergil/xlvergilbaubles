package com.xlxyvergil.xlvergilbaubles.client.item;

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
 * 崩坏结晶的基岩版几何模型：魔方壳 20 块（8 角 + 12 棱，六面心挖空）。
 *
 * <p>与祭坛 {@code client.block.AltarBedrockModels} 同一套路：登记给 SimpleBedrockModel
 * 库，路径约定 {@code assets/<命名空间>/models/bedrock/<ID 的 path>.json}，
 * 即 {@code models/bedrock/collapse_crystal.geo.json}。中心发光球不在模型里，
 * 由 {@link CollapseCrystalItemRenderer} 用朝向相机的面板画（六面洞都能看到完整球面）。</p>
 */
@OnlyIn(Dist.CLIENT)
@Mod.EventBusSubscriber(modid = Xlvergilbaubles.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class CollapseCrystalBedrockModel {

    /** 模型 ID；末尾 .geo 是库的命名习惯，拼成 collapse_crystal.geo.json。 */
    public static final ResourceLocation CRYSTAL =
            new ResourceLocation(Xlvergilbaubles.MODID, "collapse_crystal.geo");

    private CollapseCrystalBedrockModel() {
    }

    /** 登记模型加载器（COMMON_LOADER 两端可读，与祭坛一致）。 */
    @SubscribeEvent
    public static void onRegisterModel(RegisterBedrockModelEvent event) {
        event.register(CRYSTAL, RawResourceLoaders.COMMON_LOADER);
    }

    /** 重载收尾确认模型真的进了模型表，缺文件时响亮告警。 */
    @SubscribeEvent
    public static void onModelLoaded(RegisterBedrockModelReloadListenerEvent event) {
        event.register(models -> {
            boolean loaded = models.containsKey(CRYSTAL);
            Xlvergilbaubles.LOGGER.info("[crystal-model] reload done: crystal loaded={}, modelCount={}",
                    loaded, models.size());
            if (!loaded) {
                Xlvergilbaubles.LOGGER.warn("[crystal-model] 崩坏结晶模型未进入模型表，物品将不渲染。"
                        + " 检查 assets/xlvergilbaubles/models/bedrock/collapse_crystal.geo.json 是否存在且可解析。");
            }
        });
    }

    /** 取已加载模型；重载瞬间或文件缺失时返回 null，调用方必须判空。 */
    @Nullable
    public static BedrockModel get() {
        BedrockModelResourceSet set = BedrockModelResourceSet.getInstance();
        return set == null ? null : set.getModel(CRYSTAL);
    }
}
