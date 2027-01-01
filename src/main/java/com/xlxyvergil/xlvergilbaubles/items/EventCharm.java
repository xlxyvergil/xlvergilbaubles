package com.xlxyvergil.xlvergilbaubles.items;

import java.util.List;

import javax.annotation.Nullable;

import com.xlxyvergil.xlvlib.util.ItemNbtHelper;
import com.xlxyvergil.xlvlib.variant.plain.ItemVariantDefinition;
import com.xlxyvergil.xlvlib.weapon.api.VariantBehavior;
import com.xlxyvergil.xlvlib.weapon.api.WeaponModItem;
import com.xlxyvergil.xlvergilbaubles.event.XlvbEventHandlers;
import com.xlxyvergil.xlvergilbaubles.variant.XlEventCondition;
import com.xlxyvergil.xlvergilbaubles.variant.XlEventVariantDefinition;

import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * 事件改装件行为：承载 62 个事件变体（{@code event_breed} … {@code event_trade}）的游戏逻辑。
 *
 * <p>宿主物品是 {@code xlvergilbaubles:event_record} 通用 {@link WeaponModItem} 载体；
 * 具体是哪一个事件变体由栈上的变体 NBT 决定，计数写在根 tag 的 {@code event_count} 上。</p>
 *
 * <p><b>本类实现 {@link VariantBehavior} 而不是继承 {@link XlBoundModItem}</b>：
 * 事件改装件是商店货，玩家之间必须能自由交易/搬运，任何「装备即写 BoundPlayer」的逻辑
 * 都不该作用在它身上。绑定基类面向逐火之蛾 / 神之键系列行为，事件行为不继承它，
 * 由 {@code XlvbBehaviors} 按变体 id 注册为独立行为对象 —— 少一层需要维护的空实现。</p>
 */
public class EventCharm implements VariantBehavior {

    /** 栈根 tag 上的事件计数键。 */
    public static final String TAG_EVENT_COUNT = "event_count";

    /** 可安装标记（位于 eventCond 内，沿用祭坛原有 NBT 拷贝）：由刻印配方或商店 JSON 指定写入。 */
    public static final String TAG_INSCRIBED = "event_inscribed";

    /**
     * 「限定…」这几行的颜色：红色。
     *
     * <p>原来用 {@code DARK_GRAY}，在暗色 tooltip 背景上几乎看不清，玩家反馈「太暗」。
     * 条件行是这枚改装件最重要的信息（它决定计数在什么条件下才涨），单独用一个常量
     * 便于以后统一调整。</p>
     */
    private static final ChatFormatting COND_STYLE = ChatFormatting.RED;

    /** 维度到访类变体专用：最后一次装配时所在的维度 id。 */
    public static final String TAG_DIMENSION = "dimension";

    /** 62 个事件变体共用的武器改装宿主；事件改装件不绑定玩家，可自由交易。 */
    public static final String[] EVENT_VARIANT_IDS = new String[]{
            "event_breed",
            "event_craft",
            "event_dimension_visit",
            "event_dimension_visit_the_end",
            "event_dimension_visit_the_nether",
            "event_fish_eaten",
            "event_fishing",
            "event_gunkill",
            "event_gunkill_dmr",
            "event_gunkill_heavy_dragon",
            "event_gunkill_heavy_wither",
            "event_gunkill_mg",
            "event_gunkill_overworld_pistol",
            "event_gunkill_overworld_shotgun",
            "event_gunkill_overworld_sniper",
            "event_gunkill_pistol",
            "event_gunkill_pistol_dragon",
            "event_gunkill_pistol_dragon_high",
            "event_gunkill_pistol_wither_skeleton",
            "event_gunkill_rifle",
            "event_gunkill_rifle_undead",
            "event_gunkill_rifle_wither",
            "event_gunkill_rpg",
            "event_gunkill_shotgun",
            "event_gunkill_shotgun_dragon",
            "event_gunkill_smg",
            "event_gunkill_sniper",
            "event_gunkill_sniper_dragon",
            "event_gunkill_sniper_dragon_far",
            "event_gunkill_sniper_dragon_hidden",
            "event_gunkill_the_nether_pistol",
            "event_gunkill_the_nether_sniper",
            "event_gunkill_wither",
            "event_headshot",
            "event_headshot_dmr",
            "event_headshot_mg",
            "event_headshot_pistol",
            "event_headshot_rifle",
            "event_headshot_rpg",
            "event_headshot_shotgun",
            "event_headshot_smg",
            "event_headshot_sniper",
            "event_headshot_sniper_hidden",
            "event_kill",
            "event_kill_arthropod",
            "event_kill_ender_dragon",
            "event_kill_ender_dragon_weak",
            "event_kill_illager",
            "event_kill_overworld",
            "event_kill_shorter",
            "event_kill_taller",
            "event_kill_the_end",
            "event_kill_the_nether",
            "event_kill_undead",
            "event_kill_wither",
            "event_kill_wither_healthy",
            "event_kill_zombie",
            "event_kill_zombie_villager",
            "event_mine",
            "event_raid",
            "event_survival_time",
            "event_trade"
    };

