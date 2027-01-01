package com.xlxyvergil.xlvergilbaubles.items;

import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.client.item.CollapseCrystalItemRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;

import javax.annotation.Nullable;
import java.util.List;
import java.util.function.Consumer;

/**
 * 崩坏结晶。
 *
 * <p>只作为配方/祭坛道具：</p>
 * <ol>
 *   <li>放进祭坛的目标槽，作为终章（真我 / 黑渊白花）配方的「引子」；</li>
 *   <li>烛火配方（{@code collapse_crystal} 合成表）的产物。</li>
 * </ol>
 * <p>旧饰品框架时代「消耗结晶才能卸下高阶饰品」的功能已随物品改装件化整体删除；
 * 工作台卸下改装件没有任何结晶或档位门禁。</p>
 *
 * <p><b>没有进度 NBT。</b>旧机制「12 种素材各记一次、集满换终章」已整体删除 ——
 * 祭坛一次就能消耗 12 件 T3，中间那层进度记录不再有任何意义。</p>
 *
 * <p><b>为什么 stacksTo(1)：</b>它现在是纯粹的祭品 / 消耗品，一次只能用掉一个，
 * 堆叠没有收益；而且未来若再加 NBT 语义，单堆叠能避免「同 id 不同 NBT」的分堆问题。</p>
 */
public class CollapseCrystal extends Item implements com.xlxyvergil.xlvlib.modding.LibTooltipItem {

    private static final String KEY_PREFIX = "tooltip." + Xlvergilbaubles.MODID + ".collapse_crystal.";

    public CollapseCrystal(Properties properties) {
        super(properties);
    }

    /**
     * 客户端挂接 3D 渲染：基岩魔方壳 + 中心球面板（见 client.item 包）。
     * Forge 只在客户端调用本方法，服务端不会加载渲染器类。
     */
    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(new IClientItemExtensions() {
            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                return new CollapseCrystalItemRenderer();
            }
        });
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip,
                                TooltipFlag flag) {
        super.appendHoverText(stack, level, tooltip, flag);
        tooltip.add(Component.translatable(KEY_PREFIX + "usage"));
    }
}
