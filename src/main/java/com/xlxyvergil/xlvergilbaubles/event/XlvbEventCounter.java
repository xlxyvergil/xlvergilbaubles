package com.xlxyvergil.xlvergilbaubles.event;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import java.util.function.Predicate;

import javax.annotation.Nullable;

import com.xlxyvergil.tcclib.util.ItemNbtHelper;
import com.xlxyvergil.tcclib.weapon.api.InstalledWeaponMod;
import com.xlxyvergil.tcclib.weapon.api.InstalledWeaponMods;
import com.xlxyvergil.tcclib.weapon.api.WeaponModItem;
import com.xlxyvergil.xlvergilbaubles.items.EventCharm;
import com.xlxyvergil.xlvergilbaubles.items.EventRecordBlank;
import com.xlxyvergil.xlvergilbaubles.variant.XlEventVariantDefinition;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/**
 * 事件改装件计数器。计数不再属于“戴着的护符”，而是属于实际携带的武器里安装的那一枚
 * {@link EventCharm}。所有写入都经 {@link InstalledWeaponMods#update} 受控写回安装件自身 NBT，
 * 与饕餮之锅把击杀记录写在物品自身、下一次读栈时重新计算的模型一致。
 *
 * <p>击杀类事件只读取实际击杀者的主手；非击杀类事件优先读取副手，副手没有对应事件记录时才回退主手。
 * 不扫描背包或其它槽位，计数随改装件卸下/重装保留。</p>
 */
public final class XlvbEventCounter {

    public static final String TAG_EVENT_COUNT = "event_count";
    public static final int MAX_COUNT = 1_000_000;
    /** 同一次重生/维度切换可能连续投递两个事件；同游戏时刻只记一次到访。 */
    private static final Map<UUID, Long> LAST_TRANSITION_TICK = new ConcurrentHashMap<>();

    private XlvbEventCounter() {
    }

    /** 一枚已安装事件改装件的受控写回定位。 */
    public record EventSite(ItemStack weapon, ResourceLocation group, int index,
                            ItemStack mod, ResourceLocation variantId, XlEventVariantDefinition definition) {
        public CompoundTag tag() {
            return ItemNbtHelper.getTag(mod);
        }
    }

    /** 主手或副手武器上安装的事件改装件；所有事件计数共用这一双手入口。 */
    public static List<EventSite> handSites(@Nullable LivingEntity entity) {
        if (entity == null) {
            return List.of();
        }
        List<EventSite> result = new ArrayList<>(sitesOn(entity.getMainHandItem()));
        ItemStack off = entity.getOffhandItem();
        if (off != entity.getMainHandItem() && !off.isEmpty()) {
            result.addAll(sitesOn(off));
        }
        return result;
    }

    /** 兼容旧调用名：只扫描双手，不再读取玩家背包或其它装备槽。 */
    public static List<EventSite> carriedSites(@Nullable LivingEntity entity) {
        return handSites(entity);
    }

    /** 击杀类事件只认主手；其余事件副手优先，副手没有对应记录类型时才读主手。 */
    public static List<EventSite> preferredHandSites(@Nullable LivingEntity entity, @Nullable String eventType) {
        if (entity == null || eventType == null || eventType.isEmpty()) {
            return List.of();
        }
        ItemStack main = entity.getMainHandItem();
        if (isKillEvent(eventType)) {
            return sitesOn(main);
        }
        ItemStack off = entity.getOffhandItem();
        if (off != main) {
            List<EventSite> offSites = sitesOn(off);
            if (containsType(offSites, eventType)) {
                return offSites;
            }
        }
        List<EventSite> mainSites = sitesOn(main);
        return containsType(mainSites, eventType) ? mainSites : List.of();
    }

    private static boolean containsType(List<EventSite> sites, String eventType) {
        for (EventSite site : sites) {
            if (eventType.equals(XlEventVariantDefinition.eventTypeOf(site.variantId()))) {
                return true;
            }
        }
        return false;
    }

    private static boolean isKillEvent(String eventType) {
        return switch (eventType) {
            case "kill", "gunkill", "headshot", "kill_taller", "kill_shorter",
                 "kill_undead", "kill_arthropod", "kill_illager" -> true;
            default -> false;
        };
    }

    /**
     * 指定武器物品栈上已安装的事件改装件。空栈 / 无改装件返回空列表；
     * 返回的 {@code mod} 栈是反序列化副本，写回必须走 {@link #updateSite}。
     */
    public static List<EventSite> sitesOn(@Nullable ItemStack weapon) {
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
            if (def != null && EventRecordBlank.isReady(variantId, def, stack)) {
                result.add(new EventSite(weapon, mod.group(), mod.index(), stack, variantId, def));
            }
        }
        return result;
    }

    public static boolean updateSite(EventSite site, Consumer<CompoundTag> editor) {
        if (site == null || editor == null || !isSameInstalledMod(site)) {
            return false;
        }
        return InstalledWeaponMods.update(site.weapon(), site.group(), site.index(), edited -> {
            ItemNbtHelper.updateTag(edited, editor);
            return edited;
        });
    }

    /**
     * 写回前确认目标武器上同一槽位仍是原来的那枚改装件（物品与变体 id 都没变）。
     * 槽位被换成别的改装件时拒绝写入，避免把旧件的计时/计数余数记到新件上。
     */
    private static boolean isSameInstalledMod(EventSite site) {
        for (InstalledWeaponMod installed : InstalledWeaponMods.installedOn(site.weapon())) {
            if (!installed.group().equals(site.group()) || installed.index() != site.index()) {
                continue;
            }
            ItemStack current = installed.stack();
            return current.getItem() == site.mod().getItem()
                    && site.variantId().equals(variantIdOf(current));
        }
        return false;
    }

    public static void add(@Nullable LivingEntity entity, @Nullable String eventType, int delta) {
        addFiltered(entity, eventType, delta, null);
    }

    /**
     * 只给本次事件实际主体双手武器上的事件改装件计数。条件仍读安装件自己的事件定义/NBT。
     */
    public static void addFiltered(@Nullable LivingEntity entity, @Nullable String eventType, int delta,
                                   @Nullable BiPredicate<XlEventVariantDefinition, CompoundTag> acceptor) {
        addFiltered(entity, eventType, delta, acceptor, null);
    }

    /** 额外用候选物品栈核对本次事件来源，例如枪杀只允许实际持在主手且 gunId 一致的枪。 */
    public static void addFiltered(@Nullable LivingEntity entity, @Nullable String eventType, int delta,
                                   @Nullable BiPredicate<XlEventVariantDefinition, CompoundTag> acceptor,
                                   @Nullable Predicate<net.minecraft.world.item.ItemStack> weaponAcceptor) {
        if (entity == null || eventType == null || eventType.isEmpty() || delta <= 0 || entity.level().isClientSide) {
            return;
        }
        // 击杀只读实际主体主手；非击杀优先副手，没有对应记录时才回退主手。
        List<EventSite> sites = preferredHandSites(entity, eventType);
        for (EventSite site : sites) {
            if (!eventType.equals(XlEventVariantDefinition.eventTypeOf(site.variantId()))) {
                continue;
            }
            if (acceptor != null && !acceptor.test(site.definition(), site.tag())) {
                continue;
            }
            if (weaponAcceptor != null && !weaponAcceptor.test(site.weapon())) {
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
        for (EventSite site : preferredHandSites(player, XlvbEventCurioEvents.EVENT_DIMENSION_VISIT)) {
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
        for (EventSite site : preferredHandSites(player, XlvbEventCurioEvents.EVENT_DIMENSION_VISIT)) {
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
