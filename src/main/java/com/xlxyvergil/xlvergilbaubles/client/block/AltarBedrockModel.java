package com.xlxyvergil.xlvergilbaubles.client.block;

import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.client.bedrock.SimpleBedrockModel;
import net.minecraft.world.entity.Entity;

import java.io.InputStream;

/**
 * 加载祭坛的 Bedrock 几何模型（{@code altar.geo.json}）。
 *
 * <p>照女仆 {@code BedrockModelLoader.getModel(BedrockModelLoader.ALTAR)} 的做法：
 * 首次渲染时从 classpath 读 {@code .geo.json}，解析成 {@link SimpleBedrockModel} 后缓存。</p>
 */
public final class AltarBedrockModel {

    private static final String PATH = "/assets/xlvergilbaubles/models/bedrock/altar.geo.json";

    private static SimpleBedrockModel<Entity> model;

    private AltarBedrockModel() {
    }

    public static SimpleBedrockModel<Entity> get() {
        if (model == null) {
            try (InputStream stream = AltarBedrockModel.class.getResourceAsStream(PATH)) {
                if (stream == null) {
                    Xlvergilbaubles.LOGGER.error("[altar] 找不到 Bedrock 模型 {}", PATH);
                    return null;
                }
                model = new SimpleBedrockModel<>(stream);
            } catch (Exception e) {
                Xlvergilbaubles.LOGGER.error("[altar] 加载 Bedrock 模型失败", e);
                return null;
            }
        }
        return model;
    }
}