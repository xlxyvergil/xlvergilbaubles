package com.xlxyvergil.xlvergilbaubles.evolution;

import net.minecraft.world.entity.ai.attributes.Attribute;
import java.util.Optional;

import javax.annotation.Nullable;

import com.xlxyvergil.tcclib.util.CurioSearchHelper;
import com.xlxyvergil.tcclib.util.GunTypeChecker;
import com.xlxyvergil.xlvergilbaubles.util.ItemVariantKey;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/**
 * 成就条件匹配器：把 {@link XlAchievementDefinition.Conditions} 与「事件现场」比对。
 *
 * <p>逐条对齐旧工程 {@code AchievementConditionMatcher} 的分支顺序——顺序本身是语义的一部分
 * （例如 {@code healthMax} 拦的是<b>玩家</b>血量而不是被击杀者血量，换顺序会让 8 血的终局成就
 * 判错）。三处差异全部写在方法 javadoc 里。</p>
 */
public final class XlAchievementMatcher {

    private XlAchievementMatcher() {
    }

    // ------------------------------------------------------------------ 击杀类

    /**
     * 枪械击杀类条件（{@code gun_kill} / {@code gun_headshot_kill}）。
     *
     * <p>与旧实现的差异：旧工程还有 {@code attributes} 分支，本工程数据里 0 处使用，
     * 故不实现（少一条永假分支比留个没人调的反射式属性解析安全）。</p>
     */
    public static boolean matchesKillConditions(Player player, @Nullable LivingEntity killed,
            @Nullable ResourceLocation gunId, XlAchievementDefinition def) {
        XlAchievementDefinition.Conditions conditions = def.conditions();
        if (conditions == null) {
            return true;
        }
        for (String curio : conditions.equippedCurios()) {
            if (!hasEquipped(player, curio)) {
                return false;
            }
        }
        for (String effectId : conditions.requiredEffects()) {
            ResourceLocation effectRl = ResourceLocation.tryParse(effectId);
            if (effectRl == null) {
                return false;
            }
            var effect = BuiltInRegistries.MOB_EFFECT.getHolder(effectRl).orElse(null);
            if (effect == null || !player.hasEffect(effect)) {
                return false;
            }
        }
        if (!conditions.holdingGunTypes().isEmpty()) {
            if (gunId == null) {
                return false;
            }
            if (!GunTypeChecker.matchesGunTypes(gunId, conditions.holdingGunTypes())) {
                return false;
            }
        }
        if (conditions.minDistance() != null && killed != null) {
            double min = conditions.minDistance();
            if (player.distanceToSqr(killed) < min * min) {
                return false;
            }
        }
        if (!conditions.kills().isEmpty() && killed != null) {
            if (findKillCondition(killed, conditions).isEmpty()) {
                return false;
            }
        }
        // 维度过滤看的是被击杀实体所在维度
        if (!matchesKillDimension(killed, conditions)) {
            return false;
        }
        if (conditions.healthMax() != null && player.getHealth() > conditions.healthMax()) {
            return false;
        }
        if (conditions.minHeight() != null && player.getY() < conditions.minHeight()) {
            return false;
        }
        return true;
    }

    // ------------------------------------------------------------------ 死亡类

    /**
     * 死亡类条件（{@code living_death}）。
     *
     * @param otherEntity 击杀者实体（{@code resolveKillerEntity} 的结果），可为 null
     */
    public static boolean matchesDeathConditions(Player player, @Nullable LivingEntity killed,
            @Nullable Entity otherEntity, XlAchievementDefinition def) {
        XlAchievementDefinition.Conditions conditions = def.conditions();
        if (conditions == null) {
            return true;
        }
        for (String curio : conditions.equippedCurios()) {
            if (!hasEquipped(player, curio)) {
                return false;
            }
        }
        if (conditions.killer() != null) {
            if (otherEntity == null || !matchesEntityKey(conditions.killer(), otherEntity)) {
                return false;
            }
        }
        if (!conditions.kills().isEmpty() && killed != null) {
            boolean matched = false;
            for (XlAchievementDefinition.KillCondition killCondition : conditions.kills()) {
                if (matchesEntityKey(killCondition.entity(), killed)) {
                    matched = true;
                    break;
                }
            }
            if (!matched) {
                return false;
            }
        }
        if (!matchesKillDimension(killed, conditions)) {
            return false;
        }
        if (player instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
            for (XlAchievementDefinition.ExtraStat extraStat : conditions.extraStats()) {
                if (XlAchievementMachine.statValue(serverPlayer, extraStat.stat()) < extraStat.criteriaCount()) {
                    return false;
                }
            }
        }
        if (conditions.healthMax() != null && player.getHealth() > conditions.healthMax()) {
            return false;
        }
        return true;
    }

