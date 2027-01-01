package io.github.kosmx.bendylib;

import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import net.minecraft.client.model.geom.ModelPart;

/** Stand-in for the tests: the members of bendy-lib 4.0.0 that the bridge calls, by their real names and signatures. */
public final class ModelPartAccessor {
    private static final Map<ModelPart, MutableCuboid.Cube> CUBES = new WeakHashMap<>();

    public static MutableCuboid.Cube cube(ModelPart part) {
        return CUBES.computeIfAbsent(part, p -> new MutableCuboid.Cube());
    }

    public static Optional<MutableCuboid> optionalGetCuboid(ModelPart part, int index) {
        return Optional.ofNullable(CUBES.get(part));
    }
}
