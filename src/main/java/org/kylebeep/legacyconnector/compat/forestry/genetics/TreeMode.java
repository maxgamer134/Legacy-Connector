package org.kylebeep.legacyconnector.compat.forestry.genetics;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import legacyconnector.v1_7_10.forestry.api.arboriculture.ITreeGenome;
import legacyconnector.v1_7_10.forestry.api.arboriculture.ITreekeepingMode;

/** Forestry 4's treekeeping modes, which legacy code asks for its modifiers; Forestry CE has none of them and its trees grow by the normal one. */
record TreeMode(String name, float yield, float sappiness, float maturation, float mutation) implements ITreekeepingMode {
    static final List<TreeMode> ALL = List.of(new TreeMode("EASY", 1.4f, 1.3f, 1.2f, 1.2f), new TreeMode("NORMAL", 1, 1, 1, 1), new TreeMode("HARD", 0.9f, 0.9f, 0.9f, 0.9f),
            new TreeMode("HARDCORE", 0.7f, 0.7f, 0.5f, 0.5f), new TreeMode("INSANE", 0.5f, 0.5f, 0.2f, 0.1f));

    @Override public String getName() { return name; }
    @SuppressWarnings("rawtypes")
    @Override public ArrayList getDescription() { return new ArrayList<>(List.of("treemode." + name.toLowerCase(Locale.ENGLISH) + ".desc")); }
    @Override public float getHeightModifier(ITreeGenome genome, float current) { return 1; }
    @Override public float getYieldModifier(ITreeGenome genome, float current) { return yield; }
    @Override public float getSappinessModifier(ITreeGenome genome, float current) { return sappiness; }
    @Override public float getMaturationModifier(ITreeGenome genome, float current) { return maturation; }
    @Override public float getMutationModifier(ITreeGenome genome0, ITreeGenome genome1, float current) { return mutation; }
}
