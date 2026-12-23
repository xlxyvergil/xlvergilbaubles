package com.xlxyvergil.xlvergilbaubles.client.sound;

import com.xlxyvergil.xlvergilbaubles.block.AltarStructureBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

import java.util.HashMap;
import java.util.Map;

/**
 * 祭坛仪式的循环环境音。
 *
 * <p>原版 {@code Level#playSound} 每次都是从零开始播放、没有连续性，做不出「渐强进入、渐弱退出」，
 * 所以这里自己持有一个循环的 {@link AbstractTickableSoundInstance}，由客户端每 tick 把音量朝目标值推。</p>
 *
 * <p>音量曲线：仪式开头 {@link #FADE_TICKS} 拍内从 0 推到满，结尾 {@link #FADE_TICKS} 拍内推回 0；
 * 中途目标值恒为 1。仪式中断时把目标值直接置 0，声音自己淡出去，不会硬切。</p>
 *
 * <p>由 {@code AltarCoreRenderer#renderHost} 每帧调用 {@link #update(AltarStructureBlockEntity)} 驱动 ——
 * 渲染器本来就在逐帧跑，不需要额外的客户端 tick 钩子。</p>
 */
public class AltarAmbientSound extends AbstractTickableSoundInstance {

    /** 每个祭坛位置对应的正在播放的实例。 */
    private static final Map<BlockPos, AltarAmbientSound> ACTIVE = new HashMap<>();

    /** 满音量。传送门环境音本身偏轻，1.2 才听得出来。 */
    private static final float MAX_VOLUME = 1.2F;

    /** 音高略压低，比原版传送门更沉。 */
    private static final float PITCH = 0.8F;

    /** 每 tick 的音量变化步长：0 → 满约 1.7 秒。 */
    private static final float VOLUME_STEP = 0.03F;

    /**
     * 淡入淡出占用的 tick 数。
     *
     * <p>直接跟 {@link AltarStructureBlockEntity#FADE_TICKS} 走：法阵、金色核心、环境音三者必须
     * 同一时间开始淡、同一拍淡完，各写一个数字的话迟早对不齐。</p>
     */
    private static final int FADE_TICKS = AltarStructureBlockEntity.FADE_TICKS;

    /** 低于这个音量就认为已经听不见，可以停掉。 */
    private static final float SILENT = 1.0E-3F;

    private final BlockPos origin;
    private float targetVolume;
    private boolean fadingOut;

    private AltarAmbientSound(BlockPos pos) {
        super(SoundEvents.PORTAL_AMBIENT, SoundSource.BLOCKS, RandomSource.create());
        this.origin = pos.immutable();
        this.looping = true;
        // 初始音量必须非零：SoundEngine 在 play 的当下就会把音量过小的实例丢掉，
        // 之后即使把 volume 推上去也不会再播 —— 那样听起来就是「完全没声音」。
        this.volume = SILENT * 10.0F;
        this.pitch = PITCH;
        this.attenuation = Attenuation.LINEAR;
        this.x = pos.getX() + 0.5D;
        this.y = pos.getY() + 0.5D;
        this.z = pos.getZ() + 0.5D;
    }

    /**
     * 每帧同步一次状态：仪式在跑就确保有实例在播、并把目标音量抬到曲线值；
     * 仪式停了就把目标音量压到 0，让 {@link #tick()} 自己淡出。
     */
    public static void update(AltarStructureBlockEntity altar) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            return;
        }

        BlockPos pos = altar.getBlockPos();
        int timer = altar.getTimer();
        boolean running = altar.isRunning() && timer >= 0;
        float want = running ? curve(timer) : 0.0F;

        AltarAmbientSound sound = ACTIVE.get(pos);

        if (want > SILENT) {
            // 实例可能已经被 SoundEngine 自己停掉（换维度、重载音效包），
            // 那样必须重新建一个并重新 play，否则这个位置会一直静音下去。
            if (sound == null || sound.isStopped()) {
                sound = new AltarAmbientSound(pos);
                ACTIVE.put(pos, sound);
                minecraft.getSoundManager().play(sound);
            }
            sound.targetVolume = MAX_VOLUME * want;
            sound.fadingOut = false;
        } else if (sound != null) {
            sound.fadingOut = true;
        }
    }

    /** 退服 / 客户端世界卸载时停掉并清空全部实例，避免静态表跨世界残留。 */
    public static void clearAll() {
        for (AltarAmbientSound sound : ACTIVE.values()) {
            sound.stop();
        }
        ACTIVE.clear();
    }

    /** 仪式音量曲线：头尾各 {@link #FADE_TICKS} 拍线性淡入淡出，中间满值。 */
    private static float curve(int timer) {
        float fadeIn = Mth.clamp(timer / (float) FADE_TICKS, 0.0F, 1.0F);
        float fadeOut = Mth.clamp(
                (AltarStructureBlockEntity.TOTAL_TICKS - timer) / (float) FADE_TICKS, 0.0F, 1.0F);
        return Math.min(fadeIn, fadeOut);
    }

    @Override
    public void tick() {
        if (fadingOut) {
            this.volume = Mth.approach(this.volume, 0.0F, VOLUME_STEP);
            if (this.volume <= SILENT) {
                this.volume = 0.0F;
                ACTIVE.remove(this.origin, this);
                stop();
            }
            return;
        }

        this.volume = Mth.approach(this.volume, this.targetVolume, VOLUME_STEP);
    }

    @Override
    public boolean canPlaySound() {
        return true;
    }
}