    public EventCharm() {
    }

    /** 是否为任意事件记录普通卡（定义位于 xlvergilbaubles:event_*）。 */
    public static boolean is(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !(stack.getItem() instanceof WeaponModItem)) {
            return false;
        }
        ResourceLocation id = com.xlxyvergil.xlvlib.weapon.WeaponModNbt.readVariantId(stack);
        return id != null && "xlvergilbaubles".equals(id.getNamespace()) && id.getPath().startsWith("event_");
    }

    /**
     * 安装资格即类型限定：枪杀/爆头计数只能装枪械；有 eventCond.gunTypes 时按 TACZ 原始枪型
     * （含 dmr，不归一成 rifle）精确匹配；其它事件有枪型限定时同样生效，无限定可装任意武器。
     * 条件读安装件自身 NBT，安装之后计数不再重复做枪型判定。
     */
    @Override
    public boolean canBeInstalledOn(ItemStack self, ItemStack weapon, ItemVariantDefinition definition) {
        if (weapon == null || weapon.isEmpty()) {
            return false;
        }
        ItemVariantDefinition def = WeaponModItem.definitionOf(self);
        if (def == null) {
            return false;
        }
        XlEventVariantDefinition eventDef = XlEventVariantDefinition.of(def.id());
        if (eventDef == null || !EventRecordBlank.isReady(def.id(), eventDef, self)) {
            return false;
        }
        EventRecordBlank.InstallRule install = EventRecordBlank.installRule(self);
        if (install == null) {
            return false;
        }
        if (install.weapon().equals("any")) {
            return true;
        }
        com.tacz.guns.api.item.IGun gun = com.tacz.guns.api.item.IGun.getIGunOrNull(weapon);
        if (install.weapon().equals("melee")) {
            return gun == null;
        }
        if (gun == null) {
            return false;
        }
        if (install.gunTypes().isEmpty()) {
            return true;
        }
        ResourceLocation gunId = gun.getGunId(weapon);
        if (gunId == null) {
            return false;
        }
        String rawType = com.tacz.guns.api.TimelessAPI.getCommonGunIndex(gunId)
                .map(com.tacz.guns.resource.index.CommonGunIndex::getType)
                .orElse(null);
        return rawType != null && install.gunTypes().contains(rawType);
    }

    /**
     * 变体说明之后补一行 {@code event_count / eventGoal} 进度。
     *
     * <p>目标值现读变体 JSON 的 {@code eventGoal}，不在这里硬编码；读不到目标就不显示进度行，
     * 免得给玩家一个「0 / 0」的假进度。</p>
     */
    @Override
    public void appendTooltip(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag, ItemVariantDefinition definition) {
        com.xlxyvergil.xlvlib.weapon.api.WeaponModDefaultData.appendTooltip(stack, definition, tooltip);
        if (stack.isEmpty()) {
            return;
        }
        if (definition == null) {
            return;
        }
        XlEventVariantDefinition gateDef = XlEventVariantDefinition.of(definition.id());
        if (gateDef == null || !EventRecordBlank.isReady(definition.id(), gateDef, stack)) {
            tooltip.add(Component.translatable("tooltip.xlvergilbaubles.event.primary_record")
                    .withStyle(ChatFormatting.GOLD));
            return;
        }
        // 计数与 eventGoal 无关：很多变体只计数、没有目标，读 goal 来判「要不要显示」会让它们一行都不出。
        CompoundTag tag = ItemNbtHelper.getTag(stack);
        int count = tag == null ? 0 : Math.max(0, tag.getInt(TAG_EVENT_COUNT));

        // 只显示当前计数。计数无上限、也没有「满了就停」这回事，写 x / goal 会让玩家
        // 以为 goal 是封顶值。goal 只在商店条目里作为解锁价的门槛出现。
        String eventType = XlEventVariantDefinition.eventTypeOf(definition.id());
        if (XlvbEventHandlers.EVENT_SURVIVAL_TIME.equals(eventType)) {
            tooltip.add(Component.translatable("tooltip.xlvergilbaubles.event.survive",
                    formatDuration(count)).withStyle(ChatFormatting.GRAY));
        } else if (XlvbEventHandlers.EVENT_DIMENSION_VISIT.equals(eventType)) {
            // 维度到访不计数：NBT 的 dimension 键记「最后一次装配时所在的维度」，每次装配覆盖。
            String visited = tag == null ? "" : tag.getString(TAG_DIMENSION);
            if (visited.isEmpty()) {
                tooltip.add(Component.translatable("tooltip.xlvergilbaubles.event.dimension.pending")
                        .withStyle(ChatFormatting.GRAY));
            } else {
                ResourceLocation id = ResourceLocation.tryParse(visited);
                tooltip.add(Component.translatable("tooltip.xlvergilbaubles.event.dimension.recorded",
                        id == null ? Component.literal(visited) : dimensionName(id))
                        .withStyle(ChatFormatting.GREEN));
            }
            tooltip.add(Component.translatable("tooltip.xlvergilbaubles.event.count", count)
                    .withStyle(ChatFormatting.GRAY));
        } else {
            tooltip.add(Component.translatable("tooltip.xlvergilbaubles.event.count",
                    count).withStyle(ChatFormatting.GRAY));
        }

        tooltip.add(Component.translatable("tooltip.xlvergilbaubles.event.primary",
                Component.translatableWithFallback("tooltip.xlvergilbaubles.event.primary." + eventType, eventType))
                .withStyle(ChatFormatting.GRAY));

        // 判定条件：物品 NBT 的 eventCond 优先，否则用变体自带的条件。只列真正存在的约束，
        // 玩家才知道这枚护符的数要「在什么条件下」刷出来 —— JEI 里也是靠这几行看懂材料要求。
        XlEventVariantDefinition eventDef = XlEventVariantDefinition.of(definition.id());
        XlEventCondition cond = eventDef == null ? XlEventCondition.EMPTY : eventDef.effectiveCondition(tag);
        if (!cond.gunTypes().isEmpty()) {
            MutableComponent guns = Component.empty();
            for (int i = 0; i < cond.gunTypes().size(); i++) {
                if (i > 0) {
                    guns.append(Component.literal(" / "));
                }
                String type = cond.gunTypes().get(i);
                guns.append(Component.translatableWithFallback("tooltip.xlvergilbaubles.gun_type." + type, type));
            }
            tooltip.add(Component.translatable("tooltip.xlvergilbaubles.event.cond.guns", guns)
                    .withStyle(COND_STYLE));
        }
        String target = cond.target() != null ? cond.target() : XlEventVariantDefinition.eventTargetOf(definition.id());
        if (target != null) {
            tooltip.add(Component.translatable("tooltip.xlvergilbaubles.event.cond.target", targetName(target))
                    .withStyle(COND_STYLE));
        }
        if (cond.dimension() != null) {
            tooltip.add(Component.translatable("tooltip.xlvergilbaubles.event.cond.dimension", dimensionName(cond.dimension()))
                    .withStyle(COND_STYLE));
        }
        // 数值/状态类限定：距离、高度、双方生命与效果。出厂限定可能带这些门槛，
        // 不显示的话玩家不知道「远距屠龙」「残血终结」这类变体要怎么刷。
        if (cond.minDistance() > 0.0D) {
            tooltip.add(Component.translatable("tooltip.xlvergilbaubles.event.cond.distance",
                    plainNumber(cond.minDistance())).withStyle(COND_STYLE));
        }
        if (cond.minHeight() > 0.0D) {
            tooltip.add(Component.translatable("tooltip.xlvergilbaubles.event.cond.height",
                    plainNumber(cond.minHeight())).withStyle(COND_STYLE));
        }
        appendSide(tooltip, cond.attacker(), "attacker");
        appendSide(tooltip, cond.victim(), "victim");
        appendInstall(tooltip, EventRecordBlank.installRule(stack));

        // 彩蛋文本：纯装饰，数据包写了才显示。用斜体暗灰，跟进度行区分开。
        String flavor = XlEventVariantDefinition.flavorOf(definition.id());
        if (flavor != null) {
            tooltip.add(Component.translatable(flavor)
                    .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
        }
    }

    /** 单侧（击杀者/被击杀者）的数值与效果限定 → tooltip 行。 */
    private static void appendInstall(List<Component> tooltip, @Nullable EventRecordBlank.InstallRule install) {
        if (install == null) {
            return;
        }
        if (!install.weapon().equals("gun")) {
            tooltip.add(Component.translatable("tooltip.xlvergilbaubles.event.install." + install.weapon())
                    .withStyle(ChatFormatting.GRAY));
            return;
        }
        if (install.gunTypes().isEmpty()) {
            tooltip.add(Component.translatable("tooltip.xlvergilbaubles.event.install.gun")
                    .withStyle(ChatFormatting.GRAY));
            return;
        }
        MutableComponent guns = Component.empty();
        for (int i = 0; i < install.gunTypes().size(); i++) {
            if (i > 0) {
                guns.append(" / ");
            }
            guns.append(gunTypeName(install.gunTypes().get(i)));
        }
        tooltip.add(Component.translatable("tooltip.xlvergilbaubles.event.install.guns", guns)
                .withStyle(ChatFormatting.GRAY));
    }

    private static void appendSide(List<Component> tooltip, @Nullable XlEventCondition.Side side, String who) {
        if (side == null || side.isEmpty()) {
            return;
        }
        if (side.healthMin() > 0.0D) {
            tooltip.add(Component.translatable("tooltip.xlvergilbaubles.event.cond." + who + "_health_min",
                    plainNumber(side.healthMin())).withStyle(COND_STYLE));
        }
        if (side.healthMax() > 0.0D) {
            tooltip.add(Component.translatable("tooltip.xlvergilbaubles.event.cond." + who + "_health_max",
                    plainNumber(side.healthMax())).withStyle(COND_STYLE));
        }
        if (!side.effects().isEmpty()) {
            MutableComponent effects = Component.empty();
            for (int i = 0; i < side.effects().size(); i++) {
                if (i > 0) {
                    effects.append(Component.literal(" / "));
                }
                // 与本类 effectName 同一套解析：自建词条优先，避免被整合包改写后显示空白。
                effects.append(effectName(side.effects().get(i)));
            }
            tooltip.add(Component.translatable("tooltip.xlvergilbaubles.event.cond." + who + "_effects", effects)
                    .withStyle(COND_STYLE));
        }
    }

    /** 整数就不带小数点，避免「距离≥100.0」这种生硬显示。 */
    private static Component plainNumber(double value) {
        return Component.literal(value == Math.rint(value)
                ? String.valueOf((long) value) : String.valueOf(value));
    }

    /** 秒数 → {@code 12:34} / {@code 1:02:03}。 */
    public static Component recordedProgress(String eventType, int count) {
        if (XlvbEventHandlers.EVENT_SURVIVAL_TIME.equals(eventType)) {
            return Component.translatable("tooltip.xlvergilbaubles.event.survive", formatDuration(count));
        }
        return Component.translatable("tooltip.xlvergilbaubles.event.count", count);
    }

    private static String formatDuration(int seconds) {
        int safe = Math.max(0, seconds);
        int h = safe / 3600;
        int m = (safe % 3600) / 60;
        int s = safe % 60;
        return h > 0
                ? String.format("%d:%02d:%02d", h, m, s)
                : String.format("%02d:%02d", m, s);
    }

    /** 目标维度 → 本地化名。原版三维度走 lang，其余直接显示 id。 */
    public static Component dimensionName(@Nullable ResourceLocation id) {
        if (id == null) {
            return Component.literal("?");
        }
        return switch (id.getPath()) {
            case "overworld", "the_nether", "the_end" ->
                    Component.translatable("tooltip.xlvergilbaubles.dimension." + id.getPath());
            default -> Component.literal(id.toString());
        };
    }

    /**
     * 目标限定 → 可读名。{@code entity:ns:path} 走实体名，{@code mob_type:xxx} 走 mob_type 词条。
     *
     * <p><b>为什么不全走原版键</b>：原版 {@code entity.minecraft.*} 与 {@code effect.minecraft.*}
     * 会被整合包的语言修正包 / 其它模组改写，改坏时 tooltip 直接显示空白。
     * 所以本模组用到的对象都在自己语言文件里另存一份（{@code tooltip.xlvergilbaubles.entity.*}），
     * 优先读自己的键；没收录的 id 才退回原版键，保底不出现空白。</p>
     */
    public static Component targetName(String raw) {
        if (raw.startsWith("entity:")) {
            ResourceLocation id = ResourceLocation.tryParse(raw.substring("entity:".length()));
            if (id != null) {
                if (KNOWN_ENTITIES.contains(id.toString())) {
                    return Component.translatable(
                            "tooltip.xlvergilbaubles.entity." + id.getNamespace() + "." + id.getPath());
                }
                return Component.translatable("entity." + id.getNamespace() + "." + id.getPath());
            }
        } else if (raw.startsWith("mob_type:")) {
            String type = raw.substring("mob_type:".length());
            return Component.translatableWithFallback("tooltip.xlvergilbaubles.mob_type." + type, type);
        }
        return Component.literal(raw);
    }

    /**
     * 药水效果 → 可读名；本模组用到的效果优先读自己的键，其余走原版 {@code effect.*}。
     *
     * @param id 效果 id；为 {@code null} 时返回问号
     */
    public static Component effectName(@Nullable ResourceLocation id) {
        if (id == null) {
            return Component.literal("?");
        }
        if (KNOWN_EFFECTS.contains(id.toString())) {
            return Component.translatable(
                    "tooltip.xlvergilbaubles.effect." + id.getNamespace() + "." + id.getPath());
        }
        return Component.translatable("effect." + id.getNamespace() + "." + id.getPath());
    }

    /** 自建词条覆盖的实体（事件条件与配方门槛里会用到的那些）。 */
    private static final java.util.Set<String> KNOWN_ENTITIES = java.util.Set.of(
            "minecraft:wither",
            "minecraft:ender_dragon",
            "minecraft:wither_skeleton",
            "minecraft:zombie",
            "minecraft:zombie_villager",
            "minecraft:spider",
            "minecraft:cave_spider",
            "minecraft:silverfish",
            "minecraft:endermite",
            "minecraft:bee",
            "minecraft:skeleton",
            "minecraft:creeper",
            "minecraft:warden");

    /** 自建词条覆盖的药水效果（事件条件里会用到的那些）。 */
    private static final java.util.Set<String> KNOWN_EFFECTS = java.util.Set.of(
            "minecraft:speed",
            "minecraft:slowness",
            "minecraft:haste",
            "minecraft:mining_fatigue",
            "minecraft:strength",
            "minecraft:instant_health",
            "minecraft:instant_damage",
            "minecraft:jump_boost",
            "minecraft:nausea",
            "minecraft:regeneration",
            "minecraft:resistance",
            "minecraft:fire_resistance",
            "minecraft:water_breathing",
            "minecraft:invisibility",
            "minecraft:blindness",
            "minecraft:night_vision",
            "minecraft:hunger",
            "minecraft:weakness",
            "minecraft:poison",
            "minecraft:wither",
            "minecraft:health_boost",
            "minecraft:absorption",
            "minecraft:saturation",
            "minecraft:glowing",
            "minecraft:levitation",
            "minecraft:luck",
            "minecraft:unluck",
            "minecraft:slow_falling",
            "minecraft:conduit_power",
            "minecraft:dolphins_grace",
            "minecraft:bad_omen",
            "minecraft:hero_of_the_village",
            "minecraft:darkness",
            "xlvlib:qi_xi_zhe_bi");

    /** 枪械类型 → 可读名；没有词条时退回原始类型字符串。 */
    public static Component gunTypeName(String type) {
        return Component.translatableWithFallback("tooltip.xlvergilbaubles.gun_type." + type, type);
    }
}
