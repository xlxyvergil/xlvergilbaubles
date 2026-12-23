package com.xlxyvergil.xlvergilbaubles.client.fx;

import com.xlxyvergil.tcclib.client.fx.FxClientRuntime;
import com.xlxyvergil.tcclib.client.fx.api.FxEffectDefinition;
import com.xlxyvergil.tcclib.client.fx.api.FxWorldId;
import com.xlxyvergil.tcclib.fx.contract.shard.fxservice.FxClientModule;
import com.xlxyvergil.xlvergilbaubles.altar.AltarPedestals;
import com.xlxyvergil.xlvergilbaubles.block.AltarStructureBlockEntity;
import com.xlxyvergil.xlvergilbaubles.client.fx.candidate.AltarCandidateDefinitions;
import com.xlxyvergil.xlvergilbaubles.client.fx.candidate.AltarGlueController;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;

/**
 * Altar FX facade with the exact original static entry signatures. Since the 0.4.0 zero-dependency
 * switch this is the only path (there is no external VFX fallback and no mode property needed):
 * the seven ambient and ten ritual definitions of this project are driven through the ONE shared
 * {@link FxClientRuntime} client service/backend (module {@code xlvb:altar}); the vertical pillar
 * uses the {@code FxColumnStream} look. No second tick owner, backend, world identity or Bloom pass
 * is created here: this class only forwards host anchors, timers and start/stop calls on the
 * client thread via {@link AltarGlueController}.
 *
 * <p>Business logic, native auxiliary particles, BER/sigil self-rendering and saved data are
 * untouched; the block entity only calls these facade symbols. The historical
 * {@code MODE_PROPERTY}/{@code candidateSelected()} names remain only for existing dev-probe
 * diagnostics and always report the sole path.</p>
 */
public final class AltarFxEffects {

    /** Former dev opt-in property name; retained as a diagnostic constant only. */
    public static final String MODE_PROPERTY = "xlvb.fxAltar.mode";
    public static final String CANDIDATE = "candidate";

    private static AltarGlueController controller;
    private static FxClientRuntime controllerRuntime;

    private AltarFxEffects() {
    }

    /** Always true: the altar glue below is the sole FX path; kept so existing probes still link. */
    public static boolean candidateSelected() {
        return true;
    }

    /**
     * Horizontal render range of the model/sigil (128 blocks, same formula as the old binding).
     * Shared by both paths because it is pure camera geometry, not an effect backend call.
     */
    public static boolean inRenderRange(BlockPos pos) {
        var cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        double dx = pos.getX() + 0.5 - cam.x;
        double dz = pos.getZ() + 0.5 - cam.z;
        return dx * dx + dz * dz <= 128.0 * 128.0;
    }

    /** Lazily binds the altar module to the shared runtime currently owned by TCCLib's client entry. */
    private static AltarGlueController controller() {
        FxClientRuntime rt = FxClientRuntime.shared();
        if (controller == null || controllerRuntime != rt) {
            FxClientModule module = rt.registerModule(AltarGlueController.MODULE_ID);
            List<FxEffectDefinition> defs = AltarCandidateDefinitions.definitions();
            module.registerDefinitions(defs);
            AltarGlueController created = new AltarGlueController(module, AltarCandidateDefinitions.profile());
            module.addClearListener(created::onModuleCleared);
            controller = created;
            controllerRuntime = rt;
        }
        return controller;
    }

    private static FxWorldId bind(FxClientRuntime rt, Level level) {
        return rt == null ? null : rt.bindLevel(level);
    }

    private static boolean runtimeOpen() {
        return controller != null && controllerRuntime != null && !controllerRuntime.service().isClosed();
    }

