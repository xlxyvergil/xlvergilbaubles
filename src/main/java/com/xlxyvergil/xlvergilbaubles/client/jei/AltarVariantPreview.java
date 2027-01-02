package com.xlxyvergil.xlvergilbaubles.client.jei;

import com.xlxyvergil.xlvlib.util.ItemNbtHelper;
import com.xlxyvergil.xlvlib.variant.plain.ItemVariantDatapackSource;
import com.xlxyvergil.xlvlib.variant.plain.ItemVariantStacks;
import com.xlxyvergil.xlvlib.weapon.api.WeaponModItem;
import com.xlxyvergil.xlvergilbaubles.altar.AltarRecipe;
import com.xlxyvergil.xlvergilbaubles.altar.ItemReq;
import com.xlxyvergil.xlvergilbaubles.util.XlvbVariantNbt;
import net.minecraft.client.Minecraft;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 祭坛 JEI 的「开放变体目标」预览数据（1.21.1 / NeoForge）。
 *
 * <p>只处理 target 是一个<b>没有用 NBT 钉死变体</b>的 {@link WeaponModItem}（例如铭刻配方的
 * {@code target: {item: "xlvergilbaubles:event_charm"}}）。候选输入严格来自三处真值：</p>
 * <ol>
 *   <li>宿主物品自己声明的 {@link WeaponModItem#variantIds()}（顺序即声明顺序）；</li>
 *   <li>数据包实际加载到的变体定义（{@link ItemVariantDatapackSource#get} 非空）；</li>
 *   <li>目标槽自己的 {@link ItemReq#test} 判定（不另写一套「哪些变体允许」的白名单）。</li>
 * </ol>
 *
 * <p>对每个通过判定的输入，用真实 {@link AltarRecipe#assembleWithTarget} 组装出产物，二者
 * 一一成对、等长等序（见 {@link AltarPreviewPairing}）。因此 {@code event_kill}、
 * {@code event_gunkill}、{@code event_headshot} 乃至全部 62 个已加载变体都会出现；产物保留
 * 投入底符的变体，仅追加配方声明的铭刻条件。任何一步拿不到有效数据时返回空表，调用方回退
 * 到旧预览，不会把「枚举不出来」伪装成「只有这些可用」。</p>
 *
 * <p><b>1.21.1 迁移点</b>：物品注册表是 {@link BuiltInRegistries#ITEM}；自定义 NBT 走
 * {@link ItemNbtHelper}（{@code minecraft:custom_data}），不再有 {@code getTag/setTag}；
 * {@code assembleWithTarget} 第二参是 {@link HolderLookup.Provider}。</p>
 *
 * <p><b>JEI 轮播依据（1.21.1 NeoForge，本地 JEI 19.51.0.420 字节码核实）：</b>
 * {@code RecipeLayoutBuilder.buildRecipeLayout} 为整张配方布局只创建一个
 * {@code CycleTicker} 并传给每个 {@code RecipeSlot}；{@code CycleTicker.getCycled(list)}
 * 取 {@code index % list.size()}。所以只要输入表与产物表<b>等长且同序</b>，两格用同一个
 * index 同步轮播。焦点过滤方面，{@code createFocusLink(inputSlot, outputSlot)} 会把两格
 * 的匹配下标取并集后分别过滤：等长同序的两张表过滤后仍等长同序，不会出现「左边只剩某个
 * 变体、右边却在轮播另一项」。{@code createFocusLink} 要求被链接格子的原料数量相等，故只在
 * {@link Preview#isPaired()} 时由分类调用。</p>
 *
 * <p><b>未在真实客户端 GUI 中目视验证</b>：以上来自对本地 JEI 字节码与 API 签名的静态核对；
 * 实机轮播/焦点效果交给 D 在 runClient 中确认。</p>
 */
public final class AltarVariantPreview {

    private AltarVariantPreview() {
    }

    /**
     * 为配方的目标槽构造配对预览；不适用或拿不到任何有效配对时返回 {@link Preview#NONE}。
     */
    public static Preview build(AltarRecipe recipe, ItemReq target) {
        if (recipe == null || target == null) {
            return Preview.NONE;
        }
        if (recipe.isEventInscription()) {
            HolderLookup.Provider access = Minecraft.getInstance().level == null
                    ? null : Minecraft.getInstance().level.registryAccess();
            List<ItemStack> inputs = new ArrayList<>();
            List<ItemStack> outputs = new ArrayList<>();
            for (ItemStack input : target.exampleStacks()) {
                ItemStack output = recipe.assembleWithTarget(input, access);
                if (!output.isEmpty()) {
                    inputs.add(input);
                    outputs.add(output);
                }
            }
            return inputs.isEmpty() ? Preview.NONE : new Preview(inputs, outputs);
        }
        Item targetItem = target.item();
        if (!(targetItem instanceof WeaponModItem host)) {
            return Preview.NONE;
        }
        // target.nbt 显式写了 xlvlib_variant / xlvlib_series 时变体已被配方钉死，交给原来的
        // exampleStacks() 单栈/标签预览，不在这里重复推断。
        if (pinsVariant(target)) {
            return Preview.NONE;
        }
        ResourceLocation itemKey = BuiltInRegistries.ITEM.getKey(host);
        if (itemKey == null) {
            return Preview.NONE;
        }
        String namespace = itemKey.getNamespace();
        List<String> allowedPaths = new ArrayList<>();
        for (com.xlxyvergil.xlvlib.variant.plain.ItemVariantDefinition def
                : com.xlxyvergil.xlvlib.weapon.WeaponModDefinitions.source().variants().values()) {
            com.xlxyvergil.xlvlib.weapon.api.WeaponModDefinitionHeader header =
                    com.xlxyvergil.xlvlib.weapon.api.WeaponModHosts.header(def.id());
            if (header != null && itemKey.equals(header.identity().hostItemId())) {
                allowedPaths.add(def.id().getPath());
            }
        }
        HolderLookup.Provider access = Minecraft.getInstance().level == null
                ? null : Minecraft.getInstance().level.registryAccess();

        AltarPreviewPairing.Paired<ItemStack, ItemStack> paired = AltarPreviewPairing.enumerate(
                allowedPaths,
                path -> {
                    ResourceLocation variantId = ResourceLocation.tryParse(namespace + ":" + path);
                    if (variantId == null || com.xlxyvergil.xlvlib.weapon.WeaponModDefinitions.source().find(variantId) == null) {
                        // 数据包没有加载这条定义（或 path 不是合法 id）：不是可用输入。
                        return null;
                    }
                    // 与游戏内同一条构造路径：写 xlvlib_variant / xlvlib_series 并回读校验。
                    ItemStack input = ItemVariantStacks.of(host, variantId);
                    if (input == null || input.isEmpty() || input.getItem() != host) {
                        return null;
                    }
                    // 目标槽还要求别的 NBT / 数值下限时，把那些必需项叠到真实变体栈上再判定；
                    // xlvlib_variant / xlvlib_series 不覆盖，让 target.test 自己筛选匹配的变体。
                    applyRequirements(input, target);
                    return input;
                },
                target::test,
                input -> {
                    ItemStack out = recipe.assembleWithTarget(input.copy(), access);
                    return out == null || out.isEmpty() ? null : out;
                });

        if (paired.isEmpty()) {
            return Preview.NONE;
        }
        return new Preview(paired.inputs(), paired.outputs());
    }

    /** 目标槽是否用 xlvlib_variant / xlvlib_series 钉死了变体身份。 */
    private static boolean pinsVariant(ItemReq target) {
        CompoundTag required = target.nbt();
        return required != null
                && (required.contains(XlvbVariantNbt.KEY_VARIANT) || required.contains(XlvbVariantNbt.KEY_SERIES));
    }

    /** 把目标槽除变体身份键以外的必需 NBT / 数值下限叠到输入栈上（只为构造真实可达的输入）。 */
    private static void applyRequirements(ItemStack input, ItemReq target) {
        CompoundTag extras = new CompoundTag();
        if (target.nbt() != null) {
            extras = target.nbt().copy();
            extras.remove(XlvbVariantNbt.KEY_VARIANT);
            extras.remove(XlvbVariantNbt.KEY_SERIES);
        }
        Map<String, Integer> mins = target.nbtMin();
        if (mins != null) {
            for (Map.Entry<String, Integer> entry : mins.entrySet()) {
                extras.putInt(entry.getKey(), entry.getValue());
            }
        }
        if (extras.isEmpty()) {
            return;
        }
        CompoundTag toMerge = extras;
        // custom_data 键级合并：保留 ItemVariantStacks 写好的变体键，只叠加目标槽必需项。
        ItemNbtHelper.updateTag(input, custom -> custom.merge(toMerge));
    }

    /** 目标槽输入表与产物格输出表；两者始终等长等序。 */
    public static final class Preview {

        static final Preview NONE = new Preview(List.of(), List.of());

        private final List<ItemStack> inputs;
        private final List<ItemStack> outputs;

        private Preview(List<ItemStack> inputs, List<ItemStack> outputs) {
            this.inputs = List.copyOf(inputs);
            this.outputs = List.copyOf(outputs);
        }

        /** 是否有可用的配对预览；false 时分类保持旧展示路径。 */
        public boolean isPaired() {
            return !inputs.isEmpty() && inputs.size() == outputs.size();
        }

        /** 目标槽要写入的输入栈（顺序固定，长度等于 {@link #outputs()}）。 */
        public List<ItemStack> inputs() {
            return inputs;
        }

        /** 产物格要写入的输出栈（与 {@link #inputs()} 同下标一一对应）。 */
        public List<ItemStack> outputs() {
            return outputs;
        }
    }
}
