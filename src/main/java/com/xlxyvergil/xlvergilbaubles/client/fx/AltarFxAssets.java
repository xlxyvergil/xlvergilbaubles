package com.xlxyvergil.xlvergilbaubles.client.fx;

import com.lowdragmc.lowdraglib2.Platform;
import com.lowdragmc.lowdraglib2.math.GradientColor;
import com.lowdragmc.photon.client.fx.FX;
import com.lowdragmc.photon.client.gameobject.emitter.beam.BeamConfig;
import com.lowdragmc.photon.client.gameobject.emitter.beam.BeamEmitter;
import com.lowdragmc.photon.client.gameobject.emitter.data.EmissionSetting;
import com.lowdragmc.photon.client.gameobject.emitter.data.MaterialSetting;
import com.lowdragmc.photon.client.gameobject.emitter.data.RendererSetting;
import com.lowdragmc.photon.client.gameobject.emitter.data.ValueSpace;
import com.lowdragmc.photon.client.gameobject.emitter.data.material.TextureMaterial;
import com.lowdragmc.photon.client.gameobject.emitter.data.number.Constant;
import com.lowdragmc.photon.client.gameobject.emitter.data.number.NumberFunction;
import com.lowdragmc.photon.client.gameobject.emitter.data.number.NumberFunction3;
import com.lowdragmc.photon.client.gameobject.emitter.data.number.RandomConstant;
import com.lowdragmc.photon.client.gameobject.emitter.data.number.color.Gradient;
import com.lowdragmc.photon.client.gameobject.emitter.data.number.color.RandomGradient;
import com.lowdragmc.photon.client.gameobject.emitter.data.number.curve.Curve;
import com.lowdragmc.photon.client.gameobject.emitter.data.number.curve.ECBCurves;
import com.lowdragmc.photon.client.gameobject.emitter.data.shape.Circle;
import com.lowdragmc.photon.client.gameobject.emitter.data.shape.Cone;
import com.lowdragmc.photon.client.gameobject.emitter.data.shape.Dot;
import com.lowdragmc.photon.client.gameobject.emitter.data.shape.Sphere;
import com.lowdragmc.photon.client.gameobject.emitter.particle.ParticleConfig;
import com.lowdragmc.photon.client.gameobject.emitter.particle.ParticleEmitter;
import com.lowdragmc.photon.client.gameobject.emitter.particle.ParticleRendererSetting;
import com.lowdragmc.photon.gui.editor.FXProject;
import com.mojang.blaze3d.platform.GlStateManager;
import com.xlxyvergil.xlvergilbaubles.altar.AltarLayout;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.ResourceLocation;
import org.joml.Vector3f;

import java.io.File;
import java.io.IOException;

/**
 * 祭坛特效的 .fx 资源生成器 —— 把默认参数写成 Photon 编辑器可打开的工程与运行时资源。
 *
 * <h3>产物与目录（Photon 2.x / LDLib2）</h3>
 * <ul>
 *   <li>{@code ldlib2/assets/xlvergilbaubles/fx/<name>.fx}：压缩 NBT，
 *       {@code FXHelper.getFX(xlvergilbaubles:<name>)} 直接读它（走资源管理器，
 *       LDLib2 注入的 {@code ldlib2} 资源包把整个 assets 目录挂上来，发布后玩家也可用资源包覆盖）。</li>
 *   <li>{@code ldlib2/projects/fxproj/<name>.fxproj}：未压缩 NBT 工程文件，
 *       {@code /photon_editor} → File → Open Project 打开后可视化调参，
 *       改完 File → Export → FX 导出回同名 .fx 即生效（{@code /xlvb fx reload} 清缓存）。</li>
 * </ul>
 *
 * <h3>只生成一次</h3>
 * <p>文件已存在就跳过 —— 玩家在编辑器里改过的参数不会被启动覆盖。
 * 想恢复默认：删掉对应文件再 {@code /xlvb fx reload}。</p>
 *
 * <h3>发射器的局部坐标约定</h3>
 * <p>所有 .fx 的原点都是「宿主格中心、y=方块底面」。运行时绑定代码只负责
 * 平移/旋转到世界位置，效果内部的高度偏移（法阵 16 格、核心 4.5 格）写在
 * shape.position 里 —— 编辑器里看到的就是最终相对布局。</p>
 *
 * <h3>Photon 2.x 相对 1.1.17 的适配（详见移植说明）</h3>
 * <ul>
 *   <li>{@code FX.getMainFX().objects()} → {@code FX.getFxData().objects()}；序列化需要
 *       {@link HolderLookup.Provider}，根标签即 {@code fx.serializeNBT(provider)}（含 fxData），
 *       并打上 {@code version=FXProject.VERSION} 以免被当成旧版走 datafixer。</li>
 *   <li>材质从 {@code cfg.material} 移到 {@code cfg.renderer.getMaterials()}（列表，取第 0 个）。</li>
 *   <li>逐发射器泛光 {@code setBloomEffect/setBloomColor} 已移除 —— 2.x 泛光改为全局后处理
 *       （PhotonConfig.enable_bloom，按 HDR 亮度阈值），这里不再逐发射器设置。</li>
 *   <li>{@code RandomConstant} 去掉第三参（isDecimals）；{@code Curve.setCurves} 改为对
 *       {@code getCurves().getSegments()} 清空重填；{@code GradientColor} 的 RGB 合并为
 *       {@code getRgbP()}（Vector4f），alpha 仍是 {@code getAP()}。</li>
 *   <li>能量流 / 反向输出流改 {@code looping=true}：2.x 的 {@code ParticleEmitter.reset()} 会清空
 *       在飞粒子，1.1.17 的「每 tick reset 续命」不再可用，改由常驻循环 + 窗口外显式 destroy 收尾。</li>
 * </ul>
 */
public final class AltarFxAssets {

    /** 效果名清单：与 FXHelper.getFX 的 path 一一对应。 */
    public static final String STREAM = "altar_stream";
    public static final String OUTFLOW = "altar_outflow";
    public static final String BEAM = "altar_beam";
    public static final String TARGET_BEAM = "altar_target_beam";
    public static final String RING = "altar_ring";
    public static final String RING_INNER = "altar_ring_inner";
    public static final String RING_OUTER = "altar_ring_outer";
    public static final String SIGIL_DUST = "altar_sigil_dust";
    public static final String RUNE_SPARK = "altar_rune_spark";
    public static final String VEIL = "altar_veil";
    public static final String RUNE_BEAMS = "altar_rune_beams";
    public static final String SIGIL_GLOW = "altar_sigil_glow";
    public static final String PULSE_RING = "altar_pulse_ring";
    public static final String EDGE_OVERFLOW = "altar_edge_overflow";
    public static final String HALO = "altar_halo";
    public static final String PILLAR = "altar_pillar";
    public static final String BURST_ABSORB = "altar_burst_absorb";
    public static final String BURST_OUTPUT = "altar_burst_output";

    private static final String[] ALL = {
            STREAM, OUTFLOW, BEAM, TARGET_BEAM, RING, RING_INNER, RING_OUTER, SIGIL_DUST, RUNE_SPARK, VEIL,
            RUNE_BEAMS, SIGIL_GLOW, PULSE_RING, EDGE_OVERFLOW, HALO, PILLAR, BURST_ABSORB, BURST_OUTPUT
    };

    // ── 默认配色（ARGB）：法阵金 / 悬浮花粉紫 ─────────────────────
    private static final int C_GOLD = 0xFFFFD27A;
    private static final int C_PINK = 0xFFFF8FE4;
    private static final int C_VIOLET = 0xFFC05CFF;
    private static final int C_WHITE_HOT = 0xFFFFF3D6;
    private static final int C_BEAM = 0xFFFFE9B0;

