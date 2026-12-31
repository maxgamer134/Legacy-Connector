package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.function.DoubleSupplier;

/**
 * GeckoLib 4.8's {@code MolangParser}, as far as mods use it: setting the molang variables of their models. GeckoLib 4.9 keeps the variables in
 * {@code MathParser} (found by name: no compile dependency; a method handle because models set them every frame). Calls that take or answer a variable
 * ({@code register}, {@code getVariable}) go to {@link GeckoCompat}, as the layer cannot name GeckoLib's class.
 */
public final class GeckoMolangParser {
    public static final GeckoMolangParser INSTANCE = new GeckoMolangParser();

    private static final class Target {
        static final MethodHandle SET = find();

        private static MethodHandle find() {
            try {
                Class<?> parser = Class.forName("software.bernie.geckolib.loading.math.MathParser");
                return MethodHandles.publicLookup().findStatic(parser, "setVariable", MethodType.methodType(void.class, String.class, DoubleSupplier.class));
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("GeckoLib without MathParser.setVariable", e);
            }
        }
    }

    private GeckoMolangParser() {
    }

    public void setValue(String name, DoubleSupplier value) {
        if (GeckoCompat.setServerMolangValue(name, value)) return;
        try {
            Target.SET.invokeExact(name, value);
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Throwable e) {
            throw new IllegalStateException(e);
        }
    }

    /** The value is asked for once and kept until it is set again (next frame). */
    public void setMemoizedValue(String name, DoubleSupplier value) {
        setValue(name, new Memoized(value));
    }

    static final class Memoized implements DoubleSupplier {
        private final DoubleSupplier source;
        private boolean known;
        private double value;

        Memoized(DoubleSupplier source) {
            this.source = source;
        }

        @Override
        public double getAsDouble() {
            if (!known) {
                value = source.getAsDouble();
                known = true;
            }
            return value;
        }
    }
}
