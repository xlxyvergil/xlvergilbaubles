package com.xlxyvergil.xlvergilbaubles.client.jei;

import com.xlxyvergil.xlvergilbaubles.util.CollapseCrystalData;
import mezz.jei.api.ingredients.subtypes.IIngredientSubtypeInterpreter;
import mezz.jei.api.ingredients.subtypes.UidContext;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * 崩坏结晶的 JEI 子类型解释器：把「同一个物品」按「锁定组 + 已记录种数」拆成不同条目。
 *
 * <p>不解释的话，未绑定结晶（无 NBT）、真我组 3/12、黑渊组 12/12 在 JEI 里是同一个条目，
 * 玩家搜「崩坏结晶」只能看到一种状态，配方页也说不清「这个结晶还能换哪件终章」。</p>
 *
 * <p>无 NBT（干净结晶）返回 {@link IIngredientSubtypeInterpreter#NONE}，让它保持 JEI 的默认条目 ——
 * 干净结晶是玩家实际会拿去合成的那个，最该占住基础位置。</p>
 */
@OnlyIn(Dist.CLIENT)
public final class CollapseCrystalSubtypeInterpreter implements IIngredientSubtypeInterpreter<ItemStack> {

    public static final CollapseCrystalSubtypeInterpreter INSTANCE = new CollapseCrystalSubtypeInterpreter();

    private CollapseCrystalSubtypeInterpreter() {
    }

    @Override
    public String apply(ItemStack ingredient, UidContext context) {
        if (!CollapseCrystalData.isCrystal(ingredient)) {
            return IIngredientSubtypeInterpreter.NONE;
        }
        CollapseCrystalData.Group bound = CollapseCrystalData.getBoundGroup(ingredient);
        if (bound == null) {
            return IIngredientSubtypeInterpreter.NONE;
        }
        return bound.id() + ":" + CollapseCrystalData.getRecordedCount(ingredient, bound)
                + "/" + CollapseCrystalData.REQUIRED_COUNT;
    }
}