    // ── 几何常量（与 AltarSigilClient / AltarStructureBlockEntity 同源）──
    private static final float SIGIL_Y = 16.0F;
    private static final float SIGIL_HALF = 16.0F; // 外框半宽（= 预览里的 R），光刃环半径按它的比例避开符文带
    private static final float SIGIL_RING_R = 160.2F * (16.0F / 234.0F);
    private static final float CORE_HEIGHT = 4.5F;

    /**
     * 默认参数版本号。改动默认效果参数时 +1 —— 比它旧的生成文件会被重写，
     * 玩家在编辑器里导出后手动把 {@code _xlvb_gen} 改成更大值即可保留自己的版本。
     */
    private static final int GEN_VERSION = 13;

    private AltarFxAssets() {
    }

    /**
     * 确保全部 .fx / .fxproj 存在且为当前默认版本。客户端启动时调一次；幂等。
     *
     * @param assetsDir LDLib2 资源目录（{@code LDLib2.getAssetsDir()}，即游戏目录下 ldlib2/assets/）
     */
    public static void ensureAll(File assetsDir) {
        File fxDir = new File(assetsDir, "xlvergilbaubles/fx");
        File projDir = new File(assetsDir.getParentFile(), "projects/fxproj");
        if (!fxDir.exists() && !fxDir.mkdirs()) {
            return;
        }
        if (!projDir.exists() && !projDir.mkdirs()) {
            return;
        }
        HolderLookup.Provider provider = Platform.getFrozenRegistry();
        for (String name : ALL) {
            File fxFile = new File(fxDir, name + ".fx");
            File projFile = new File(projDir, name + ".fxproj");
            if (fxFile.exists() && projFile.exists() && isCurrentGen(fxFile)) {
                continue; // 当前版本或玩家自定义（_xlvb_gen >= GEN_VERSION）：不覆盖
            }
            FX fx = build(name);
            if (fx == null) {
                continue;
            }
            try {
                // 运行时 .fx：根标签就是 FX 的序列化（含 fxData）。打上当前版本号，
                // 避免 FXHelper.applyVersionFixes 把它当 V5 旧文件跑 datafixer。
                CompoundTag tag = fx.serializeNBT(provider);
                tag.putInt("version", FXProject.VERSION);
                tag.putInt("_xlvb_gen", GEN_VERSION);
                NbtIo.writeCompressed(tag, fxFile.toPath());
                // 工程文件走 IProject 的 {meta, data:{fx:...}} 形态，编辑器打开才有材质/渐变面板
                CompoundTag projTag = new CompoundTag();
                CompoundTag meta = new CompoundTag();
                meta.putString("version", FXProject.VERSION + ".0");
                meta.putString("suffix", ".fxproj");
                meta.putString("name", name);
                meta.putInt("version_num", FXProject.VERSION);
                projTag.put("meta", meta);
                CompoundTag data = new CompoundTag();
                data.put("fx", fx.serializeNBT(provider));
                projTag.put("data", data);
                NbtIo.write(projTag, projFile.toPath());
            } catch (IOException e) {
                com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles.LOGGER.warn(
                        "祭坛特效资源写入失败: {}", name, e);
            }
        }
    }

    /** 读 .fx 的 {@code _xlvb_gen}：>= GEN_VERSION 视为当前/玩家自定义，不覆盖。 */
    private static boolean isCurrentGen(File fxFile) {
        try {
            CompoundTag tag = NbtIo.readCompressed(fxFile.toPath(), NbtAccounter.unlimitedHeap());
            return tag.getInt("_xlvb_gen") >= GEN_VERSION;
        } catch (IOException e) {
            return false; // 读不出来就重写
        }
    }

    /** 按名字构建默认 FX。 */
    private static FX build(String name) {
        FX fx = new FX();
        switch (name) {
            case STREAM -> fx.getFxData().objects().add(buildStream());
            case OUTFLOW -> fx.getFxData().objects().add(buildOutflow());
            case BEAM -> fx.getFxData().objects().add(buildBeam(0.09F, C_BEAM, C_PINK));
            case TARGET_BEAM -> fx.getFxData().objects().add(buildBeam(0.11F, C_WHITE_HOT, C_GOLD));
            // 三层高速旋转光刃环：半径避开符文带（0.68R），内两层顺时针/逆时针、外层慢转
            case RING -> fx.getFxData().objects().add(buildRing(SIGIL_HALF * 0.50F, 2.5F, C_GOLD, C_PINK, 2.0F));
            case RING_INNER -> fx.getFxData().objects().add(buildRing(SIGIL_HALF * 0.57F, -2.0F, C_PINK, C_VIOLET, 1.6F));
            case RING_OUTER -> fx.getFxData().objects().add(buildRing(SIGIL_HALF * 0.85F, 1.5F, C_VIOLET, C_GOLD, 1.2F));
            case SIGIL_DUST -> fx.getFxData().objects().add(buildSigilDust());
            case RUNE_SPARK -> fx.getFxData().objects().add(buildRuneSpark());
            case VEIL -> fx.getFxData().objects().add(buildVeil());
            case RUNE_BEAMS -> buildRuneBeams(fx);
            case SIGIL_GLOW -> fx.getFxData().objects().add(buildSigilGlow());
            case PULSE_RING -> fx.getFxData().objects().add(buildPulseRing());
            case EDGE_OVERFLOW -> fx.getFxData().objects().add(buildEdgeOverflow());
            case HALO -> fx.getFxData().objects().add(buildHalo());
            case PILLAR -> fx.getFxData().objects().add(buildPillar());
            case BURST_ABSORB -> fx.getFxData().objects().add(buildBurst(C_BEAM, C_PINK, 26, 0.10F));
            case BURST_OUTPUT -> fx.getFxData().objects().add(buildBurst(C_WHITE_HOT, C_GOLD, 34, 0.14F));
            default -> {
                return null;
            }
        }
        return fx;
    }

    // ------------------------------------------------------------------
    // 各发射器默认参数
    // ------------------------------------------------------------------

