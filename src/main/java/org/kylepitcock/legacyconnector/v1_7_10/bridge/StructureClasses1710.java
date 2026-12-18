package org.kylepitcock.legacyconnector.v1_7_10.bridge;

import java.lang.reflect.Constructor;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenerator;
import legacyconnector.v1_7_10.net.minecraft.world.gen.structure.StructureBoundingBox;
import legacyconnector.v1_7_10.net.minecraft.world.gen.structure.StructureComponent;
import legacyconnector.v1_7_10.net.minecraft.world.gen.structure.StructureVillagePieces;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.WorldGenLevel;
import org.kylepitcock.legacyconnector.core.LegacyModRecord;
import org.kylepitcock.legacyconnector.core.LegacyMods;
import org.kylepitcock.legacyconnector.core.worldgen.LegacyStructureClasses;
import org.kylepitcock.legacyconnector.core.worldgen.LegacyStructureClasses.Kind;

/**
 * The 1.7.10 family's structure classes ({@link LegacyStructureClasses}): mod classes built on {@code WorldGenerator} itself (not on the
 * tree, plant or ore generators) and on {@code StructureComponent} (not village houses: those join modern villages,
 * {@code LegacyVillageAdditions}). {@code /place structure} builds them as their mods' generators do:
 *
 * <ul>
 *   <li>a world generator: made with its no-argument (or {@code boolean notify}) constructor and run at the command's position;</li>
 *   <li>a component: laid out at the position by a constructor of the usual forms of mods' stand-alone components
 *       ({@code (Random, x, z)}, {@code (direction, Random, x, z)}, {@code (Random, x, y, z)}, {@code (direction, Random, x, y, z)}),
 *       continued like a structure start ({@code buildComponent}) and built whole.</li>
 * </ul>
 */
public final class StructureClasses1710 implements LegacyStructureClasses.Family {
    static final StructureClasses1710 INSTANCE = new StructureClasses1710();
    /** Pieces a component may add by continuing its layout, at most. */
    private static final int MAX_PIECES = 256;

    private StructureClasses1710() {}

    static void register() {
        LegacyStructureClasses.addFamily(INSTANCE);
    }

    @Override
    public boolean owns(LegacyModRecord mod) {
        return "1.7.10".equals(LegacyMods.family(mod.version));
    }

    @Override
    public Kind kind(String apiClass) {
        Class<?> c;
        try {
            c = Class.forName(apiClass.replace('/', '.'), false, StructureClasses1710.class.getClassLoader());
        } catch (ClassNotFoundException | LinkageError | RuntimeException e) {
            return null;
        }
        if (StructureComponent.class.isAssignableFrom(c)) return StructureVillagePieces.Village.class.isAssignableFrom(c) ? null : Kind.COMPONENT;
        // only WorldGenerator itself: the API's tree, plant, ore and lake generators are bases of what is no structure
        if (WorldGenerator.class.isAssignableFrom(c)) return c.getSimpleName().equals("WorldGenerator") ? Kind.GENERATOR : null;
        return null;
    }

    @Override
    public boolean place(WorldGenLevel level, Class<?> type, Kind kind, BlockPos pos, long seed) {
        World world = World.mcc$wrap(level);
        Random rand = new Random(seed);
        int x = pos.getX(), y = pos.getY(), z = pos.getZ();
        if (kind == Kind.GENERATOR) {
            WorldGenerator generator = (WorldGenerator) construct(type, rand, x, y, z, true);
            return generator != null && generator.generate(world, rand, x, y, z);
        }
        StructureComponent first = (StructureComponent) construct(type, rand, x, y, z, false);
        if (first == null || first.getBoundingBox() == null) return false;
        List<Object> pieces = new ArrayList<>();
        pieces.add(first);
        try {
            first.buildComponent(first, pieces, rand);
        } catch (RuntimeException | LinkageError e) {
            // a component that only continues inside its mod's own start: built alone
        }
        boolean built = false;
        for (int n = 0; n < pieces.size() && n < MAX_PIECES; n++) {
            if (!(pieces.get(n) instanceof StructureComponent c) || c.getBoundingBox() == null) continue;
            StructureBoundingBox b = c.getBoundingBox();
            // the whole footprint at once, every height: the live level takes writes anywhere
            StructureBoundingBox area = new StructureBoundingBox(b.minX, 0, b.minZ, b.maxX, 511, b.maxZ);
            java.lang.reflect.Method own = ownBuild(c.getClass());
            if (own != null) {
                // the component builds in its own method, which its mod's generator calls; the vanilla one is a stub there
                try {
                    built |= Boolean.TRUE.equals(own.invoke(c, world, rand));
                } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                    org.slf4j.LoggerFactory.getLogger("LegacyConnector/Structures").warn("Legacy structure piece {} failed to build", c.getClass().getName(),
                            e instanceof java.lang.reflect.InvocationTargetException ite ? ite.getCause() : e);
                }
            } else {
                built |= c.addComponentParts(world, rand, area);
            }
        }
        return built;
    }

    /**
     * A component's own whole-piece build, {@code boolean addComponentParts(World, Random)}, declared by the mod's class (or a mod base
     * class below {@code StructureComponent}): mods whose stand-alone structures are built by their own generator call that one, and
     * their override of the vanilla {@code (World, Random, StructureBoundingBox)} method does nothing. Null when the class has none.
     */
    private static java.lang.reflect.Method ownBuild(Class<?> type) {
        for (Class<?> c = type; c != null && c != StructureComponent.class && c != Object.class; c = c.getSuperclass()) {
            if (c.getName().startsWith("legacyconnector.")) break; // the shim's own classes
            try {
                java.lang.reflect.Method m = c.getDeclaredMethod("addComponentParts", World.class, Random.class);
                if (m.getReturnType() != boolean.class || java.lang.reflect.Modifier.isStatic(m.getModifiers())) continue;
                m.setAccessible(true);
                return m;
            } catch (NoSuchMethodException | RuntimeException | LinkageError e) {
                // the superclass
            }
        }
        return null;
    }

    /** An instance by the first constructor of a known form, or null. */
    private static Object construct(Class<?> type, Random rand, int x, int y, int z, boolean generator) {
        for (Constructor<?> k : type.getDeclaredConstructors()) {
            Object[] args = arguments(k.getParameterTypes(), rand, x, y, z, generator);
            if (args == null) continue;
            try {
                k.setAccessible(true);
                return k.newInstance(args);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                // the next form
            }
        }
        return null;
    }

    private static Object[] arguments(Class<?>[] p, Random rand, int x, int y, int z, boolean generator) {
        if (generator) {
            if (p.length == 0) return new Object[0];
            if (p.length == 1 && p[0] == boolean.class) return new Object[] {true};
            return null;
        }
        int dir = rand.nextInt(4);
        if (matches(p, Random.class, int.class, int.class)) return new Object[] {rand, x, z};
        if (matches(p, int.class, Random.class, int.class, int.class)) return new Object[] {dir, rand, x, z};
        if (matches(p, Random.class, int.class, int.class, int.class)) return new Object[] {rand, x, y, z};
        if (matches(p, int.class, Random.class, int.class, int.class, int.class)) return new Object[] {dir, rand, x, y, z};
        return null;
    }

    private static boolean matches(Class<?>[] p, Class<?>... want) {
        return java.util.Arrays.equals(p, want);
    }
}
