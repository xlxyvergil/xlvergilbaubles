package com.xlxyvergil.xlvergilbaubles.client.bedrock;

import com.xlxyvergil.xlvergilbaubles.client.bedrock.client.bedrock.AbstractBedrockEntityModel;
import com.xlxyvergil.xlvergilbaubles.client.bedrock.client.bedrock.model.BedrockPart;
import com.xlxyvergil.xlvergilbaubles.client.bedrock.client.bedrock.pojo.BedrockModelPOJO;
import com.xlxyvergil.xlvergilbaubles.client.bedrock.client.bedrock.pojo.BedrockVersion;
import net.minecraft.world.entity.Entity;

import java.io.InputStream;

/**
 * 不做任何动画的基岩版实体模型 —— 照女仆
 * {@code com.github.tartaricacid.touhoulittlemaid.client.model.bedrock.SimpleBedrockModel}。
 *
 * <p>只负责把 {@code .geo.json} 读成可渲染的 {@link AbstractBedrockEntityModel}，
 * {@link #setupAnim} 留空（静态结构体无骨骼动画）。</p>
 */
public class SimpleBedrockModel<T extends Entity> extends AbstractBedrockEntityModel<T> {
    public static final BedrockPart EMPTY = new BedrockPart();

    public SimpleBedrockModel(InputStream stream) {
        super(stream);
    }

    public SimpleBedrockModel(BedrockModelPOJO pojo, BedrockVersion version) {
        super(pojo, version);
    }

    @Override
    public void setupAnim(T entity, float limbSwing, float limbSwingAmount, float ageInTicks,
                          float netHeadYaw, float headPitch) {
    }

    public BedrockPart getPart(String partName) {
        return this.modelMap.getOrDefault(partName, EMPTY);
    }
}