    /**
     * 基座 → 核心的螺旋能量流。
     *
     * <p>局部 +Y 即流向（运行时由绑定代码旋转对准核心）。粒子从原点小圆盘出发，
     * 轨道速度绕 Y 螺旋、轴向力随生命周期加速；拖尾是「彩色能量流」的主体。
     * duration=1 + looping=true：2.x 常驻循环发射，窗口外由绑定代码显式 destroy，残粒自然消散。</p>
     */
    private static ParticleEmitter buildStream() {
        ParticleEmitter emitter = new ParticleEmitter();
        emitter.setName("stream");
        ParticleConfig cfg = emitter.config;
        cfg.setDuration(1);
        cfg.setLooping(true);
        cfg.setSimulationSpace(ParticleConfig.Space.World);
        cfg.setMaxParticles(160);
        cfg.setStartLifetime(new RandomConstant(14, 20));
        // 初速按 6 格距离标定：0.05 × speed × 17 ≈ 6。实际距离由运行时的 scale 补偿。
        cfg.setStartSpeed(new RandomConstant(6.0F, 7.5F));
        cfg.setStartSize(new NumberFunction3(0.25, 0.25, 0.25));
        // 出生纯白：本色由 ColorOverLifetime 全权控制（两者是相乘关系，
        // 出生带色会把渐变乘暗 —— 旧版「只见金色」的另一半原因）
        cfg.setStartColor(NumberFunction.color(-1));
        cfg.emission.setEmissionRate(NumberFunction.constant(3.2F));

        // 形状必须用 Cone(angle=0)：初速纯 +Y（= 流轴，运行时旋向核心）。
        // 旧版用 Circle —— 它的初速是圆盘径向（水平向外），根本没有沿流轴的分量，
        // 粒子只在基座周围打转，这就是「不飞向核心」的根因。
        Cone cone = new Cone();
        cone.setAngle(0);
        cone.setRadius(0.12F);
        cfg.shape.setShape(cone);

        // 彩色流光：每颗粒子沿生命周期走完 白热→金→粉→紫→青 全程渐变，
        // 拖尾继承实时颜色 —— 一条流光的尾巴上同时挂着整段彩虹。
        cfg.colorOverLifetime.setEnable(true);
        cfg.colorOverLifetime.setColor(rainbowGradient(false));

        // ── 弧形的关键：轨道中心偏置 ─────────────────────────────
        // 旧版 offset=(0,0,0)：粒子绕「自己所在的流轴」旋转，半径只有出生圆盘的
        // 0.12 格 —— 6 格距离上就是一条直线，完全看不出弧。
        // 现在把旋转中心偏到流轴侧面 1.6 格处：粒子一出生就绕这个偏心画大弧
        // （每 tick 0.3 rad × 17 tick ≈ 290°），中心再随生命周期收回流轴 ——
        // 轨迹读作「从基座甩出一条大弧线、末端螺旋收紧汇入核心」。
        cfg.velocityOverLifetime.setEnable(true);
        cfg.velocityOverLifetime.setOrbital(new NumberFunction3(0, 6.0F, 0));
        Curve arcCenter = new Curve(0, 1.6F, 0, 1.6F, 1.6F, "lifetime", "orbital offset");
        // 前 60% 保持大弧，后 40% 收紧到 0.15 —— 末端小螺旋没入核心光晕
        setCurves(arcCenter, new ECBCurves(0, 1, 0.35F, 1, 0.75F, 0.45F, 1, 0.09F));
        cfg.velocityOverLifetime.setOffset(new NumberFunction3(arcCenter, new Constant(0), new Constant(0)));
        cfg.forceOverLifetime.setEnable(true);
        cfg.forceOverLifetime.setSimulationSpace(ValueSpace.Local);
        Curve accel = new Curve(0, 2, 0, 2, 0, "lifetime", "force");
        setCurves(accel, new ECBCurves(0, 0.05F, 0.4F, 0.15F, 0.7F, 0.6F, 1, 1));
        cfg.forceOverLifetime.setForce(new NumberFunction3(new Constant(0), accel, new Constant(0)));

        cfg.sizeOverLifetime.setEnable(true);
        Curve size = new Curve(0, 1, 0, 1, 1, "lifetime", "size");
        // 末端收到 0：弧的终点在核心附近淡没，不残留悬空光点
        setCurves(size, new ECBCurves(0, 1, 0.3F, 0.95F, 0.7F, 0.6F, 1, 0));
        cfg.sizeOverLifetime.setSize(new NumberFunction3(size, NumberFunction.copy(size), NumberFunction.copy(size)));

        cfg.trails.setEnable(true);
        cfg.trails.setRatio(1.0F);
        cfg.trails.setLifetime(NumberFunction.constant(0.85F));
        cfg.trails.setDieWithParticles(false);
        cfg.trails.setInheritParticleColor(true);
        // time=12 / minVertexDistance=0.05：稳态尾点数 ~10，远离渲染期越界边界。
        cfg.trails.config.setTime(12);
        cfg.trails.config.setMinVertexDistance(0.05F);
        // 粗拖尾：widthOverTrail × 粒子实时尺寸（sizeAffectsWidth=true）。
        // 0.45 × 0.25 ≈ 0.11 格实宽 —— 能量束而非细线；粒子末端缩小时尾巴同步收尖。
        cfg.trails.config.setWidthOverTrail(taperCurve(0.45F, 0.05F));
        Gradient tailFade = new Gradient();
        tailFade.getGradientColor().addAlpha(0, 0.0F);
        tailFade.getGradientColor().addAlpha(1, 1.0F);
        cfg.trails.config.setColorOverTrail(tailFade);
        additive(trailMat(cfg));
        glowTexture(trailMat(cfg));

        additive(particleMat(cfg));
        glowTexture(particleMat(cfg));
        cfg.lights.setEnable(true);
        return emitter;
    }

    /**
     * 核心 → 祭坛的成品凝聚流光（反向输出段）。
     *
     * <p>与能量流同一套螺旋拖尾机制，但方向反过来、配色偏金白 ——
     * 读作「核心把成品的能量洒回台上，渐渐凝成实物」。局部 +Y 由运行时旋到
     * 核心→祭坛方向（竖直向下），距离约 2 格，初速按 2 格标定。</p>
     */
    private static ParticleEmitter buildOutflow() {
        ParticleEmitter emitter = new ParticleEmitter();
        emitter.setName("outflow");
        ParticleConfig cfg = emitter.config;
        cfg.setDuration(1);
        cfg.setLooping(true);
        cfg.setSimulationSpace(ParticleConfig.Space.World);
        cfg.setMaxParticles(120);
        cfg.setStartLifetime(new RandomConstant(14, 20));
        // 2 格距离标定：0.05 × speed × 17 ≈ 2
        cfg.setStartSpeed(new RandomConstant(2.0F, 2.6F));
        cfg.setStartSize(new NumberFunction3(0.25, 0.25, 0.25));
        // 出生纯白 + 生命周期彩虹（反向：青→紫→粉→金→白热，读作能量落定成实物）
        cfg.setStartColor(NumberFunction.color(-1));
        cfg.colorOverLifetime.setEnable(true);
        cfg.colorOverLifetime.setColor(rainbowGradient(true));
        cfg.emission.setEmissionRate(NumberFunction.constant(3.4F));

        // Cone(angle=0)：初速纯 +Y（运行时旋向祭坛），Circle 的径向初速飞不出去
        Cone cone = new Cone();
        cone.setAngle(0);
        cone.setRadius(0.15F);
        cfg.shape.setShape(cone);

        // 弧形机制与能量流相同：偏心轨道画弧、末端收紧（幅度按 2 格距离等比缩小）
        cfg.velocityOverLifetime.setEnable(true);
        cfg.velocityOverLifetime.setOrbital(new NumberFunction3(0, 5.0F, 0));
        Curve arcCenter = new Curve(0, 0.55F, 0, 0.55F, 0.55F, "lifetime", "orbital offset");
        setCurves(arcCenter, new ECBCurves(0, 1, 0.35F, 1, 0.75F, 0.45F, 1, 0.09F));
        cfg.velocityOverLifetime.setOffset(new NumberFunction3(arcCenter, new Constant(0), new Constant(0)));
        cfg.forceOverLifetime.setEnable(true);
        cfg.forceOverLifetime.setSimulationSpace(ValueSpace.Local);
        Curve accel = new Curve(0, 2, 0, 2, 0, "lifetime", "force");
        setCurves(accel, new ECBCurves(0, 0.05F, 0.4F, 0.15F, 0.7F, 0.6F, 1, 1));
        cfg.forceOverLifetime.setForce(new NumberFunction3(new Constant(0), accel, new Constant(0)));

        // 末端稍放大：能量落到台上「铺开」成实物
        cfg.sizeOverLifetime.setEnable(true);
        Curve size = new Curve(0, 1, 0, 1, 1, "lifetime", "size");
        setCurves(size, new ECBCurves(0, 0.8F, 0.3F, 0.7F, 0.7F, 1.0F, 1, 1.3F));
        cfg.sizeOverLifetime.setSize(new NumberFunction3(size, NumberFunction.copy(size), NumberFunction.copy(size)));

        cfg.trails.setEnable(true);
        cfg.trails.setRatio(1.0F);
        cfg.trails.setLifetime(NumberFunction.constant(0.85F));
        cfg.trails.setDieWithParticles(false);
        cfg.trails.setInheritParticleColor(true);
        cfg.trails.config.setTime(12);
        cfg.trails.config.setMinVertexDistance(0.05F);
        cfg.trails.config.setWidthOverTrail(taperCurve(0.4F, 0.05F));
        Gradient tailFade = new Gradient();
        tailFade.getGradientColor().addAlpha(0, 0.0F);
        tailFade.getGradientColor().addAlpha(1, 1.0F);
        cfg.trails.config.setColorOverTrail(tailFade);
        additive(trailMat(cfg));
        glowTexture(trailMat(cfg));

        additive(particleMat(cfg));
        glowTexture(particleMat(cfg));
        cfg.lights.setEnable(true);
        return emitter;
    }

