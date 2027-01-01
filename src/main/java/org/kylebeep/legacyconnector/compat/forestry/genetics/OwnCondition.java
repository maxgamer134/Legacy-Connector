package org.kylebeep.legacyconnector.compat.forestry.genetics;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import forestry.api.ForestryRegistries;
import forestry.api.IForestryApi;
import forestry.api.arboriculture.ITreeSpecies;
import forestry.api.core.climate.IClimateProvider;
import forestry.api.core.genetics.IGenome;
import forestry.api.core.genetics.IMutation;
import forestry.api.core.genetics.IMutationCondition;
import forestry.api.core.genetics.MutationConditionType;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import legacyconnector.v1_7_10.forestry.api.apiculture.BeeManager;
import legacyconnector.v1_7_10.forestry.api.apiculture.IAlleleBeeSpecies;
import legacyconnector.v1_7_10.forestry.api.apiculture.IBeeGenome;
import legacyconnector.v1_7_10.forestry.api.apiculture.IBeeHousing;
import legacyconnector.v1_7_10.forestry.api.apiculture.IBeeMutation;
import legacyconnector.v1_7_10.forestry.api.arboriculture.IAlleleTreeSpecies;
import legacyconnector.v1_7_10.forestry.api.arboriculture.ITreeGenome;
import legacyconnector.v1_7_10.forestry.api.arboriculture.ITreeMutation;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import org.kylebeep.legacyconnector.compat.forestry.housing.Housings;

/**
 * What a legacy mod wrote itself about a mutation's chance, as a condition modern Forestry asks when its bees breed: one of the mod's own
 * {@code IMutationCondition}s, or ({@link #WHOLE}) the {@code getChance} of a mutation class of its own. Mutations are data there, and the code is not;
 * the data names it by the mutation and the condition's place in it.
 */
public record OwnCondition(String mutation, int index) implements IMutationCondition {
    /** The place of a mutation that answers for its chance itself. */
    static final int WHOLE = -1;
    static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("legacyconnector", "own_condition");

