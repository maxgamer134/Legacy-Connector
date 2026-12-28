package org.kylebeep.legacyconnector.v1_17_1.world.structure;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;

import legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistry;
import legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistryWrapper;
import legacyconnector.v1_20_1.net.minecraftforge.registries.IForgeRegistry;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

/**
 * Forge 36/37's {@code ForgeRegistries.STRUCTURE_FEATURES} as a 1.16 or 1.17 mod sees it: every entry is a {@link StructureFeature1171} (a mod casts each
 * one, e.g. to group them by generation step). A mod's own 1.16/1.17 structure is listed as itself; any other structure type (vanilla's, a native mod's,
 * a 1.18 mod's) as its {@link TypeView} (one per type), which stands for the world's structures of that type, so a mod that places the starts of every
 * listed feature (its own chunk generator's decoration) places vanilla's too.
 */
public final class StructureFeatures1171 {
    private static final Map<StructureType<?>, TypeView> VIEWS = Collections.synchronizedMap(new IdentityHashMap<>());
    private static volatile IForgeRegistry<?> registry;

    private StructureFeatures1171() {}

    private static final ForgeRegistry.View VIEW = new ForgeRegistry.View() {
        @Override
        public Object legacy(Object raw) {
            if (raw instanceof StructureFeature1171<?> own) return own;
            return raw instanceof StructureType<?> type ? VIEWS.computeIfAbsent(type, TypeView::new) : null;
        }

        @Override
        public Object raw(Object legacy) {
            return legacy instanceof TypeView view ? view.type : legacy;
        }
    };

    /** 1.16's {@code ForgeRegistries.STRUCTURE_FEATURES}. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static IForgeRegistry structureFeatures() {
        IForgeRegistry<?> r = registry;
        if (r == null) {
            synchronized (StructureFeatures1171.class) {
                if (registry == null) registry = new ForgeRegistryWrapper(BuiltInRegistries.STRUCTURE_TYPE, VIEW);
                r = registry;
            }
        }
        return r;
    }

    /** A structure type that is no 1.16/1.17 structure feature, seen as one: the world's structures of that type. */
    public static final class TypeView extends VanillaStructureFeature1171 {
        private final StructureType<?> type;

        TypeView(StructureType<?> type) {
            super(String.valueOf(BuiltInRegistries.STRUCTURE_TYPE.getKey(type)));
            this.type = type;
        }

        public StructureType<?> type() {
            return type;
        }

        @Override
        public boolean matches(Holder<Structure> structure) {
            return structure != null && structure.value().type() == type;
        }

        /** The step of the world's first structure of the type (1.21.1 keeps the step on the structure), else surface structures. */
        @Override
        public GenerationStep.Decoration getDecorationStage() {
            MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
            if (server != null) {
                for (Structure s : server.registryAccess().registryOrThrow(Registries.STRUCTURE)) {
                    if (s.type() == type) return s.step();
                }
            }
            return GenerationStep.Decoration.SURFACE_STRUCTURES;
        }

        public Identifier getRegistryName() {
            return BuiltInRegistries.STRUCTURE_TYPE.getKey(type);
        }
    }
}