    /** 吸收期激光束：宽度脉动 + UV 流动。end 由运行时按基座→核心向量覆写。 */
    private static BeamEmitter buildBeam(float width, int colorA, int colorB) {
        BeamEmitter emitter = new BeamEmitter();
        emitter.setName("beam");
        BeamConfig cfg = emitter.getConfig();
        cfg.setDuration(24);
        cfg.setLooping(true);
        cfg.getEnd().set(0, 4.0F, 0); // 占位：运行时覆写为真实方向与长度
        Curve pulse = new Curve(0, width, width * 0.6F, width, width, "duration", "width");
        setCurves(pulse, new ECBCurves(0, 0.6F, 0.3F, 1, 0.7F, 1, 1, 0.6F));
        cfg.setWidth(pulse);
        RandomGradient color = new RandomGradient();
        copyGradient(color.getGradientColor0(), colorA, colorB);
        copyGradient(color.getGradientColor1(), colorB, colorA);
        cfg.setColor(color);
        Curve scroll = new Curve(0, 1, 0, 1, 0, "duration", "uv offset");
        setCurves(scroll, new ECBCurves(0, 0, 0.3F, 0.3F, 0.7F, 0.7F, 1, 1));
        cfg.setEmitRate(scroll);
        additive(beamMat(cfg));
        beamMat(cfg).setMaterial(new TextureMaterial(ResourceLocation.parse("photon:textures/particle/laser.png")));
        cfg.getLights().setEnable(true);
        return emitter;
    }

    /**
     * 法阵环流：符文环半径上一条可见的流动光带（常驻 looping）。
     *
     * <p>粗粒子 + 短拖尾 + 高密度 —— 远看是一条绕环流动的光带而非零星光点。
     * 外环顺时针、内环逆时针（orbit 正负），双层反向是「法阵在运转」的最直接读法。</p>
     */
    private static ParticleEmitter buildRing(float radius, float orbit, int colorA, int colorB, float rate) {
        ParticleEmitter emitter = new ParticleEmitter();
        emitter.setName("ring");
        ParticleConfig cfg = emitter.config;
        cfg.setDuration(200);
        cfg.setLooping(true);
        cfg.setSimulationSpace(ParticleConfig.Space.Local);
        cfg.setMaxParticles(360);
        cfg.setStartLifetime(new RandomConstant(30, 50));
        cfg.setStartSpeed(NumberFunction.constant(0));
        cfg.setStartSize(new NumberFunction3(0.16, 0.16, 0.16));
        RandomGradient color = new RandomGradient();
        copyGradient(color.getGradientColor0(), colorA, colorA);
        copyGradient(color.getGradientColor1(), colorB, colorB);
        cfg.setStartColor(color);
        cfg.emission.setEmissionRate(NumberFunction.constant(rate * 3.5F));

        Circle shape = new Circle();
        shape.setRadius(radius);
        shape.setRadiusThickness(0.05F);
        cfg.shape.setShape(shape);
        cfg.shape.setPosition(new NumberFunction3(0, SIGIL_Y, 0));

        cfg.velocityOverLifetime.setEnable(true);
        cfg.velocityOverLifetime.setOrbital(new NumberFunction3(0, orbit, 0));

        cfg.colorOverLifetime.setEnable(true);
        Gradient fade = new Gradient();
        fade.getGradientColor().addAlpha(0, 0.0F);
        fade.getGradientColor().addAlpha(0.5F, 0.9F);
        fade.getGradientColor().addAlpha(1, 0.0F);
        cfg.colorOverLifetime.setColor(fade);

        // 长拖尾：高速旋转下每颗粒子拉出一道光弧，连起来就是旋转光刃环
        cfg.trails.setEnable(true);
        cfg.trails.setRatio(0.9F);
        cfg.trails.setLifetime(NumberFunction.constant(0.7F));
        cfg.trails.config.setTime(14);
        cfg.trails.config.setMinVertexDistance(0.05F);
        cfg.trails.config.setWidthOverTrail(taperCurve(0.35F, 0.04F));
        additive(trailMat(cfg));
        glowTexture(trailMat(cfg));

        additive(particleMat(cfg));
        glowTexture(particleMat(cfg));
        cfg.lights.setEnable(true);
        return emitter;
    }

    /**
     * 12 条符文光柱：每个基座符文牌 → 天幕的竖直脉动光束（常驻 looping）。
     *
     * <p>把「12 基座」和「天上法阵」在视觉上锁在一起 —— 远看是一圈支撑天幕的光柱。
     * 位置读 {@link AltarLayout} 偏移表（与基座摆放、JEI 摆位图同源）；
     * 12 条的脉动周期各错开一点，避免整圈同步闪烁的机械感。</p>
     */
    private static void buildRuneBeams(FX fx) {
        for (int k = 0; k < 12; k++) {
            BeamEmitter beam = new BeamEmitter();
            beam.setName("rune_beam_" + k);
            // 局部位置：基座中心、基座顶（y=1，「基座内」）；root 在宿主格中心。
            // 符文牌已外移到祭坛外围，光柱留在基座内，两者层级错开。
            beam.updatePos(new Vector3f(AltarLayout.offsetX(k), 1.0F, AltarLayout.offsetZ(k)));
            BeamConfig cfg = beam.getConfig();
            cfg.setDuration(20 + k);          // 12 条周期错开，脉动不同步
            cfg.setLooping(true);
            cfg.getEnd().set(0, SIGIL_Y - 1.0F, 0); // 从基座顶竖直向上连到天幕
            Curve pulse = new Curve(0, 0.09F, 0.04F, 0.09F, 0.07F, "duration", "width");
            setCurves(pulse, new ECBCurves(0, 0.45F, 0.3F, 1, 0.7F, 1, 1, 0.45F));
            cfg.setWidth(pulse);
            RandomGradient color = new RandomGradient();
            copyGradient(color.getGradientColor0(), C_GOLD, C_PINK);
            copyGradient(color.getGradientColor1(), C_PINK, C_GOLD);
            cfg.setColor(color);
            Curve scroll = new Curve(0, 1, 0, 1, 0, "duration", "uv offset");
            setCurves(scroll, new ECBCurves(0, 0, 0.3F, 0.3F, 0.7F, 0.7F, 1, 1));
            cfg.setEmitRate(scroll);
            additive(beamMat(cfg));
            beamMat(cfg).setMaterial(new TextureMaterial(ResourceLocation.parse("photon:textures/particle/laser.png")));
            cfg.getLights().setEnable(true);
            fx.getFxData().objects().add(beam);
        }
    }

