package com.xlxyvergil.xlvergilbaubles.client.particles;

import com.xlxyvergil.xlvergilbaubles.particle.AltarShardParticleOption;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * 祭坛吸收期间的物品碎屑。
 *
 * <p><b>运动完全由这里接管</b>，不走原版粒子的速度积分：构造时记下起点与终点，
 * 每 tick 用 {@link Vec3#lerp} 沿直线插值，走满 {@link #TRAVEL_TICKS} 就
 * {@code remove()}。这样碎屑一定停在金色核心上，不会因为残余速度穿过去 ——
 * 原版 {@code ParticleTypes.ITEM} 做不到这一点，它的水平速度在寿命内衰减不完。</p>
 *
 * <p><b>贴图</b>不用整张物品图标 —— 那样只是「缩小的物品图片在飞」。这里先取物品模型的
 * 粒子图标（{@code getParticleIcon()}），再从这张图里随机抠一块
 * {@link #SHARD_PIXELS}×{@link #SHARD_PIXELS} 的像素当碎屑，所以钻石碎屑是青色小碎块、
 * 铁锭碎屑是灰白小碎块，看得出是从物品上崩下来的。注意
 * {@link ParticleRenderType#TERRAIN_SHEET} 必须配方块图集的 sprite，物品模型的粒子图标
 * 正好来自方块图集，两者对得上。</p>
 *
 * <p><b>1.21.1</b>：{@code ParticleProvider} 的 {@code createParticle} 签名未变
 * （{@code (T, ClientLevel, double x, double y, double z, double xSpeed, double ySpeed, double zSpeed)}），
 * {@code TextureSheetParticle} 仍以 {@code getU0()/getV0()} 等 protected getter 现算 UV。</p>
 */
public class AltarShardParticle extends TextureSheetParticle {

    /**
     * 从起点走到核心需要的 tick 数。
     *
     * <p>直接引用 {@link AltarShardParticleOption#TRAVEL_TICKS}：服务端要用同一个数字
     * 推算收尾淡出什么时候开始，各写一份迟早会漂。</p>
     */
    private static final int TRAVEL_TICKS = AltarShardParticleOption.TRAVEL_TICKS;

    /** 走到终点的判定阈值（格²）；插值已经保证精确到达，这里只防浮点误差。 */
    private static final double ARRIVE_EPSILON = 1.0E-4D;

    /** 从物品贴图里抠出的方形像素边长。3×3 已经足够看清，再大就回到「缩小的物品图」了。 */
    private static final int SHARD_PIXELS = 3;

    private final Vec3 from;
    private final Vec3 to;

    /**
     * 当前这枚碎屑在 atlas 里的 UV。
     *
     * <p>{@code TextureSheetParticle} 自己没有 UV 字段，四个 UV 由 protected 的
     * {@code getU0()/getU1()/getV0()/getV1()} 从 {@code this.sprite} 现算。想要只画 sprite
     * 的一小块，只能覆盖这四个 getter 并把答案存自己的字段里。</p>
     */
    private float shardU0;
    private float shardU1;
    private float shardV0;
    private float shardV1;

    protected AltarShardParticle(ClientLevel level, double x, double y, double z,
                                 AltarShardParticleOption option) {
        // 基类构造器的速度参数给 0：本类不用它的积分，纯靠插值
        super(level, x, y, z, 0.0D, 0.0D, 0.0D);
        this.from = new Vec3(x, y, z);
        this.to = option.target();

        ItemStack stack = option.stack();
        TextureAtlasSprite sprite = Minecraft.getInstance().getItemRenderer()
                .getItemModelShaper().getItemModel(stack).getParticleIcon();
        this.setSprite(sprite);
        cropToShard(sprite, level);

        // 抠的是 3×3 像素，本身已经够小；再按原版 BreakingItemParticle 的量级给个 0.06，
        // 太大会把相邻像素一起糊进来，失去碎屑感。
        this.quadSize = 0.06F;

        this.lifetime = TRAVEL_TICKS;
        this.gravity = 0.0F;
        this.friction = 1.0F;
        this.hasPhysics = false;
        this.xd = 0.0D;
        this.yd = 0.0D;
        this.zd = 0.0D;

        // 初始就落到起点，避免第一帧停在基类默认位置上闪一下
        this.setPos(from.x, from.y, from.z);
    }

    @Override
    public void tick() {
        this.age++;
        double progress = Math.min(1.0D, (double) this.age / TRAVEL_TICKS);
        Vec3 pos = from.lerp(to, progress);
        this.setPos(pos.x, pos.y, pos.z);

        // 线性插值会让碎屑从基座到核心一直保持同样的速度感；
        // 想让它「越靠近越快」可以换成 progress * progress，但那样末段会跳。
        if (progress >= 1.0D || this.getPos().distanceToSqr(this.to) < ARRIVE_EPSILON) {
            this.remove();
        }
    }

    /**
     * 把当前 UV 从「整张 sprite」缩到「sprite 内随机的 3×3 像素块」。
     *
     * <p>以像素为单位算步长而不是写死 1/16 —— 物品图标常是 16×16，但模组作者给
     * 自定义模型配 32×32 甚至更大的粒子图标也很常见，写死会把碎块裁歪。</p>
     */
    private void cropToShard(TextureAtlasSprite sprite, ClientLevel level) {
        // 尺寸在 SpriteContents 上；TextureAtlasSprite 自己没有 width()/height()
        int width = Math.max(SHARD_PIXELS, sprite.contents().width());
        int height = Math.max(SHARD_PIXELS, sprite.contents().height());
        int originX = level.random.nextInt(width - SHARD_PIXELS + 1);
        int originY = level.random.nextInt(height - SHARD_PIXELS + 1);

        float stepU = (sprite.getU1() - sprite.getU0()) / width;
        float stepV = (sprite.getV1() - sprite.getV0()) / height;

        this.shardU0 = sprite.getU0() + originX * stepU;
        this.shardU1 = this.shardU0 + SHARD_PIXELS * stepU;
        this.shardV0 = sprite.getV0() + originY * stepV;
        this.shardV1 = this.shardV0 + SHARD_PIXELS * stepV;
    }

    @Override
    protected float getU0() {
        return this.shardU0;
    }

    @Override
    protected float getU1() {
        return this.shardU1;
    }

    @Override
    protected float getV0() {
        return this.shardV0;
    }

    @Override
    protected float getV1() {
        return this.shardV1;
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.TERRAIN_SHEET;
    }

    /** 注册进 {@code RegisterParticleProvidersEvent} 的工厂。 */
    public record Provider() implements ParticleProvider<AltarShardParticleOption> {
        @Override
        public Particle createParticle(AltarShardParticleOption option, ClientLevel level,
                                       double x, double y, double z,
                                       double xSpeed, double ySpeed, double zSpeed) {
            return new AltarShardParticle(level, x, y, z, option);
        }
    }
}