    private static final MapCodec<OwnCondition> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(Codec.STRING.fieldOf("mutation").forGetter(OwnCondition::mutation),
            Codec.INT.fieldOf("index").forGetter(OwnCondition::index)).apply(i, OwnCondition::new));
    private static final StreamCodec<RegistryFriendlyByteBuf, OwnCondition> STREAM_CODEC = StreamCodec.composite(ByteBufCodecs.STRING_UTF8, OwnCondition::mutation,
            ByteBufCodecs.VAR_INT, OwnCondition::index, OwnCondition::new);
    private static final MutationConditionType<OwnCondition> TYPE = new MutationConditionType<>(CODEC, STREAM_CODEC);

    private static final AtomicBoolean FAILED = new AtomicBoolean();
    private static volatile boolean registered;
    /** The mutations by the name the data uses; made again when a mod has registered more. */
    private static volatile Map<String, legacyconnector.v1_7_10.forestry.api.genetics.IMutation> byName = Map.of();

    /** While the registries are open. */
    public static void register() {
        Registry.register(ForestryRegistries.MUTATION_CONDITION_TYPE, ID, TYPE);
        registered = true;
    }

    static boolean registered() {
        return registered;
    }

    /** A mutation that keeps its conditions as a list. */
    interface Conditions {
        List<legacyconnector.v1_7_10.forestry.api.genetics.IMutationCondition> conditions();
    }

    // ---- writing ----

    /** The names of these mutations, in their order: parents and result, and a number for the second of the same. */
    static List<String> names(List<legacyconnector.v1_7_10.forestry.api.genetics.IMutation> mutations) {
        Map<String, Integer> seen = new HashMap<>();
        List<String> out = new ArrayList<>();
        for (var m : mutations) {
            if (!usable(m)) {
                out.add(null);
                continue;
            }
            String key = Mutations.Tracker.key(m);
            int n = seen.merge(key, 1, Integer::sum);
            out.add(n == 1 ? key : key + "#" + n);
        }
        return out;
    }

    static boolean usable(legacyconnector.v1_7_10.forestry.api.genetics.IMutation m) {
        var t = m.getTemplate();
        return m.getAllele0() != null && m.getAllele1() != null && t != null && t.length > 0 && t[0] != null;
    }

    JsonObject json() {
        JsonObject o = new JsonObject();
        o.addProperty("type", ID.toString());
        o.addProperty("mutation", mutation);
        o.addProperty("index", index);
        return o;
    }

    /** The conditions of a mutation as modern data: modern Forestry's own where it has the same, else the mod's. */
    static JsonArray conditions(legacyconnector.v1_7_10.forestry.api.genetics.IMutation m, String name) {
        JsonArray out = new JsonArray();
        if (m instanceof Conditions own) {
            for (int i = 0; i < own.conditions().size(); i++) {
                JsonObject same = own.conditions().get(i) instanceof Mutations.DataCondition d ? d.modernJson() : null;
                out.add(same != null ? same : new OwnCondition(name, i).json());
            }
        } else if (m instanceof IBeeMutation || m instanceof ITreeMutation) {
            out.add(new OwnCondition(name, WHOLE).json());
        }
        return out;
    }

    // ---- asking ----

    private static legacyconnector.v1_7_10.forestry.api.genetics.IMutation find(String name) {
        var known = byName.get(name);
        if (known != null) return known;
        Map<String, legacyconnector.v1_7_10.forestry.api.genetics.IMutation> made = new HashMap<>();
        if (BeeManager.beeRoot instanceof BeeRoot bees) add(made, bees.mutations());
        if (TreeRoot.INSTANCE != null) add(made, TreeRoot.INSTANCE.mutations());
        byName = made;
        return made.get(name);
    }

    private static void add(Map<String, legacyconnector.v1_7_10.forestry.api.genetics.IMutation> to, List<legacyconnector.v1_7_10.forestry.api.genetics.IMutation> mutations) {
        List<legacyconnector.v1_7_10.forestry.api.genetics.IMutation> all = List.copyOf(mutations);
        List<String> names = names(all);
        for (int i = 0; i < names.size(); i++) if (names.get(i) != null) to.put(names.get(i), all.get(i));
    }

    private legacyconnector.v1_7_10.forestry.api.genetics.IMutationCondition condition() {
        return find(mutation) instanceof Conditions own && index >= 0 && index < own.conditions().size() ? own.conditions().get(index) : null;
    }

    /** Modern Forestry looks with the active species of the first genome and the inactive one of the second; those two are the alleles Forestry 4 handed over. */
    @Override
    public float modifyChance(Level level, BlockPos pos, IMutation<?> modern, IGenome first, IGenome second, IClimateProvider climate, float chance) {
        World world = World.mcc$wrap(level);
        if (world == null) return chance;
        try {
            if (modern.getResult() instanceof ITreeSpecies) return tree(world, level, pos, first, second, climate, chance);
            IAlleleBeeSpecies a0 = ModernGenomes.speciesFor(first.getActiveSpecies().id()), a1 = ModernGenomes.speciesFor(second.getInactiveSpecies().id());
            IBeeGenome g0 = ModernGenomes.toLegacyGenome(first), g1 = ModernGenomes.toLegacyGenome(second);
            if (index == WHOLE) {
                var housing = Housings.at(level, pos);
                if (housing == null || !(find(mutation) instanceof IBeeMutation own)) return chance;
                // the mod's answer has the housing's modifiers in it, and modern Forestry multiplies by them once more
                float modifiers = IForestryApi.INSTANCE.getHiveManager().createBeeHousingModifier(housing)
                        .modifyMutationChance(first, second, (IMutation) modern, 1);
                return whole(own, Housings.legacy(housing), a0, a1, g0, g1, modifiers);
            }
            var condition = condition();
            return condition == null ? chance : chance * condition.getChance(world, pos.getX(), pos.getY(), pos.getZ(), a0, a1, g0, g1, Housings.legacy(climate, world, pos));
        } catch (RuntimeException | LinkageError e) {
            if (FAILED.compareAndSet(false, true)) AlleleRegistry.LOG.error("The chance of the legacy mutation {} could not be asked (logged once); it does not happen", mutation, e);
            return 0;
        }
    }

    /** Trees have no housing: the place is that of the leaves. */
    private float tree(World world, Level level, BlockPos pos, IGenome first, IGenome second, IClimateProvider climate, float chance) {
        IAlleleTreeSpecies a0 = ModernTrees.speciesFor(first.getActiveSpecies().id()), a1 = ModernTrees.speciesFor(second.getInactiveSpecies().id());
        ITreeGenome g0 = ModernTrees.toLegacyGenome(first), g1 = ModernTrees.toLegacyGenome(second);
        if (index == WHOLE) return find(mutation) instanceof ITreeMutation own ? Math.max(0, own.getChance(world, pos.getX(), pos.getY(), pos.getZ(), a0, a1, g0, g1) / 100) : chance;
        var condition = condition();
        return condition == null ? chance : chance * condition.getChance(world, pos.getX(), pos.getY(), pos.getZ(), a0, a1, g0, g1, Housings.legacy(climate, world, pos));
    }

    static float whole(IBeeMutation own, IBeeHousing housing, IAlleleBeeSpecies a0, IAlleleBeeSpecies a1, IBeeGenome g0, IBeeGenome g1, float modifiers) {
        float percent = own.getChance(housing, a0, a1, g0, g1);
        return percent <= 0 || modifiers <= 0 ? 0 : percent / 100 / modifiers;
    }

    @Override
    public Component getDescription() {
        String text;
        if (index == WHOLE) {
            var own = find(mutation);
            List<String> lines = new ArrayList<>();
            if (own != null && own.getSpecialConditions() != null) for (Object line : own.getSpecialConditions()) lines.add(String.valueOf(line));
            text = String.join(", ", lines);
        } else {
            var condition = condition();
            text = condition == null ? null : condition.getDescription();
        }
        return text == null ? Component.empty() : Component.literal(text);
    }

    @Override
    public MutationConditionType<?> type() {
        return TYPE;
    }
}
