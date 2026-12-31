package org.kylebeep.legacyconnector.compat.jade;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.mcp.mobius.waila.api.IWailaBlockDecorator;
import legacyconnector.v1_7_10.mcp.mobius.waila.api.IWailaConfigHandler;
import legacyconnector.v1_7_10.mcp.mobius.waila.api.IWailaDataAccessor;
import legacyconnector.v1_7_10.mcp.mobius.waila.api.IWailaDataProvider;
import legacyconnector.v1_7_10.mcp.mobius.waila.api.impl.ModuleRegistrar;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraftforge.client.event.RenderWorldLastEvent;
import legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.client.renderoracle.RenderTrace;
import org.kylebeep.legacyconnector.compat.waila.WailaBridge;
import snownee.jade.api.BlockAccessor;

/** The 1.7.10 decorators: they draw over the looked-at block with the stack a provider took it for, and see the block itself as Waila did. */
class WailaDecorator1710Test {
    @BeforeAll
    static void boot(@TempDir java.nio.file.Path gameDir) {
        GameForTests.boot();
        if (net.neoforged.fml.loading.FMLPaths.GAMEDIR.get() == null) net.neoforged.fml.loading.FMLPaths.loadAbsolutePaths(gameDir);
    }

    private static Object trace(String method) throws Exception {
        Method m = RenderTrace.class.getDeclaredMethod(method);
        m.setAccessible(true);
        return m.invoke(null);
    }

    private static BlockAccessor accessor(BlockState state, BlockHitResult hit) {
        return (BlockAccessor) java.lang.reflect.Proxy.newProxyInstance(WailaDecorator1710Test.class.getClassLoader(), new Class<?>[] {BlockAccessor.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getBlockState" -> state;
                    case "getPosition" -> hit.getBlockPos();
                    case "getHitResult" -> hit;
                    case "getSide" -> hit.getDirection();
                    case "getPickedResult" -> new ItemStack(state.getBlock());
                    default -> null;
                });
    }

