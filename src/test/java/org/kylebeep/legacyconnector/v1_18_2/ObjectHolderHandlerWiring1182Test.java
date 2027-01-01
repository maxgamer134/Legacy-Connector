package org.kylebeep.legacyconnector.v1_18_2;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_20_1.net.minecraftforge.registries.ObjectHolderRegistry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_20_1.ObjectHolders1201;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

/**
 * The places that end a registry's event run the handlers of {@code ObjectHolderRegistry.addHandler} for that registry
 * ({@code ObjectHolderHandlers1201Test} covers {@code registered} itself).
 */
class ObjectHolderHandlerWiring1182Test {
    @BeforeAll
    static void bootstrap() {
        if (net.neoforged.fml.loading.LoadingModList.get() == null) {
            net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        }
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static java.lang.reflect.Field active;
    private static Object before;

    /** Posting an event asks for the mod that is loading, and without one for the list of mods, which a test has not. */
    @org.junit.jupiter.api.BeforeEach
    void aModIsLoading() throws Exception {
        active = net.neoforged.fml.ModLoadingContext.class.getDeclaredField("activeContainer");
        active.setAccessible(true);
        before = active.get(net.neoforged.fml.ModLoadingContext.get());
        var info = (net.neoforged.neoforgespi.language.IModInfo) java.lang.reflect.Proxy.newProxyInstance(ObjectHolderHandlerWiring1182Test.class.getClassLoader(),
                new Class<?>[] {net.neoforged.neoforgespi.language.IModInfo.class}, (p, m, a) -> switch (m.getName()) {
                    case "getModId", "getNamespace" -> "wiringtest";
                    default -> null;
                });
        active.set(net.neoforged.fml.ModLoadingContext.get(), new net.neoforged.fml.ModContainer(info) {
            @Override
            public net.neoforged.bus.api.IEventBus getEventBus() {
                return null;
            }
        });
    }

    @org.junit.jupiter.api.AfterEach
    void noModIsLoading() throws Exception {
        active.set(net.neoforged.fml.ModLoadingContext.get(), before);
    }

    /** What a handler added now sees of {@code name}. Handlers stay for the whole JVM: this one only writes its list. */
    private static List<ResourceLocation> watch(ResourceLocation name) {
        List<ResourceLocation> seen = new ArrayList<>();
        ObjectHolderRegistry.addHandler(filter -> {
            if (filter.test(name)) seen.add(name);
        });
        return seen;
    }

    @Test
    @SuppressWarnings("unchecked")
    void theLatePartOfALegacyEventRunsTheHandlers() throws Exception {
        var seen = watch(Registries.ITEM.location());
        var field = Registry1182.class.getDeclaredField("PENDING_LATE");
        field.setAccessible(true);
        var pending = (List<Object>) field.get(null);
        synchronized (pending) {
            pending.add(Registries.ITEM);
        }
        Registry1182.postLate(List.of());
        assertTrue(!seen.isEmpty(), "the item registry's handlers");
    }

    @Test
    void aLegacyEventPostedWholeRunsTheHandlers() throws Exception {
        var seen = watch(Registries.ITEM.location());
        var post = Arrays.stream(Registry1182.class.getDeclaredMethods()).filter(m -> m.getName().equals("postWhole")).findFirst().orElseThrow();
        post.setAccessible(true);
        post.invoke(null, Registries.ITEM, List.of());
        assertTrue(!seen.isEmpty(), "the item registry's handlers");
    }

    @Test
    void theEndOfTheBiomeEventRunsTheHandlers() throws Exception {
        var seen = watch(Registries.BIOME.location());
        // afterBiomes leaves a flag that ObjectHolderFill1201Test expects to be unset: put it back
        var flag = ObjectHolders1201.class.getDeclaredField("biomesPosted");
        flag.setAccessible(true);
        boolean before = flag.getBoolean(null);
        try {
            ObjectHolders1201.afterBiomes();
        } finally {
            flag.setBoolean(null, before);
        }
        assertTrue(!seen.isEmpty(), "the biome registry's handlers");
    }

    /** NeoForge's own events end in the mixin, which this test does not run: its wrapper is read for the call. */
    @Test
    void theRegisterEventWrapperCallsTheHandlers() throws Exception {
        ClassNode node = new ClassNode();
        try (InputStream in = getClass().getClassLoader().getResourceAsStream("org/kylebeep/legacyconnector/mixin/GameDataRegisterGuardMixin.class")) {
            new ClassReader(in.readAllBytes()).accept(node, 0);
        }
        var wrapper = node.methods.stream().filter(m -> m.name.equals("legacyconnector$containRegister")).findFirst().orElseThrow();
        assertTrue(Arrays.stream(wrapper.instructions.toArray()).anyMatch(i -> i instanceof MethodInsnNode call
                && call.owner.equals("org/kylebeep/legacyconnector/v1_20_1/ObjectHolders1201") && call.name.equals("registered")));
    }
}
