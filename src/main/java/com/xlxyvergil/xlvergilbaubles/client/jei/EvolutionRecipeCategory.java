package com.xlxyvergil.xlvergilbaubles.client.jei;

import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.registry.XlItems;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import javax.annotation.Nullable;

/**
 * 进化路径类别：左槽源饰品、{@code +} 位崩坏结晶、箭头指向进化产物，底部三行说明。
 *
 * <p>第三行只显示成就名称，深灰 0x404040，与前两行同色；类别宽度取当前语言下最长的一行，
 * 超长成就名按字符宽度截断补 {@code …}（不按字节切，否则中文会切出半个字）。</p>
 *
 * <p><b>图标为什么是铁砧：</b>本模组的进化机制就是「铁砧左槽放源饰品 + 右槽放崩坏结晶」，
 * 类别图标与催化剂都用铁砧，玩家在 JEI 里搜「铁砧」就能直接找到这条进化路径。</p>
 *
 * <p>布局与旧工程 {@code tcc.jei.EvolutionRecipeCategory} 逐像素一致，两个模组的 JEI 页面
 * 看起来是同一套设计。</p>
 */
public class EvolutionRecipeCategory implements IRecipeCategory<EvolutionRecipe> {

    /** 配方类型 id：{@code xlvergilbaubles:evolution}。 */
    public static final RecipeType<EvolutionRecipe> TYPE =
            RecipeType.create(Xlvergilbaubles.MODID, "evolution", EvolutionRecipe.class);

    private static final int SLOT_Y = 16;
    private static final int INPUT_X = 6;
    private static final int PLUS_X = 24;
    private static final int CRYSTAL_X = 40;
    private static final int ARROW_X = 62;
    private static final int OUTPUT_X = 88;

    private static final int TEXT_X = 6;
    private static final int TEXT_Y = 44;
    private static final int LINE_STEP = 11;
    private static final int MIN_WIDTH = 108;
    /** 类别宽度上限，超长成就名截断而不让类别整体变宽。 */
    private static final int MAX_WIDTH = 240;
    private static final int HEIGHT = 80;

    /** JEI 类别背景是浅灰，文字用深灰。 */
    private static final int COLOR_HINT = 0x404040;

    private static final String ELLIPSIS = "…";

    /** 宽度缓存，仅语言或成就名集合变化时重算。 */
    private static int cachedWidth = -1;
    private static int cachedKey;

    private final IDrawable arrow;
    private final IDrawable icon;

    public EvolutionRecipeCategory(IGuiHelper guiHelper) {
        this.arrow = guiHelper.getRecipeArrow();
        this.icon = guiHelper.createDrawableItemStack(new ItemStack(Items.ANVIL));
    }

    @Override
    public RecipeType<EvolutionRecipe> getRecipeType() {
        return TYPE;
    }

    @Override
    public Component getTitle() {
        return Component.translatable("jei." + Xlvergilbaubles.MODID + ".category.evolution");
    }

    @Override
    public int getWidth() {
        return measureWidth();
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
    public void setRecipe(IRecipeLayoutBuilder builder, EvolutionRecipe recipe, IFocusGroup focuses) {
        builder.addInputSlot(INPUT_X, SLOT_Y).addItemStack(recipe.from());
        // 结晶用已注册的那一项，不要在这里 new 一个新的注册项
        builder.addInputSlot(CRYSTAL_X, SLOT_Y).addItemStack(new ItemStack(XlItems.COLLAPSE_CRYSTAL.get()));
        builder.addOutputSlot(OUTPUT_X, SLOT_Y).addItemStack(recipe.to());
    }

    @Override
    public void draw(EvolutionRecipe recipe, IRecipeSlotsView recipeSlotsView, GuiGraphics guiGraphics,
                     double mouseX, double mouseY) {
        this.arrow.draw(guiGraphics, ARROW_X, SLOT_Y);

        Font font = currentFont();
        if (font == null) {
            return;
        }

        guiGraphics.drawString(font, "+", PLUS_X, SLOT_Y + 4, COLOR_HINT, false);

        int y = TEXT_Y;
        guiGraphics.drawString(font, Component.translatable("jei." + Xlvergilbaubles.MODID + ".evolution.line1"),
                TEXT_X, y, COLOR_HINT, false);
        guiGraphics.drawString(font, Component.translatable("jei." + Xlvergilbaubles.MODID + ".evolution.line2"),
                TEXT_X, y + LINE_STEP, COLOR_HINT, false);

        String achievementId = recipe.achievementId();
        if (achievementId != null && !achievementId.isEmpty()) {
            String text = fitText(font, achievementLine(achievementId), MAX_WIDTH - TEXT_X * 2);
            guiGraphics.drawString(font, text, TEXT_X, y + LINE_STEP * 2, COLOR_HINT, false);
        }
    }

    /** 「成就：<advancement.title>」整行文本。 */
    private static String achievementLine(String achievementId) {
        return Component.translatable("jei." + Xlvergilbaubles.MODID + ".evolution.achievement")
                .append(Component.translatable(achievementKey(achievementId)))
                .getString();
    }

    /** 成就 id（{@code xlvergilbaubles:raven_to_island}）→ 语言键（{@code advancement.xlvergilbaubles.raven_to_island.title}）。 */
    private static String achievementKey(String achievementId) {
        return "advancement." + achievementId.replace(':', '.').replace('/', '.') + ".title";
    }

    /** 超出宽度的文本按字符截断并补 …，避免压到类别背景之外。 */
    private static String fitText(Font font, String text, int maxWidth) {
        if (font.width(text) <= maxWidth) {
            return text;
        }
        int budget = maxWidth - font.width(ELLIPSIS);
        if (budget <= 0) {
            return ELLIPSIS;
        }
        StringBuilder builder = new StringBuilder();
        int width = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            int charWidth = font.width(String.valueOf(c));
            if (width + charWidth > budget) {
                break;
            }
            builder.append(c);
            width += charWidth;
        }
        return builder + ELLIPSIS;
    }

    private static int measureWidth() {
        Font font = currentFont();
        if (font == null) {
            return 220;
        }
        int key = System.identityHashCode(Language.getInstance()) * 31
                + EvolutionRecipeSource.achievementIds().size();
        if (cachedWidth > 0 && key == cachedKey) {
            return cachedWidth;
        }
        int textWidth = Math.max(
                font.width(Component.translatable("jei." + Xlvergilbaubles.MODID + ".evolution.line1")),
                font.width(Component.translatable("jei." + Xlvergilbaubles.MODID + ".evolution.line2")));
        textWidth = Math.max(textWidth, widestAchievementLine(font));
        int width = Math.max(MIN_WIDTH, Math.min(MAX_WIDTH, TEXT_X + textWidth + TEXT_X));
        cachedWidth = width;
        cachedKey = key;
        return width;
    }

    /** 遍历 evolves.json 里的全部成就，取「成就：<名称>」最宽的一行。 */
    private static int widestAchievementLine(Font font) {
        int widest = 0;
        for (String achievementId : EvolutionRecipeSource.achievementIds()) {
            widest = Math.max(widest, font.width(achievementLine(achievementId)));
        }
        return widest;
    }

    @Nullable
    private static Font currentFont() {
        Minecraft minecraft = Minecraft.getInstance();
        return minecraft == null ? null : minecraft.font;
    }
}
