package com.xlxyvergil.xlvergilbaubles.client.jei;

import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.altar.AltarLayout;
import com.xlxyvergil.xlvergilbaubles.altar.AltarRecipe;
import com.xlxyvergil.xlvergilbaubles.altar.ItemReq;
import com.xlxyvergil.xlvergilbaubles.registry.XlBlocks;
import com.xlxyvergil.xlvergilbaubles.variant.VariantDisplay;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.IRecipeSlotBuilder;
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
 * 玩家能看见变体名与 tooltip。T1/T2/T3 是同一个物品 id，不显示 NBT 的话三个档位外观完全相同。</p>
 *
 * <p><b>铭刻类配方为什么输入/产物同步轮播多个变体</b>：target 只写 {@code item: event_charm}
 * （不写 {@code xlvlib_variant}）时，所有合法底符变体都能投入，产物保留投入的那个变体、只追加
 * 铭刻条件；旧预览只放一个兜底的 {@code event_kill}，会误导持有 {@code event_gunkill} 等
 * 底符的玩家。现在目标槽与产物格分别写入等长、同序的「真实有效输入表」与「真实
 * assembleWithTarget 产物表」，并 {@code createFocusLink} 联动（见
 * {@link AltarVariantPreview}）。数据拿不到完整配对时回退旧展示。</p>
 */
public class AltarRecipeCategory implements IRecipeCategory<AltarRecipe> {

    public static final RecipeType<AltarRecipe> TYPE =
            RecipeType.create(Xlvergilbaubles.MODID, "altar", AltarRecipe.class);

    /** 每格边长。半径 6 的布局 = 13 格宽。 */
    private static final int CELL = 7;
    /** 布局区中心（祭坛所在格的中心）。 */
    private static final int CX = 70;
    private static final int CY = 51;
    /** 目标物（祭坛顶上那一格）的竖直中心。 */
    private static final int TARGET_CY = CY;
    /** 祭坛图标：贴着目标物下边缘，玩家一眼看出「目标物放在祭坛上」。 */
    private static final int ALTAR_Y = CY + 7;
    /** 产物格中心。 */
    private static final int RESULT_CX = 150;
    private static final int RESULT_CY = 51;

    private static final int WIDTH = 180;
    /** 比旧版高 30px：给「变体保留 / 仅铭刻条件」两行说明留出空间，不压到最下面的基座格。 */
    private static final int HEIGHT = 156;

