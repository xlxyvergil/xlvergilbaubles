package com.xlxyvergil.xlvergilbaubles.util;

import com.xlxyvergil.tcclib.util.ItemNbtHelper;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.registry.XlItems;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;

/**
 * 崩坏结晶的 NBT 契约与素材分组判断（真我 / 黑渊白花两组）。
 *
 * <p><b>语义（沿用旧工程 {@code tcc.util.CollapseCrystalData}）：</b>结晶吸收同类饰品，
 * 每种素材只记录一次；两种素材各需 {@link #REQUIRED_COUNT} 种，集满产出终章饰品。首次成功合成时
 * 结晶会被「锁定」到某一组（{@link #KEY_SELECT_GROUP}），之后只能与同组素材继续合成，
 * 防止两组混记把进度摊薄。</p>
 *
 * <p><b>为什么 NBT 键不带 {@code tcc_} 前缀：</b>旧键名（{@code tcc_recorded_*}）只是为了避开
 * 旧工程其它模组的键冲突；本工程是独立命名空间，且旧结晶物品没有注册项（旧存档里的结晶会直接
 * 消失），不存在需要读旧键的存档，所以按切片规格直接叫 {@code progress_true_self} /
 * {@code progress_heiyuan} / {@code select_group}。</p>
 *
 * <p><b>素材判断为什么只看 item tag、不看变体 NBT：</b>1.20.1 的 {@code ItemStack#is(TagKey)}
 * 只比对物品 id，tag 无法表达「同一宿主的第 3 档变体」。新工程把旧 74 个 id 收拢成 26 个宿主，
 * 所以两个 tag 里写的是<strong>宿主物品 id</strong>：任何一个档位的该宿主物品都算该种素材。
 * 每次仍按物品 id 去重，12 种 = 12 个不同宿主，闭环前提不变。</p>
 */
public final class CollapseCrystalData {

    /** 集满所需的素材种类数（两组各自独立计数）。 */
    public static final int REQUIRED_COUNT = 12;

    /** 真我组已记录素材列表的 NBT 键。 */
    public static final String KEY_PROGRESS_TRUE_SELF = "progress_true_self";
    /** 黑渊白花组已记录素材列表的 NBT 键。 */
    public static final String KEY_PROGRESS_HEIYUAN = "progress_heiyuan";
    /** 结晶锁定的目标组（值为 {@link Group#id()}）；缺省表示尚未锁定。 */
    public static final String KEY_SELECT_GROUP = "select_group";

    /** 真我素材（逐火之蛾 tcc_3rd 的 12 个 3 阶饰品所对应的宿主物品）。 */
    public static final TagKey<Item> TRUE_SELF_MATERIALS =
            TagKey.create(Registries.ITEM, Xlvergilbaubles.id("true_self_materials"));
    /** 黑渊白花素材（神之键 tcc_tdk 的 12 个 3 阶饰品所对应的宿主物品）。 */
    public static final TagKey<Item> HEIYUAN_BAIHUA_MATERIALS =
            TagKey.create(Registries.ITEM, Xlvergilbaubles.id("heiyuan_baihua_materials"));

    private CollapseCrystalData() {
    }

    /**
     * 素材组。tag 与 NBT 键都在枚举上收敛，配方里只出现 {@code Group}，不再出现裸 {@code TagKey}。
     */
    public enum Group {
        /** 逐火之蛾「真我」组，终章物品 = 真我。 */
        TRUE_SELF("true_self"),
        /** 神之键「黑渊白花」组，终章物品 = 黑渊白花。 */
        HEIYUAN("heiyuan");

        private final String id;

        Group(String id) {
            this.id = id;
        }

        /** 写进 {@link #KEY_SELECT_GROUP} 的字符串值。 */
        public String id() {
            return id;
        }

        /** 本组进度列表的 NBT 键。 */
        public String nbtKey() {
            return this == TRUE_SELF ? KEY_PROGRESS_TRUE_SELF : KEY_PROGRESS_HEIYUAN;
        }

