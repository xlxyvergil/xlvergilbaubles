package com.xlxyvergil.xlvergilbaubles.client.jei;

import net.minecraft.core.Holder;
import net.neoforged.neoforge.common.NeoForge;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.xlxyvergil.tcclib.client.VariantSubtypeInterpreter;
import com.xlxyvergil.tcclib.variant.VariantNbt;
import com.xlxyvergil.tcclib.variant.VariantStacks;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.registry.XlItems;
import com.xlxyvergil.xlvergilbaubles.util.CollapseCrystalData;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.registration.ISubtypeRegistration;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.neoforged.neoforgespi.locating.IModFile;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.registries.DeferredHolder;

import javax.annotation.Nullable;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * 本模组自己的 JEI 插件（每个模组一份，不跨模组共用）。
 *
 * <p><b>只注册展示类配方：</b>崩坏结晶合成是 {@code CustomRecipe}，它的输入组合有 2^24 种，
 * 不可能穷举成 JEI 配方；旧工程的做法就是把「结晶 + 该组 12 种素材 → 终章」摆出来给玩家看，
 * 这里照旧，两条展示配方（真我组 / 黑渊组）。</p>
 *
 * <p><b>子类型解释器：</b>26 个宿主物品共用 id、靠 NBT 变体区分，不注册解释器时 JEI 会按
 * 「物品 + 全量 NBT」当子类型，同一变体换个附魔就成另一个条目。共用库的
 * {@link VariantSubtypeInterpreter} 把子类型收敛成变体 id；结晶则按锁定组 + 记录数区分。</p>
 *
 * <p><b>素材列表为什么直接读 classpath 的 tag JSON：</b>JEI 在 {@code registerRecipes} 阶段注册条目，
 * 此时客户端 tag 绑定可能还没做完（尤其 {@code /reload} 后的第一帧），走
 * {@code stack.is(tag)} 会拿到空表。旧工程注释里写明了这个坑，这里沿用同一套读法。</p>
 */
@JeiPlugin
public final class XlvbJeiPlugin implements IModPlugin {

    /** 空白之键：没有变体定义（不写 {@code curio_variants/}），注册它的子类型解释器只会得到 NONE，纯为成组。 */
    private static final ResourceLocation KONGBAI_ZHIJIAN = Xlvergilbaubles.id("kongbai_zhijian");

    /** 1.20.1 的数据包目录是 {@code tags/items}；保留 {@code tags/item} 回退以便将来升 1.21 不用改。 */
    private static final String[] TRUE_SELF_TAG_PATHS = {
            "data/xlvergilbaubles/tags/items/true_self_materials.json",
            "data/xlvergilbaubles/tags/item/true_self_materials.json"
    };
    private static final String[] HEIYUAN_TAG_PATHS = {
            "data/xlvergilbaubles/tags/items/heiyuan_baihua_materials.json",
            "data/xlvergilbaubles/tags/item/heiyuan_baihua_materials.json"
    };

    /** 变体定义目录：和素材 tag 同源，一样直接读模组文件，不看客户端定义表同步到没到。 */
    private static final String VARIANT_DIR = "data/xlvergilbaubles/curio_variants";

    /** 素材展示的那一档：{@code modelPredicateValue} = 3（3 阶 / special，每个宿主唯一一份）。 */
    private static final double MATERIAL_TIER_PREDICATE = 3.0D;

    /** 宿主物品 id → 该宿主的最高档变体 NBT；{@code null} 表示还没算过。 */
    @Nullable
    private static Map<String, VariantNbt> topTierVariants;

    @Override
    public ResourceLocation getPluginUid() {
        return Xlvergilbaubles.id("jei");
    }

    @Override
    public void registerItemSubtypes(ISubtypeRegistration registration) {
        // 26 个宿主物品：保留未注册的变体条目（无 NBT 的宿主物品仍然可搜）
        for (DeferredHolder<Item, Item> host : XlItems.orderedHosts()) {
            VariantSubtypeInterpreter.register(registration, host.get());
        }
        // 空白之键已注册（tcc_kb 唯一占用者），但它没有变体定义，解释器只会返 NONE
        BuiltInRegistries.ITEM.getOptional(KONGBAI_ZHIJIAN)
                .ifPresent(item -> VariantSubtypeInterpreter.register(registration, item));
        // 崩坏结晶：按锁定组 + 记录数区分（专用解释器，不能用变体解释器——结晶没有变体定义）
        registration.registerSubtypeInterpreter(XlItems.COLLAPSE_CRYSTAL.get(),
                CollapseCrystalSubtypeInterpreter.INSTANCE);
    }

    @Override
    public void registerCategories(IRecipeCategoryRegistration registration) {
        registration.addRecipeCategories(
                new CollapseCrystalRecipeCategory(registration.getJeiHelpers().getGuiHelper()),
                new EvolutionRecipeCategory(registration.getJeiHelpers().getGuiHelper()));
    }

