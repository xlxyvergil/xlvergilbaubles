package com.xlxyvergil.xlvergilbaubles.altar;

import com.google.gson.JsonObject;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/**
 * 一条材料/目标物的要求：<b>指定物品 + 指定 NBT 子集</b>。
 *
 * <p>为什么不用原版 {@code Ingredient}：T1/T2/T3 是同一个物品 id，靠 {@code tcc_variant}
 * 区分。原版 {@code forge:nbt} 走 {@code NbtUtils.compareNbt(required, actual, true)}，
 * 那个 {@code true} 是 Fuzzy 模式，<b>先比键的数量</b>，数量不等直接 false。饰品一旦绑定，
 * 根标签多出 {@code IsBound} / {@code BoundPlayer} / {@code BoundPlayerName} 三个键，
 * 配方里的单键 NBT 立刻失效，表现为「没绑定的能匹配、绑定后就不认了」。</p>
 *
 * <p>这里改成<b>子集匹配</b>：配方要求的每个键都必须存在且值相等，多余键不管。绑定与否、
 * 有没有附魔、带不带计数，都不影响身份判定。</p>
 *
 * <p>JSON 三种写法：</p>
 * <pre>
 *   "minecraft:diamond"                                    // 只要求物品
 *   {"item": "minecraft:diamond"}                          // 同上
 *   {"item": "xlvergilbaubles:kalpas", "nbt": "{tcc_variant:\"kalpas\"}"}
 * </pre>
 */
public record ItemReq(Item item, @Nullable CompoundTag nbt) {

    /**
     * 需要「忽略命名空间」比较的键：变体 id 与系列 id。
     *
     * <p><b>为什么必须特殊对待</b>：配方 JSON 里写的是裸路径 {@code aomie}，而
     * {@code VariantStacks.of(host, definition.id().toString())} 写进 NBT 的是全 id
     * {@code xlvergilbaubles:aomie}。{@code StringTag.equals} 逐字符比较，两者永远不等 ——
     * 表现为「物品 id 完全正确、配方却一个都不匹配」。</p>
     */
    private static final java.util.Set<String> VARIANT_KEYS =
            java.util.Set.of("tcc_variant", "tcc_series");

    /**
     * 两个变体 id 是否指向同一变体：裸路径按本模组命名空间补全后再比。
     */
    private static boolean variantIdEquals(Tag want, Tag have) {
        if (!(want instanceof net.minecraft.nbt.StringTag w)
                || !(have instanceof net.minecraft.nbt.StringTag h)) {
            return want.equals(have);
        }
        return qualifyVariantId(w.getAsString()).equals(qualifyVariantId(h.getAsString()));
    }

    private static String qualifyVariantId(String id) {
        return id.indexOf(':') >= 0 ? id : com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles.MODID + ":" + id;
    }

    /**
     * 造一个示例 stack：物品 + 配方要求的 NBT。
     *
     * <p>JEI 显示用：原版 {@code Ingredient} 表达不了 NBT 子集匹配，只能塞一个带完整 NBT 的
     * 示例栈；玩家从 JEI 拖出来的就是这个带变体的 stack，能直接放进祭坛。</p>
     */
    public ItemStack exampleStack() {
        ItemStack stack = new ItemStack(item);
        if (nbt != null && !nbt.isEmpty()) {
            stack.setTag(nbt.copy());
        }
        return stack;
    }
    public boolean test(ItemStack stack) {
        if (stack.isEmpty() || !stack.is(item)) {
            return false;
        }
        if (nbt == null || nbt.isEmpty()) {
            return true;
        }
        return nbtSubset(stack.getTag(), nbt);
    }

    /**
     * {@code required} 是 {@code actual} 的子集吗。
     *
     * <p>CompoundTag 逐键递归，ListTag 按长度 + 逐元素比较，其余类型直接 {@code equals}；
     * 不比对类型名，{@code Tag.equals} 已包含类型判断。</p>
     */
    public static boolean nbtSubset(@Nullable CompoundTag actual, CompoundTag required) {
        if (required.isEmpty()) {
            return true;
        }
        if (actual == null) {
            return false;
        }
        for (String key : required.getAllKeys()) {
            Tag want = required.get(key);
            Tag have = actual.get(key);
            if (have == null) {
                return false;
            }
            if (want instanceof CompoundTag wantCompound) {
                if (!(have instanceof CompoundTag haveCompound)
                        || !nbtSubset(haveCompound, wantCompound)) {
                    return false;
                }
            } else if (want instanceof ListTag wantList) {
                if (!(have instanceof ListTag haveList) || !listEquals(haveList, wantList)) {
                    return false;
                }
            } else if (VARIANT_KEYS.contains(key)) {
                // 变体 id 允许裸路径与全 id 两种写法：aomie == xlvergilbaubles:aomie。
                // 数据包里写的是裸路径，而栈上的 NBT 可能是全 id，逐字符比较会漏配。
                if (!variantIdEquals(want, have)) {
                    return false;
                }
            } else if (!want.equals(have)) {
                return false;
            }
        }
        return true;
    }

    private static boolean listEquals(ListTag a, ListTag b) {
        if (a.size() != b.size()) {
            return false;
        }
        for (int i = 0; i < a.size(); i++) {
            Tag x = a.get(i);
            Tag y = b.get(i);
            if (x instanceof CompoundTag xc && y instanceof CompoundTag yc) {
                if (!nbtSubset(xc, yc)) {
                    return false;
                }
            } else if (!x.equals(y)) {
                return false;
            }
        }
        return true;
    }

    // ---------------------------------------------------------------- 序列化

    public static ItemReq fromJson(com.google.gson.JsonElement element) {
        if (element.isJsonPrimitive()) {
            return ofItem(element.getAsString(), null);
        }
        JsonObject json = element.getAsJsonObject();
        String id = GsonHelper.getAsString(json, "item");
        CompoundTag tag = json.has("nbt") ? parseSnbt(GsonHelper.getAsString(json, "nbt"), id) : null;
        return ofItem(id, tag);
    }

    private static ItemReq ofItem(String id, @Nullable CompoundTag tag) {
        ResourceLocation key = ResourceLocation.tryParse(id);
        Item item = key == null ? null : ForgeRegistries.ITEMS.getValue(key);
        if (item == null) {
            throw new IllegalArgumentException("祭坛配方引用了未注册物品: " + id);
        }
        return new ItemReq(item, tag);
    }

    private static CompoundTag parseSnbt(String snbt, String owner) {
        try {
            return TagParser.parseTag(snbt);
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
            throw new IllegalArgumentException("祭坛配方的 nbt 写法有误（" + owner + "）: " + snbt, e);
        }
    }

    public void toNetwork(FriendlyByteBuf buf) {
        buf.writeResourceLocation(ForgeRegistries.ITEMS.getKey(item));
        buf.writeBoolean(nbt != null);
        if (nbt != null) {
            buf.writeNbt(nbt);
        }
    }

    public static ItemReq fromNetwork(FriendlyByteBuf buf) {
        Item item = ForgeRegistries.ITEMS.getValue(buf.readResourceLocation());
        CompoundTag tag = buf.readBoolean() ? buf.readNbt() : null;
        if (item == null) {
            throw new IllegalStateException("祭坛配方同步时收到未注册物品");
        }
        return new ItemReq(item, tag);
    }
}
