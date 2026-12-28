package com.xlxyvergil.xlvergilbaubles.capability;

import net.neoforged.neoforge.common.NeoForge;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import javax.annotation.Nullable;

import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.util.INBTSerializable;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * 改装件适应状态能力（S13 从旧饰品适应能力搬来）。
 *
 * <p><b>它解决的是「状态住在哪儿」</b>：苦痛的适应机制需要跨 tick、跨重登记住
 * 「最近在挨哪一类伤害、叠了几层、什么时候该忘了」，这份状态既不属于物品（同一个改装件 id
 * 可以有两件）、也不属于某个事件（事件没有生命周期），只能挂在<b>持有者</b>身上。</p>
 *
 * <p><b>数据形状</b>：{@code 改装件族 id → AdaptInstance}，一个实例管一族改装件。
 * 「族」的粒度是<b>单个档位</b>，不是整个系列：苦痛三档各用本档 id
 * （{@code kalpas} / {@code huajie_zhiyan} / {@code aomie}），与旧实现一致 ——
 * 进化换档就是换族，上一档攒的层数留在旧族里不继承；卸下时逐族注销。
 * 每个实例内部按 {@code DamageSource#getMsgId()} 记层数，换伤害类型即重头算。</p>
 *
 * <p><b>衰减</b>：{@code decayTicks} 内没再挨打就整族清零（旧实现 {@code checkDecay} 的语义，
 * 不是「掉一层」）。判定两处都会做 —— 受击时惰性判定（保证数值永远正确），
 * 以及每 tick 的 {@link #tickDecay}（保证内存不留死条目）。</p>
 *
 * <p><b>所有 LivingEntity</b>：与旧工程一致。data attachment 由 {@link XlAdaptationCapability#get}
 * 直接在实体上读写，女仆等非玩家持有者同样有适应状态（修复 S13 收敛到玩家的差异）。</p>
 */
public final class XlAdaptationCapability {

    /** 能力 id（{@code xlvergilbaubles:adaptation}，旧的 tcc 版本为 {@code tcc:adaptation}）。 */
    public static final ResourceLocation ID = Xlvergilbaubles.id("adaptation");

    /** 附件类型注册器（1.21.1 用 data attachment 取代旧的 Capability 体系）。 */
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENT_TYPES =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, Xlvergilbaubles.MODID);

    /**
     * 附件句柄（旧 {@code Capability<Handler>}）：取用改走 {@link Player#getData}。
     *
     * <p>1.21.1 的 NeoForge 删掉了 {@code Capability}/{@code ICapabilityProvider} 与惰性能力包装整套，
     * 玩家级持久数据改用 data attachment：默认值由 {@code serializable} 的工厂给出，
     * 序列化走 {@link Handler#serializeNBT(HolderLookup.Provider)}，随实体 NBT 落盘。</p>
     */
    public static final Supplier<AttachmentType<Handler>> ADAPTATION = ATTACHMENT_TYPES.register("adaptation",
            () -> AttachmentType.serializable(holder -> new Handler()).build());

    private static final String TAG_INSTANCES = "instances";
    private static final String TAG_ADAPT_FACTOR = "adaptFactor";
    private static final String TAG_DECAY_TICKS = "decayTicks";
    private static final String TAG_MAX_COUNT = "maxAdaptCount";
    private static final String TAG_LAST_HIT = "lastHitTick";
    private static final String TAG_MEMORY = "memory";
    private static final String TAG_COUNTS = "counts";

    private XlAdaptationCapability() {
    }

    // ------------------------------------------------------------------ 门面

    /** 取能力实例；实体为 null 时返回 {@code null}（任何 LivingEntity 都有 data attachment）。 */
    @Nullable
    public static Handler get(@Nullable LivingEntity entity) {
        if (entity == null) {
            return null;
        }
        return entity.getData(ADAPTATION);
    }

    /** 是否有任何在册的适应条目（旧 {@code Handler#hasAny}，伤害事件的第一道守卫）。 */
    public static boolean hasAny(@Nullable LivingEntity entity) {
        Handler handler = get(entity);
        return handler != null && handler.hasAny();
    }

    /**
     * 记一次受击并返回「该伤害类型当前的层数」。
     *
     * <p>同时完成三件事：① 按 {@code decayTicks} 惰性判定过期；② 刷新实例配置
     * （换档/换改装件后立刻按新配置算，旧实现只在装备时注册一次，换档后配置是陈旧的）；
     * ③ 叠层并按 {@code maxCount} 封顶。</p>
     *
     * @return 受击后的层数；没有能力实例（非玩家）时返回 {@code 0}
     */
    public static int recordHit(@Nullable LivingEntity entity, String instanceId, String hitKey,
            double adaptFactor, int decayTicks, int maxCount) {
        Handler handler = get(entity);
        if (handler == null) {
            return 0;
        }
        AdaptInstance instance = handler.register(instanceId, adaptFactor, decayTicks, maxCount);
        return instance.record(hitKey, gameTimeOf(entity));
    }

    /** 读某伤害类型当前的层数（调试 / tooltip 用），没有记录返回 {@code 0}。 */
    public static int stacks(@Nullable LivingEntity entity, String instanceId, String hitKey) {
        Handler handler = get(entity);
        return handler == null ? 0 : handler.stacks(instanceId, hitKey);
    }

    /**
     * 卸下改装件 / 未装配时调用：丢掉这一族的全部记忆（旧 {@code unregister} 语义）。
     *
     * <p><b>注销不存在的族是空操作</b>（{@link Handler#unregister} 走 {@code Map#remove}），
     * 所以调用方可以把同一系列所有档位的 id 一起注销，不必先判「有没有叠过层」；
     * {@code null} / 空 id 同样直接忽略，不会抛异常。实体为 {@code null}
     * （卸载钩子拿不到持有者）时同样是空操作。</p>
     */
    public static void unregister(@Nullable LivingEntity entity, @Nullable String instanceId) {
        if (instanceId == null || instanceId.isEmpty()) {
            return;
        }
        Handler handler = get(entity);
        if (handler != null) {
            handler.unregister(instanceId);
        }
    }

    /** 清空全部族（死亡时调用）。 */
    public static void clear(@Nullable LivingEntity entity) {
        Handler handler = get(entity);
        if (handler != null) {
            handler.clear();
        }
    }

    /**
     * 每 tick 的衰减清扫：把已过期的实例整族摘掉。
     *
     * @return 本次是否清掉了东西
     */
    public static boolean tickDecay(@Nullable LivingEntity entity) {
        Handler handler = get(entity);
        return handler != null && handler.tickDecay(gameTimeOf(entity));
    }

    private static long gameTimeOf(LivingEntity entity) {
        Level level = entity.level();
        return level == null ? 0L : level.getGameTime();
    }

    // ------------------------------------------------------------------ 单个族的状态

    /**
     * 一族改装件（如苦痛三档）的适应状态。
     *
     * <p>{@code memory} 只用于「保持最近受击类型的顺序」与调试可读性，真正的层数在
     * {@code counts} 里；两者必须同时清空。</p>
     */
    public static final class AdaptInstance {
        // 防止持续生成新伤害类型时，单个实体的内存和存档无限增长。
        static final int MAX_TYPES = 256;

        private double adaptFactor;
        private int decayTicks;
        private int maxAdaptCount;
        private long lastHitTick = -1L;
        private final List<String> memory = new ArrayList<>();
        private final Map<String, Integer> counts = new HashMap<>();

        AdaptInstance(double adaptFactor, int decayTicks, int maxAdaptCount) {
            this.adaptFactor = adaptFactor;
            this.decayTicks = Math.max(1, decayTicks);
            this.maxAdaptCount = Math.max(1, maxAdaptCount);
        }

        /** 配置刷新：只改参数，不动已积累的记忆（换档/改配置后下一次受击即生效）。 */
        void refresh(double adaptFactor, int decayTicks, int maxAdaptCount) {
            this.adaptFactor = adaptFactor;
            this.decayTicks = Math.max(1, decayTicks);
            this.maxAdaptCount = Math.max(1, maxAdaptCount);
        }

        public double adaptFactor() {
            return adaptFactor;
        }

        public int decayTicks() {
            return decayTicks;
        }

        public int maxAdaptCount() {
            return maxAdaptCount;
        }

        public long lastHitTick() {
            return lastHitTick;
        }

        public int stacks(String hitKey) {
            return counts.getOrDefault(hitKey, 0);
        }

        /** {@code decayTicks} 内没挨打 → 整族清零。返回是否真的清了。 */
        boolean checkDecay(long currentTick) {
            if (lastHitTick < 0L) {
                return false;
            }
            if (currentTick - lastHitTick > decayTicks) {
                memory.clear();
                counts.clear();
                lastHitTick = -1L;
                return true;
            }
            return false;
        }

        /** 记一次受击：同类型叠层（封顶 {@code maxAdaptCount}），换类型重头算。 */
        int record(String hitKey, long currentTick) {
            checkDecay(currentTick);
            lastHitTick = currentTick;
            if (hitKey == null) {
                return 0;
            }
            if (memory.contains(hitKey)) {
                memory.remove(hitKey);
                memory.add(0, hitKey);
                int count = Math.min(counts.getOrDefault(hitKey, 1) + 1, maxAdaptCount);
                counts.put(hitKey, count);
                return count;
            }
            if (memory.size() >= MAX_TYPES) {
                counts.remove(memory.remove(memory.size() - 1));
            }
            memory.add(0, hitKey);
            counts.put(hitKey, 1);
            return 1;
        }

        CompoundTag serializeNBT() {
            CompoundTag tag = new CompoundTag();
            tag.putDouble(TAG_ADAPT_FACTOR, adaptFactor);
            // 旧工程按「秒」存（decaySeconds），这里同样存秒，读回时再乘 20，跨版本读数不漂
            tag.putInt(TAG_DECAY_TICKS, decayTicks / 20);
            tag.putInt(TAG_MAX_COUNT, maxAdaptCount);
            tag.putLong(TAG_LAST_HIT, lastHitTick);
            ListTag list = new ListTag();
            memory.forEach(key -> list.add(StringTag.valueOf(key)));
            tag.put(TAG_MEMORY, list);
            CompoundTag countTag = new CompoundTag();
            counts.forEach(countTag::putInt);
            tag.put(TAG_COUNTS, countTag);
            return tag;
        }

        static AdaptInstance deserializeNBT(CompoundTag tag) {
            AdaptInstance instance = new AdaptInstance(
                    tag.getDouble(TAG_ADAPT_FACTOR),
                    tag.getInt(TAG_DECAY_TICKS) * 20,
                    tag.getInt(TAG_MAX_COUNT));
            instance.lastHitTick = tag.getLong(TAG_LAST_HIT);
            if (tag.contains(TAG_MEMORY, Tag.TAG_LIST)) {
                ListTag list = tag.getList(TAG_MEMORY, Tag.TAG_STRING);
                CompoundTag countTag = tag.getCompound(TAG_COUNTS);
                // 旧档按最近使用顺序存储；跳过重复键和没有对应记忆的孤立计数。
                for (int i = 0; i < list.size() && instance.memory.size() < MAX_TYPES; i++) {
                    String key = list.getString(i);
                    if (instance.counts.containsKey(key)) continue;
                    instance.memory.add(key);
                    instance.counts.put(key, Math.max(1, Math.min(instance.maxAdaptCount, countTag.getInt(key))));
                }
            }
            return instance;
        }
    }

    // ------------------------------------------------------------------ 数据体

    /** 全部族的数据体，随实体 NBT 序列化。 */
    public static final class Handler implements INBTSerializable<CompoundTag> {

        private final Map<String, AdaptInstance> instances = new LinkedHashMap<>();

        public boolean hasAny() {
            return !instances.isEmpty();
        }

        /** 取（必要时创建/刷新）一族实例。 */
        public AdaptInstance register(String id, double adaptFactor, int decayTicks, int maxAdaptCount) {
            AdaptInstance instance = instances.get(id);
            if (instance == null) {
                instance = new AdaptInstance(adaptFactor, decayTicks, maxAdaptCount);
                instances.put(id, instance);
            } else {
                instance.refresh(adaptFactor, decayTicks, maxAdaptCount);
            }
            return instance;
        }

        @Nullable
        public AdaptInstance instance(String id) {
            return instances.get(id);
        }

        /** 摘掉一族；该族不在册时是空操作（{@code Map#remove} 语义，重复注销无副作用）。 */
        public void unregister(String id) {
            instances.remove(id);
        }

        public void clear() {
            instances.clear();
        }

        public int stacks(String id, String hitKey) {
            AdaptInstance instance = instances.get(id);
            return instance == null ? 0 : instance.stacks(hitKey);
        }

        /** 摘掉所有已过期的族。返回是否清掉了东西。 */
        public boolean tickDecay(long currentTick) {
            boolean[] cleared = {false};
            instances.entrySet().removeIf(entry -> {
                if (entry.getValue().checkDecay(currentTick)) {
                    cleared[0] = true;
                    return true;
                }
                return false;
            });
            return cleared[0];
        }

        /**
         * 跨维度/重生复制（来自旧玩家的实例）。
         *
         * <p>走一次 NBT 往返而不是共享对象：旧实体在克隆窗口里仍然活着，
         * 共享同一批 {@link AdaptInstance} 会让两边的叠层互相串。</p>
         */
        public void copyFrom(Handler other) {
            if (other == null || other == this) {
                return;
            }
            instances.clear();
            other.instances.forEach((id, instance) -> instances.put(id,
                    AdaptInstance.deserializeNBT(instance.serializeNBT())));
        }

        @Override
        public CompoundTag serializeNBT(HolderLookup.Provider provider) {
            CompoundTag tag = new CompoundTag();
            CompoundTag all = new CompoundTag();
            instances.forEach((id, instance) -> all.put(id, instance.serializeNBT()));
            tag.put(TAG_INSTANCES, all);
            return tag;
        }

        @Override
        public void deserializeNBT(HolderLookup.Provider provider, CompoundTag tag) {
            instances.clear();
            if (tag == null || !tag.contains(TAG_INSTANCES, Tag.TAG_COMPOUND)) {
                return;
            }
            CompoundTag all = tag.getCompound(TAG_INSTANCES);
            for (String id : all.getAllKeys()) {
                instances.put(id, AdaptInstance.deserializeNBT(all.getCompound(id)));
            }
        }
    }
}