    @Override
    public void registerRecipes(IRecipeRegistration registration) {
        // 展示配方要读变体定义（终章 stack），世界还没建好时定义一定没同步到位
        Level level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        registration.addRecipes(CollapseCrystalRecipeCategory.TYPE, buildCollapseRecipes());
        registration.addRecipes(EvolutionRecipeCategory.TYPE, evolutionRecipes());
    }

    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        // 合成在工作台里做，但玩家关心的是「这物品能拿去合什么」，催化剂用结晶本身
        registration.addRecipeCatalyst(new ItemStack(XlItems.COLLAPSE_CRYSTAL.get()),
                CollapseCrystalRecipeCategory.TYPE);
        // 进化在铁砧里做：铁砧作催化剂，搜「铁砧」就能找到进化路径类别
        registration.addRecipeCatalyst(new ItemStack(Items.ANVIL), EvolutionRecipeCategory.TYPE);
    }

    /**
     * 进化路径展示配方：合并后的 {@code achievement_definitions.json} 里每条 {@code reward.type = evolve}
     * 一条（带成就 id），每条 {@code linkedEvolves} 联动再一条（无独立成就），共 48 条。
     *
     * <p>解析与「变体 id → 宿主物品」的反查都在 {@link EvolutionRecipeSource} 里：优先用服务端下发的
     * 只读快照，未同步时退回 jar 内种子。</p>
     */
    private static List<EvolutionRecipe> evolutionRecipes() {
        return EvolutionRecipeSource.build();
    }

    /** 两条展示配方：真我组 → 真我，黑渊组 → 黑渊白花。终章变体解析失败就跳过该条并在日志里点名。 */
    private static List<CollapseCrystalRecipe> buildCollapseRecipes() {
        List<CollapseCrystalRecipe> recipes = new ArrayList<>(2);
        addIfValid(recipes, "zhen_wo", TRUE_SELF_TAG_PATHS, XlItems.ZHEN_WO.get());
        addIfValid(recipes, "heiyuan_baihua", HEIYUAN_TAG_PATHS, XlItems.HEIYUAN_BAIHUA.get());
        return recipes;
    }

    private static void addIfValid(List<CollapseCrystalRecipe> recipes, String variantPath,
                                   String[] tagPaths, Item host) {
        ItemStack output = VariantStacks.of(host, Xlvergilbaubles.id(variantPath).toString());
        if (output.isEmpty()) {
            Xlvergilbaubles.LOGGER.debug("JEI：终章变体 {} 尚未同步，跳过该展示配方", variantPath);
            return;
        }
        List<ItemStack> materials = readMaterials(tagPaths);
        if (materials.isEmpty()) {
            Xlvergilbaubles.LOGGER.debug("JEI：{} 的素材 tag 读不到条目，跳过该展示配方", variantPath);
            return;
        }
        if (materials.size() != CollapseCrystalData.REQUIRED_COUNT) {
            // 素材只写 3 阶、查不到就略过，所以这里点名到具体缺口，别让残缺配方静默上线
            Xlvergilbaubles.LOGGER.warn("JEI：{} 的素材只凑到 {}/{} 种 3 阶变体",
                    variantPath, materials.size(), CollapseCrystalData.REQUIRED_COUNT);
        }
        recipes.add(new CollapseCrystalRecipe(new ItemStack(XlItems.COLLAPSE_CRYSTAL.get()),
                materials, output));
    }

    /**
     * 读模组自带的 tag JSON 并按 id 解析成物品栈（不依赖客户端 tag 绑定是否已完成）。
     *
     * @param resourcePaths 依次尝试的 classpath 路径
     * @return 解析成功且已注册的物品栈；全部路径都读不到时返回空表（不是 {@code null}）
     */
    private static List<ItemStack> readMaterials(String... resourcePaths) {
        for (String path : resourcePaths) {
            InputStream stream = XlvbJeiPlugin.class.getResourceAsStream("/" + path);
            if (stream == null) {
                continue;
            }
            try (InputStream input = stream) {
                JsonElement root = JsonParser.parseReader(
                        new InputStreamReader(input, StandardCharsets.UTF_8));
                if (!root.isJsonObject()) {
                    Xlvergilbaubles.LOGGER.debug("JEI：素材表 {} 不是 JSON 对象", path);
                    continue;
                }
                JsonElement values = root.getAsJsonObject().get("values");
                if (values == null || !values.isJsonArray()) {
                    Xlvergilbaubles.LOGGER.debug("JEI：素材表 {} 没有 values 数组", path);
                    continue;
                }
                List<ItemStack> stacks = new ArrayList<>();
                for (JsonElement value : values.getAsJsonArray()) {
                    String id = materialId(value);
                    // tag 引用（"#..."）不展开：本模组的两份素材表都是扁平物品 id
                    if (id == null || id.startsWith("#")) {
                        Xlvergilbaubles.LOGGER.debug("JEI：跳过不支持的 tag 条目 {}（{}）", value, path);
                        continue;
                    }
                    ResourceLocation location = ResourceLocation.tryParse(id);
                    if (location == null) {
                        Xlvergilbaubles.LOGGER.debug("JEI：素材 id 非法 {}（{}）", id, path);
                        continue;
                    }
                    Optional<Item> item = BuiltInRegistries.ITEM.getOptional(location);
                    if (item.isEmpty()) {
                        Xlvergilbaubles.LOGGER.debug("JEI：素材 id 无注册项 {}（{}）", id, path);
                        continue;
                    }
                    ItemStack stack = new ItemStack(item.get());
                    // 素材表里是宿主物品 id，但结晶要的素材一律是「3 阶」饰品（见 CollapseCrystalData 的 tag 注释），
                    // 写成宿主 id 只会得到 1 阶模型，所以必须写 3 阶变体的 id。
                    // 变体 id 照样从模组文件里查（{@link #topTierVariants()}），不依赖客户端定义表是否已同步。
                    VariantNbt variant = topTierVariants().get(location.toString());
                    if (variant == null) {
                        // 只写 3 阶：查不到就是数据缺失，不回退到基础变体（那会画成 1 阶模型，等于显示错素材）
                        Xlvergilbaubles.LOGGER.warn("JEI：素材 {} 找不到 3 阶变体，已从展示配方中略过", id);
                        continue;
                    }
                    variant.write(stack);
                    stacks.add(stack);
                }
                if (!stacks.isEmpty()) {
                    return stacks;
                }
            } catch (Exception exception) {
                Xlvergilbaubles.LOGGER.debug("JEI：读取素材表 {} 失败", path, exception);
            }
        }
        return List.of();
    }

    /**
     * 扫 {@code data/xlvergilbaubles/curio_variants} 建立「宿主物品 id → 最高档变体」的映射。
     *
     * <p><b>为什么不查 {@code VariantDatapackSource}：</b>JEI 在 {@code registerRecipes} 阶段注册条目，
     * 那时客户端定义表可能还没同步（同素材 tag 的坑），查表会把整条配方跳过。这里走模组自带文件，
     * 结果与同步时序无关，也与 tag 的读法一致。</p>
     *
     * <p><b>为什么是 {@code modelPredicateValue = 3}：</b>每个宿主恰好有 3 档变体，谓词 1/2/3 各一份；
     * 结晶的两张素材表要的都是 3 阶（{@code special} 档在数据里也占谓词 3），所以取谓词最大的那份。
     * 素材必须拿到 3 阶，<b>没有基础变体回退</b>。</p>
     *
     * @return 宿主物品 id → 3 阶变体 NBT；模组文件读不到时返回空表（不是 {@code null}）
     */
    private static Map<String, VariantNbt> topTierVariants() {
        if (topTierVariants != null) {
            return topTierVariants;
        }
        Map<String, VariantNbt> variants = new HashMap<>();
        IModFile modFile = ModList.get().getModFileById(Xlvergilbaubles.MODID).getFile();
        Path directory = modFile.findResource(VARIANT_DIR);
        try (Stream<Path> files = Files.walk(directory)) {
            for (Path file : files.toList()) {
                if (!file.getFileName().toString().endsWith(".json")) {
                    continue;
                }
                // 单份定义出错只跳过这一份，不让整张映射表作废
                try {
                    JsonElement root = JsonParser.parseString(
                            Files.readString(file, StandardCharsets.UTF_8));
                    if (!root.isJsonObject()) {
                        continue;
                    }
                    JsonObject definition = root.getAsJsonObject();
                    JsonElement predicate = definition.get("modelPredicateValue");
                    JsonElement icon = definition.get("icon");
                    if (predicate == null || !predicate.isJsonPrimitive()
                            || !predicate.getAsJsonPrimitive().isNumber()
                            || icon == null || !icon.isJsonPrimitive()
                            || predicate.getAsDouble() < MATERIAL_TIER_PREDICATE) {
                        continue;
                    }
                    String hostId = icon.getAsString();
                    if (!hostId.contains(":")) {
                        hostId = Xlvergilbaubles.MODID + ":" + hostId;
                    }
                    JsonElement series = definition.get("series");
                    ResourceLocation variantId = Xlvergilbaubles.id(
                            file.getFileName().toString().replace(".json", ""));
                    variants.put(hostId, new VariantNbt(variantId.toString(),
                            series == null ? null : series.getAsString()));
                } catch (Exception exception) {
                    Xlvergilbaubles.LOGGER.debug("JEI：变体定义 {} 解析失败，已跳过", file, exception);
                }
            }
        } catch (Exception exception) {
            Xlvergilbaubles.LOGGER.debug("JEI：读取变体定义目录失败，素材将退回基础变体", exception);
        }
        topTierVariants = variants;
        return variants;
    }

    @Nullable
    private static String materialId(JsonElement value) {
        if (value.isJsonPrimitive()) {
            return value.getAsString();
        }
        if (value.isJsonObject()) {
            JsonObject object = value.getAsJsonObject();
            JsonElement id = object.get("id");
            return id == null ? null : id.getAsString();
        }
        return null;
    }
}
