package org.kylebeep.legacyconnector.loader;

import java.util.Set;
import java.util.stream.Collectors;
import net.neoforged.neoforgespi.transformation.ClassProcessorProvider;
import net.neoforged.neoforgespi.transformation.ProcessorName;
import net.neoforged.neoforgespi.transformation.SimpleClassProcessor;
import net.neoforged.neoforgespi.transformation.SimpleTransformationContext;
import org.kylebeep.legacyconnector.loader.transform.NativeCrossCalls;
import org.objectweb.asm.tree.ClassNode;

/**
 * Class processor of FancyModLoader 11 (a service of the loader jar, asked after the mods are discovered): rewrites the classes of native
 * mods that call classes of hosted legacy jars, as {@link NativeCrossCalls#prepare} listed them. No processor when there are none.
 */
public final class NativeCrossCallsCoreMod implements ClassProcessorProvider {
    @Override
    public void createProcessors(Context context, Collector collector) {
        Set<String> targets = NativeCrossCalls.targets();
        if (!targets.isEmpty()) collector.add(new Rewrite(targets));
    }

    private static final class Rewrite extends SimpleClassProcessor {
        private final Set<Target> targets;

        Rewrite(Set<String> names) {
            targets = names.stream().map(n -> new Target(n.replace('/', '.'))).collect(Collectors.toUnmodifiableSet());
        }

        @Override
        public ProcessorName name() {
            return new ProcessorName("legacyconnector", "native_cross_calls");
        }

        @Override
        public Set<Target> targets() {
            return targets;
        }

        @Override
        public void transform(ClassNode input, SimpleTransformationContext context) {
            NativeCrossCalls.rewrite(input);
        }
    }
}
