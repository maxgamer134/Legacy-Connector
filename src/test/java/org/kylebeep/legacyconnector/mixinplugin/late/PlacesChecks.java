package org.kylebeep.legacyconnector.mixinplugin.late;

import java.lang.reflect.Proxy;
import java.util.LinkedHashMap;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.client.multiplayer.GuiConnecting;
import legacyconnector.v1_12_2.net.minecraft.client.multiplayer.ServerAddress;
import legacyconnector.v1_12_2.net.minecraft.client.multiplayer.ServerData;
import legacyconnector.v1_12_2.net.minecraft.client.network.ServerPinger;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import net.minecraft.client.model.EndermanModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.VexModel;
import net.minecraft.client.model.ZombieModel;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.monster.Vex;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesBodies1122;
import org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesClock1122;
import org.kylebeep.legacyconnector.v1_7_10.bridge.HookedPlace;

/** What {@link GamePlacesRun} does with the game's changed classes; each answers what it saw. */
public final class PlacesChecks {
    private PlacesChecks() {}

    public static final class Hooks {
        static int asked;

        public static String local(String typed) {
            asked++;
            return "127.0.0.1:1";
        }

        public static IBlockState gold(IBlockState state, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos) {
            return pos.getY() == 5 ? Blocks.GOLD_BLOCK.getDefaultState() : state;
        }
    }

    public static Map<String, Object> poses() throws Exception {
        GameForTests.living();
        var level = org.kylebeep.legacyconnector.BlocksLevel.of(Map.of()).withWorldData();
        Map<String, Object> said = new LinkedHashMap<>();
        var zombie = new ZombieModel<Zombie>(LayerDefinition.create(HumanoidModel.createMesh(CubeDeformation.NONE, 0), 64, 64).bakeRoot());
        zombie.setupAnim(new Zombie(EntityType.ZOMBIE, level), 0, 0, 0, 0, 0);
        said.put("zombie", zombie.head.yRot + " " + (zombie.rightArm.xRot != 9 && zombie.leftArm.xRot != 9));
        var enderman = new EndermanModel<EnderMan>(EndermanModel.createBodyLayer().bakeRoot());
        enderman.setupAnim(new EnderMan(EntityType.ENDERMAN, level), 0, 0, 0, 0, 0);
        said.put("enderman", enderman.head.yRot + " " + (enderman.rightArm.xRot != 9 && enderman.leftArm.xRot != 9));
        var root = VexModel.createBodyLayer().bakeRoot();
        new VexModel(root).setupAnim(new Vex(EntityType.VEX, level), 0, 0, 0, 0, 0);
        said.put("vex", root.getChild("root").getChild("head").yRot + " " + root.getChild("root").getChild("body").getChild("left_arm").xRot);
        return said;
    }

    public static Map<String, Object> addresses() throws Exception {
        GameForTests.boot();
        Map<String, Object> said = new LinkedHashMap<>();
        HookedPlace.with("1.12.2", CoremodSitesClock1122.ADDRESS, Hooks.class, "local", "(Ljava/lang/String;)Ljava/lang/String;", "", () -> {
            var typed = new GuiConnecting(null, null, new ServerData("a", "abc", false)).mcc$address();
            said.put("typed", told(typed));
            var read = ServerAddress.fromString("abc");
            said.put("read", told(new GuiConnecting(null, null, read.getIP(), read.getPort()).mcc$address()));
            var old = legacyconnector.v1_7_10.net.minecraft.client.multiplayer.ServerAddress.func_78860_a("abc");
            said.put("old", told(new legacyconnector.v1_7_10.net.minecraft.client.multiplayer.GuiConnecting(null, null, old.getIP(), old.getPort()).mcc$address()));
            String end = "answered";
            try {
                new ServerPinger().ping(new ServerData("a", "abc", false));
            } catch (java.net.UnknownHostException e) {
                end = "unknown";
            } catch (Exception e) {
                end = "no server"; // the game's pinger has read the address and found nobody at that port
            }
            said.put("ping", end + " " + Hooks.asked);
            Hooks.asked = 0;
            CoremodSitesClock1122.address("abc");
            CoremodSitesClock1122.address("abc");
            said.put("apart", Hooks.asked);
        });
        return said;
    }

    private static String told(net.minecraft.client.multiplayer.resolver.ServerAddress address) {
        String told = address.getHost() + " " + address.getPort() + " " + Hooks.asked;
        Hooks.asked = 0;
        return told;
    }