    private static List<AltarGlueController.GhostPedestal> ghostSlots(Level level, BlockPos hostPos) {
        AltarStructureBlockEntity fxHost = level.getBlockEntity(hostPos) instanceof AltarStructureBlockEntity h ? h : null;
        if (fxHost == null || !fxHost.isRunning()) return List.of();
        List<AltarPedestals.Slot> filled = AltarPedestals.ghostFilled(level, hostPos.above(), fxHost);
        List<AltarGlueController.GhostPedestal> out = new ArrayList<>(filled.size());
        for (AltarPedestals.Slot slot : filled) {
            BlockPos p = slot.pos();
            out.add(new AltarGlueController.GhostPedestal(p.getX(), p.getY(), p.getZ()));
        }
        return out;
    }

    /** Idempotent ambient start (the seven resident definitions on the candidate path). */
    public static void ensureAmbient(Level level, BlockPos hostPos) {
        AltarGlueController c = controller();
        FxWorldId world = bind(controllerRuntime, level);
        if (c == null || world == null) return;
        c.ensureAmbient(world, hostPos.getX(), hostPos.getY(), hostPos.getZ());
    }

    /** Pulse ring while a ritual is running; old semantics preserved. */
    public static void setPulse(Level level, BlockPos hostPos, boolean active) {
        AltarGlueController c = controller();
        FxWorldId world = bind(controllerRuntime, level);
        if (c == null || world == null) return;
        c.setPulse(world, hostPos.getX(), hostPos.getY(), hostPos.getZ(), active);
    }

    /** Ritual streams/beams/runes/pillar/halo/outflow driven by the original client timer. */
    public static void tickStreams(Level level, BlockPos hostPos, int timer) {
        AltarGlueController c = controller();
        FxWorldId world = bind(controllerRuntime, level);
        if (c == null || world == null) return;
        c.tickStreams(world, hostPos.getX(), hostPos.getY(), hostPos.getZ(), timer,
                () -> ghostSlots(level, hostPos));
    }

    public static void burstAbsorb(Level level, BlockPos hostPos) {
        AltarGlueController c = controller();
        FxWorldId world = bind(controllerRuntime, level);
        if (c == null || world == null) return;
        c.burstAbsorb(world, hostPos.getX(), hostPos.getY(), hostPos.getZ());
    }

    public static void burstOutput(Level level, BlockPos hostPos) {
        AltarGlueController c = controller();
        FxWorldId world = bind(controllerRuntime, level);
        if (c == null || world == null) return;
        c.burstOutput(world, hostPos.getX(), hostPos.getY(), hostPos.getZ());
    }

    /** Hard stop of ONE altar host (out of range, removal, chunk unload): including residual instances. */
    public static void stopAll(BlockPos hostPos) {
        if (runtimeOpen()) {
            controller.stopAll(hostPos.getX(), hostPos.getY(), hostPos.getZ());
        }
    }

    /** Whole-altar reset for logout / client level unload: module-scoped, workbench instances stay untouched. */
    public static void clearAll() {
        if (runtimeOpen()) {
            controller.clearAll();
        } else {
            controller = null;
            controllerRuntime = null;
        }
    }

    /** Normal residual stop of the ritual layers of one altar; the seven ambient layers stay active. */
    public static void stopRitual(BlockPos hostPos) {
        if (runtimeOpen()) {
            controller.stopRitual(hostPos.getX(), hostPos.getY(), hostPos.getZ());
        }
    }

    /**
     * {@code /xlvb fx reload}: stop this module's altar hosts and republish the rebuilt altar
     * definitions through the shared module (no global runtime reload, no workbench reset).
     * Returns the number of republished own altar definitions (17), no longer an external cache count.
     */
    public static int reload() {
        AltarGlueController c = controller();
        if (c == null) return 0;
        return c.reload(AltarCandidateDefinitions.definitions());
    }

    /** Diagnostics only (probe/tests): currently tracked altar hosts on the candidate path, -1 when inactive. */
    public static int trackedHosts() {
        return runtimeOpen() ? controller.trackedHosts() : -1;
    }
}
