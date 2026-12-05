package com.xlxyvergil.xlvergilbaubles.client;

import net.neoforged.neoforge.common.NeoForge;
import com.mojang.blaze3d.platform.InputConstants;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;

/**
 * 探索高亮的客户端键位与目标缓存（仅客户端）。
 *
 * <p>相对旧实现的两处收拢（语义不变）：
 * <ol>
 *   <li>旧工程 {@code LootrHighlightClientData} / {@code SpawnerHighlightClientData} 是两份
 *       几乎逐行相同的类，这里合成 {@link HighlightTargets} 的两个实例
 *       （{@link #LOOTR} / {@link #SPAWNER}），计时与过期逻辑只有一份。</li>
 *   <li>箱子/矿车分色（旧工程在客户端按 AABB 里有没有矿车来猜）保留：服务端只发坐标，
 *       分组仍在客户端做，避免给网络包加字段。</li>
 * </ol></p>
 *
 * <p>计时用 {@code level.getGameTime()} 而不是系统时钟：单机暂停时游戏时间不走，
 * 线框也跟着暂停，不会出现「切出去喝口水回来，高亮已经过期」。</p>
 */
@EventBusSubscriber(modid = Xlvergilbaubles.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class HighlightSkillKeys {

    /** 高亮键：默认 V（沿用旧工程习惯，与新工程的结界键同键位、同为技能键语义）。 */
    public static final KeyMapping ACTIVATE = new KeyMapping(
            "key.xlvergilbaubles.activate_highlight",
            InputConstants.Type.KEYSYM,
            InputConstants.KEY_V,
            "key.categories.xlvergilbaubles");

    /** 高亮窗口时长（tick）：30 秒。 */
    public static final long DURATION_TICKS = 30L * 20L;

    /** Lootr 目标（箱子绿框 / 矿车蓝框）。 */
    public static final HighlightTargets LOOTR = new HighlightTargets();

    /** 刷怪笼目标（红框）。 */
    public static final HighlightTargets SPAWNER = new HighlightTargets();

    private HighlightSkillKeys() {
    }

    @SubscribeEvent
    public static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
        event.register(ACTIVATE);
    }

    /** 抽干本 tick 排队的点击（理由同 {@link ZhenWoBarrierKeys#drainClick()}）。 */
    public static boolean drainClick() {
        boolean pressed = false;
        while (ACTIVATE.consumeClick()) {
            pressed = true;
        }
        return pressed;
    }

    /** 断线/退出世界：清掉两份缓存，否则线框会画在下一个世界不存在的坐标上。 */
    public static void clearAll() {
        LOOTR.clear();
        SPAWNER.clear();
    }

    /**
     * 一份带过期时间的坐标集合（只存服务端下发的坐标，不存任何服务端状态）。
     */
    public static final class HighlightTargets {

        private final Set<BlockPos> positions = new HashSet<>();
        private final Set<BlockPos> chestPositions = new HashSet<>();
        private final Set<BlockPos> minecartPositions = new HashSet<>();
        private long expiresAt;

        private HighlightTargets() {
        }

        /** 覆盖式写入（服务端每次下发都是完整列表，不做增量合并）。 */
        public void set(@Nullable Collection<BlockPos> positions) {
            this.chestPositions.clear();
            this.minecartPositions.clear();
            this.positions.clear();
            if (positions != null) {
                this.positions.addAll(positions);
            }
            this.expiresAt = nowTicks() + DURATION_TICKS;
        }

        /**
         * Lootr 专用写入：在<b>收包那一刻</b>把坐标分成「箱子」与「矿车」两桶。
         *
         * <p>分组放在收包时而不是每帧：分组要查实体（{@code getEntitiesOfClass}），
         * 每帧对每个坐标查一次纯属浪费；而战利品矿车一旦停下就不再移动，收到包时的
         * 判断足以让绿/蓝两色的归属正确。</p>
         */
        public void setLootr(@Nullable Collection<BlockPos> positions) {
            set(positions);
            if (positions == null) {
                return;
            }
            for (BlockPos pos : positions) {
                if (isMinecartAt(Minecraft.getInstance().level, pos)) {
                    this.minecartPositions.add(pos);
                } else {
                    this.chestPositions.add(pos);
                }
            }
        }

        public void clear() {
            this.positions.clear();
            this.chestPositions.clear();
            this.minecartPositions.clear();
            this.expiresAt = 0L;
        }

        /** 是否仍在 30 秒窗口内且非空。 */
        public boolean isActive() {
            return !this.positions.isEmpty() && nowTicks() < this.expiresAt;
        }

        public Set<BlockPos> positions() {
            return this.positions;
        }

        /** 箱子桶（绿框）。 */
        public Set<BlockPos> chestPositions() {
            return this.chestPositions;
        }

        /** 矿车桶（蓝框）。 */
        public Set<BlockPos> minecartPositions() {
            return this.minecartPositions;
        }

        /** 该坐标上是否压着矿车（Lootr 战利品矿车与箱子共用同一套坐标列表）。 */
        private static boolean isMinecartAt(@Nullable Level level, BlockPos pos) {
            if (level == null) {
                return false;
            }
            AABB search = new AABB(pos).inflate(0.5D);
            return !level.getEntitiesOfClass(AbstractMinecart.class, search).isEmpty();
        }

        private static long nowTicks() {
            Level level = Minecraft.getInstance().level;
            return level == null ? 0L : level.getGameTime();
        }
    }
}