    /** What the creative screen's init finds as the selected tab; there is no client, so it ends right after the mixin. */
    private static String opened() throws Exception {
        var unsafe = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        unsafe.setAccessible(true);
        var type = net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen.class;
        var init = type.getDeclaredMethod("init");
        init.setAccessible(true);
        try {
            init.invoke(((sun.misc.Unsafe) unsafe.get(null)).allocateInstance(type));
            return "init went on without a client";
        } catch (java.lang.reflect.InvocationTargetException e) {
            if (!(e.getCause() instanceof NullPointerException)) throw e;
        }
        return net.minecraft.core.registries.BuiltInRegistries.CREATIVE_MODE_TAB.getKey(
                org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesClientGui.selectedCreativeTab()).getPath();
    }

    private static java.lang.reflect.Field field(Class<?> type, String name) throws Exception {
        var f = type.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    private static void show(net.minecraft.resources.ResourceKey<net.minecraft.world.item.CreativeModeTab> key) throws Exception {
        var tab = net.minecraft.core.registries.BuiltInRegistries.CREATIVE_MODE_TAB.get(key);
        field(net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen.class, "selectedTab").set(null, tab);
        org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesClientGui.syncShownTab(tab);
        org.kylebeep.legacyconnector.v1_12_2.client.CreativeScreen1122.shown(tab);
    }

    public static Map<String, Object> creative() throws Exception {
        GameForTests.entities();
        field(Class.forName("org.kylebeep.legacyconnector.v1_12_2.client.Client1122"), "present").set(null, true);
        var old12 = field(legacyconnector.v1_12_2.net.minecraft.client.gui.inventory.GuiContainerCreative.class, "selectedTabIndex");
        var old7 = field(legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiContainerCreative.class, "selectedTabIndex");
        Map<String, Object> said = new LinkedHashMap<>();
        show(net.minecraft.world.item.CreativeModeTabs.COMBAT);
        said.put("untouched", opened());
        old12.setInt(null, legacyconnector.v1_12_2.net.minecraft.creativetab.CreativeTabs.SEARCH.getTabIndex());
        said.put("1.12.2", opened());
        show(net.minecraft.world.item.CreativeModeTabs.COMBAT);
        old7.setInt(null, legacyconnector.v1_7_10.net.minecraft.creativetab.CreativeTabs.tabAllSearch.getTabIndex());
        said.put("1.7.10", opened());
        show(net.minecraft.world.item.CreativeModeTabs.FOOD_AND_DRINKS);
        said.put("after", opened() + " " + old12.getInt(null) + " " + old7.getInt(null));
        said.put("again", opened());
        return said;
    }

    /** Has a tile entity below 10. */
    private static final class Some1122 extends legacyconnector.v1_12_2.net.minecraft.block.Block {
        static final legacyconnector.v1_12_2.net.minecraft.block.properties.PropertyInteger KIND =
                legacyconnector.v1_12_2.net.minecraft.block.properties.PropertyInteger.create("kind", 0, 15);

        Some1122() {
            super(legacyconnector.v1_12_2.net.minecraft.block.material.Material.ROCK);
        }

        @Override public legacyconnector.v1_12_2.net.minecraft.block.state.BlockStateContainer createBlockState() {
            return new legacyconnector.v1_12_2.net.minecraft.block.state.BlockStateContainer(this, KIND);
        }

        @Override public int getMetaFromState(IBlockState state) {
            return state.getValue(KIND);
        }

        @Override public IBlockState getStateFromMeta(int meta) {
            return getDefaultState().withProperty(KIND, meta);
        }

        @Override public boolean hasTileEntity(IBlockState state) {
            if (state.getValue(KIND) == 15) throw new IllegalStateException("no answer for this one");
            return state.getValue(KIND) < 10;
        }
    }

    /** The same in 1.7.10's words. */
    private static final class Some1710 extends legacyconnector.v1_7_10.net.minecraft.block.Block {
        Some1710() {
            super(legacyconnector.v1_7_10.net.minecraft.block.material.Material.rock);
        }

        @Override public boolean hasTileEntity(int metadata) {
            if (metadata == 15) throw new IllegalStateException("no answer for this one");
            return metadata < 10;
        }

        @Override public legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity createTileEntity(legacyconnector.v1_7_10.net.minecraft.world.World world, int metadata) {
            return new legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity();
        }
    }

    /** Whether the block's class has tile entities, and whether the game's piston pushes it. */
    public static Map<String, Object> pushes() throws Exception {
        GameForTests.boot();
        ((net.minecraft.core.MappedRegistry<?>) net.minecraft.core.registries.BuiltInRegistries.BLOCK).unfreeze();
        var new12 = new Some1122();
        new12.setRegistryName(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("pushes", "some"));
        var host12 = new org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122EntityBlock(new12, net.minecraft.world.level.block.state.BlockBehaviour.Properties.of());
        new12.mcc$modern = host12;
        var host7 = org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter.create(new Some1710()).block();
        var meta12 = org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockCore.META;
        var meta7 = org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockCore.META;
        Map<String, BlockState> states = new LinkedHashMap<>();
        states.put("1.12.2 with", host12.defaultBlockState().setValue(meta12, 3));
        states.put("1.12.2 without", host12.defaultBlockState().setValue(meta12, 12));
        states.put("1.7.10 with", host7.defaultBlockState().setValue(meta7, 3));
        states.put("1.7.10 without", host7.defaultBlockState().setValue(meta7, 12));
        states.put("1.12.2 failing", host12.defaultBlockState().setValue(meta12, 15));
        states.put("1.7.10 failing", host7.defaultBlockState().setValue(meta7, 15));
        states.put("1.12.2 without, one left there", host12.defaultBlockState().setValue(meta12, 12));
        states.put("1.7.10 without, one left there", host7.defaultBlockState().setValue(meta7, 12));
        states.put("chest", net.minecraft.world.level.block.Blocks.CHEST.defaultBlockState());
        states.put("stone", net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
        var level = org.kylebeep.legacyconnector.BlocksLevel.of(Map.of()).withWorldData();
        org.kylebeep.legacyconnector.Allocated.set(level, net.minecraft.world.level.Level.class, "worldBorder", new net.minecraft.world.level.border.WorldBorder());
        var at = new net.minecraft.core.BlockPos(1, 64, 1);
        var east = net.minecraft.core.Direction.EAST;
        Map<String, Object> said = new LinkedHashMap<>();
        var left = at.above();
        level.writes = true;
        level.tiles = new java.util.HashMap<>(Map.of(left, new net.minecraft.world.level.block.entity.ChestBlockEntity(left, net.minecraft.world.level.block.Blocks.CHEST.defaultBlockState())));
        states.forEach((what, state) -> said.put(what, state.hasBlockEntity() + " "
                + net.minecraft.world.level.block.piston.PistonBaseBlock.isPushable(state, level, what.endsWith("left there") ? left : at, east, false, east)));
        return said;
    }

    /** The state the last model was asked its layers for. */
    private static BlockState layersOf;

    public static Map<String, Object> sodium() throws Exception {
        return drawnAs("net.caffeinemc.mods.sodium.client.");
    }

    public static Map<String, Object> embeddium() throws Exception {
        return drawnAs("org.embeddedt.embeddium.impl.");
    }

    private static Map<String, Object> drawnAs(String mesher) throws Exception {
        GameForTests.entities();
        BlockState stone = net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), gold = net.minecraft.world.level.block.Blocks.GOLD_BLOCK.defaultBlockState();
        var models = new BlockModelShaper(null);
        models.replaceCache(new java.util.HashMap<>(Map.of(stone, model("stone"), gold, model("gold"))));
        Map<String, Object> said = new LinkedHashMap<>();
        HookedPlace.with("1.12.2", CoremodSitesBodies1122.BLOCK_STATE, Hooks.class, "gold",
                "(Lnet/minecraft/block/state/IBlockState;Lnet/minecraft/util/math/BlockPos;)Lnet/minecraft/block/state/IBlockState;", "", () -> {
            said.put("at5", mesh(mesher, models, stone, 5));
            said.put("at6", mesh(mesher, models, stone, 6));
        });
        said.put("without", mesh(mesher, models, stone, 5));
        return said;
    }

    private static String mesh(String mesher, BlockModelShaper models, BlockState state, int y) throws Exception {
        layersOf = null;
        Object context = Class.forName(mesher + "render.chunk.compile.ChunkBuildContext").getConstructor().newInstance();
        context.getClass().getField("models").set(context, models);
        context.getClass().getField("state").set(context, state);
        context.getClass().getField("y").setInt(context, y);
        Object task = Class.forName(mesher + "render.chunk.compile.tasks.ChunkBuilderMeshingTask").getConstructor().newInstance();
        Object out = task.getClass().getMethod("execute", context.getClass(), Class.forName(mesher + "util.task.CancellationToken")).invoke(task, context, null);
        return out.getClass().getField("model").get(out) + " " + name(out, "state") + " " + name(out, "loop") + (layersOf == null ? "" : " " + name(layersOf));
    }

    private static String name(Object out, String field) throws Exception {
        return name((BlockState) out.getClass().getField(field).get(out));
    }

    private static String name(BlockState state) {
        return net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
    }

    private static BakedModel model(String name) {
        return (BakedModel) Proxy.newProxyInstance(PlacesChecks.class.getClassLoader(), new Class<?>[] {BakedModel.class},
                (self, method, args) -> {
                    if (method.getName().equals("getRenderTypes")) layersOf = (BlockState) args[0];
                    return method.getName().equals("toString") ? name : null;
                });
    }
}
