package com.xlxyvergil.xlvergilbaubles.client.jei;

import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.altar.AltarLayout;
import com.xlxyvergil.xlvergilbaubles.altar.AltarRecipe;
import com.xlxyvergil.xlvergilbaubles.altar.ItemReq;
import com.xlxyvergil.xlvergilbaubles.registry.XlBlocks;

import com.xlxyvergil.xlvlib.util.ItemNbtHelper;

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

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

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
 *
 * <p><b>铭刻类配方为什么输入/产物同步轮播多个变体</b>：target 只写 {@code item: event_charm}
 * （不写 {@code xlvlib_variant}）时，所有合法底符变体都能投入，产物保留投入的那个变体、只追加
 * 铭刻条件；旧预览只放一个兜底的 {@code event_kill}，会误导持有 {@code event_gunkill} 等
 * 底符的玩家。现在目标槽与产物格分别写入等长、同序的「真实有效输入表」与「真实
 * assembleWithTarget 产物表」，并 {@code createFocusLink} 联动（见
 * {@link AltarVariantPreview}）。数据拿不到完整配对时回退旧展示。</p>
 *
 * <p><b>1.21.1 / JEI 19.21 迁移点</b>：{@code IRecipeCategory} 不再有 {@code getBackground()}
 * 与 {@code getRegistryName(T)} —— 背景大小改由 {@link #getWidth()}/{@link #getHeight()} 声明，
 * 面板全部在 {@link #draw} 里自绘；配方 id 由 JEI 侧从 {@code RecipeType} 与注册顺序分配。
 * {@code setRecipe}/{@code draw}/{@code getTooltipStrings} 的签名保持 1.20.1 形态。</p>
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

    private final IDrawable icon;
    /**
     * 最近一次 setRecipe 中成功启用「变体输入 ↔ 对应产物」配对预览的配方。
     * 只用于 draw 决定是否画说明行，避免每帧重算 62 组真实栈；同一配方重排布局时刷新。
     */
    private final java.util.Set<AltarRecipe> variantPreviewRecipes =
            java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());

    public AltarRecipeCategory(IGuiHelper helper) {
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

    @Override
    public IDrawable getIcon() {
        return icon;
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
        // 之间波动，直接按格点画会有几处挤在一起；这里只借用「半径 6、正北起顺时针」的布局语义，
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
        // copy_target 动态配方塞 target 全部成员的示例栈（每成员盖上 result 声明的组件），
        // JEI 对多栈 Ingredient 自动轮播 —— 玩家看出「任意剑都能进、产物是对应那把+附魔」。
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
        } else if (recipe.isCopyTarget()) {
            resultSlot.addIngredients(copyTargetDisplay(recipe));
            // hover 说明：这是动态产物，产出随投入的目标物变化。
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
        var gate = recipe.getAdvancement();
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

        // copy_target 动态产物提示：单独一行小字，放在硬条件行上方（y = HEIGHT - 32），
        // 不压成就门（HEIGHT - 12）与硬条件行（HEIGHT - 22）。
        if (recipe.isCopyTarget()) {
            graphics.drawString(font,
                    Component.translatable("jei." + Xlvergilbaubles.MODID + ".altar.copy_target"),
                    6, HEIGHT - 32, 0x7A9ABF, false);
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
     * <p>标签要求塞<b>全部成员</b>的示例栈（{@link ItemReq#exampleStacks()}），
     * JEI 对多栈 Ingredient 自动轮播，玩家能看到标签里都有哪些物品；
     * 每个成员都带上配方要求的 NBT，拖出来哪一个都能用。</p>
     */
    private static Ingredient toIngredient(ItemReq req) {
        return Ingredient.of(req.exampleStacks());
    }

    /**
     * copy_target 产物的展示 Ingredient：target 全部成员示例栈 × result 显式组件。
     *
     * <p>基底复用 {@link ItemReq#exampleStacks()}（标签全成员、各带目标要求的 NBT，
     * 与材料槽同一条 VariantDisplay 路径）；每个成员再按 {@code getResultItem} 的既有逻辑
     * 盖上 result 声明的组件：</p>
     * <ul>
     *   <li>非 custom_data 组件走 {@code applyComponents(patch.forget(CUSTOM_DATA))} ——
     *       只应用显式声明/移除的条目，不把占位壳 BARRIER 的默认组件盖上去；</li>
     *   <li>custom_data 键级合并（{@code ItemNbtHelper.updateTag + merge}），不整组件替换，
     *       免得抹掉示例栈上已补的变体键；显式移除语法（Optional.empty）则整个移除；</li>
     *   <li>数量按 result 的 count。</li>
     * </ul>
     *
     * <p>标签未绑定/为空时 exampleStacks 返回空数组，退回 {@code getResultItem(null)}
     * 的单栈（BARRIER 占位），保证槽位永不空白。</p>
     */
    private static Ingredient copyTargetDisplay(AltarRecipe recipe) {
        ItemReq target = recipe.getTarget();
        // 构造器守卫保证 copy_target 必有 target；这里再判一次只为编译器与未来改动兜底。
        if (target == null) {
            return Ingredient.of(recipe.getResultItem(null));
        }
        ItemStack[] bases = target.exampleStacks();
        if (bases.length == 0) {
            return Ingredient.of(recipe.getResultItem(null));
        }
        ItemStack shell = recipe.getResult();
        DataComponentPatch patch = shell.getComponentsPatch();
        Optional<? extends net.minecraft.world.item.component.CustomData> shellCustomData =
                patch.get(DataComponents.CUSTOM_DATA);
        ItemStack[] displays = new ItemStack[bases.length];
        for (int i = 0; i < bases.length; i++) {
            ItemStack display = bases[i].copy();
            display.applyComponents(patch.forget(type -> type == DataComponents.CUSTOM_DATA));
            if (shellCustomData != null) {
                if (shellCustomData.isEmpty()) {
                    // 显式移除语法：移除整个 custom_data 组件（与 assembleWithTarget 一致）。
                    display.remove(DataComponents.CUSTOM_DATA);
                } else {
                    CompoundTag shellTag = shellCustomData.get().copyTag();
                    ItemNbtHelper.updateTag(display, merged -> merged.merge(shellTag));
                }
            }
            display.setCount(shell.getCount());
            displays[i] = display;
        }
        return Ingredient.of(displays);
    }
}
