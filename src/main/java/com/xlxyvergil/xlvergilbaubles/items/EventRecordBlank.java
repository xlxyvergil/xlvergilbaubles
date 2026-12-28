package com.xlxyvergil.xlvergilbaubles.items;

import com.xlxyvergil.xlvlib.util.ItemNbtHelper;
import com.xlxyvergil.xlvergilbaubles.variant.XlEventVariantDefinition;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** 事件记录的安装规则查询。可安装标记与安装条件都来自物品自身 NBT。 */
public final class EventRecordBlank extends Item {
    public static final String TAG_INSTALL = "event_install";
    private static final Set<String> GUN_TYPES = Set.of("pistol", "rifle", "dmr", "smg", "rpg", "mg", "sniper", "shotgun");

    public record InstallRule(String weapon, List<String> gunTypes) {
        public InstallRule {
            gunTypes = List.copyOf(gunTypes);
        }
    }

    public EventRecordBlank(Properties properties) {
        super(properties);
    }

    /** 是否带可安装标记；主条件记录与空白刻印不带此标记。 */
    public static boolean isInscribed(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        CompoundTag tag = ItemNbtHelper.getTag(stack);
        return tag != null && tag.getBoolean(EventCharm.TAG_INSCRIBED);
    }

    @Nullable
    public static InstallRule installRule(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        CompoundTag tag = ItemNbtHelper.getTag(stack);
        if (tag == null || !tag.contains(TAG_INSTALL, Tag.TAG_COMPOUND)) {
            return null;
        }
        CompoundTag install = tag.getCompound(TAG_INSTALL);
        String weapon = install.getString("weapon");
        if (!weapon.equals("any") && !weapon.equals("melee") && !weapon.equals("gun")) {
            return null;
        }
        List<String> guns = new ArrayList<>();
        if (install.contains("gunTypes")) {
            if (!weapon.equals("gun") || !install.contains("gunTypes", Tag.TAG_LIST)) {
                return null;
            }
            for (String type : install.getList("gunTypes", Tag.TAG_STRING).copy().stream()
                    .map(Tag::getAsString).toList()) {
                if (!GUN_TYPES.contains(type)) {
                    return null;
                }
                guns.add(type);
            }
            if (guns.isEmpty()) {
                return null;
            }
        }
        return new InstallRule(weapon, guns);
    }

    /** 可安装、可计数：必须带可安装标记和合法的安装条件声明。 */
    public static boolean isReady(ResourceLocation variant, XlEventVariantDefinition definition, ItemStack stack) {
        return variant != null && definition != null && stack != null && !stack.isEmpty()
                && isInscribed(stack) && installRule(stack) != null;
    }
}
