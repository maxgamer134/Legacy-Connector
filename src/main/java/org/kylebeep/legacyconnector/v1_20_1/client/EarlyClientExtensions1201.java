package org.kylebeep.legacyconnector.v1_20_1.client;

import java.util.IdentityHashMap;
import java.util.function.Consumer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.fluids.FluidType;
import org.kylebeep.legacyconnector.v1_20_1.LoadGuard1201;

/**
 * Forge up to 1.20.1 asked a block, item, mob effect or fluid type for its client extensions ({@code initializeClient}) inside its own constructor;
 * NeoForge 1.21.1 asks once, after registration. A mod may hand the object to its own {@code initializeClient} in a variable that only lives as long
 * as the construction (Moonlight's fluid type keeps its fluid in a thread local), and the late question then throws and fails mod loading. So
 * hosted objects are also asked where Forge asked them, and what they answer there is what gets registered.
 */
public final class EarlyClientExtensions1201 {
    private static final IdentityHashMap<Object, Object> ANSWERS = new IdentityHashMap<>();

    private EarlyClientExtensions1201() {}

    /** At the end of the base class' constructor, where Forge asked. Whatever goes wrong here leaves NeoForge's own question as the only one. */
    public static void construct(Object target) {
        // The game's own objects are built during bootstrap, before there is a mod list to ask.
        if (!FMLEnvironment.dist.isClient() || target.getClass().getName().startsWith("net.minecraft.")
                || LoadGuard1201.hostedModOf(target.getClass()) == null) return;
        try {
            ask(target, answer -> {
                synchronized (ANSWERS) {
                    ANSWERS.put(target, answer);
                }
            });
        } catch (Throwable t) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Client")
                    .debug("{} could not answer initializeClient while being built; asked again after registration", target.getClass().getName(), t);
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes", "deprecation", "removal"})
    private static void ask(Object target, Consumer answers) {
        if (target instanceof Item item) item.initializeClient(answers);
        else if (target instanceof Block block) block.initializeClient(answers);
        else if (target instanceof MobEffect effect) effect.initializeClient(answers);
        else if (target instanceof FluidType fluid) fluid.initializeClient(answers);
    }

    /** What the object answered while it was built, or null; asked once. */
    public static Object taken(Object target) {
        synchronized (ANSWERS) {
            return ANSWERS.remove(target);
        }
    }
}
