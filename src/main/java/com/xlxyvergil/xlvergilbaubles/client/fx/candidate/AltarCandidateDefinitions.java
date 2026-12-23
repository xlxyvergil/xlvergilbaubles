package com.xlxyvergil.xlvergilbaubles.client.fx.candidate;

import com.xlxyvergil.tcclib.client.fx.api.FxEffectDefinition;
import com.xlxyvergil.tcclib.fx.contract.shard.fxkernel.FxKernelProfile;
import com.xlxyvergil.xlvergilbaubles.fx.contract.shard.altarambient.AltarAmbientDefinitions;
import com.xlxyvergil.xlvergilbaubles.fx.contract.shard.altarritual.AltarRitualDefinitions;

import java.util.ArrayList;
import java.util.List;

/**
 * Altar definition table used only by the explicit
 * {@code -Dxlvb.fxAltar.mode=candidate} glue.
 *
 * <p>The table is the seven ambient definitions from {@link AltarAmbientDefinitions} followed by
 * the seven remaining ritual definitions from {@link AltarRitualDefinitions}: horizontal pedestal
 * material streams ({@code altar_stream}, {@code altar_beam}), reverse outflow, pulse ring, core
 * halo and the two bursts. All fourteen share the one canonical version Bloom profile of their
 * source tables. {@code altar_sigil_glow} stays absent.</p>
 *
 * <p>The old vertical altar columns are no longer emission definitions at all: the central pillar,
 * the absorb target beam and the twelve pedestal rune beams have been removed from the production
 * ritual table together with their exclusive builders, constants and diagnostics. The vertical
 * light columns are now drawn as continuous straight client-side ribbons by
 * {@code AltarLightColumns} in the existing sigil render pass.</p>
 */
public final class AltarCandidateDefinitions {

    private AltarCandidateDefinitions() {
    }

    /** This build's kernel profile, as authored by the existing altar definition tables. */
    public static FxKernelProfile profile() {
        return AltarRitualDefinitions.profile();
    }

    /** The fourteen active definitions: seven ambient, then the seven remaining ritual definitions in authored order. */
    public static List<FxEffectDefinition> definitions() {
        List<FxEffectDefinition> out = new ArrayList<>(14);
        out.addAll(AltarAmbientDefinitions.definitions());
        out.addAll(AltarRitualDefinitions.definitions());
        return List.copyOf(out);
    }
}