    // ------------------------------------------------------------------ 轮询类

    /** {@code stat_polling} / {@code play_time}：只查佩戴、维度与属性阈值。 */
    public static boolean matchesStatBiomeConditions(Player player, XlAchievementDefinition def) {
        XlAchievementDefinition.Conditions conditions = def.conditions();
        if (conditions == null) {
            return true;
        }
        if (!matchesEquippedCurios(player, conditions)) {
            return false;
        }
        if (conditions.dimension() != null) {
            ResourceKey<Level> target = dimensionKey(conditions.dimension());
            if (target == null || player.level().dimension() != target) {
                return false;
            }
        }
        return true;
    }

    /**
     * {@code biome_visit}：佩戴 + <b>已到访</b>过的维度。
     *
     * <p>与 {@link #matchesStatBiomeConditions} 的唯一差异是 {@code dimension} 的语义：轮询类判的是
     * 「现在就在这个维度」，而 {@code biome_visit} 的维度是里程碑条件，判的是「曾经去过」——数据里
     * {@code qianjie_yicheng_grant} 要 {@code minecraft:the_nether}、
     * {@code qianjie_to_yongjie_zhijian} 要 {@code minecraft:the_end}，指的是目的地而不是当前落脚点。
     * 佩戴（{@code equippedCurios}）这一段两条路径共用同一个实现，避免出现
     * 「{@code continue} 只作用于内层循环」那类静默失效。</p>
     */
    public static boolean matchesBiomeVisitConditions(Player player, XlAchievementDefinition def) {
        XlAchievementDefinition.Conditions conditions = def.conditions();
        if (conditions == null) {
            return true;
        }
        if (!matchesEquippedCurios(player, conditions)) {
            return false;
        }
        if (conditions.dimension() == null) {
            return true;
        }
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return false;
        }
        return XlAchievementMachine.hasVisitedDimension(serverPlayer, conditions.dimension());
    }

    /**
     * {@code equippedCurios} 校验：任一未佩戴即 false。
     *
     * <p>刻意不用 {@code for (...) { if (缺失) continue; }} 的写法——那种写法在「缺失」分支里
     * {@code continue} 只跳过内层循环，调用方照旧计数，等于没校验。</p>
     */
    private static boolean matchesEquippedCurios(Player player, XlAchievementDefinition.Conditions conditions) {
        for (String curio : conditions.equippedCurios()) {
            if (!hasEquipped(player, curio)) {
                return false;
            }
        }
        return true;
    }

    /** 按维度过滤击杀目标；被击杀实体为 null 时放行。 */
    private static boolean matchesKillDimension(@Nullable LivingEntity killed,
            XlAchievementDefinition.Conditions conditions) {
        if (conditions.dimension() == null || killed == null) {
            return true;
        }
        ResourceKey<Level> target = dimensionKey(conditions.dimension());
        return target != null && killed.level().dimension() == target;
    }

    @Nullable
    public static ResourceKey<Level> dimensionKey(@Nullable String dimensionId) {
        if (dimensionId == null) {
            return null;
        }
        ResourceLocation rl = ResourceLocation.tryParse(dimensionId);
        return rl == null ? null : ResourceKey.create(Registries.DIMENSION, rl);
    }

    /** 在击杀条件里找匹配项（实体类型 + 模式）；无匹配返回空。 */
    public static Optional<XlAchievementDefinition.KillCondition> findKillCondition(LivingEntity killed,
            XlAchievementDefinition.Conditions conditions) {
        if (killed == null || conditions == null) {
            return Optional.empty();
        }
        for (XlAchievementDefinition.KillCondition killCondition : conditions.kills()) {
            if (matchesEntityKey(killCondition.entity(), killed)) {
                return Optional.of(killCondition);
            }
        }
        return Optional.empty();
    }

    // ------------------------------------------------------------------ 实体键

    /**
     * 实体键匹配（旧 {@code EntityConditionHelper.matchesEntityKey} 的等价实现）：
     * {@code *} 任意；{@code #undead} 等原版 MobType；{@code #minecraft:skeletons} 实体类型标签；
     * 其它精确比对注册名。
     */
    public static boolean matchesEntityKey(@Nullable String entityKey, @Nullable Entity entity) {
        if (entityKey == null || entityKey.isEmpty() || entity == null) {
            return false;
        }
        if ("*".equals(entityKey)) {
            return true;
        }
        if (entityKey.startsWith("#")) {
            String tagStr = entityKey.substring(1);
            TagKey<EntityType<?>> mobTypeTag = parseMobTypeTag(tagStr);
            if (mobTypeTag != null) {
                return entity.getType().is(mobTypeTag);
            }
            ResourceLocation tagId = ResourceLocation.tryParse(tagStr);
            if (tagId == null) {
                return false;
            }
            TagKey<EntityType<?>> tag = TagKey.create(Registries.ENTITY_TYPE, tagId);
            return entity.getType().is(tag);
        }
        String typeKey = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString();
        return typeKey.equals(entityKey);
    }

    /**
     * 原版 MobType 名称解析（大小写不敏感）；未知返回 null，交回调用方当实体标签处理。
     *
     * <p>1.21.1 删掉了 {@code MobType} 枚举，原版的「亡灵/节肢/灾厄/水生」改为实体类型标签
     * （{@code data/minecraft/tags/entity_type/{undead,arthropod,illager,aquatic}.json}），
     * 这里把旧名称映射到对应的 {@link TagKey}，判定语义与旧 {@code getMobType() == mobType} 一致。</p>
     */
    @Nullable
    private static TagKey<EntityType<?>> parseMobTypeTag(String name) {
        return switch (name.toLowerCase()) {
            case "undead", "minecraft:undead" -> EntityTypeTags.UNDEAD;
            case "arthropod", "minecraft:arthropod" -> EntityTypeTags.ARTHROPOD;
            case "illager", "minecraft:illager" -> EntityTypeTags.ILLAGER;
            case "water", "minecraft:water" -> EntityTypeTags.AQUATIC;
            default -> null;
        };
    }

    // ------------------------------------------------------------------ 饰品

    /**
     * 玩家是否佩戴了指定变体。
     *
     * <p>数据里的 {@code equippedCurios} 写的是<b>变体 id</b>（如 {@code xlvergilbaubles:raven}），
     * 而佩戴着的 stack 是「宿主物品 + {@code tcc_variant}」，所以必须比 NBT 里的变体名，
     * 不能比物品注册名——比物品名会把同系列三档全部误判为同一件。</p>
     */
    public static boolean hasEquipped(Player player, String variantId) {
        String expected = normalize(variantId);
        for (var stack : CurioSearchHelper.equippedStacks(player)) {
            String actual = variantIdOf(stack);
            if (actual != null && (actual.equals(expected) || normalize(actual).equals(expected))) {
                return true;
            }
        }
        return false;
    }

    /**
     * 取 stack 上的变体 id；<b>没有变体返回 null</b>（与 {@link ItemVariantKey#of} 的差别在这里：
     * 本方法的调用方要区分「不是变体物品」，所以不接受物品 id 回落）。
     *
     * @return 带命名空间的变体 id（裸路径会被补全）；无变体 NBT 返回 {@code null}
     */
    @Nullable
    public static String variantIdOf(@Nullable net.minecraft.world.item.ItemStack stack) {
        return ItemVariantKey.hasVariant(stack) ? ItemVariantKey.of(stack) : null;
    }

    /** 去掉命名空间后的裸路径。 */
    public static String normalize(@Nullable String id) {
        if (id == null) {
            return "";
        }
        int colon = id.indexOf(':');
        return colon >= 0 ? id.substring(colon + 1) : id;
    }
}
