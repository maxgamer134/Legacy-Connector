package org.kylepitcock.legacyconnector.loader.transform.compat.ports;

import java.util.ArrayList;
import java.util.List;

/** Every port fix, one list per mod (see {@code PortFixes}). */
public final class Registry {
    private Registry() {}

    public static List<PortFix> all() {
        List<PortFix> all = new ArrayList<>();
        all.addAll(ThermalDynamicsFixes.all());
        all.addAll(ThermalFoundationFixes.all());
        all.addAll(CoFHCoreFixes.all());
        all.addAll(RedstoneArsenalFixes.all());
        all.addAll(NaturaFixes.all());
        all.addAll(MaricultureFixes.all());
        all.addAll(MinechemFixes.all());
        all.addAll(GeoChestsFixes.all());
        all.addAll(QCraftFixes.all());
        all.addAll(SimplyJetpacksFixes.all());
        all.addAll(ArtificeFixes.all());
        all.addAll(BetterStorageFixes.all());
        all.addAll(AbyssalCraftFixes.all());
        all.addAll(HardcoreEnderExpansionFixes.all());
        all.addAll(LotrFixes.all());
        all.addAll(AlfheimFixes.all());
        all.addAll(AsjCoreFixes.all());
        all.addAll(RedstoneArmoryFixes.all());
        all.addAll(OpenModularTurretsFixes.all());
        all.addAll(RivalRebelsFixes.all());
        all.addAll(DragonAPIFixes.all());
        all.addAll(RotaryCraftFixes.all());
        all.addAll(ReactorCraftFixes.all());
        all.addAll(ShadowWorldFixes.all());
        all.addAll(ChromatiCraftFixes.all());
        all.addAll(ThaumcraftNeiPluginFixes.all());
        all.addAll(GanysSurfaceFixes.all());
        return all;
    }
}
