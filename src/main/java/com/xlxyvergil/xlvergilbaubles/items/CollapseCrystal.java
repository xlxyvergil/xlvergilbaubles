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
 * <p>三种用途：</p>
 * <ol>
 *   <li>放进祭坛的目标槽，作为终章（真我 / 黑渊白花）配方的「引子」；</li>
 *   <li>取下逐火之蛾 / 神之键 3 阶饰品时的消耗品（逻辑在
 *       {@code items.XlBoundCurioItem#hasCollapseCrystal}，按物品 id 的 path 匹配，
 *       本物品注册为 {@code xlvergilbaubles:collapse_crystal} 即自动接上）；</li>
 *   <li>烛火配方（{@code collapse_crystal} 合成表）的产物。</li>
 * </ol>
 *
 * <p><b>没有进度 NBT。</b>旧机制「12 种素材各记一次、集满换终章」已整体删除 ——
 * 祭坛一次就能消耗 12 件 T3，中间那层进度记录不再有任何意义。</p>
 *
 * <p><b>为什么 stacksTo(1)：</b>它现在是纯粹的祭品 / 消耗品，一次只能用掉一个，
 * 堆叠没有收益；而且未来若再加 NBT 语义，单堆叠能避免「同 id 不同 NBT」的分堆问题。</p>
 */
public class CollapseCrystal extends Item {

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
