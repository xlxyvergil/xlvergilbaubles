package com.xlxyvergil.xlvergilbaubles.client.jei;

import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.altar.AltarLayout;
import com.xlxyvergil.xlvergilbaubles.altar.AltarRecipe;
import com.xlxyvergil.xlvergilbaubles.altar.ItemReq;
import com.xlxyvergil.xlvergilbaubles.registry.XlBlocks;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;

import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;

import javax.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 祭坛配方的 JEI 页面 —— 按真实摆位画平面图。
 *
 * <p>不是「一排格子」而是<b>俯视图</b>：中心是祭坛，12 个基座按游戏里的钟位摆在半径 6 的
 * 圆周上，每个基座格子放它要求的材料。玩家照着这张图摆就能成。</p>
 *
 * <pre>
 *            ·  ·  ·  ·                    ┌──────┐
 *          ·  ■  ■  ■  ·                  │      │
 *        ·  ■  ·  ·  ■  ·        →        │ 产物 │
 *        ·  ■  · ◎  ·  ■  ·               │      │
 *        ·  ■  ·  ·  ■  ·                └──────┘
 *          ·  ■  ■  ■  ·
 *            ·  ·  ·  ·
 * </pre>
 *
 * <p>◎ = 祭坛（目标槽放在它上面），■ = 有材料的基座，· = 空基座（配方没要求这一位）。</p>
 *
 * <p><b>为什么用 {@link AltarLayout#offsetX}/{@link AltarLayout#offsetZ}：</b>格子位置必须和
 * 游戏里 {@code AltarLayout.OFFSETS} 同源，否则玩家照着摆会对不上；硬编码副本迟早会分叉。</p>
 *
 * <p><b>NBT 怎么显示</b>：{@link ItemReq} 带 NBT 时，那一格摆的是带该 NBT 的示例 stack，
 * 玩家能看见变体名与 tooltip。T1/T2/T3 是同一个物品 id，不显示 NBT 的话三个档位看起来一模一样。</p>
 */
public class AltarRecipeCategory implements IRecipeCategory<AltarRecipe> {

    public static final RecipeType<AltarRecipe> TYPE =
            RecipeType.create(Xlvergilbaubles.MODID, "altar", AltarRecipe.class);

    /** 每格边长。半径 6 的布局 = 13 格宽，13 × 13px = 169px，加上左右留白刚好。 */
    private static final int CELL = 10;
    /** 布局区中心（祭坛所在格的中心）。 */
    private static final int CX = 104;
    private static final int CY = 104;
    /** 目标物（祭坛顶上那一格）的竖直中心。 */
    private static final int TARGET_CY = CY;
    /** 祭坛图标：贴着目标物下边缘，玩家一眼看出「目标物放在祭坛上」。 */
    private static final int ALTAR_Y = CY + 9;
    /** 产物格中心。 */
    private static final int RESULT_CX = 212;
    private static final int RESULT_CY = 104;

    private static final int WIDTH = 276;
    private static final int HEIGHT = 194;

    private final IDrawable background;
    private final IDrawable icon;

    public AltarRecipeCategory(IGuiHelper helper) {
        this.background = helper.createBlankDrawable(WIDTH, HEIGHT);
        this.icon = helper.createDrawableIngredient(VanillaTypes.ITEM_STACK,
                new ItemStack(XlBlocks.ALTAR.get()));
    }

    @Override
    public RecipeType<AltarRecipe> getRecipeType() {
        return TYPE;
    }

    @Override
    public Component getTitle() {
        return Component.translatable("jei." + Xlvergilbaubles.MODID + ".category.altar");
    }

    /**
     * JEI 23 的 {@code IRecipeCategory} 没有 {@code getBackground}，背景由
     * {@link #draw} 自绘；这里返回空白 drawable。
     */
    @Override
    public IDrawable getBackground() {
        return background;
    }

    @Override
    public IDrawable getIcon() {
        return icon;
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, AltarRecipe recipe, IFocusGroup focuses) {
        // 目标物：画在祭坛图标上方一格，视觉上就是「放在祭坛顶上」。
        // 没有 target 的配方（纯材料合成）不占这一格。
        ItemReq target = recipe.getTarget();
        if (target != null) {
            builder.addSlot(RecipeIngredientRole.INPUT, CX - 8, TARGET_CY - 8)
                    .addIngredients(toIngredient(target))
                    .setSlotName("target");
        }

        // 12 个基座：位置完全照搬游戏里的钟位偏移
        List<ItemReq> ingredients = recipe.rawIngredients();
        for (int i = 0; i < ingredients.size() && i < AltarLayout.SLOT_COUNT; i++) {
            int sx = CX + AltarLayout.offsetX(i) * CELL - 8;
            int sy = CY + AltarLayout.offsetZ(i) * CELL - 8;
            builder.addSlot(RecipeIngredientRole.INPUT, sx, sy)
                    .addIngredients(toIngredient(ingredients.get(i)))
                    .setSlotName("pedestal_" + i);
        }

        // 产物：带 NBT 的成品 stack，玩家能看到最终变体
        builder.addSlot(RecipeIngredientRole.OUTPUT, RESULT_CX - 8, RESULT_CY - 8)
                .addItemStack(recipe.getResultItem(null))
                .setSlotName("result");
    }

    @Override
    public void draw(AltarRecipe recipe, IRecipeSlotsView slotsView, GuiGraphics graphics,
                     double mouseX, double mouseY) {
        var font = Minecraft.getInstance().font;

        // 空基座的虚位：画一个淡格子，让玩家看出「这一位不用放」
        for (int i = 0; i < AltarLayout.SLOT_COUNT; i++) {
            int sx = CX + AltarLayout.offsetX(i) * CELL;
            int sy = CY + AltarLayout.offsetZ(i) * CELL;
            if (i >= recipe.rawIngredients().size()) {
                drawSlotOutline(graphics, sx - 8, sy - 8, 0x30FFFFFF);
            }
        }

        // 中心祭坛：把方块图标垫在目标槽下面（先画图标，槽位随后盖上去只露出边缘）
        graphics.renderItem(new ItemStack(XlBlocks.ALTAR.get()), CX - 8, ALTAR_Y);

        // 箭头居中放在圆环右边界（CX + 6*CELL + 8）与产物左边界之间，避免压到 3 点位置的空基座槽。
        // 箭头图形占 y..y+8，中心在 y+4，故传 RESULT_CY - 4 才能对齐产物槽中心。
        drawArrow(graphics, RESULT_CX - 36, RESULT_CY - 4);

        // 成就门：配方要求先达成某个进度才能开始。
        // 显示成就的本地化标题而不是裸 id 路径（lang 里 advancement.xlvergilbaubles.<id>.title）。
        ResourceLocation gate = recipe.getAdvancement();
        if (gate != null) {
            Component gateTitle = Component.translatable(
                    "advancement." + Xlvergilbaubles.MODID + "." + gate.getPath() + ".title");
            graphics.drawString(font,
                    Component.translatable("jei." + Xlvergilbaubles.MODID + ".altar.gate", gateTitle),
                    6, HEIGHT - 12, 0x9A9A9A, false);
        }

        // 页面画不出来、但摆对了也合不出来的硬条件，单独一行写清楚：
        // ① 信标必须满层（tryInsert 对每条配方都查 pyramidLevels）；
        // ② require_owner 配方要求目标物已绑定当前玩家，否则走 owner 不匹配分支。
        var hard = Component.empty()
                .append(Component.translatable("jei." + Xlvergilbaubles.MODID + ".altar.need_beacon"));
        if (recipe.requireOwner()) {
            hard.append(Component.literal("　"))
                    .append(Component.translatable("jei." + Xlvergilbaubles.MODID + ".altar.require_owner"));
        }
        graphics.drawString(font, hard, 6, HEIGHT - 22, 0x8A8A8A, false);

        // 「基座材料 12 / 11」这类提示由空位虚框自己说明，不再画文字
    }

    /**
     * 鼠标停在某个槽位上时，额外显示该格要求的 NBT 键。
     *
     * <p>26 个宿主物品共用同一个物品 id，T1/T2/T3 的区别全在 NBT 的
     * {@code tcc_variant} 里，而物品自身的 tooltip 不写变体名 —— 不加这段，
     * 两个终章配方的 12 个材料在 JEI 里看起来完全一样。</p>
     *
     * <p>只列配方<b>要求</b>的键（{@link ItemReq#nbt()} 是子集匹配的必需项），
     * 不是示例栈的全部 NBT。{@link ItemReq#nbtMin()} 的键另起「至少 N」行，
     * 免得把「必须等于」和「至少达到」混成一句。</p>
     */
    @Override
    public List<Component> getTooltipStrings(AltarRecipe recipe, IRecipeSlotsView slotsView,
                                             double mouseX, double mouseY) {
        List<Component> tips = new ArrayList<>();

        if (recipe.getTarget() != null && hitSlot(mouseX, mouseY, CX, TARGET_CY)) {
            appendNbt(tips, recipe.getTarget());
        }

        List<ItemReq> ingredients = recipe.rawIngredients();
        for (int i = 0; i < ingredients.size() && i < AltarLayout.SLOT_COUNT; i++) {
            if (hitSlot(mouseX, mouseY,
                    CX + AltarLayout.offsetX(i) * CELL,
                    CY + AltarLayout.offsetZ(i) * CELL)) {
                appendNbt(tips, ingredients.get(i));
            }
        }
        return tips;
    }

    private static boolean hitSlot(double mouseX, double mouseY, int cx, int cy) {
        return mouseX >= cx - 8 && mouseX < cx + 8 && mouseY >= cy - 8 && mouseY < cy + 8;
    }

    private static void appendNbt(List<Component> tips, ItemReq req) {
        CompoundTag nbt = req.nbt();
        Map<String, Integer> nbtMin = req.nbtMin();
        boolean hasNbt = nbt != null && !nbt.isEmpty();
        boolean hasMin = nbtMin != null && !nbtMin.isEmpty();
        if (!hasNbt && !hasMin) {
            return;
        }
        if (hasNbt) {
            tips.add(Component.translatable("jei." + Xlvergilbaubles.MODID + ".altar.nbt")
                    .withStyle(ChatFormatting.GRAY));
            for (String key : nbt.getAllKeys()) {
                tips.add(Component.literal("  " + key + ": " + nbt.get(key).getAsString())
                        .withStyle(ChatFormatting.DARK_GRAY));
            }
        }
        if (hasMin) {
            // 下限键单独标「至少 N」：它和上面的精确子集语义不同，不能混在同一段里。
            for (Map.Entry<String, Integer> entry : nbtMin.entrySet()) {
                tips.add(Component.literal("  " + entry.getKey() + ": ")
                        .append(Component.translatable("jei." + Xlvergilbaubles.MODID + ".altar.nbt_min",
                                entry.getValue()))
                        .withStyle(ChatFormatting.DARK_GRAY));
            }
        }
    }

    /** 一格 1px 边框，用来标出「这里可以空着」。 */
    private static void drawSlotOutline(GuiGraphics graphics, int x, int y, int color) {
        graphics.fill(x, y, x + 16, y + 1, color);
        graphics.fill(x, y + 15, x + 16, y + 16, color);
        graphics.fill(x, y, x + 1, y + 16, color);
        graphics.fill(x + 15, y, x + 16, y + 16, color);
    }

    /** 一格小箭头，纯色块画，不依赖贴图。 */
    private static void drawArrow(GuiGraphics graphics, int x, int y) {
        int color = 0xFF8A8A8A;
        graphics.fill(x, y + 3, x + 14, y + 5, color);
        graphics.fill(x + 12, y, x + 14, y + 8, color);
        graphics.fill(x + 14, y + 1, x + 16, y + 7, color);
        graphics.fill(x + 16, y + 2, x + 18, y + 6, color);
    }

    /**
     * {@link ItemReq} → JEI 的 {@link Ingredient}。
     *
     * <p>原版 {@code Ingredient} 表达不了 NBT 子集匹配，只能塞一个带完整 NBT 的示例栈；
     * 从 JEI 拖出来的也正是这个 stack，可直接放进祭坛。</p>
     */
    private static Ingredient toIngredient(ItemReq req) {
        return Ingredient.of(req.exampleStack());
    }

    @Nullable
    @Override
    public ResourceLocation getRegistryName(AltarRecipe recipe) {
        return recipe.getId();
    }
}
