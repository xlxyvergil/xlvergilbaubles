package com.xlxyvergil.xlvergilbaubles.capability;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import javax.annotation.Nullable;

import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;

import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.CapabilityManager;
import net.minecraftforge.common.capabilities.CapabilityToken;
import net.minecraftforge.common.capabilities.ICapabilitySerializable;
import net.minecraftforge.common.util.LazyOptional;

/**
 * 玩家持久数据能力（S13 从旧 {@code TccPlayerDataCapability} 搬来的玩家级账本）。
 *
 * <p><b>存什么</b>：只存「玩家级、跨存档事件、不属于原版 stats」的东西 —— 成就进度（按
 * advancement id 记）、模组自定义计数器、到访过的群系 / 维度集合。原版已有的统计
 * （{@code minecraft:mob_kills}、{@code play_time} 等）继续走原版 stats，不在这里抄一份。</p>
 *
 * <p><b>为什么是 capability 而不是 {@code persistentData}</b>：{@code persistentData} 是
 * 「谁都能写、键名全靠约定」的公共抽屉，写进去的数据没有归属、没人负责序列化时机；
 * capability 由 Forge 随实体 NBT 一起读写与跨维度克隆，语义和旧工程一致。</p>
 *
 * <p><b>只给 Player</b>：{@link XlCapabilityEvents#onAttachCapabilities} 只对
 * {@link Player} 挂 provider。女仆 / 一般生物不需要这份账本（旧工程挂在所有
 * {@code LivingEntity} 上，是过度挂载）。</p>
 *
 * <p><b>旧数据迁移</b>：S13 之前本工程把成就进度写在 {@code player.getPersistentData()} 的
 * {@code XlvbAchProgress} / {@code XlvbAchCounters} / {@code XlvbVisitedBiomes} /
 * {@code XlvbVisitedDimensions} 四个键里。首次取用本能力时会把它们导入并<b>删掉旧键</b>
 * （{@link #migrateFromPersistentData}），导入后本能力是唯一数据源，不会出现两套并存。</p>
 */
public final class XlPlayerDataCapability {

    /** 能力 id（{@code xlvergilbaubles:player_data}，旧的 tcc 版本为 {@code tcc:player_data}）。 */
    public static final ResourceLocation ID = Xlvergilbaubles.id("player_data");

    /** 能力句柄。Forge 47.x 的获取方式：{@link CapabilityManager#get} + 匿名 {@link CapabilityToken}。 */
    public static final Capability<Handler> CAPABILITY = CapabilityManager.get(new CapabilityToken<>() {
    });

    /** 迁移用：S13 之前写在 persistentData 里的成就进度键。 */
    public static final String LEGACY_PROGRESS = "XlvbAchProgress";
    /** 迁移用：S13 之前写在 persistentData 里的自定义计数器键。 */
    public static final String LEGACY_COUNTERS = "XlvbAchCounters";
    /** 迁移用：S13 之前写在 persistentData 里的到访群系键。 */
    public static final String LEGACY_BIOMES = "XlvbVisitedBiomes";
    /** 迁移用：S13 之前写在 persistentData 里的到访维度键。 */
    public static final String LEGACY_DIMENSIONS = "XlvbVisitedDimensions";

    private static final String TAG_PROGRESS = "achievementProgress";
    private static final String TAG_COUNTERS = "counters";
    private static final String TAG_BIOMES = "visitedBiomes";
    private static final String TAG_DIMENSIONS = "visitedDimensions";

    private XlPlayerDataCapability() {
    }

    /**
     * 取玩家的能力实例；玩家没有该能力（非 Player、或注册顺序出错）时返回 {@code null}。
     *
     * <p>取用时顺手做一次旧 persistentData 迁移（幂等：导完即删旧键）。</p>
     */
    @Nullable
    public static Handler get(@Nullable Player player) {
        if (player == null) {
            return null;
        }
        Handler handler = player.getCapability(CAPABILITY).resolve().orElse(null);
        if (handler != null) {
            handler.migrateFromPersistentData(player.getPersistentData());
        }
        return handler;
    }

    // ------------------------------------------------------------------ 数据结构

    /**
     * 数据体。字段全部是「键 → 值」的平面结构，序列化时整份写出，不做增量合并。
     */
    public static final class Handler {

        private final Map<String, Integer> achievementProgress = new HashMap<>();
        private final Map<String, Integer> counters = new HashMap<>();
        private final Set<String> visitedBiomes = new HashSet<>();
        private final Set<String> visitedDimensions = new HashSet<>();