    private final IDrawable background;
    private final IDrawable icon;
    /**
     * 最近一次 setRecipe 中成功启用「变体输入 ↔ 对应产物」配对预览的配方。
     * 只用于 draw 决定是否画说明行，避免每帧重算 62 组真实栈；同一配方重排布局时刷新。
     */
    private final java.util.Set<AltarRecipe> variantPreviewRecipes =
            java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());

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
        // 开放变体目标（如铭刻配方只写 item: event_charm、不写 xlvlib_variant）：
        // 按 WeaponModItem.variantIds + 实际加载定义 + target.test 构造全部真实有效输入，
        // 再用真实 assembleWithTarget 逐个组装出产物。两表等长同序，交给 JEI 同一个 ticker 轮播。
        AltarVariantPreview.Preview variantPreview = AltarVariantPreview.build(recipe, recipe.getTarget());
        if (variantPreview.isPaired()) {
            variantPreviewRecipes.add(recipe);
        } else {
            variantPreviewRecipes.remove(recipe);
        }

        // 目标物：画在祭坛图标上方一格，视觉上就是「放在祭坛顶上」。
        // 没有 target 的配方（纯材料合成）不占这一格。
        ItemReq target = recipe.getTarget();
        IRecipeSlotBuilder targetSlot = null;
        if (target != null) {
            targetSlot = builder.addSlot(RecipeIngredientRole.INPUT, CX - 8, TARGET_CY - 8)
                    .setSlotName("target");
            if (variantPreview.isPaired()) {
                targetSlot.addIngredients(VanillaTypes.ITEM_STACK, variantPreview.inputs());
                targetSlot.addTooltipCallback((slotView, tooltip) -> tooltip.add(
                        Component.translatable("jei." + Xlvergilbaubles.MODID + ".altar.variants.target.tooltip")
                                .withStyle(ChatFormatting.GRAY)));
            } else {
                targetSlot.addIngredients(toIngredient(target));
            }
        }

        // 12 个基座：按角度均匀分布（30° 一格）。AltarLayout 的格点表相邻间距在 2.83~3.16 格
        // 之间波动，直接按格点画会有几处挤在一起；这里只沿用「半径 6、正北起顺时针」的布局语义，
        // 位置改由角度算，视觉上等距。
        List<ItemReq> ingredients = recipe.rawIngredients();
        for (int i = 0; i < ingredients.size() && i < AltarLayout.SLOT_COUNT; i++) {
            int sx = slotX(i) - 8;
            int sy = slotY(i) - 8;
            builder.addSlot(RecipeIngredientRole.INPUT, sx, sy)
                    .addIngredients(toIngredient(ingredients.get(i)))
                    .setSlotName("pedestal_" + i);
        }

        // 产物：静态配方照旧单栈（带 NBT 的成品，玩家能看到最终变体）；
        // copy_target 动态配方展示 target 全部成员的示例栈轮播，每成员叠加 result 声明的
        // NBT（附魔等），让玩家看到「投入哪件、产出就是那件 + 这些附魔」的成品效果。
        IRecipeSlotBuilder resultSlot = builder.addSlot(RecipeIngredientRole.OUTPUT, RESULT_CX - 8, RESULT_CY - 8)
                .setSlotName("result");
        if (variantPreview.isPaired()) {
            resultSlot.addIngredients(VanillaTypes.ITEM_STACK, variantPreview.outputs());
            resultSlot.addTooltipCallback((slotView, tooltip) -> tooltip.add(
                    Component.translatable("jei." + Xlvergilbaubles.MODID + ".altar.variants.result.tooltip")
                            .withStyle(ChatFormatting.GRAY)));
            if (recipe.isCopyTarget()) {
                resultSlot.addTooltipCallback((slotView, tooltip) -> tooltip.add(
                        Component.translatable("jei." + Xlvergilbaubles.MODID + ".altar.copy_target.tooltip")
                                .withStyle(ChatFormatting.GRAY)));
            }
            if (targetSlot != null) {
                // 两表等长同序：焦点命中任一格的若干变体下标时，JEI 取并集过滤后两格仍一一对应。
                builder.createFocusLink(targetSlot, resultSlot);
            }
        } else if (recipe.isCopyTarget() && target != null) {
            resultSlot.addIngredients(copyTargetIngredient(recipe, target));
            // hover 说明：这一格不是固定产物，而是「投入的目标物本身 + 配方附加效果」。
            resultSlot.addTooltipCallback((slotView, tooltip) -> tooltip.add(
                    Component.translatable("jei." + Xlvergilbaubles.MODID + ".altar.copy_target.tooltip")
                            .withStyle(ChatFormatting.GRAY)));
        } else {
            resultSlot.addItemStack(recipe.getResultItem(null));
        }
    }

    @Override
    public void draw(AltarRecipe recipe, IRecipeSlotsView slotsView, GuiGraphics graphics,
                     double mouseX, double mouseY) {
        var font = Minecraft.getInstance().font;

        // 空基座的虚位：画一个淡格子，让玩家看出「这一位不用放」
        for (int i = 0; i < AltarLayout.SLOT_COUNT; i++) {
            int sx = slotX(i);
            int sy = slotY(i);
            if (i >= recipe.rawIngredients().size()) {
                drawSlotOutline(graphics, sx - 8, sy - 8, 0x30FFFFFF);
            }
        }

        // 中心祭坛：把方块图标垫在目标槽下面（先画图标，槽位随后盖上去只露出边缘）
        graphics.renderItem(new ItemStack(XlBlocks.ALTAR.get()), CX - 8, ALTAR_Y);

        // 箭头居中放在圆环右边界（CX + 6*CELL + 8）与产物左边界之间，避免压到 3 点位置的空基座槽。
        // 箭头图形占 y..y+8，中心在 y+4，故传 RESULT_CY - 4 才能对齐产物槽中心。
        drawArrow(graphics, RESULT_CX - 30, RESULT_CY - 4);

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
        // ① 祭坛必须已经成型（未成型时核心格是普通方块，没有可放核心物的槽）；
        // ② require_owner 配方要求目标物已绑定当前玩家，否则走 owner 不匹配分支。
        var hard = Component.empty()
                .append(Component.translatable("jei." + Xlvergilbaubles.MODID + ".altar.need_structure"));
        if (recipe.requireOwner()) {
            hard.append(Component.literal("　"))
                    .append(Component.translatable("jei." + Xlvergilbaubles.MODID + ".altar.require_owner"));
        }
        graphics.drawString(font, hard, 6, HEIGHT - 22, 0x8A8A8A, false);

        // 动态产物提示：copy_target 配方的产物随目标槽变化，页面上写明白，
        // 免得玩家把轮播里的某一件当成唯一产物。放在硬条件行上方一行。
        if (recipe.isCopyTarget()) {
            graphics.drawString(font,
                    Component.translatable("jei." + Xlvergilbaubles.MODID + ".altar.copy_target"),
                    6, HEIGHT - 32, 0x9A9A9A, false);
        }

        // 变体配对预览的固定说明：两行都短到能放进 180px 面板。
        // 第一行点明产物保留投入底符的变体；第二行点明配方只追加铭刻条件、不限定变体种类。
        // 完整说明（含「可投入变体不限于当前显示的一项」）在目标槽/产物格的 hover tooltip 里。
        if (variantPreviewRecipes.contains(recipe)) {
            graphics.drawString(font,
                    Component.translatable("jei." + Xlvergilbaubles.MODID + ".altar.variants.keep"),
                    6, HEIGHT - 42, 0x9AD0A0, false);
            graphics.drawString(font,
                    Component.translatable("jei." + Xlvergilbaubles.MODID + ".altar.variants.only"),
                    6, HEIGHT - 52, 0x9A9A9A, false);
        }

        // 「基座材料 12 / 11」这类提示由空位虚框自己说明，不再画文字
    }

    /**
     * 鼠标停在某个槽位上时，额外显示该格要求的 NBT 键。
     *
     * <p>26 个宿主物品共用同一个物品 id，T1/T2/T3 的区别全在 NBT 的
     * {@code xlvlib_variant} 里，而物品自身的 tooltip 不写变体名 —— 不加这段，
     * 两个终章配方的 12 个材料在 JEI 里外观完全相同。</p>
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
            if (hitSlot(mouseX, mouseY, slotX(i), slotY(i))) {
                appendNbt(tips, ingredients.get(i));
            }
        }
        return tips;
    }

    /** 第 {@code index} 个基座在页面上的中心 X（均匀圆周：0 = 北，顺时针每 30°）。 */
    private static int slotX(int index) {
        return CX + (int) Math.round(Math.sin(Math.toRadians(index * 30.0)) * 6 * CELL);
    }

    /** 第 {@code index} 个基座在页面上的中心 Y。 */
    private static int slotY(int index) {
        return CY - (int) Math.round(Math.cos(Math.toRadians(index * 30.0)) * 6 * CELL);
    }

    private static boolean hitSlot(double mouseX, double mouseY, int cx, int cy) {
        return mouseX >= cx - 8 && mouseX < cx + 8 && mouseY >= cy - 8 && mouseY < cy + 8;
    }

    private static void appendNbt(List<Component> tips, ItemReq req) {
        // 与祭坛诊断共用同一套「人话」描述：变体名、条件、计数下限，不吐原始 SNBT。
        Component detail = req.requirementComponent();
        if (detail.getString().isEmpty()) {
            return;
        }
        tips.add(Component.translatable("jei." + Xlvergilbaubles.MODID + ".altar.nbt")
                .withStyle(ChatFormatting.GRAY));
        tips.add(Component.literal("  ").append(detail).withStyle(ChatFormatting.DARK_GRAY));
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
     *
     * <p>标签写法塞入全部成员的示例栈，JEI 原生支持多栈轮播；每个成员都带上
     * 配方要求的 NBT / 刚好达标的下限值，拖出来任何一个都能直接用。</p>
     */
    private static Ingredient toIngredient(ItemReq req) {
        return Ingredient.of(req.exampleStacks().stream());
    }

    /**
     * copy_target 的产物 Ingredient：target 每个候选成员各一个示例栈（JEI 自动轮播）。
     *
     * <p>每成员的物品经 {@link VariantDisplay#displayStack} 补合法变体（与
     * {@code AltarRecipe#getResultItem} 的展示壳同一路径），再叠加 result 声明的显式 NBT
     * （附魔等）——真实合成时 {@code assembleWithTarget} 也是「目标物 tag 为底 → result.nbt
     * 键覆盖」，这里预览的正是合并后的成品效果。数量取 result 壳的数量。</p>
     */
    private static Ingredient copyTargetIngredient(AltarRecipe recipe, ItemReq target) {
        ItemStack shell = recipe.getResult();
        List<ItemStack> stacks = new ArrayList<>();
        for (net.minecraft.world.item.Item candidate : target.displayItems()) {
            CompoundTag extra = shell.hasTag() ? shell.getTag().copy() : null;
            ItemStack display = VariantDisplay.displayStack(candidate, extra);
            display.setCount(shell.getCount());
            stacks.add(display);
        }
        // 标签当前没有任何成员时退回展示壳（首候选路径），保证槽位不空。
        if (stacks.isEmpty()) {
            stacks.add(recipe.getResultItem(null));
        }
        return Ingredient.of(stacks.stream());
    }

    @Nullable
    @Override
    public ResourceLocation getRegistryName(AltarRecipe recipe) {
        return recipe.getId();
    }
}