    /**
     * 法阵本体的旋转底光盘（常驻 looping）。
     *
     * <p>第一层真正作用在「纹样平面」上的光：Horizontal 渲染让大尺寸 glow 粒子平躺
     * 贴在法阵面（SIGIL_Y），在平面内缓慢自转（rotationOverLifetime.roll）。
     * 低透明度加法叠光铺在纹样下，读作「能量在纹样里缓缓流转」，而不是周边光点。
     * 维持 2~3 颗常驻、各自随机初始相位，避免同步。</p>
     */
    private static ParticleEmitter buildSigilGlow() {
        ParticleEmitter emitter = new ParticleEmitter();
        emitter.setName("sigil_glow");
        ParticleConfig cfg = emitter.config;
        cfg.setDuration(200);
        cfg.setLooping(true);
        cfg.setSimulationSpace(ParticleConfig.Space.Local);
        cfg.setMaxParticles(6);
        cfg.setStartLifetime(new RandomConstant(100, 140));
        cfg.setStartSpeed(NumberFunction.constant(0));
        // 柔光盘：±6 格，轻垫中心（过大会盖过中心花导致俯视过曝）
        cfg.setStartSize(new NumberFunction3(6.0, 6.0, 6.0));
        // 随机初始相位（roll=z），多颗错开
        cfg.setStartRotation(new NumberFunction3(new Constant(0), new Constant(0), new RandomConstant(0, 360)));
        RandomGradient color = new RandomGradient();
        copyGradient(color.getGradientColor0(), C_GOLD, C_GOLD);
        copyGradient(color.getGradientColor1(), C_PINK, C_VIOLET);
        cfg.setStartColor(color);
        cfg.emission.setEmissionRate(NumberFunction.constant(0.06F));

        Dot dot = new Dot();
        cfg.shape.setShape(dot);
        cfg.shape.setPosition(new NumberFunction3(0, SIGIL_Y, 0));

        // 平面内慢自转：lifetime 内转 ~50°
        cfg.rotationOverLifetime.setEnable(true);
        Curve roll = new Curve(0, 50, 0, 50, 0, "lifetime", "roll");
        setCurves(roll, new ECBCurves(0, 0, 0.3F, 0.3F, 0.7F, 0.7F, 1, 1));
        cfg.rotationOverLifetime.setRoll(roll);

        // 低透明度呼吸：轻垫底，不盖过中心花（俯视过曝修复）
        cfg.colorOverLifetime.setEnable(true);
        Gradient fade = new Gradient();
        fade.getGradientColor().addAlpha(0, 0.0F);
        fade.getGradientColor().addAlpha(0.3F, 0.12F);
        fade.getGradientColor().addAlpha(0.7F, 0.10F);
        fade.getGradientColor().addAlpha(1, 0.0F);
        cfg.colorOverLifetime.setColor(fade);

        // Horizontal：粒子平躺朝上，贴合法阵水平面
        cfg.renderer.setRenderMode(ParticleRendererSetting.Mode.Horizontal);
        additive(particleMat(cfg));
        glowTexture(particleMat(cfg));
        cfg.lights.setEnable(true);
        return emitter;
    }

    /**
     * 法阵中心向外扩散的脉冲环（常驻 looping，周期 burst）。
     *
     * <p>第二层本体光效：Horizontal + ring 贴图，从中心出生、尺寸由小扩到覆盖整个
     * 法阵、alpha 亮起再淡出 —— 像心跳一样一波波扫过纹样。每 28 tick 一发，
     * 给静态贴图一个明确的「法阵在 pulsing」的节奏。</p>
     */
    private static ParticleEmitter buildPulseRing() {
        ParticleEmitter emitter = new ParticleEmitter();
        emitter.setName("pulse_ring");
        ParticleConfig cfg = emitter.config;
        cfg.setDuration(200);
        cfg.setLooping(true);
        cfg.setSimulationSpace(ParticleConfig.Space.Local);
        cfg.setMaxParticles(8);
        cfg.setStartLifetime(new RandomConstant(28, 32));
        cfg.setStartSpeed(NumberFunction.constant(0));
        cfg.setStartSize(new NumberFunction3(1.0, 1.0, 1.0));
        cfg.setStartColor(NumberFunction.color(C_WHITE_HOT));
        cfg.emission.setEmissionRate(NumberFunction.constant(0));
        // 每 28 tick 一发，无限循环
        EmissionSetting.Burst b = new EmissionSetting.Burst();
        b.time = 0;
        b.setCount(NumberFunction.constant(1));
        b.cycles = 0;
        b.interval = 28;   // pulse 2.0：更频繁的脉冲
        b.probability = 1;
        cfg.emission.getBursts().add(b);

        Dot dot = new Dot();
        cfg.shape.setShape(dot);
        cfg.shape.setPosition(new NumberFunction3(0, SIGIL_Y, 0));

        // 尺寸由 1 扩到 13（±13 格，扫过整个法阵），先快后慢
        cfg.sizeOverLifetime.setEnable(true);
        Curve grow = new Curve(0, 13, 0, 13, 1, "lifetime", "size");
        setCurves(grow, new ECBCurves(0, 0.08F, 0.25F, 0.5F, 0.6F, 0.85F, 1, 1));
        cfg.sizeOverLifetime.setSize(new NumberFunction3(grow, NumberFunction.copy(grow), NumberFunction.copy(grow)));

        // alpha：快速亮起 → 随扩散淡出
        cfg.colorOverLifetime.setEnable(true);
        Gradient fade = new Gradient();
        fade.getGradientColor().addAlpha(0, 0.0F);
        fade.getGradientColor().addAlpha(0.12F, 1.0F);
        fade.getGradientColor().addAlpha(0.6F, 0.5F);
        fade.getGradientColor().addAlpha(1, 0.0F);
        cfg.colorOverLifetime.setColor(fade);

        cfg.renderer.setRenderMode(ParticleRendererSetting.Mode.Horizontal);
        particleMat(cfg).setCull(false); // 双面：仰视也可见，俯视仰视一致
        additive(particleMat(cfg));
        particleMat(cfg).setMaterial(new TextureMaterial(ResourceLocation.parse("photon:textures/particle/ring.png")));
        cfg.lights.setEnable(true);
        return emitter;
    }