        // -------------------------------------------------------------- 成就进度

        public int progress(String advancementId) {
            return achievementProgress.getOrDefault(advancementId, 0);
        }

        public void setProgress(String advancementId, int value) {
            if (advancementId == null) {
                return;
            }
            if (value == 0) {
                achievementProgress.remove(advancementId);
            } else {
                achievementProgress.put(advancementId, value);
            }
        }

        // -------------------------------------------------------------- 计数器

        public int counter(String key) {
            return counters.getOrDefault(key, 0);
        }

        public void setCounter(String key, int value) {
            if (key == null) {
                return;
            }
            if (value == 0) {
                counters.remove(key);
            } else {
                counters.put(key, value);
            }
        }

        public int addCounter(String key, int delta) {
            int value = counter(key) + delta;
            setCounter(key, value);
            return value;
        }

        // -------------------------------------------------------------- 群系 / 维度

        public boolean hasVisitedBiome(String biomeId) {
            return visitedBiomes.contains(biomeId);
        }

        public void addVisitedBiome(String biomeId) {
            if (biomeId != null) {
                visitedBiomes.add(biomeId);
            }
        }

        public boolean hasVisitedDimension(String dimensionId) {
            return visitedDimensions.contains(dimensionId);
        }

        public void addVisitedDimension(String dimensionId) {
            if (dimensionId != null) {
                visitedDimensions.add(dimensionId);
            }
        }

        // -------------------------------------------------------------- 只读快照（同步给客户端用）

        /**
         * 成就进度的只读副本（{@code advancement id → 进度}）。
         *
         * <p>tooltip 在客户端渲染，而本能力只在服务端可用，所以进度必须由服务端主动下发；
         * 这里返回副本，避免同步线程直接读到正在被事件线程改写的 HashMap。</p>
         */
        public Map<String, Integer> progressSnapshot() {
            return new HashMap<>(achievementProgress);
        }

        /** 自定义计数器的只读副本（{@code 计数器键 → 值}，含子击杀进度）。 */
        public Map<String, Integer> counterSnapshot() {
            return new HashMap<>(counters);
        }

        /** 到访群系的只读副本。 */
        public Set<String> visitedBiomeSnapshot() {
            return new HashSet<>(visitedBiomes);
        }

        /** 到访维度的只读副本。 */
        public Set<String> visitedDimensionSnapshot() {
            return new HashSet<>(visitedDimensions);
        }

        // -------------------------------------------------------------- 维护

        /** 调试/测试用：清空进度与计数器（不动群系/维度记录，旧工程同款）。 */
        public void clearProgressAndCounters() {
            achievementProgress.clear();
            counters.clear();
        }

        /** 跨维度/重生复制（来自旧玩家的实例）。 */
        public void copyFrom(Handler other) {
            if (other == null || other == this) {
                return;
            }
            achievementProgress.clear();
            achievementProgress.putAll(other.achievementProgress);
            counters.clear();
            counters.putAll(other.counters);
            visitedBiomes.clear();
            visitedBiomes.addAll(other.visitedBiomes);
            visitedDimensions.clear();
            visitedDimensions.addAll(other.visitedDimensions);
        }

        /**
         * 把 S13 之前写在 persistentData 里的四个键导入本实例，随后删除旧键。
         *
         * <p>只在旧键存在时动手；每次取用都会调一次，删掉旧键后自然变成空操作。</p>
         */
        public void migrateFromPersistentData(CompoundTag playerData) {
            if (playerData == null || playerData.isEmpty()) {
                return;
            }
            boolean touched = false;
            if (playerData.contains(LEGACY_PROGRESS, Tag.TAG_COMPOUND)) {
                CompoundTag progress = playerData.getCompound(LEGACY_PROGRESS);
                for (String key : progress.getAllKeys()) {
                    achievementProgress.put(key, progress.getInt(key));
                }
                playerData.remove(LEGACY_PROGRESS);
                touched = true;
            }
            if (playerData.contains(LEGACY_COUNTERS, Tag.TAG_COMPOUND)) {
                CompoundTag legacyCounters = playerData.getCompound(LEGACY_COUNTERS);
                for (String key : legacyCounters.getAllKeys()) {
                    counters.put(key, legacyCounters.getInt(key));
                }
                playerData.remove(LEGACY_COUNTERS);
                touched = true;
            }
            if (playerData.contains(LEGACY_BIOMES, Tag.TAG_COMPOUND)) {
                CompoundTag biomes = playerData.getCompound(LEGACY_BIOMES);
                visitedBiomes.addAll(biomes.getAllKeys());
                playerData.remove(LEGACY_BIOMES);
                touched = true;
            }
            if (playerData.contains(LEGACY_DIMENSIONS, Tag.TAG_COMPOUND)) {
                CompoundTag dimensions = playerData.getCompound(LEGACY_DIMENSIONS);
                visitedDimensions.addAll(dimensions.getAllKeys());
                playerData.remove(LEGACY_DIMENSIONS);
                touched = true;
            }
            if (touched) {
                Xlvergilbaubles.LOGGER.info(
                        "[XLVB][capability] 已把 persistentData 里的旧成就账本迁移到 player_data 能力"
                                + "（进度 {} 条 / 计数器 {} 条 / 群系 {} / 维度 {}）",
                        achievementProgress.size(), counters.size(),
                        visitedBiomes.size(), visitedDimensions.size());
            }
        }

