package com.xlxyvergil.xlvergilbaubles.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

/**
 * 光树：一个「只有渲染、没有逻辑」的纯表现实体。
 *
 * <p><b>为什么是实体而不是粒子：</b>整棵树是一张上万面的封闭网格，只能由实体渲染器逐帧提交；
 * 粒子系统每帧要维护上万个体素，且无法做背面剔除。</p>
 *
 * <p><b>为什么不需要同步进度：</b>生长进度由 {@code level().getGameTime()} 在两端各自推算，
 * 客户端拿到的出生时刻与服务器一致（同一条 AddEntity 包），所以只同步「实体存在」就够了。
 * 这也是把 {@code updateInterval} 设成 {@link Integer#MAX_VALUE} 的原因 —— 它是个静态物体。</p>
 *
 * <p><b>必须自杀：</b>实体会被写进区块存档，忘了 {@link #discard()} 就是永久残留。</p>
 *
 * <p><b>1.21.1 改写点</b>：{@code defineSynchedData} 变成
 * {@code defineSynchedData(SynchedEntityData.Builder)} —— 1.20.5 起同步字段必须交给 builder，
 * 不能直接往 {@code entityData} 里塞。</p>
 */
public class AltarTreeEntity extends Entity {

    /** 生长时长（tick）。到点前只画「已长出的那部分」。 */
    public static final int GROW_TICKS = 120;
    /** 满状态保持时长。 */
    public static final int HOLD_TICKS = 100;
    /** 淡出时长。 */
    public static final int FADE_TICKS = 60;

    /** 出生时刻；-1 表示还没取到（客户端首帧渲染早于首个 tick）。 */
    private int birth = -1;

    public AltarTreeEntity(EntityType<?> type, Level level) {
        super(type, level);
        // 不做任何物理与碰撞：它是一团光，玩家能直接穿过去
        this.noPhysics = true;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        // 无同步字段：进度是本地按游戏刻推算的
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        // 不落盘任何状态：重进世界时由出生时刻重新推算即可（且它本来就会自行消亡）
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        // 同上
    }

    @Override
    public void tick() {
        super.tick();
        if (birth < 0) {
            birth = (int) level().getGameTime();
        }
        if (age() > GROW_TICKS + HOLD_TICKS + FADE_TICKS) {
            discard();
        }
    }

    /** 已存在的刻数（客户端与服务端各自推算，值一致）。 */
    public int age() {
        if (birth < 0) {
            return 0;
        }
        return (int) (level().getGameTime() - birth);
    }

    /** 生长进度 0..1。 */
    public float progress(float partialTick) {
        return Math.min(1.0F, (age() + partialTick) / GROW_TICKS);
    }

    /** 当前透明度系数 0..1（含淡出）。 */
    public float fade(float partialTick) {
        float t = age() + partialTick;
        if (t <= GROW_TICKS + HOLD_TICKS) {
            return 1.0F;
        }
        return Math.max(0.0F, 1.0F - (t - GROW_TICKS - HOLD_TICKS) / FADE_TICKS);
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean canBeCollidedWith() {
        return false;
    }

    /**
     * 视锥剔除用的包围盒。默认返回实体自身的 1×1 盒，而树冠要展开到 30 格开外、
     * 高 40 格，不放大就会「正要看见树冠时整棵树突然消失」。
     */
    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(44.0, 44.0, 44.0);
    }
}