    @Test
    void theDecoratorOfTheLookedAtBlockDrawsInItsOwnState() throws Exception {
        List<String> drawn = new ArrayList<>();
        var stone = legacyconnector.v1_7_10.net.minecraft.init.Blocks.stone;
        Item apple = legacyconnector.v1_7_10.net.minecraft.init.Items.apple;
        IWailaBlockDecorator decorator = (stack, accessor, config) -> {
            var at = accessor.getPosition();
            var from = accessor.getRenderingPosition();
            drawn.add(at.blockX + " " + at.blockY + " " + at.blockZ + " seen " + from.xCoord + " " + Math.round(from.yCoord * 100.0D) + " " + from.zCoord + " "
                    + (stack.getItem() == apple) + " " + (accessor.getStack().getItem() == Item.getItemFromBlock(stone)) + " " + accessor.getNBTData());
            RenderTrace.event("decorated");
        };
        IWailaBlockDecorator broken = (stack, accessor, config) -> {
            throw new IllegalStateException("broken");
        };
        ModuleRegistrar.instance().registerDecorator(broken, stone.getClass());
        ModuleRegistrar.instance().registerDecorator(decorator, stone.getClass());
        ModuleRegistrar.instance().registerStackProvider(new IWailaDataProvider() {
            @Override
            public legacyconnector.v1_7_10.net.minecraft.item.ItemStack getWailaStack(IWailaDataAccessor accessor, IWailaConfigHandler config) {
                return new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(apple);
            }

            @Override
            public List<String> getWailaHead(legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack, List<String> tip, IWailaDataAccessor accessor, IWailaConfigHandler config) {
                return tip;
            }

            @Override
            public List<String> getWailaBody(legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack, List<String> tip, IWailaDataAccessor accessor, IWailaConfigHandler config) {
                return tip;
            }

            @Override
            public List<String> getWailaTail(legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack, List<String> tip, IWailaDataAccessor accessor, IWailaConfigHandler config) {
                return tip;
            }
        }, stone.getClass());

        LocalPlayer player = Allocated.of(LocalPlayer.class);
        Camera camera = Allocated.of(Camera.class);
        Allocated.set(camera, Camera.class, "position", new Vec3(0.0D, 65.62D, 0.0D));
        GameRenderer renderer = Allocated.of(GameRenderer.class);
        Allocated.set(renderer, GameRenderer.class, "mainCamera", camera);
        Minecraft mc = Allocated.of(Minecraft.class);
        Allocated.set(mc, Minecraft.class, "gameRenderer", renderer);
        Allocated.set(mc, Minecraft.class, "timer", Allocated.of(DeltaTracker.Timer.class));
        Allocated.set(mc, Minecraft.class, "level", Allocated.of(ClientLevel.class));
        Allocated.set(mc, Minecraft.class, "player", player);

        var field = Minecraft.class.getDeclaredField("instance");
        field.setAccessible(true);
        Object before = field.get(null);
        BlockState[] there = {Blocks.DIRT.defaultBlockState()};
        var decorators = new LegacyDecorators1710(hit -> accessor(there[0], hit));
        MinecraftForge.EVENT_BUS.register(decorators);
        List<String> calls = new ArrayList<>();
        try {
            field.set(null, mc);
            Allocated.set(mc, Minecraft.class, "hitResult", new BlockHitResult(new Vec3(3.5D, 64.0D, 2.5D), Direction.UP, new BlockPos(3, 64, 2), false));
            MinecraftForge.EVENT_BUS.post(new RenderWorldLastEvent(null, 0.0F));
            assertEquals(List.of(), drawn, "dirt has no decorator");

            there[0] = Blocks.STONE.defaultBlockState();
            trace("start");
            try {
                MinecraftForge.EVENT_BUS.post(new RenderWorldLastEvent(null, 0.0F));
            } finally {
                for (Object op : (List<?>) trace("stop")) {
                    var call = (RenderTrace.Op) op;
                    calls.add(call.name().replace("GL11.gl", "") + java.util.Arrays.toString(call.args()));
                }
            }
        } finally {
            MinecraftForge.EVENT_BUS.unregister(decorators);
            WailaBridge.INSTANCE.decorators.clear();
            WailaBridge.INSTANCE.stack.byClass.remove(stone.getClass());
            field.set(null, before);
        }
        // from where the world is drawn (a camera without a view entity: its own place), 1.62 above the ground
        assertEquals(List.of("3 64 2 seen 3.0 -162 2.0 true true null"), drawn, "the decorator of the stone looked at");
        calls.removeIf(call -> !call.matches("(PushAttrib|PopAttrib|PushMatrix|PopMatrix|Enable|Disable|DepthMask|BlendFunc|decorated).*"));
        assertEquals(List.of("PushAttrib[8256]", "Disable[3553]", "Enable[3042]", "BlendFunc[770, 771]", "DepthMask[false]", "PushMatrix[]", "PopMatrix[]",
                "PushMatrix[]", "decorated[]", "PopMatrix[]", "Enable[3553]", "PopAttrib[]", "DepthMask[true]"), calls);
    }

    @Test
    void theEntityAccessorSaysWhereTheEntityWasHit() throws ReflectiveOperationException {
        var item = Allocated.of(legacyconnector.v1_7_10.net.minecraft.entity.item.EntityItem.class);
        var jade = (snownee.jade.api.EntityAccessor) java.lang.reflect.Proxy.newProxyInstance(WailaDecorator1710Test.class.getClassLoader(),
                new Class<?>[] {snownee.jade.api.EntityAccessor.class}, (proxy, method, args) -> method.getName().equals("getHitResult")
                        ? new net.minecraft.world.phys.EntityHitResult(Allocated.of(net.minecraft.world.entity.item.ItemEntity.class), new Vec3(1.0D, 2.5D, 3.0D)) : null);
        var hit = new LegacyConnectorJadeClient.EntityAccessorView(jade, item).getPosition();
        org.junit.jupiter.api.Assertions.assertSame(item, hit.entityHit);
        assertEquals(2.5D, hit.hitVec.yCoord);
        assertEquals(legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition.MovingObjectType.ENTITY, hit.typeOfHit);
    }
}
