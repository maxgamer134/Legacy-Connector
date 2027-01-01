package legacyconnector.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.Capability;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.neoforged.neoforge.items.wrapper.InvWrapper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_20_1.migrate.ContainerHandlers1201;

/** The handle of one of several capability types a library merged into one: the mod sees its type's view, and the handle is as lasting as any other. */
class CapsViewHandleTest {
    @BeforeAll
    static void boot() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.DEDICATED_SERVER);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private record View(Object of) {}

    @Test
    void aViewKeepsItsHandleWhileTheHandlerIsTheSame() {
        var barrel = new BarrelBlockEntity(BlockPos.ZERO, Blocks.BARREL.defaultBlockState());
        boolean[] has = {true};
        Capability<View> cap = new Capability<>("m/IOld", null, null, null, all -> has[0] ? new View(all) : null);
        Object handler = new Object();
        var first = Caps1201.handed(barrel, cap, null, false, () -> handler);
        assertSame(handler, ((View) first.resolve().orElseThrow()).of());
        assertSame(first, Caps1201.handed(barrel, cap, null, false, () -> handler));
        var other = Caps1201.handed(barrel, cap, null, false, Object::new);
        assertNotSame(first, other);
        Caps1201.invalidate(barrel);
        assertFalse(first.isPresent() || other.isPresent());
        var last = Caps1201.handed(barrel, cap, null, false, () -> handler);
        has[0] = false;
        assertFalse(Caps1201.handed(barrel, cap, null, false, () -> handler).isPresent(), "nothing of the kind any more");
        assertFalse(last.isPresent());
    }

    /** Forge's private {@code chestHandler} holds the handle the chest answered with, until a mod writes the field or the chest's state changes. */
    @Test
    void aChestsFieldHoldsTheHandleItGave() {
        var items = legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.ForgeCapabilities.ITEM_HANDLER;
        var chest = new ChestBlockEntity(BlockPos.ZERO, Blocks.CHEST.defaultBlockState());
        assertNull(ContainerHandlers1201.chestHandler(chest), "nobody asked yet");
        var given = Caps1201.handed(chest, items, Direction.UP, true, () -> new InvWrapper(chest));
        assertSame(given, ContainerHandlers1201.chestHandler(chest));
        assertNull(ContainerHandlers1201.given(chest, Direction.UP), "a read writes nothing");

        ContainerHandlers1201.setChestHandler(chest, null);
        assertNull(ContainerHandlers1201.chestHandler(chest), "a mod emptied it");
        var next = Caps1201.handed(chest, items, Direction.UP, true, () -> new InvWrapper(chest));
        assertNotSame(given, next);
        assertTrue(given.isPresent(), "who holds the first one keeps it");
        assertSame(next, ContainerHandlers1201.chestHandler(chest));

        chest.setBlockState(Blocks.CHEST.defaultBlockState().setValue(ChestBlock.TYPE, ChestType.LEFT));
        assertNull(ContainerHandlers1201.chestHandler(chest), "a second half came");
        Caps1201.invalidate(chest);
        assertFalse(given.isPresent() || next.isPresent());
    }
}
