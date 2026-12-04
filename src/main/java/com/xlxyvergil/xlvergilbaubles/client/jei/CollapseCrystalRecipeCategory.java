package com.xlxyvergil.xlvergilbaubles.client.jei;

import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.registry.XlItems;
import com.xlxyvergil.xlvergilbaubles.util.CollapseCrystalData;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.util.List;

/**
 * 崩坏结晶合成类别：196×64，左侧结晶输入槽、中间 6 列素材网格、右侧终章输出槽。
 *
 * <p>布局与旧工程 {@code tcc.jei.CollapseCrystalRecipeCategory} 逐像素一致（素材 12 种按
 * 6×2 网格摆放），这样两个模组的 JEI 页面看起来是同一套设计。</p>
 */
public class CollapseCrystalRecipeCategory implements IRecipeCategory<CollapseCrystalRecipe> {

    /** 配方类型 id：{@code xlvergilbaubles:collapse_crystal}。 */
    public static final RecipeType<CollapseCrystalRecipe> TYPE =
            RecipeType.create(Xlvergilbaubles.MODID, "collapse_crystal", CollapseCrystalRecipe.class);

    /** 类别尺寸。 */
    public static final int WIDTH = 196;
    public static final int HEIGHT = 64;

    private static final int COLS = 6;
    private static final int SLOT = 16;
    private static final int GAP = 2;
    private static final int STEP = SLOT + GAP;

    /** 底部说明行：左行从 x=36 开始，右行右对齐到类别边界内，右边距 8px，两行同在 y=54。 */
    private static final int NOTE_X = 36;
    private static final int TEXT_Y = 54;
    private static final int TEXT_MARGIN = 8;
    /** JEI 类别背景是浅灰，文字用深灰。 */
    private static final int COLOR_TEXT = 0x404040;

    private final IDrawable arrow;
    private final IDrawable icon;

    public CollapseCrystalRecipeCategory(IGuiHelper guiHelper) {
        this.arrow = guiHelper.getRecipeArrow();
        this.icon = guiHelper.createDrawableItemStack(new ItemStack(XlItems.COLLAPSE_CRYSTAL.get()));
    }

    @Override
    public RecipeType<CollapseCrystalRecipe> getRecipeType() {
        return TYPE;
    }

    @Override
    public Component getTitle() {
        return Component.translatable("jei." + Xlvergilbaubles.MODID + ".category.collapse");
    }

    @Override
    public int getWidth() {
        return WIDTH;
    }

    @Override
    public int getHeight() {
        return HEIGHT;
    }

    @Override
    @Nullable
    public IDrawable getIcon() {
        return icon;
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, CollapseCrystalRecipe recipe, IFocusGroup focuses) {
        // 结晶作为输入，垂直居中（与输出槽同高，箭头直接连起来）
        builder.addInputSlot(8, 22).addItemStack(recipe.crystal());

        // 素材 6 列 × 2 行
        List<ItemStack> materials = recipe.materials();
        int startX = 36;
        int startY = 12;
        for (int i = 0; i < materials.size(); i++) {
            int col = i % COLS;
            int row = i / COLS;
            builder.addInputSlot(startX + col * STEP, startY + row * STEP)
                    .addItemStack(materials.get(i));
        }

        builder.addOutputSlot(172, 22).addItemStack(recipe.output());
    }

    @Override
    public void draw(CollapseCrystalRecipe recipe, IRecipeSlotsView recipeSlotsView,
                     GuiGraphics guiGraphics, double mouseX, double mouseY) {
        this.arrow.draw(guiGraphics, 146, 24);

        Minecraft minecraft = Minecraft.getInstance();
        Component note = Component.translatable("jei." + Xlvergilbaubles.MODID + ".collapse.complete",
                recipe.materials().size(), CollapseCrystalData.REQUIRED_COUNT);
        guiGraphics.drawString(minecraft.font, note, NOTE_X, TEXT_Y, COLOR_TEXT, false);
        Component hint = Component.translatable("jei." + Xlvergilbaubles.MODID + ".collapse.hint");
        guiGraphics.drawString(minecraft.font, hint,
                WIDTH - TEXT_MARGIN - minecraft.font.width(hint), TEXT_Y, COLOR_TEXT, false);
    }
}
