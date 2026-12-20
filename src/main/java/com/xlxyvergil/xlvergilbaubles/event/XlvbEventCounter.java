package com.xlxyvergil.xlvergilbaubles.event;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiPredicate;
import java.util.function.Consumer;

import javax.annotation.Nullable;

import com.xlxyvergil.tcclib.util.ItemNbtHelper;
import com.xlxyvergil.tcclib.weapon.api.InstalledWeaponMod;
import com.xlxyvergil.tcclib.weapon.api.InstalledWeaponMods;
import com.xlxyvergil.tcclib.weapon.api.WeaponModItem;
import com.xlxyvergil.xlvergilbaubles.items.EventCharm;
import com.xlxyvergil.xlvergilbaubles.variant.XlEventVariantDefinition;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * 事件改装件计数器。计数不再属于“戴着的护符”，而是属于实际携带的武器里安装的那一枚
 * {@link EventCharm}。所有写入都经 {@link InstalledWeaponMods#update} 受控写回安装件自身 NBT，
 * 与饕餮之锅把击杀记录写在物品自身、下一次读栈时重新计算的模型一致。
 *
 * <p>战斗类（枪杀/爆头/击杀）只记到主手武器；探索/生活/时长类扫描玩家携带的武器
 * （背包 + 副手）。计数随改装件卸下/重装保留，不写玩家实体属性。</p>
 */
public final class XlvbEventCounter {

    public static final String TAG_EVENT_COUNT = "event_count";
    public static final int MAX_COUNT = 1_000_000;
    /** 同一次重生/维度切换可能连续投递两个事件；同游戏时刻只记一次到访。 */
    private static final Map<UUID, Long> LAST_TRANSITION_TICK = new ConcurrentHashMap<>();

    private static final Set<String> COMBAT_EVENTS = Set.of(
            XlvbEventCurioEvents.EVENT_GUNKILL,
            XlvbEventCurioEvents.EVENT_HEADSHOT,
            XlvbEventCurioEvents.EVENT_KILL,
            XlvbEventCurioEvents.EVENT_KILL_UNDEAD,
            XlvbEventCurioEvents.EVENT_KILL_ARTHROPOD,
            XlvbEventCurioEvents.EVENT_KILL_ILLAGER,
            XlvbEventCurioEvents.EVENT_KILL_TALLER,
            XlvbEventCurioEvents.EVENT_KILL_SHORTER);

    private XlvbEventCounter() {
    }

    /** 一枚已安装事件改装件的受控写回定位。 */
    public record EventSite(ItemStack weapon, ResourceLocation group, int index,
                            ItemStack mod, ResourceLocation variantId, XlEventVariantDefinition definition) {
        public CompoundTag tag() {
            return ItemNbtHelper.getTag(mod);
        }
    }

    /** 玩家主手武器上安装的事件改装件（战斗计数只认这一把）。 */
    public static List<EventSite> mainhandSites(@Nullable LivingEntity entity) {
        if (entity == null) {
            return List.of();
        }
        return sitesOn(entity.getMainHandItem());
    }

    /** 玩家携带的所有武器上的事件改装件（背包主槽 + 副手）。 */
    public static List<EventSite> carriedSites(@Nullable LivingEntity entity) {
        if (entity == null) {
            return List.of();
        }
        List<EventSite> result = new ArrayList<>();
        if (entity instanceof Player player) {
            for (ItemStack weapon : player.getInventory().items) {
                result.addAll(sitesOn(weapon));
            }
            for (ItemStack weapon : player.getInventory().offhand) {
                result.addAll(sitesOn(weapon));
            }
            return result;
        }
        // 非玩家生物（例如女仆）：只读其实际装备/手持槽，不涉及主人背包。
        for (ItemStack weapon : entity.getAllSlots()) {
            result.addAll(sitesOn(weapon));
        }
        return result;
    }

    private static List<EventSite> sitesOn(@Nullable ItemStack weapon) {
        if (weapon == null || weapon.isEmpty()) {
            return List.of();
        }
        List<InstalledWeaponMod> installed = InstalledWeaponMods.installedOn(weapon);
        if (installed.isEmpty()) {
            return List.of();
        }
        List<EventSite> result = new ArrayList<>();
        for (InstalledWeaponMod mod : installed) {
            ItemStack stack = mod.stack();
            if (!(stack.getItem() instanceof EventCharm)) {
                continue;
            }
            ResourceLocation variantId = variantIdOf(stack);
            if (variantId == null) {
                continue;
            }
            XlEventVariantDefinition def = XlEventVariantDefinition.of(variantId);
            if (def != null) {
                result.add(new EventSite(weapon, mod.group(), mod.index(), stack, variantId, def));
            }
        }
        return result;
    }

    public static boolean updateSite(EventSite site, Consumer<CompoundTag> editor) {
        if (site == null || editor == null) {
            return false;
        }
        return InstalledWeaponMods.update(site.weapon(), site.group(), site.index(), edited -> {
            ItemNbtHelper.updateTag(edited, editor);
            return edited;
        });
    }

    public static void add(@Nullable LivingEntity entity, @Nullable String eventType, int delta) {
        addFiltered(entity, eventType, delta, null);
    }

    /**
     * 只给本次事件实际归属的武器上的事件改装件计数。gunkill/headshot/kill* 只看主手武器；
     * 其它事件看玩家携带的全部武器。条件仍读安装件自己的事件定义/NBT。
     */
    public static void addFiltered(@Nullable LivingEntity entity, @Nullable String eventType, int delta,
                                   @Nullable BiPredicate<XlEventVariantDefinition, CompoundTag> acceptor) {
        if (entity == null || eventType == null || eventType.isEmpty() || delta <= 0 || entity.level().isClientSide) {
            return;
        }
        // 战斗事件只看实际造成击杀的生物主手武器；不经主人/坐骑/宠物归属换算。
        List<EventSite> sites = COMBAT_EVENTS.contains(eventType) ? mainhandSites(entity) : carriedSites(entity);
        for (EventSite site : sites) {
            if (!eventType.equals(XlEventVariantDefinition.eventTypeOf(site.variantId()))) {
                continue;
            }
            if (acceptor != null && !acceptor.test(site.definition(), site.tag())) {
                continue;
            }
            addToSite(site, delta);
        }
    }

    public static boolean addToSite(EventSite site, int delta) {
        if (site == null || delta <= 0) {
            return false;
        }
        int current = Math.max(0, site.tag().getInt(TAG_EVENT_COUNT));
        if (current >= MAX_COUNT) {
            return false;
        }
        int next = (int) Math.min((long) MAX_COUNT, (long) current + delta);
        if (next <= current) {
            return false;
        }
        return updateSite(site, tag -> tag.putInt(TAG_EVENT_COUNT, next));
    }

    /**
     * 维度到访：给携带的 dimension_visit 改装件写“最后到访的维度”（兼容旧配方 NBT 匹配）。
     * 具体维度限定读安装件自身条件；不满足限定维度的改装件不被覆盖。
     */
    public static void recordDimension(@Nullable ServerPlayer player) {
        if (player == null || player.level().isClientSide) {
            return;
        }
        String dimension = player.level().dimension().location().toString();
        for (EventSite site : carriedSites(player)) {
            if (!XlvbEventCurioEvents.EVENT_DIMENSION_VISIT.equals(XlEventVariantDefinition.eventTypeOf(site.variantId()))) {
                continue;
            }
            ResourceLocation required = site.definition().effectiveCondition(site.tag()).dimension();
            if (required != null && !required.toString().equals(dimension)) {
                continue;
            }
            if (dimension.equals(site.tag().getString(EventCharm.TAG_DIMENSION))) {
                continue;
            }
            updateSite(site, tag -> tag.putString(EventCharm.TAG_DIMENSION, dimension));
        }
    }

    /** 玩家重生或切换维度：符合条件的 dimension_visit 改装件计一次访问并刷新最后到访维度。 */
    public static void recordTransition(@Nullable ServerPlayer player) {
        if (player == null || player.level().isClientSide) {
            return;
        }
        long now = player.level().getGameTime();
        Long previous = LAST_TRANSITION_TICK.put(player.getUUID(), now);
        if (previous != null && previous == now) {
            return;
        }
        recordDimension(player);
        String current = player.level().dimension().location().toString();
        for (EventSite site : carriedSites(player)) {
            if (!XlvbEventCurioEvents.EVENT_DIMENSION_VISIT.equals(XlEventVariantDefinition.eventTypeOf(site.variantId()))) {
                continue;
            }
            ResourceLocation required = site.definition().effectiveCondition(site.tag()).dimension();
            if (required != null && !required.toString().equals(current)) {
                continue;
            }
            addToSite(site, 1);
        }
    }

    public static int count(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return 0;
        }
        return Math.max(0, ItemNbtHelper.getTag(stack).getInt(TAG_EVENT_COUNT));
    }

    @Nullable
    public static ResourceLocation variantIdOf(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty() || !(stack.getItem() instanceof WeaponModItem)) {
            return null;
        }
        var def = WeaponModItem.definitionOf(stack);
        return def == null ? null : def.id();
    }
}