    /**
     * 纹样边缘溢出的能量（常驻 looping）。
     *
     * <p>第三层本体光效：沿符文环半径出生、带短拖尾向上向外飘散的小粒子 ——
     * 读作「纹样里的能量满得溢出来」。与环流（沿环切向流动）不同，这里是
     * 从环上「脱离」向上散开，给纹样边缘一层毛茸茸的能量光晕。</p>
     */
    private static ParticleEmitter buildEdgeOverflow() {
        ParticleEmitter emitter = new ParticleEmitter();
        emitter.setName("edge_overflow");
        ParticleConfig cfg = emitter.config;
        cfg.setDuration(180);
        cfg.setLooping(true);
        cfg.setSimulationSpace(ParticleConfig.Space.World);
        cfg.setMaxParticles(160);
        cfg.setStartLifetime(new RandomConstant(16, 26));
        cfg.setStartSpeed(new RandomConstant(0.4F, 0.9F));
        cfg.setStartSize(new NumberFunction3(0.08, 0.08, 0.08));
        RandomGradient color = new RandomGradient();
        copyGradient(color.getGradientColor0(), C_GOLD, C_PINK);
        copyGradient(color.getGradientColor1(), C_PINK, C_VIOLET);
        cfg.setStartColor(color);
        cfg.emission.setEmissionRate(NumberFunction.constant(3.5F)); // glow 2.0：更密的溢出

        // 沿符文环薄圈出生（Circle 初速径向向外，正好「溢出」）
        Circle shape = new Circle();
        shape.setRadius(SIGIL_RING_R);
        shape.setRadiusThickness(0.10F);
        cfg.shape.setShape(shape);
        cfg.shape.setPosition(new NumberFunction3(0, SIGIL_Y, 0));

        // 向上飘 + 轻微外扩
        cfg.velocityOverLifetime.setEnable(true);
        cfg.velocityOverLifetime.setLinear(new NumberFunction3(0, 0.7F, 0));

        cfg.sizeOverLifetime.setEnable(true);
        Curve shrink = new Curve(0, 1, 0, 1, 1, "lifetime", "size");
        setCurves(shrink, new ECBCurves(0, 1, 0.3F, 0.7F, 0.7F, 0.3F, 1, 0));
        cfg.sizeOverLifetime.setSize(new NumberFunction3(shrink, NumberFunction.copy(shrink), NumberFunction.copy(shrink)));

        cfg.colorOverLifetime.setEnable(true);
        Gradient fade = new Gradient();
        fade.getGradientColor().addAlpha(0, 0.0F);
        fade.getGradientColor().addAlpha(0.2F, 0.8F);
        fade.getGradientColor().addAlpha(1, 0.0F);
        cfg.colorOverLifetime.setColor(fade);

        // 短拖尾：溢出的能量拉出小光丝
        cfg.trails.setEnable(true);
        cfg.trails.setRatio(0.7F);
        cfg.trails.setLifetime(NumberFunction.constant(0.5F));
        cfg.trails.config.setTime(7);
        cfg.trails.config.setMinVertexDistance(0.05F);
        cfg.trails.config.setWidthOverTrail(taperCurve(0.25F, 0.03F));
        additive(trailMat(cfg));
        glowTexture(trailMat(cfg));

        additive(particleMat(cfg));
        glowTexture(particleMat(cfg));
        cfg.lights.setEnable(true);
        return emitter;
    }

    /**
     * 法阵天幕内缓缓飘落的光尘（常驻 looping）。
     *
     * <p>整个 32 格圆盘内随机出生、带轻微噪声漂移、慢速下落 ——
     * 给天幕一层「能量场里浮着微尘」的氛围，替代旧版手绘的多层叠画辉光。</p>
     */
    private static ParticleEmitter buildSigilDust() {
        ParticleEmitter emitter = new ParticleEmitter();
        emitter.setName("sigil_dust");
        ParticleConfig cfg = emitter.config;
        cfg.setDuration(240);
        cfg.setLooping(true);
        cfg.setSimulationSpace(ParticleConfig.Space.World);
        cfg.setMaxParticles(400);
        cfg.setStartLifetime(new RandomConstant(50, 90));
        cfg.setStartSpeed(NumberFunction.constant(0));
        cfg.setStartSize(new NumberFunction3(0.06, 0.06, 0.06));
        RandomGradient color = new RandomGradient();
        copyGradient(color.getGradientColor0(), C_GOLD, C_WHITE_HOT);
        copyGradient(color.getGradientColor1(), C_PINK, C_VIOLET);
        cfg.setStartColor(color);
        cfg.emission.setEmissionRate(NumberFunction.constant(4.5F));

        // 整个天幕圆盘内出生（radiusThickness=1 → 全面积），抬到法阵高度
        Circle shape = new Circle();
        shape.setRadius(SIGIL_RING_R * 1.05F);
        shape.setRadiusThickness(1.0F);
        cfg.shape.setShape(shape);
        cfg.shape.setPosition(new NumberFunction3(0, SIGIL_Y, 0));

        // 缓慢下落 + 轻微螺旋漂移
        cfg.velocityOverLifetime.setEnable(true);
        cfg.velocityOverLifetime.setLinear(new NumberFunction3(0, -0.35F, 0));
        cfg.velocityOverLifetime.setOrbital(new NumberFunction3(0, 0.15F, 0));

        // 噪声：位置轻微抖动，读作「浮在气流里」。legacy=true 沿用 1.1.17 的 Perlin 漂移手感。
        cfg.noise.setEnable(true);
        cfg.noise.setLegacy(true);
        cfg.noise.setFrequency(0.6F);
        cfg.noise.setPosition(new NumberFunction3(0.12, 0.06, 0.12));

        // alpha 呼吸：0→0.7→0
        cfg.colorOverLifetime.setEnable(true);
        Gradient fade = new Gradient();
        fade.getGradientColor().addAlpha(0, 0.0F);
        fade.getGradientColor().addAlpha(0.3F, 0.7F);
        fade.getGradientColor().addAlpha(0.7F, 0.5F);
        fade.getGradientColor().addAlpha(1, 0.0F);
        cfg.colorOverLifetime.setColor(fade);

        additive(particleMat(cfg));
        glowTexture(particleMat(cfg));
        cfg.lights.setEnable(true);
        return emitter;
    }

    /**
     * 符文环上的闪烁星火（常驻 looping）。
     *
     * <p>比环流更亮更小、寿命短、带短拖尾 —— 12 个钟位附近随机迸出的小火花，
     * 让符文环读作「正在运转」而不是一张贴图。出生点用 Circle 薄环 + 噪声散开。</p>
     */
    private static ParticleEmitter buildRuneSpark() {
        ParticleEmitter emitter = new ParticleEmitter();
        emitter.setName("rune_spark");
        ParticleConfig cfg = emitter.config;
        cfg.setDuration(160);
        cfg.setLooping(true);
        cfg.setSimulationSpace(ParticleConfig.Space.World);
        cfg.setMaxParticles(140);
        cfg.setStartLifetime(new RandomConstant(10, 18));
        cfg.setStartSpeed(new RandomConstant(0.3F, 0.8F));
        cfg.setStartSize(new NumberFunction3(0.075, 0.075, 0.075));
        RandomGradient color = new RandomGradient();
        copyGradient(color.getGradientColor0(), C_WHITE_HOT, C_GOLD);
        copyGradient(color.getGradientColor1(), C_PINK, C_WHITE_HOT);
        cfg.setStartColor(color);
        cfg.emission.setEmissionRate(NumberFunction.constant(2.2F));

        Circle shape = new Circle();
        shape.setRadius(SIGIL_RING_R);
        shape.setRadiusThickness(0.12F);
        cfg.shape.setShape(shape);
        cfg.shape.setPosition(new NumberFunction3(0, SIGIL_Y, 0));

        // 轻微向外 + 向上飘
        cfg.velocityOverLifetime.setEnable(true);
        cfg.velocityOverLifetime.setLinear(new NumberFunction3(0, 0.25F, 0));

        cfg.sizeOverLifetime.setEnable(true);
        Curve shrink = new Curve(0, 1, 0, 1, 1, "lifetime", "size");
        setCurves(shrink, new ECBCurves(0, 1, 0.3F, 0.7F, 0.7F, 0.3F, 1, 0));
        cfg.sizeOverLifetime.setSize(new NumberFunction3(shrink, NumberFunction.copy(shrink), NumberFunction.copy(shrink)));

        // 短拖尾：火花「划过去」的动感
        cfg.trails.setEnable(true);
        cfg.trails.setRatio(0.6F);
        cfg.trails.setLifetime(NumberFunction.constant(0.5F));
        cfg.trails.config.setTime(6);
        cfg.trails.config.setMinVertexDistance(0.05F);
        cfg.trails.config.setWidthOverTrail(taperCurve(0.02F, 0.002F));
        additive(trailMat(cfg));
        glowTexture(trailMat(cfg));

        additive(particleMat(cfg));
        glowTexture(particleMat(cfg));
        cfg.lights.setEnable(true);
        return emitter;
    }