        // -------------------------------------------------------------- 序列化

        public CompoundTag serializeNBT() {
            CompoundTag tag = new CompoundTag();
            if (!achievementProgress.isEmpty()) {
                CompoundTag progress = new CompoundTag();
                achievementProgress.forEach(progress::putInt);
                tag.put(TAG_PROGRESS, progress);
            }
            if (!counters.isEmpty()) {
                CompoundTag counterTag = new CompoundTag();
                counters.forEach(counterTag::putInt);
                tag.put(TAG_COUNTERS, counterTag);
            }
            if (!visitedBiomes.isEmpty()) {
                ListTag list = new ListTag();
                visitedBiomes.forEach(id -> list.add(StringTag.valueOf(id)));
                tag.put(TAG_BIOMES, list);
            }
            if (!visitedDimensions.isEmpty()) {
                ListTag list = new ListTag();
                visitedDimensions.forEach(id -> list.add(StringTag.valueOf(id)));
                tag.put(TAG_DIMENSIONS, list);
            }
            return tag;
        }

        public void deserializeNBT(CompoundTag tag) {
            achievementProgress.clear();
            counters.clear();
            visitedBiomes.clear();
            visitedDimensions.clear();
            if (tag == null) {
                return;
            }
            if (tag.contains(TAG_PROGRESS, Tag.TAG_COMPOUND)) {
                CompoundTag progress = tag.getCompound(TAG_PROGRESS);
                for (String key : progress.getAllKeys()) {
                    achievementProgress.put(key, progress.getInt(key));
                }
            }
            if (tag.contains(TAG_COUNTERS, Tag.TAG_COMPOUND)) {
                CompoundTag counterTag = tag.getCompound(TAG_COUNTERS);
                for (String key : counterTag.getAllKeys()) {
                    counters.put(key, counterTag.getInt(key));
                }
            }
            if (tag.contains(TAG_BIOMES, Tag.TAG_LIST)) {
                ListTag list = tag.getList(TAG_BIOMES, Tag.TAG_STRING);
                for (int i = 0; i < list.size(); i++) {
                    visitedBiomes.add(list.getString(i));
                }
            }
            if (tag.contains(TAG_DIMENSIONS, Tag.TAG_LIST)) {
                ListTag list = tag.getList(TAG_DIMENSIONS, Tag.TAG_STRING);
                for (int i = 0; i < list.size(); i++) {
                    visitedDimensions.add(list.getString(i));
                }
            }
        }
    }

    // ------------------------------------------------------------------ provider

    /** 标准 Forge 三件套里的 provider：{@code ICapabilitySerializable<CompoundTag>} + 单个 LazyOptional。 */
    public static final class Provider implements ICapabilitySerializable<CompoundTag> {

        private final Handler handler = new Handler();
        private final LazyOptional<Handler> lazy = LazyOptional.of(() -> handler);

        @Override
        public <T> LazyOptional<T> getCapability(Capability<T> capability, @Nullable Direction side) {
            return capability == CAPABILITY ? lazy.cast() : LazyOptional.empty();
        }

        @Override
        public CompoundTag serializeNBT() {
            return handler.serializeNBT();
        }

        @Override
        public void deserializeNBT(CompoundTag nbt) {
            handler.deserializeNBT(nbt);
        }
    }
}
