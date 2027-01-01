package org.kylebeep.legacyconnector.v1_20_1.capabilities;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import legacyconnector.v1_20_1.Caps1201;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.BoundCapability;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.Capability;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.CapabilityManager;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.CapabilityToken;
import net.minecraft.SharedConstants;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.neoforged.neoforge.capabilities.EntityCapability;
import net.neoforged.neoforge.capabilities.ICapabilityProvider;
import net.neoforged.neoforge.capabilities.ItemCapability;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** A capability type of a library whose 1.21.1 build merged several into one: bound to the library's key, whichever way a mod names it first. */
class BoundCapability1201Test {
    private static final ItemCapability<Object, Void> MERGED = ItemCapability.createVoid(ResourceLocation.fromNamespaceAndPath("lctest", "merged"), Object.class);

    private static final EntityCapability<Object, Void> OF_ENTITIES = EntityCapability.createVoid(ResourceLocation.fromNamespaceAndPath("lctest", "merged"), Object.class);

    @BoundCapability(Bind.class)
    public interface Bound {
        Object seen();
    }

    @BoundCapability(BindOther.class)
    public interface NamedByClass {}

    public interface Plain {}

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static final class Bind implements Supplier<Capability<Bound>> {
        @Override
        public Capability<Bound> get() {
            return new Capability<Bound>("lib/old/Bound", null, (EntityCapability) OF_ENTITIES, (ItemCapability) MERGED, all -> "none".equals(all) ? null : (Bound) () -> all);
        }
    }

    public static final class BindOther implements Supplier<Capability<NamedByClass>> {
        @Override
        public Capability<NamedByClass> get() {
            return new Capability<>("lib/old/NamedByClass");
        }
    }

    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void theTypeIsBoundToTheLibrarysKeyAndKeepsItsOldName() {
        Capability<Bound> cap = CapabilityManager.get(new CapabilityToken<Bound>() {});
        assertSame(MERGED, cap.mcc$item);
        assertEquals("lib/old/Bound", cap.getName());
        assertTrue(cap.isRegistered());
        assertSame(cap, CapabilityManager.get(new CapabilityToken<Bound>() {}));
        assertEquals("all", cap.mcc$view.apply("all").seen());
        assertNull(cap.mcc$view.apply("none"));
        assertNull(CapabilityManager.get(new CapabilityToken<Plain>() {}).mcc$view);
    }

    /** 1.16.5's {@code @CapabilityInject(Type.class)}: the library registers its type, no mod does. */
    @Test
    void aFieldWaitingForTheTypeIsFilledAtOnce() {
        Capability<?>[] got = new Capability<?>[2];
        CapabilityManager.mcc$whenRegistered(NamedByClass.class.getName(), c -> got[0] = c);
        assertNotNull(got[0]);
        assertEquals("lib/old/NamedByClass", got[0].getName());
        CapabilityManager.mcc$whenRegistered(Plain.class.getName(), c -> got[1] = c);
        assertNull(got[1], "a mod's own type waits for the mod");
    }

    /** What the library answers for an entity comes to the mod as the view of its kind; no handler, or one without the kind, is no capability. */
    @Test
    void theLibrarysHandlerIsAnsweredThroughTheView() throws Exception {
        Capability<Bound> cap = CapabilityManager.get(new CapabilityToken<Bound>() {});
        var unsafe = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        unsafe.setAccessible(true);
        Entity entity = (Entity) ((sun.misc.Unsafe) unsafe.get(null)).allocateInstance(ItemEntity.class);
        var type = Entity.class.getDeclaredField("type");
        type.setAccessible(true);
        type.set(entity, EntityType.ITEM);
        assertFalse(Caps1201.getCapability(entity, cap).isPresent());

        var field = EntityCapability.class.getDeclaredField("providers");
        field.setAccessible(true);
        @SuppressWarnings("unchecked")
        var providers = (Map<EntityType<?>, List<ICapabilityProvider<Entity, Void, Object>>>) field.get(OF_ENTITIES);
        Object[] answer = {"tank"};
        providers.put(EntityType.ITEM, List.of((e, side) -> answer[0]));
        assertEquals("tank", Caps1201.getCapability(entity, cap).orElse(null).seen());
        answer[0] = "none";
        assertFalse(Caps1201.getCapability(entity, cap).isPresent());
    }
}