    /**
     * 法阵边缘垂落的光帘（常驻 looping）。
     *
     * <p>从 32 格天幕的环边缘出生、带长拖尾缓缓垂落 —— 远看像一圈从天幕垂下的
     * 光之帷幕，把「天上的一张图」和「地上的祭坛」在视觉上连起来。
     * 这是旧版手绘法阵完全没有的层次，也是 Photon 相对手绘最明显的优势。</p>
     */
    private static ParticleEmitter buildVeil() {
        ParticleEmitter emitter = new ParticleEmitter();
        emitter.setName("veil");
        ParticleConfig cfg = emitter.config;
        cfg.setDuration(200);
        cfg.setLooping(true);
        cfg.setSimulationSpace(ParticleConfig.Space.World);
        cfg.setMaxParticles(200);
        cfg.setStartLifetime(new RandomConstant(40, 70));
        cfg.setStartSpeed(NumberFunction.constant(0));
        cfg.setStartSize(new NumberFunction3(0.05, 0.05, 0.05));
        RandomGradient color = new RandomGradient();
        copyGradient(color.getGradientColor0(), C_GOLD, C_PINK);
        copyGradient(color.getGradientColor1(), C_VIOLET, C_PINK);
        cfg.setStartColor(color);
        cfg.emission.setEmissionRate(NumberFunction.constant(5.0F));

        // 环边缘薄圈出生，法阵高度
        Circle shape = new Circle();
        shape.setRadius(SIGIL_RING_R * 1.02F);
        shape.setRadiusThickness(0.04F);
        cfg.shape.setShape(shape);
        cfg.shape.setPosition(new NumberFunction3(0, SIGIL_Y, 0));

        // 缓慢垂落（-0.9 × 0.05 × 55 ≈ 2.5 格）+ 极慢公转让帘幕整体流动
        cfg.velocityOverLifetime.setEnable(true);
        cfg.velocityOverLifetime.setLinear(new NumberFunction3(0, -0.9F, 0));
        cfg.velocityOverLifetime.setOrbital(new NumberFunction3(0, 0.12F, 0));

        // alpha：出生即亮、落到一半开始淡出
        cfg.colorOverLifetime.setEnable(true);
        Gradient fade = new Gradient();
        fade.getGradientColor().addAlpha(0, 0.0F);
        fade.getGradientColor().addAlpha(0.15F, 0.75F);
        fade.getGradientColor().addAlpha(0.6F, 0.45F);
        fade.getGradientColor().addAlpha(1, 0.0F);
        cfg.colorOverLifetime.setColor(fade);

        // 长拖尾：垂落轨迹本身就是一条条光线
        cfg.trails.setEnable(true);
        cfg.trails.setRatio(1.0F);
        cfg.trails.setLifetime(NumberFunction.constant(0.7F));
        cfg.trails.setDieWithParticles(false);
        cfg.trails.config.setTime(14);
        cfg.trails.config.setMinVertexDistance(0.08F);
        cfg.trails.config.setWidthOverTrail(taperCurve(0.03F, 0.003F));
        Gradient tailFade = new Gradient();
        tailFade.getGradientColor().addAlpha(0, 0.0F);
        tailFade.getGradientColor().addAlpha(1, 1.0F);
        cfg.trails.config.setColorOverTrail(tailFade);
        additive(trailMat(cfg));
        glowTexture(trailMat(cfg));

        additive(particleMat(cfg));
        glowTexture(particleMat(cfg));
        cfg.lights.setEnable(true);
        return emitter;
    }

    /** 核心呼吸辉光。 */
    private static ParticleEmitter buildHalo() {
        ParticleEmitter emitter = new ParticleEmitter();
        emitter.setName("halo");
        ParticleConfig cfg = emitter.config;
        cfg.setDuration(160);
        cfg.setLooping(true);
        cfg.setSimulationSpace(ParticleConfig.Space.Local);
        cfg.setMaxParticles(40);
        cfg.setStartLifetime(new RandomConstant(20, 32));
        // 初速 0：光晕粒子固定在核心位置呼吸，不向外散开/下沉（"溜下来"修复）
        cfg.setStartSpeed(NumberFunction.constant(0.0F));
        cfg.setStartSize(new NumberFunction3(0.10, 0.10, 0.10));
        cfg.setStartColor(NumberFunction.color(C_WHITE_HOT));
        cfg.emission.setEmissionRate(NumberFunction.constant(0.6F));

        Circle shape = new Circle();
        shape.setRadius(0.18F);
        cfg.shape.setShape(shape);
        cfg.shape.setPosition(new NumberFunction3(0, CORE_HEIGHT, 0));

        cfg.sizeOverLifetime.setEnable(true);
        Curve pulse = new Curve(0, 1, 0, 1, 0.5F, "lifetime", "size");
        setCurves(pulse, new ECBCurves(0, 0.4F, 0.3F, 1, 0.7F, 1, 1, 0.2F));
        cfg.sizeOverLifetime.setSize(new NumberFunction3(pulse, NumberFunction.copy(pulse), NumberFunction.copy(pulse)));

        cfg.colorOverLifetime.setEnable(true);
        Gradient fade = new Gradient();
        fade.getGradientColor().addAlpha(0, 0.0F);
        fade.getGradientColor().addAlpha(0.4F, 0.7F);
        fade.getGradientColor().addAlpha(1, 0.0F);
        cfg.colorOverLifetime.setColor(fade);

        additive(particleMat(cfg));
        glowTexture(particleMat(cfg));
        cfg.lights.setEnable(true);
        return emitter;
    }

    /** 核心 → 法阵中心的升腾光柱（带短拖尾）。 */
    private static ParticleEmitter buildPillar() {
        ParticleEmitter emitter = new ParticleEmitter();
        emitter.setName("pillar");
        ParticleConfig cfg = emitter.config;
        cfg.setDuration(180);
        cfg.setLooping(true);
        cfg.setSimulationSpace(ParticleConfig.Space.World);
        cfg.setMaxParticles(90);
        float rise = SIGIL_Y - CORE_HEIGHT;
        int life = 30;
        cfg.setStartLifetime(new RandomConstant(life - 6, life + 6));
        float speed = rise / (0.05F * life);
        cfg.setStartSpeed(new RandomConstant(speed * 0.8F, speed * 1.1F));
        cfg.setStartSize(new NumberFunction3(0.05, 0.05, 0.05));
        RandomGradient color = new RandomGradient();
        copyGradient(color.getGradientColor0(), C_GOLD, C_WHITE_HOT);
        copyGradient(color.getGradientColor1(), C_PINK, C_VIOLET);
        cfg.setStartColor(color);
        cfg.emission.setEmissionRate(NumberFunction.constant(1.4F));

        Cone cone = new Cone();
        cone.setAngle(0);
        cone.setRadius(0.18F);
        cfg.shape.setShape(cone);
        cfg.shape.setPosition(new NumberFunction3(0, CORE_HEIGHT, 0));

        cfg.velocityOverLifetime.setEnable(true);
        cfg.velocityOverLifetime.setOrbital(new NumberFunction3(0, 2.0F, 0));

        cfg.sizeOverLifetime.setEnable(true);
        Curve size = new Curve(0, 1, 0, 1, 1, "lifetime", "size");
        setCurves(size, new ECBCurves(0, 0.7F, 0.3F, 0.5F, 0.7F, 0.9F, 1, 1.4F));
        cfg.sizeOverLifetime.setSize(new NumberFunction3(size, NumberFunction.copy(size), NumberFunction.copy(size)));
        cfg.colorOverLifetime.setEnable(true);
        Gradient fade = new Gradient();
        fade.getGradientColor().addAlpha(0, 0.0F);
        fade.getGradientColor().addAlpha(0.25F, 0.8F);
        fade.getGradientColor().addAlpha(0.8F, 0.5F);
        fade.getGradientColor().addAlpha(1, 0.0F);
        cfg.colorOverLifetime.setColor(fade);

        cfg.trails.setEnable(true);
        cfg.trails.setRatio(0.85F);
        cfg.trails.setLifetime(NumberFunction.constant(0.5F));
        cfg.trails.config.setTime(10);
        cfg.trails.config.setWidthOverTrail(taperCurve(0.025F, 0.002F));
        additive(trailMat(cfg));
        glowTexture(trailMat(cfg));

        additive(particleMat(cfg));
        glowTexture(particleMat(cfg));
        cfg.lights.setEnable(true);
        return emitter;
    }