        /** 本组进度的语言键（{@code progress_true_self} / {@code progress_heiyuan}）。 */
        public String translationKey() {
            return "tooltip." + Xlvergilbaubles.MODID + ".collapse_crystal.progress_" + id;
        }

        /** 本组素材 tag。 */
        public TagKey<Item> tag() {
            return this == TRUE_SELF ? TRUE_SELF_MATERIALS : HEIYUAN_BAIHUA_MATERIALS;
        }

        /** 从 NBT 值反查组；未知值返回 {@code null}（损坏的 NBT 不当作任何一组）。 */
        @Nullable
        public static Group byId(@Nullable String raw) {
            if (raw == null) {
                return null;
            }
            for (Group group : values()) {
                if (group.id.equals(raw)) {
                    return group;
                }
            }
            return null;
        }
    }

    /** 是不是崩坏结晶本体。 */
    public static boolean isCrystal(ItemStack stack) {
        return !stack.isEmpty() && stack.getItem() == XlItems.COLLAPSE_CRYSTAL.get();
    }

    /** 素材归属的组；不属于任何一组时返回 {@code null}。 */
    @Nullable
    public static Group groupOf(ItemStack stack) {
        if (stack.isEmpty()) {
            return null;
        }
        if (stack.is(TRUE_SELF_MATERIALS)) {
            return Group.TRUE_SELF;
        }
        if (stack.is(HEIYUAN_BAIHUA_MATERIALS)) {
            return Group.HEIYUAN;
        }
        return null;
    }

    /** 该组是否有任何已记录素材（决定 tooltip 是否显示这一行）。 */
    public static boolean hasProgress(ItemStack stack, Group group) {
        return getRecordedCount(stack, group) > 0;
    }

    /** 该组已记录的素材种数。 */
    public static int getRecordedCount(ItemStack stack, Group group) {
        CompoundTag tag = ItemNbtHelper.getTag(stack);
        return tag.getList(group.nbtKey(), Tag.TAG_STRING).size();
    }

    /** 结晶锁定的目标组；{@code null} 表示尚未锁定，可任选一组开始收集。 */
    @Nullable
    public static Group getBoundGroup(ItemStack stack) {
        CompoundTag tag = ItemNbtHelper.getTag(stack);
        if (!tag.contains(KEY_SELECT_GROUP, Tag.TAG_STRING)) {
            return null;
        }
        return Group.byId(tag.getString(KEY_SELECT_GROUP));
    }

    /** 锁定结晶的目标组（首次成功合成时调用）。 */
    public static void bindGroup(ItemStack stack, Group group) {
        ItemNbtHelper.updateTag(stack, tag -> tag.putString(KEY_SELECT_GROUP, group.id()));
    }

    /** 该素材是否已被本组记录过（按物品注册 id 去重）。 */
    public static boolean isRecorded(ItemStack stack, Group group, Item item) {
        CompoundTag tag = ItemNbtHelper.getTag(stack);
        ListTag list = tag.getList(group.nbtKey(), Tag.TAG_STRING);
        String id = itemId(item);
        for (int i = 0; i < list.size(); i++) {
            if (list.getString(i).equals(id)) {
                return true;
            }
        }
        return false;
    }

    /** 把素材记入本组（幂等：同一种只记一次）。 */
    public static void record(ItemStack stack, Group group, Item item) {
        if (isRecorded(stack, group, item)) {
            return;
        }
        String id = itemId(item);
        ItemNbtHelper.updateTag(stack, tag -> {
            // getList 返回的是标签自身持有的 ListTag 实例，就地追加后必须重新 put 回去
            ListTag list = tag.getList(group.nbtKey(), Tag.TAG_STRING);
            list.add(StringTag.valueOf(id));
            tag.put(group.nbtKey(), list);
        });
    }

    /** 物品注册 id 字符串；注册表里查不到时返回 {@code "unknown"}（不让 null 进 NBT）。 */
    public static String itemId(Item item) {
        ResourceLocation name = BuiltInRegistries.ITEM.getKey(item);
        return name != null ? name.toString() : "unknown";
    }
}
