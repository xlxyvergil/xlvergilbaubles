package com.xlxyvergil.xlvergilbaubles.variant;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * 事件类（击杀 / 挖掘 / 合成）的附加条件。
 *
 * <p>数据包写一个 {@code eventCond} 对象，本类负责解析与判定。所有字段都是<b>可选</b>：
 * 一个都没写就是 {@link #EMPTY}，判定恒为真 —— 老配方不需要改。</p>
 *
 * <h2>结构</h2>
 * <pre>{@code
 * "eventCond": {
 *   "dimension": "minecraft:the_end",
 *   "height": { "min": 200, "max": 320 },
 *   "distance": { "min": 15, "max": 60 },
 *   "gunTypes": ["sniper"],
 *   "attacker": {
 *     "effects": ["minecraft:invisibility"],
 *     "positiveMin": 3,
 *     "negativeMin": 0,
 *     "sneaking": true,
 *     "mounted": false,
 *     "airborne": true,
 *     "inWater": false,
 *     "inRain": true,
 *     "fullHealth": false
 *   },
 *   "victim": {
 *     "effects": ["minecraft:poison", "minecraft:wither"],
 *     "positiveMin": 0,
 *     "negativeMin": 2,
 *     "healthMax": 8,
 *     "healthMin": 10,
 *     "fullHealth": true
 *   }
 * }
 * }</pre>
 *
 * <p><b>为什么分 attacker / victim 两组</b>：同一种限定在两边语义不同，
 * 「击杀者潜行」和「目标潜行」是两件事；用扁平命名会变成 {@code attackerSneaking} /
 * {@code victimSneaking} 这种一长串前缀，还要给每个字段各写一遍解析。
 * 分组之后两边共用同一套 {@link Side} 逻辑。</p>
 *
 * <p><b>生命字段的基准按侧区分</b>：{@code attacker} 侧比的是事件发生那一刻的<b>当前血量</b>
 * （{@code getHealth()}），例如 {@code attacker.healthMax = 8} 表示「击杀这个实体时，持有者自己的血量 ≤ 8」；
 * {@code victim} 侧比的是目标的<b>最大生命</b>（{@code getMaxHealth()}），例如
 * {@code victim.healthMin = 100} 表示「只对最大生命 ≥ 100 的目标计数」——死亡事件里目标血量已归零，
 * 只有最大生命还有意义。两边的 {@code max} 都是上限、{@code min} 都是下限。</p>
 *
 * <p><b>布尔项为什么用三态</b>：{@code null} = 不限，{@code true} = 必须满足，
 * {@code false} = 必须不满足。「必须是空中击杀」和「必须不是空中击杀」都要能表达。</p>
 *
 * <p><b>距离用两个实体之间的直线距离</b>（{@code attacker.distanceTo(victim)}），
 * 不是弹道长度。理由：弹道起点是枪口，玩家真正关心的是「多远打死的」，
 * 而贴脸命中时弹道长度会因为子弹出生点偏移而失真。</p>
 *
 * <p><b>枪械类型</b>：{@code gunTypes} 写 TACZ 的类型串（{@code sniper} / {@code rifle} /
 * {@code pistol} / {@code shotgun} / {@code smg} / {@code mg} / {@code rpg}），
 * 由调用方把本次击杀用的枪 id 归一成类型后传进来。只有枪杀类事件能提供它，
 * 别的场合（挖掘 / 合成 / 近战击杀）带了这个条件一律判失败。</p>
 *
 * <p><b>爆头不在本类里</b>：爆头是独立的 {@code event_headshot} 变体，
 * 由 {@code XlvbGunEvents#onGunKill} 的 {@code if (event.isHeadShot())} 分支单独计数，
 * 与 {@code event_gunkill} 分工明确 —— 前者只管「爆头击杀」，后者只管「枪械击杀」。</p>
 *
 * <p><b>目标限定</b>：{@code target} 与变体 JSON 里的 {@code eventTarget} 语法相同
 * （{@code entity:xxx} / {@code mob_type:undead} / {@code #tag} …），语义是「配方额外收窄」。
 * 变体自带的目标是「这个改装件默认数什么」，条件里的目标是「这条配方只认其中的哪一部分」——
 * 两者都写了就取交集（条件优先，因为它是更具体的那一层）。</p>
 *
 * @param minDistance 最小距离（格）；{@code 0} 表示不限
 * @param maxDistance 最大距离（格）；{@code 0} 或负数表示不限
 * @param dimension   限定维度；{@code null} 表示不限
 * @param minHeight   位置 Y 下限；{@code 0} 表示不限
 * @param maxHeight   位置 Y 上限；{@code 0} 表示不限
 * @param gunTypes    击杀所用枪械类型；空列表表示不限
 * @param target      目标限定，覆盖变体自带的 {@code eventTarget}；{@code null} 表示沿用变体的
 * @param attacker    击杀者侧条件；{@code null} 表示不限
 * @param victim      被击杀者侧条件；{@code null} 表示不限
 */
public record XlEventCondition(double minDistance,
                               double maxDistance,
                               @Nullable ResourceLocation dimension,
                               double minHeight,
                               double maxHeight,
                               List<String> gunTypes,
                               @Nullable String target,
                               @Nullable Side attacker,
                               @Nullable Side victim) {

    /** 无条件：所有判定直接放行。 */
    public static final XlEventCondition EMPTY =
            new XlEventCondition(0.0D, 0.0D, null, 0.0D, 0.0D, List.of(), null, null, null);

    public XlEventCondition {
        gunTypes = List.copyOf(gunTypes);
    }

    /**
     * 单侧（击杀者或被击杀者）的条件。所有字段可选，{@code null} 表示该侧不限。
     *
     * @param effects      身上<b>任意一个</b>即算满足的药水效果 id；空列表表示不限
     * @param positiveMin  正面效果数量的下限；{@code 0} 表示不限
     * @param negativeMin  负面效果数量的下限；{@code 0} 表示不限
     * @param healthMax    生命上限（击杀者侧比 {@code getHealth()}、被击杀者侧比 {@code getMaxHealth()}）；{@code 0} 表示不限
     * @param healthMin    生命下限（同上，两侧基准不同）；{@code 0} 表示不限
     * @param sneaking     是否必须潜行
     * @param mounted      是否必须处于骑乘状态
     * @param airborne     是否必须离地（跳跃中 / 下落中 / 飞行中）
     * @param inWater      是否必须在水里
     * @param inRain       是否必须站在雨中
     * @param fullHealth   是否必须满血
     */
    public record Side(List<ResourceLocation> effects,
                       int positiveMin,
                       int negativeMin,
                       double healthMax,
                       double healthMin,
                       @Nullable Boolean sneaking,
                       @Nullable Boolean mounted,
                       @Nullable Boolean airborne,
                       @Nullable Boolean inWater,
                       @Nullable Boolean inRain,
                       @Nullable Boolean fullHealth) {

        /** 空条件：任何实体都满足。 */
        public static final Side EMPTY =
                new Side(List.of(), 0, 0, 0.0D, 0.0D, null, null, null, null, null, null);

        public Side {
            effects = List.copyOf(effects);
        }

        /** 是否没有任何约束。 */
        public boolean isEmpty() {
            return effects.isEmpty() && positiveMin <= 0 && negativeMin <= 0
                    && healthMax <= 0.0D && healthMin <= 0.0D
                    && sneaking == null && mounted == null && airborne == null
                    && inWater == null && inRain == null && fullHealth == null;
        }

        /** 该侧是否要求「必须为真」的布尔项（用于实体缺失时的保守拒绝）。 */
        public boolean requiresTrueFlag() {
            return Boolean.TRUE.equals(sneaking) || Boolean.TRUE.equals(mounted)
                    || Boolean.TRUE.equals(airborne) || Boolean.TRUE.equals(inWater)
                    || Boolean.TRUE.equals(inRain) || Boolean.TRUE.equals(fullHealth);
        }

        /**
         * 判定实体是否满足本侧条件。
         *
         * @param entity      被测实体；为 {@code null} 时，凡是要求「必须为真」的都判失败
         * @param byMaxHealth 生命门槛的基准：{@code false} 比当前血量（击杀者侧），
         *                    {@code true} 比最大生命（被击杀者侧，此时当前血量已归零、没有意义）
         */
        public boolean matches(@Nullable LivingEntity entity, boolean byMaxHealth) {
            if (isEmpty()) {
                return true;
            }
            if (entity == null) {
                // 没有击杀者（摔死 / 岩浆烧死）时，「必须潜行」这类要求不可能满足
                return !requiresTrueFlag() && positiveMin <= 0 && negativeMin <= 0
                        && healthMax <= 0.0D && healthMin <= 0.0D && effects.isEmpty();
            }
            if (!effects.isEmpty() && !hasAnyEffect(entity, effects)) {
                return false;
            }
            if (positiveMin > 0 && countEffects(entity, true) < positiveMin) {
                return false;
            }
            if (negativeMin > 0 && countEffects(entity, false) < negativeMin) {
                return false;
            }
            double health = byMaxHealth ? entity.getMaxHealth() : entity.getHealth();
            if (healthMax > 0.0D && health > healthMax) {
                return false;
            }
            if (healthMin > 0.0D && health < healthMin) {
                return false;
            }
            if (!flag(sneaking, entity.isShiftKeyDown())) {
                return false;
            }
            if (!flag(mounted, entity.getVehicle() != null)) {
                return false;
            }
            if (!flag(airborne, !entity.onGround())) {
                return false;
            }
            if (!flag(inWater, entity.isInWater())) {
                return false;
            }
            if (!flag(inRain, entity.level().isRainingAt(entity.blockPosition()))) {
                return false;
            }
            return flag(fullHealth, entity.getHealth() >= entity.getMaxHealth());
        }

        private static boolean flag(@Nullable Boolean constraint, boolean actual) {
            return constraint == null || constraint == actual;
        }

        private static boolean hasAnyEffect(LivingEntity entity, List<ResourceLocation> wanted) {
            for (ResourceLocation id : wanted) {
                MobEffect effect = ForgeRegistries.MOB_EFFECTS.getValue(id);
                if (effect != null && entity.hasEffect(effect)) {
                    return true;
                }
            }
            return false;
        }

        private static int countEffects(LivingEntity entity, boolean beneficial) {
            int n = 0;
            for (MobEffectInstance instance : entity.getActiveEffects()) {
                if (instance.getEffect().isBeneficial() == beneficial) {
                    n++;
                }
            }
            return n;
        }

        static Side fromJson(JsonObject json) {
            return new Side(
                    ids(json, "effects"),
                    (int) dbl(json, "positiveMin", 0.0D),
                    (int) dbl(json, "negativeMin", 0.0D),
                    dbl(json, "healthMax", 0.0D),
                    dbl(json, "healthMin", 0.0D),
                    bool(json, "sneaking"),
                    bool(json, "mounted"),
                    bool(json, "airborne"),
                    bool(json, "inWater"),
                    bool(json, "inRain"),
                    bool(json, "fullHealth"));
        }

        /** 序列化本侧条件；只写存在的约束（与 {@link #fromNbt} 互逆）。 */
        CompoundTag toNbt() {
            CompoundTag tag = new CompoundTag();
            if (!effects.isEmpty()) {
                ListTag list = new ListTag();
                for (ResourceLocation id : effects) {
                    list.add(net.minecraft.nbt.StringTag.valueOf(id.toString()));
                }
                tag.put("effects", list);
            }
            if (positiveMin > 0) {
                tag.putDouble("positiveMin", positiveMin);
            }
            if (negativeMin > 0) {
                tag.putDouble("negativeMin", negativeMin);
            }
            if (healthMax > 0.0D) {
                tag.putDouble("healthMax", healthMax);
            }
            if (healthMin > 0.0D) {
                tag.putDouble("healthMin", healthMin);
            }
            putFlag(tag, "sneaking", sneaking);
            putFlag(tag, "mounted", mounted);
            putFlag(tag, "airborne", airborne);
            putFlag(tag, "inWater", inWater);
            putFlag(tag, "inRain", inRain);
            putFlag(tag, "fullHealth", fullHealth);
            return tag;
        }

        private static void putFlag(CompoundTag tag, String key, @Nullable Boolean value) {
            if (value != null) {
                tag.putBoolean(key, value);
            }
        }

        static Side fromNbt(CompoundTag tag) {
            return new Side(
                    nbtIds(tag, "effects"),
                    (int) nbtDbl(tag, "positiveMin", 0.0D),
                    (int) nbtDbl(tag, "negativeMin", 0.0D),
                    nbtDbl(tag, "healthMax", 0.0D),
                    nbtDbl(tag, "healthMin", 0.0D),
                    nbtBool(tag, "sneaking"),
                    nbtBool(tag, "mounted"),
                    nbtBool(tag, "airborne"),
                    nbtBool(tag, "inWater"),
                    nbtBool(tag, "inRain"),
                    nbtBool(tag, "fullHealth"));
        }
    }

    /** 是否没有任何约束（用于快速跳过判定）。 */
    public boolean isEmpty() {
        return minDistance <= 0.0D && maxDistance <= 0.0D
                && dimension == null && minHeight <= 0.0D && maxHeight <= 0.0D
                && gunTypes.isEmpty() && target == null
                && (attacker == null || attacker.isEmpty())
                && (victim == null || victim.isEmpty());
    }

    /**
     * 判定一次事件是否满足全部条件。
     *
     * @param performer 施动者，可为 {@code null}（环境伤害 / 无主击杀）
     * @param target    受动者，可为 {@code null}（挖掘 / 合成这类没有对象的场合）
     * @return 全部满足返回 {@code true}；任一不满足立即返回 {@code false}
     */
    public boolean matches(@Nullable LivingEntity performer, @Nullable LivingEntity target) {
        return matches(performer, target, null);
    }

    /**
     * 判定一次事件是否满足全部条件，并带上本次使用的枪械类型。
     *
     * @param performer 施动者，可为 {@code null}
     * @param target    受动者，可为 {@code null}
     * @param gunType   本次击杀所用枪械的类型串；非枪杀事件传 {@code null}
     * @return 全部满足返回 {@code true}；任一不满足立即返回 {@code false}
     */
    public boolean matches(@Nullable LivingEntity performer, @Nullable LivingEntity target,
                           @Nullable String gunType) {
        if (isEmpty()) {
            return true;
        }
        // 枪械类型只有枪杀事件提供得了；别的场合带了这条要求一定不满足
        if (!gunTypes.isEmpty() && (gunType == null || !gunTypes.contains(gunType))) {
            return false;
        }
        // 维度与高度看「事件发生的位置」：有受动者就用受动者的（在末地把它打死），
        // 没有就退到施动者（在末地挖的方块）。两边都没有时一律判失败 —— 位置不明的
        // 事件不该算进带位置要求的计数。
        if (dimension != null || minHeight > 0.0D || maxHeight > 0.0D) {
            LivingEntity where = target != null ? target : performer;
            if (where == null) {
                return false;
            }
            if (dimension != null && !dimension.equals(where.level().dimension().location())) {
                return false;
            }
            double y = where.getY();
            if (minHeight > 0.0D && y < minHeight) {
                return false;
            }
            if (maxHeight > 0.0D && y > maxHeight) {
                return false;
            }
        }
        if (minDistance > 0.0D || maxDistance > 0.0D) {
            if (performer == null || target == null) {
                return false;
            }
            double d = performer.distanceTo(target);
            if (d < minDistance) {
                return false;
            }
            if (maxDistance > 0.0D && d > maxDistance) {
                return false;
            }
        }
        // 击杀者侧比「击杀那一刻的当前血量」；被击杀者侧比「最大生命」——
        // 死亡事件里目标当前血量已经是 0，拿它做门槛没有信息量。
        if (attacker != null && !attacker.matches(performer, false)) {
            return false;
        }
        if (victim != null && !victim.matches(target, true)) {
            return false;
        }
        return true;
    }

    /**
     * 从变体 JSON 的 {@code eventCond} 解析。
     *
     * <p>字段全部可选，写错类型只忽略该项、不整条拒绝 —— 条件写错最多让判定变宽松，
     * 而整条拒绝会让玩家的改装件直接失效，代价不对等。</p>
     *
     * @param element {@code eventCond} 的值；为 {@code null} 或非对象时返回 {@link #EMPTY}
     */
    public static XlEventCondition fromJson(@Nullable JsonElement element) {
        if (element == null || !element.isJsonObject()) {
            return EMPTY;
        }
        JsonObject json = element.getAsJsonObject();
        JsonObject distance = obj(json, "distance");
        JsonObject height = obj(json, "height");
        return new XlEventCondition(
                distance == null ? 0.0D : dbl(distance, "min", 0.0D),
                distance == null ? 0.0D : dbl(distance, "max", 0.0D),
                id(json, "dimension"),
                height == null ? 0.0D : dbl(height, "min", 0.0D),
                height == null ? 0.0D : dbl(height, "max", 0.0D),
                strings(json, "gunTypes"),
                str(json, "target"),
                side(json, "attacker"),
                side(json, "victim"));
    }

    /**
     * 把条件序列化成 NBT（与 {@link #fromNbt} 互逆），用于商店造货时把变体的出厂限定
     * 写进改装件自身的 {@code eventCond}。
     *
     * <p>只写真正存在的约束：没写的键不出现，{@link #isEmpty()} 时返回空 compound。
     * 数值一律 double、布尔一律 byte，保证 {@code fromNbt} 读回来的语义与本对象一致。</p>
     */
    public CompoundTag toNbt() {
        CompoundTag tag = new CompoundTag();
        if (isEmpty()) {
            return tag;
        }
        if (minDistance > 0.0D || maxDistance > 0.0D) {
            CompoundTag distance = new CompoundTag();
            if (minDistance > 0.0D) {
                distance.putDouble("min", minDistance);
            }
            if (maxDistance > 0.0D) {
                distance.putDouble("max", maxDistance);
            }
            tag.put("distance", distance);
        }
        if (dimension != null) {
            tag.putString("dimension", dimension.toString());
        }
        if (minHeight > 0.0D || maxHeight > 0.0D) {
            CompoundTag height = new CompoundTag();
            if (minHeight > 0.0D) {
                height.putDouble("min", minHeight);
            }
            if (maxHeight > 0.0D) {
                height.putDouble("max", maxHeight);
            }
            tag.put("height", height);
        }
        if (!gunTypes.isEmpty()) {
            ListTag guns = new ListTag();
            for (String gun : gunTypes) {
                guns.add(net.minecraft.nbt.StringTag.valueOf(gun));
            }
            tag.put("gunTypes", guns);
        }
        if (target != null) {
            tag.putString("target", target);
        }
        if (attacker != null && !attacker.isEmpty()) {
            tag.put("attacker", attacker.toNbt());
        }
        if (victim != null && !victim.isEmpty()) {
            tag.put("victim", victim.toNbt());
        }
        return tag;
    }

    /**
     * 从物品 NBT 的 {@code eventCond} 解析（配方级覆盖）。
     *
     * <p>变体定义里的 {@code eventCond} 是这类改装件天生的判定；配方可以给<b>单件物品</b>
     * 再写一个 {@code eventCond}，用更具体的条件覆盖它 —— 例如 {@code event_gunkill}
     * 默认数「枪杀任意生物」，某个 T3 配方要求「枪杀末影龙」，就在材料上写
     * {@code {eventCond:{target:"entity:minecraft:ender_dragon"}}}。</p>
     *
     * <p>失败策略与 {@link #fromJson} 相同：字段写错只忽略该项。</p>
     *
     * @param tag {@code eventCond} 对应的 compound；为 {@code null} 时返回 {@link #EMPTY}
     */
    public static XlEventCondition fromNbt(@Nullable CompoundTag tag) {
        if (tag == null || tag.isEmpty()) {
            return EMPTY;
        }
        CompoundTag distance = nbtObj(tag, "distance");
        CompoundTag height = nbtObj(tag, "height");
        return new XlEventCondition(
                distance == null ? 0.0D : nbtDbl(distance, "min", 0.0D),
                distance == null ? 0.0D : nbtDbl(distance, "max", 0.0D),
                nbtId(tag, "dimension"),
                height == null ? 0.0D : nbtDbl(height, "min", 0.0D),
                height == null ? 0.0D : nbtDbl(height, "max", 0.0D),
                nbtStrings(tag, "gunTypes"),
                nbtStr(tag, "target"),
                nbtSide(tag, "attacker"),
                nbtSide(tag, "victim"));
    }

    @Nullable
    private static CompoundTag nbtObj(CompoundTag tag, String key) {
        return tag.contains(key, Tag.TAG_COMPOUND) ? tag.getCompound(key) : null;
    }

    @Nullable
    private static String nbtStr(CompoundTag tag, String key) {
        if (!tag.contains(key, Tag.TAG_STRING)) {
            return null;
        }
        String value = tag.getString(key);
        return value.isBlank() ? null : value;
    }

    private static List<String> nbtStrings(CompoundTag tag, String key) {
        if (!tag.contains(key, Tag.TAG_LIST)) {
            return List.of();
        }
        ListTag list = tag.getList(key, Tag.TAG_STRING);
        List<String> out = new ArrayList<>(list.size());
        for (int i = 0; i < list.size(); i++) {
            String value = list.getString(i);
            if (!value.isBlank()) {
                out.add(value);
            }
        }
        return out;
    }

    @Nullable
    private static ResourceLocation nbtId(CompoundTag tag, String key) {
        String value = nbtStr(tag, key);
        return value == null ? null : ResourceLocation.tryParse(value);
    }

    private static List<ResourceLocation> nbtIds(CompoundTag tag, String key) {
        List<String> raw = nbtStrings(tag, key);
        if (raw.isEmpty()) {
            return List.of();
        }
        List<ResourceLocation> out = new ArrayList<>(raw.size());
        for (String value : raw) {
            ResourceLocation id = ResourceLocation.tryParse(value);
            if (id != null) {
                out.add(id);
            }
        }
        return out;
    }

    @Nullable
    private static Boolean nbtBool(CompoundTag tag, String key) {
        if (!tag.contains(key)) {
            return null;
        }
        if (tag.contains(key, Tag.TAG_BYTE)) {
            return tag.getBoolean(key);
        }
        return null;
    }

    private static double nbtDbl(CompoundTag tag, String key, double fallback) {
        if (!tag.contains(key, Tag.TAG_ANY_NUMERIC)) {
            return fallback;
        }
        return tag.getDouble(key);
    }

    @Nullable
    private static Side nbtSide(CompoundTag tag, String key) {
        CompoundTag o = nbtObj(tag, key);
        return o == null ? null : Side.fromNbt(o);
    }

    /** 读非空字符串；缺失、非字符串或空白返回 {@code null}（= 不限）。 */
    @Nullable
    private static String str(JsonObject json, String key) {
        JsonElement e = json.get(key);
        if (e instanceof JsonPrimitive p && p.isString() && !p.getAsString().isBlank()) {
            return p.getAsString();
        }
        return null;
    }

    /** 读字符串数组；缺失或元素非字符串时跳过该项（条件写错只放宽，不整条拒绝）。 */
    private static List<String> strings(JsonObject json, String key) {
        JsonElement e = json.get(key);
        if (!(e instanceof JsonArray array)) {
            return List.of();
        }
        List<String> out = new ArrayList<>(array.size());
        for (JsonElement item : array) {
            if (item instanceof JsonPrimitive p && p.isString() && !p.getAsString().isBlank()) {
                out.add(p.getAsString());
            }
        }
        return out;
    }

    /** 读单个命名空间 id；缺失、非字符串或解析失败返回 {@code null}（= 不限）。 */
    @Nullable
    private static ResourceLocation id(JsonObject json, String key) {
        JsonElement e = json.get(key);
        if (e instanceof JsonPrimitive p && p.isString()) {
            return ResourceLocation.tryParse(p.getAsString());
        }
        return null;
    }

    @Nullable
    private static Side side(JsonObject json, String key) {
        JsonObject o = obj(json, key);
        return o == null ? null : Side.fromJson(o);
    }

    @Nullable
    private static JsonObject obj(JsonObject json, String key) {
        JsonElement e = json.get(key);
        return e != null && e.isJsonObject() ? e.getAsJsonObject() : null;
    }

    private static double dbl(JsonObject json, String key, double fallback) {
        JsonElement e = json.get(key);
        if (e instanceof JsonPrimitive p && p.isNumber()) {
            return p.getAsDouble();
        }
        return fallback;
    }

    /** 读三态布尔；缺失或非布尔返回 {@code null}（= 不限）。 */
    @Nullable
    private static Boolean bool(JsonObject json, String key) {
        JsonElement e = json.get(key);
        if (e instanceof JsonPrimitive p && p.isBoolean()) {
            return p.getAsBoolean();
        }
        return null;
    }

    private static List<ResourceLocation> ids(JsonObject json, String key) {
        JsonElement e = json.get(key);
        if (!(e instanceof JsonArray array)) {
            return List.of();
        }
        List<ResourceLocation> out = new ArrayList<>(array.size());
        for (JsonElement item : array) {
            if (!(item instanceof JsonPrimitive p) || !p.isString()) {
                continue;
            }
            ResourceLocation id = ResourceLocation.tryParse(p.getAsString());
            if (id != null) {
                out.add(id);
            }
        }
        return out;
    }
}