    /** 一次性全向火花爆发。 */
    private static ParticleEmitter buildBurst(int colorA, int colorB, int count, float power) {
        ParticleEmitter emitter = new ParticleEmitter();
        emitter.setName("burst");
        ParticleConfig cfg = emitter.config;
        cfg.setDuration(count + 30);
        cfg.setLooping(false);
        cfg.setSimulationSpace(ParticleConfig.Space.World);
        cfg.setMaxParticles(count * 2);
        cfg.setStartLifetime(new RandomConstant(12, 22));
        cfg.setStartSpeed(new RandomConstant(power * 14, power * 22));
        cfg.setStartSize(new NumberFunction3(0.06, 0.06, 0.06));
        RandomGradient color = new RandomGradient();
        copyGradient(color.getGradientColor0(), colorA, colorA);
        copyGradient(color.getGradientColor1(), colorB, colorB);
        cfg.setStartColor(color);
        cfg.emission.setEmissionRate(NumberFunction.constant(0));
        EmissionSetting.Burst b = new EmissionSetting.Burst();
        b.time = 0;
        b.setCount(NumberFunction.constant(count));
        b.cycles = 1;
        b.interval = 1;
        b.probability = 1;
        cfg.emission.getBursts().add(b);

        Sphere sphere = new Sphere();
        sphere.setRadius(0.15F);
        cfg.shape.setShape(sphere);

        cfg.physics.setEnable(true);
        cfg.physics.setHasCollision(false);
        cfg.physics.setFriction(NumberFunction.constant(0.92F));

        cfg.sizeOverLifetime.setEnable(true);
        Curve shrink = new Curve(0, 1, 0, 1, 1, "lifetime", "size");
        setCurves(shrink, new ECBCurves(0, 1, 0.3F, 0.8F, 0.7F, 0.4F, 1, 0));
        cfg.sizeOverLifetime.setSize(new NumberFunction3(shrink, NumberFunction.copy(shrink), NumberFunction.copy(shrink)));

        cfg.trails.setEnable(true);
        cfg.trails.setRatio(0.7F);
        cfg.trails.setLifetime(NumberFunction.constant(0.5F));
        cfg.trails.config.setTime(8);
        cfg.trails.config.setWidthOverTrail(taperCurve(0.03F, 0.002F));
        additive(trailMat(cfg));
        glowTexture(trailMat(cfg));

        additive(particleMat(cfg));
        glowTexture(particleMat(cfg));
        cfg.lights.setEnable(true);
        return emitter;
    }

    // ------------------------------------------------------------------
    // 工具
    // ------------------------------------------------------------------

    /** 粒子发射器的主材质（2.x 材质挂在 renderer.materials 列表，取第 0 个）。 */
    private static MaterialSetting particleMat(ParticleConfig cfg) {
        return cfg.renderer.getMaterials().get(0);
    }

    /** 拖尾材质。 */
    private static MaterialSetting trailMat(ParticleConfig cfg) {
        return cfg.trails.config.renderer.getMaterials().get(0);
    }

    /** 光束材质。 */
    private static MaterialSetting beamMat(BeamConfig cfg) {
        return cfg.getRenderer().getMaterials().get(0);
    }

    /** 2.x 的 Curve.curves 是 final：清空段列表再重填，等价于 1.1.17 的 setCurves。 */
    private static void setCurves(Curve curve, ECBCurves curves) {
        curve.getCurves().getSegments().clear();
        curve.getCurves().getSegments().addAll(curves.getSegments());
    }

    private static void additive(MaterialSetting material) {
        material.getBlendMode().setSrcColorFactor(GlStateManager.SourceFactor.SRC_ALPHA);
        material.getBlendMode().setDstColorFactor(GlStateManager.DestFactor.ONE);
        material.getBlendMode().setSrcAlphaFactor(GlStateManager.SourceFactor.ONE);
        material.getBlendMode().setDstAlphaFactor(GlStateManager.DestFactor.ZERO);
        material.setDepthMask(false);
    }

    private static void glowTexture(MaterialSetting material) {
        material.setMaterial(new TextureMaterial(ResourceLocation.parse("minecraft:textures/particle/glow.png")));
    }

    private static Curve taperCurve(float head, float tail) {
        Curve curve = new Curve(0, head, 0, head, head, "trail position", "width");
        setCurves(curve, new ECBCurves(0, tail / head, 0.3F, tail / head + 0.1F, 0.7F, 0.6F, 1, 1));
        return curve;
    }

    /** 用 from→to 两端色重建目标渐变（2.x GradientColor 的 RGB 合并为 rgbP，直接拷点即可）。 */
    private static void copyGradient(GradientColor target, int from, int to) {
        GradientColor src = new GradientColor(from, to);
        target.getAP().clear();
        target.getAP().addAll(src.getAP());
        target.getRgbP().clear();
        target.getRgbP().addAll(src.getRgbP());
    }

    /**
     * 全彩虹渐变（白热→金→粉→紫→青蓝，reverse 时倒序）。
     *
     * <p>必须先清空默认控制点：{@code new GradientColor()} 自带纯白两端，
     * 直接 addRGB 会在同位置留下重复点，插值命中默认白点、自定义色全被跳过。
     * alpha 单独重建：出生快速淡入、末端轻微淡出（配合 size 收 0 干净消失）。</p>
     */
    private static Gradient rainbowGradient(boolean reverse) {
        float[][] stops = {
                {0.0F, 1.0F, 0.95F, 0.84F},   // 白热
                {0.25F, 1.0F, 0.82F, 0.48F},  // 金
                {0.5F, 1.0F, 0.56F, 0.89F},   // 粉
                {0.75F, 0.75F, 0.36F, 1.0F},  // 紫
                {1.0F, 0.45F, 0.9F, 1.0F},    // 青蓝
        };
        Gradient gradient = new Gradient();
        GradientColor gc = gradient.getGradientColor();
        gc.getRgbP().clear();
        gc.getAP().clear();
        for (float[] s : stops) {
            float t = reverse ? 1.0F - s[0] : s[0];
            gc.addRGB(t, s[1], s[2], s[3]);
        }
        gc.addAlpha(0.0F, 0.0F);
        gc.addAlpha(0.1F, 1.0F);
        gc.addAlpha(0.85F, 0.9F);
        gc.addAlpha(1.0F, 0.0F);
        return gradient;
    }
}