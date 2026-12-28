package org.kylebeep.legacyconnector.v1_16_5.migrate;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import legacyconnector.v1_20_1.Early1201;
import net.minecraft.SharedConstants;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Forge 36's {@code Item.ister}, which a 1.16 library looks up by name in a class initializer and reads and writes at client setup to give items their
 * renderer: the lookup gets a stand-in, a read answers the renderer the item has (null without one), and a write gives the item that renderer.
 */
class ItemIster1165Test {
    private static net.neoforged.api.distmarker.Dist before;

    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        if (dist.get(null) == null) dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        // only a client has renderers, and FMLEnvironment keeps the side FMLLoader had when some test first used it: the server, after a test of one
        before = net.neoforged.fml.loading.FMLEnvironment.getDist();
        setEnvironmentDist(net.neoforged.api.distmarker.Dist.CLIENT);
    }

    @AfterAll
    static void sideAsBefore() throws Exception {
        setEnvironmentDist(before);
    }

    @SuppressWarnings("removal")
    private static void setEnvironmentDist(net.neoforged.api.distmarker.Dist d) throws Exception {
        var uf = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        uf.setAccessible(true);
        sun.misc.Unsafe u = (sun.misc.Unsafe) uf.get(null);
        var field = net.neoforged.fml.loading.FMLEnvironment.class.getDeclaredField("dist");
        u.putObjectVolatile(u.staticFieldBase(field), u.staticFieldOffset(field), d);
    }

    @AfterEach
    void takeTheRendererAway() {
        Isters1165.fieldSet(Items.STICK, null);
    }

    @Test
    void theLookupOnItemFindsTheStandIn() throws Exception {
        var field = Early1201.classGetDeclaredField(Item.class, "ister");
        assertSame(ReflectedFields1165.class, field.getDeclaringClass());
        assertSame(ReflectedFields1165.class, Early1201.classGetDeclaredField(net.minecraft.world.item.SwordItem.class, "ister").getDeclaringClass(),
                "items' subclasses too");
        assertNull(ReflectedFields1165.standIn(Object.class, "ister"), "only on items");
    }

    @Test
    void anItemWithoutARendererReadsNull() throws Exception {
        var field = Early1201.classGetDeclaredField(Item.class, "ister");
        field.setAccessible(true);
        assertNull(Early1201.fieldGet(field, Items.STICK));
    }

    @Test
    void aRendererWrittenAtClientSetupIsTheItemsRenderer() throws Exception {
        var field = Early1201.classGetDeclaredField(Item.class, "ister");
        field.setAccessible(true);
        BlockEntityWithoutLevelRenderer renderer = new BlockEntityWithoutLevelRenderer(null, null);
        Early1201.fieldSet(field, Items.STICK, (Supplier<Object>) () -> renderer);

        Object read = Early1201.fieldGet(field, Items.STICK);
        assertInstanceOf(Supplier.class, read, "the library checks the field is empty before it writes, and reads it back as a supplier");
        assertSame(renderer, ((Supplier<?>) read).get());
        assertSame(renderer, Client1165.ownRenderer(Items.STICK), "the renderer the item's client extensions answer");

        Early1201.fieldSet(field, Items.STICK, null);
        assertNull(Early1201.fieldGet(field, Items.STICK), "null takes it away");
        assertNull(Client1165.ownRenderer(Items.STICK));
    }

    @Test
    void aWriteOfAnythingButASupplierIsRefused() throws Exception {
        var field = Early1201.classGetDeclaredField(Item.class, "ister");
        assertThrows(IllegalArgumentException.class, () -> Early1201.fieldSet(field, Items.STICK, "not a supplier"));
    }
}
