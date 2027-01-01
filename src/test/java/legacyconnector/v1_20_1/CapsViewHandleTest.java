package legacyconnector.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.Capability;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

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
}
