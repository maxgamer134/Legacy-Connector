package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.LegacyModRecord;
import org.kylebeep.legacyconnector.core.LegacyMods;
import org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSites1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesLimits1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesModern1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesMore1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesWeather1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesWhole1122;
import org.kylebeep.legacyconnector.v1_12_2.client.CoremodClientTicks1122;
import org.kylebeep.legacyconnector.v1_12_2.client.CoremodClicks1122;
import org.kylebeep.legacyconnector.v1_12_2.client.CoremodNameTags1122;
import org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesBodies1122;
import org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesPictures1122;
import org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesRender1122;

/** The places mixins of several mods share (the client's tick, a chunk that arrived, a name over an entity) bind hooks of their shapes as a start does. */
class CoremodTickAndNamePlacesTest {
    private static final List<String> TOLD = new ArrayList<>();
    private static boolean answer;

    public static class Hooks {
        public static boolean plain() {
            TOLD.add("plain");
            return answer;
        }

        public static boolean game1710(legacyconnector.v1_7_10.net.minecraft.client.Minecraft mc) {
            TOLD.add("1710");
            return answer;
        }

        public static boolean game1122(legacyconnector.v1_12_2.net.minecraft.client.Minecraft mc) {
            TOLD.add("1122");
            return answer;
        }

        public static void ended(legacyconnector.v1_12_2.net.minecraft.client.Minecraft mc) {
            TOLD.add("ended");
        }

        public static void chunk1122(legacyconnector.v1_12_2.net.minecraft.client.network.NetHandlerPlayClient net,
                legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketChunkData packet) {}

        public static void chunk1710(legacyconnector.v1_7_10.net.minecraft.network.play.server.S21PacketChunkData packet) {}

        public static boolean name(legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.Render<?> render, legacyconnector.v1_12_2.net.minecraft.entity.Entity entity,
                String text, double x, double y, double z, int seen) {
            TOLD.add(text + " " + x + " " + y + " " + z + " " + seen);
            return text.startsWith("hidden");
        }

        public static boolean blockSet(boolean result, legacyconnector.v1_12_2.net.minecraft.world.World world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos,
                legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state, int flags) {
            TOLD.add(result + " " + flags);
            return answer;
        }

        public static void blockTold(legacyconnector.v1_12_2.net.minecraft.world.World world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos,
                legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state, int flags) {}

        public static boolean flames(legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.Render<?> render, legacyconnector.v1_12_2.net.minecraft.entity.Entity entity, double x, double y,
                double z, float partialTick) {
            TOLD.add(x + " " + y + " " + z + " " + partialTick);
            return answer;
        }

        public static boolean entityLeft(legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderManager manager, legacyconnector.v1_12_2.net.minecraft.entity.Entity entity,
                double x, double y, double z, float yaw, float partialTick, boolean boxes) {
            return answer;
        }

        public static boolean armourLeft(legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase entity, float limbSwing, float limbSwingAmount, float partialTick, float age,
                float headYaw, float headPitch, float scale, legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot slot) {
            TOLD.add(limbSwing + " " + scale);
            return answer;
        }

        public static void layers(legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderPlayer render, legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderManager manager,
                boolean smallArms) {}

        public static void models(legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelLoader loader) {}

        public static void fog(legacyconnector.v1_12_2.net.minecraft.client.renderer.EntityRenderer renderer, int start, float partialTick) {}

        public static void chunkSet(legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk chunk, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state) {
            TOLD.add("set");
        }

        public static boolean chunkRefused(legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk chunk, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state) {
            return answer;
        }

        public static Object[] chunkAnswered(legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk chunk, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state) {
            return answer ? new Object[] {null} : null;
        }

        public static legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState chunkResult(legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState before, legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk chunk, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state) {
            TOLD.add("result");
            return before;
        }

        public static boolean rayLooks(legacyconnector.v1_12_2.net.minecraft.world.World world, legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d from, legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d to, boolean liquid, boolean bodies, boolean last) {
            TOLD.add("looks " + liquid + " " + bodies);
            return false;
        }

        public static Object[] rayInstead(legacyconnector.v1_12_2.net.minecraft.world.World world, legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d from, legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d to, boolean liquid, boolean bodies, boolean last) {
            return answer ? new Object[] {null} : null;
        }

        public static legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult rayAnswer(legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult hit, legacyconnector.v1_12_2.net.minecraft.world.World world, legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d from, legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d to, boolean liquid, boolean bodies, boolean last) {
            TOLD.add("answers");
            return null;
        }

        public static boolean told(legacyconnector.v1_12_2.net.minecraft.world.World world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, legacyconnector.v1_12_2.net.minecraft.block.Block changed, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos from) {
            return answer;
        }

        public static void ticked(legacyconnector.v1_12_2.net.minecraft.world.WorldServer world) {
            TOLD.add("ticked");
        }

        public static boolean immune(boolean own, legacyconnector.v1_12_2.net.minecraft.entity.Entity entity) {
            return !own;
        }

        public static boolean keeps(legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving entity, legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
            return answer;
        }

        public static void kept(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP player, legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
            TOLD.add("kept");
        }

        public static Object[] colour(legacyconnector.v1_12_2.net.minecraft.entity.Entity entity) {
            return new Object[] {0x123456};
        }

        public static void saved(legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player, legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
            TOLD.add("saved " + tag);
        }

        public static boolean takesAtServer(legacyconnector.v1_12_2.net.minecraft.network.play.client.CPacketCustomPayload packet,
                legacyconnector.v1_12_2.net.minecraft.network.NetHandlerPlayServer handler) {
            TOLD.add("server " + packet.getChannelName() + " " + packet.getBufferData().readableBytes());
            return packet.getChannelName().startsWith("test:");
        }

        public static boolean takesAtClient(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketCustomPayload packet,
                legacyconnector.v1_12_2.net.minecraft.client.network.NetHandlerPlayClient handler) {
            TOLD.add("client " + packet.getChannelName() + " " + packet.getBufferData().readableBytes());
            return packet.getChannelName().startsWith("test:");
        }

        public static boolean drewBody(legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderPlayer renderer,
                legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase player, float swing, float amount, float age, float yaw, float pitch, float scale) {
            TOLD.add("body " + (renderer != null) + " " + swing + " " + scale);
            return true;
        }

        public static void leaves(legacyconnector.v1_12_2.net.minecraft.server.integrated.IntegratedServer server) {
            TOLD.add("leaves " + server);
        }

        public static float wide(float fov) {
            return fov * 2.0F;
        }

        public static boolean windowClick(legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiContainer gui, int x, int y, int button) {
            TOLD.add("click " + x + " " + y + " " + button);
            return button == 2;
        }

        public static int lessGreen(int green) {
            return green / 2;
        }

        public static float gamma(float setting) {
            return setting + 100.0F;
        }

        public static int notTheEnd(int dimension) {
            TOLD.add("dimension " + dimension);
            return 0;
        }

        public static float sun(legacyconnector.v1_7_10.net.minecraft.client.multiplayer.WorldClient world, float partialTick) {
            return partialTick / 4.0F;
        }

        public static boolean stays() {
            return answer;
        }

        public static int views(legacyconnector.v1_12_2.net.minecraft.client.Minecraft game) {
            return -1;
        }

        public static void hasLeft() {
            TOLD.add("left");
        }

        public static void posted(java.util.function.Predicate<legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation> filter) {
            TOLD.add("recipes " + filter.test(legacyconnector.v1_12_2.net.minecraftforge.registries.GameData.RECIPES)
                    + " blocks " + filter.test(legacyconnector.v1_12_2.net.minecraftforge.registries.GameData.BLOCKS));
        }

        public static void left(legacyconnector.v1_12_2.net.minecraft.client.multiplayer.WorldClient world, String message) {
            TOLD.add("world " + world + message);
        }

        public static void shrunk(legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase entity) {
            TOLD.add("placed " + entity);
        }

        public static boolean keptOut(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, legacyconnector.v1_7_10.net.minecraft.entity.Entity entity) {
            TOLD.add("portal " + x + " " + y + " " + z);
            return x == 1;
        }

        public static Object[] whole(legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, legacyconnector.v1_12_2.net.minecraft.util.EnumFacing side) {
            TOLD.add(pos.getX() + " " + pos.getY() + " " + pos.getZ() + " " + side);
            return answer ? new Object[] {false} : null;
        }

        public static Object[] locked(int window, int slot, int button, legacyconnector.v1_12_2.net.minecraft.inventory.ClickType type,
                legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player) {
            TOLD.add(window + " " + slot + " " + button + " " + type);
            return slot == 36 ? new Object[1] : null;
        }

        public static boolean clicked(legacyconnector.v1_7_10.net.minecraft.client.multiplayer.PlayerControllerMP controller, int x, int y, int z, int side) {
            TOLD.add(x + " " + y + " " + z + " " + side);
            return answer;
        }

        public static boolean letGo(legacyconnector.v1_7_10.net.minecraft.client.multiplayer.PlayerControllerMP controller) {
            return answer;
        }

        public static float keptDig(float own, int x, int y, int z, int side, legacyconnector.v1_7_10.net.minecraft.client.multiplayer.PlayerControllerMP controller) {
            return -own * side;
        }

        public static boolean climbs(boolean on, legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase entity) {
            return !on;
        }

        public static boolean quiet(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, legacyconnector.v1_7_10.net.minecraft.block.Block changed) {
            TOLD.add(x + " " + y + " " + z);
            return answer;
        }

        public static List<Object> more(List<Object> found, legacyconnector.v1_7_10.net.minecraft.world.World world, legacyconnector.v1_7_10.net.minecraft.entity.Entity but, legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB box, legacyconnector.v1_7_10.net.minecraft.command.IEntitySelector selector) {
            found.add("a");
            found.add("b");
            return found;
        }

        public static int pushes(int limit) {
            return limit * 2;
        }

        public static float drifts(float limit, legacyconnector.v1_12_2.net.minecraft.entity.item.EntityBoat boat) {
            return limit + 5.0F;
        }

        public static double rolls(double speed, legacyconnector.v1_12_2.net.minecraft.entity.item.EntityMinecart cart) {
            return speed / 2;
        }

        public static boolean grows(boolean free, legacyconnector.v1_12_2.net.minecraft.block.Block block) {
            return !free;
        }

        public static void joined(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketJoinGame packet) {}
    }

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @BeforeEach
    void forget() {
        TOLD.clear();
    }

    private static String desc(String hook) {
        var named = java.util.Arrays.stream(Hooks.class.getMethods()).filter(m -> m.getName().equals(hook)).toList();
        assertEquals(1, named.size(), "handlers named " + hook);
        return org.objectweb.asm.Type.getMethodDescriptor(named.get(0));
    }

    /** The hook listed at the place while {@code run} runs. */
    @SuppressWarnings("unchecked")
    private static void with(CoremodSites.Site site, String version, String name, Runnable run) throws Exception {
        with(site, version, name, "", run);
    }

    /** {@code op}: how the loader lists the hook; {@code CoremodSites.RESULT} is a handler whose answer counts as it is, null too. */
    private static void with(CoremodSites.Site site, String version, String name, String op, Runnable run) throws Exception {
        var modsField = LegacyMods.class.getDeclaredField("MODS");
        modsField.setAccessible(true);
        var mods = (List<LegacyModRecord>) modsField.get(null);
        List<LegacyModRecord> previous = new ArrayList<>(mods);
        var meta = new JsonObject();
        meta.addProperty("modernId", "test");
        var rec = new LegacyModRecord(version, "test", Hooks.class.getName(), null, null, meta);
        rec.mainClass = Hooks.class;
        var ready = CoremodSites.class.getDeclaredField("ready");
        var list = CoremodSites.Site.class.getDeclaredField("listed");
        var hooks = CoremodSites.Site.class.getDeclaredField("hooks");
        var any = CoremodSites.Site.class.getDeclaredField("any");
        for (var f : List.of(ready, list, hooks, any)) f.setAccessible(true);
        Object readyBefore = ready.get(null), hooksBefore = hooks.get(site), anyBefore = any.get(site);
        var listed = op.equals(CoremodSites.ADDED_FIELD) ? new CoremodSites.Listed("test#head-cancel", "net/minecraft/client/model/ModelBiped", name, "Z", op)
                : new CoremodSites.Listed("test#head", Hooks.class.getName().replace('.', '/'), name, desc(name), op);
        try {
            mods.clear();
            mods.add(rec);
            ready.set(null, true);
            ((List<Object>) list.get(site)).add(listed);
            any.set(site, true);
            hooks.set(site, null);
            assertTrue(site.active(), name + " is bound");
            run.run();
            assertEquals(0, site.failureCount(), name);
        } finally {
            ((List<Object>) list.get(site)).remove(listed);
            any.set(site, anyBefore);
            hooks.set(site, hooksBefore);
            ready.set(null, readyBefore);
            mods.clear();
            mods.addAll(previous);
        }
    }

    /** One method of both versions: each hook is called once, with the game object of its version, and its answer leaves the tick or the picking out. */
    @Test
    void theTicksStartServesBothVersions() throws Exception {
        for (String[] hook : new String[][] {{"plain", "1.7.10"}, {"plain", "1.12.2"}, {"game1710", "1.7.10"}, {"game1122", "1.12.2"}}) {
            for (boolean out : new boolean[] {false, true}) {
                answer = out;
                TOLD.clear();
                with(CoremodClientTicks1122.START, hook[1], hook[0], () -> assertEquals(out, CoremodClientTicks1122.starts()));
                with(CoremodClientTicks1122.PICK, hook[1], hook[0], () -> assertEquals(out, CoremodClientTicks1122.picks()));
                assertEquals(2, TOLD.size(), TOLD::toString);
            }
        }
        assertFalse(CoremodClientTicks1122.starts(), "no hook, no change");
        with(CoremodClientTicks1122.END, "1.12.2", "ended", CoremodClientTicks1122::ends);
        assertEquals("ended", TOLD.get(TOLD.size() - 1));
    }

    @Test
    void theEndOfAChunkPacketTakesTheConnectionToo() throws Exception {
        with(CoremodSitesModern1122.Client.CHUNK_DATA, "1.12.2", "chunk1122", () -> {});
        with(CoremodSitesNet.Client.CHUNK_DATA, "1.7.10", "chunk1710", () -> {});
    }

    @Test
    void theRegistryEventsAreToldInForgesTwoCalls() throws Exception {
        TOLD.clear();
        with(org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesLimits1122.REGISTRIES_POSTED, "1.12.2", "posted", () -> {
            org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesLimits1122.registriesPosted(false);
            org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesLimits1122.registriesPosted(true);
        });
        assertEquals(List.of("recipes false blocks true", "recipes true blocks false"), TOLD);
    }

    @Test
    void aPacketOfNoChannelIsOfferedToTheHooks() throws Exception {
        TOLD.clear();
        var unsafe = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        unsafe.setAccessible(true);
        var made = (sun.misc.Unsafe) unsafe.get(null);
        Object server = made.allocateInstance(legacyconnector.v1_12_2.net.minecraft.network.NetHandlerPlayServer.class);
        Object client = made.allocateInstance(legacyconnector.v1_12_2.net.minecraft.client.network.NetHandlerPlayClient.class);
        var atServer = legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.Side.SERVER;
        var atClient = legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.Side.CLIENT;
        with(org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodPackets1122.SERVER, "1.12.2", "takesAtServer", () -> {
            assertTrue(org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodPackets1122.takes("test:hello", new byte[3], atServer, server));
            assertFalse(org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodPackets1122.takes("MC|Brand", new byte[1], atServer, server));
            org.kylebeep.legacyconnector.v1_12_2.bridge.FmlChannelBridge1122.deliver("test:delivered", new byte[2], atServer, server);
        });
        with(org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodPackets1122.Client.CLIENT, "1.12.2", "takesAtClient", () -> {
            assertTrue(org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodPackets1122.takes("test:hello", new byte[4], atClient, client));
            assertFalse(org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodPackets1122.takes("test:hello", new byte[4], atClient, null));
        });
        assertEquals(List.of("server test:hello 3", "server MC|Brand 1", "server test:delivered 2", "client test:hello 4"), TOLD);
    }

    @Test
    void aHookDrawsThePlayersBody() throws Exception {
        TOLD.clear();
        org.kylebeep.legacyconnector.GameForTests.boot();
        var renderer = new legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderPlayer(null, false);
        var draw = renderer.getClass().getDeclaredMethod("renderModel", legacyconnector.v1_12_2.net.minecraft.client.entity.AbstractClientPlayer.class, float.class, float.class,
                float.class, float.class, float.class, float.class);
        draw.setAccessible(true);
        with(org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesPlayer1122.MODEL_RENDER, "1.12.2", "drewBody", () -> {
            try {
                draw.invoke(renderer, null, 1.0F, 2.0F, 3.0F, 4.0F, 5.0F, 0.0625F); // the game's own draw needs the player
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        });
        assertEquals(List.of("body true 1.0 0.0625"), TOLD);
    }

    /** A transformer's {@code if (this.added) return;} at the start of the biped's pose: the model keeps the pose it has while the field is set. */
    @Test
    void aModelWithTheAddedFieldSetKeepsItsPose() throws Exception {
        org.kylebeep.legacyconnector.GameForTests.boot();
        var model = new legacyconnector.v1_12_2.net.minecraft.client.model.ModelBiped();
        with(org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesPlayer1122.ANGLES_KEPT, "1.12.2", "added", CoremodSites.ADDED_FIELD, () -> {
            CoremodFields.putInt(model, 1, "ModelBiped.added");
            model.setRotationAngles(0.0F, 0.0F, 0.0F, 90.0F, 0.0F, 0.0625F, null);
            assertEquals(0.0F, model.bipedHead.rotateAngleY);
            CoremodFields.putInt(model, 0, "ModelBiped.added");
            model.setRotationAngles(0.0F, 0.0F, 0.0F, 90.0F, 0.0F, 0.0625F, null);
            assertEquals(1.5707964F, model.bipedHead.rotateAngleY, 0.001F);
        });
    }

    @Test
    void theLightMapOf1710TakesItsHandlers() throws Exception {
        with(org.kylebeep.legacyconnector.v1_12_2.client.CoremodLightmap1122.GAMMA, "1.7.10", "gamma", () -> assertEquals(101.0F, org.kylebeep.legacyconnector.v1_12_2.client.CoremodLightmap1122.gamma(1.0F)));
        with(org.kylebeep.legacyconnector.v1_12_2.client.CoremodLightmap1122.DIMENSION_1710, "1.7.10", "notTheEnd", () -> assertEquals(0, org.kylebeep.legacyconnector.v1_12_2.client.CoremodLightmap1122.DIMENSION_1710.modify(0, 1)));
        assertEquals(List.of("dimension 1"), TOLD);
        with(org.kylebeep.legacyconnector.v1_12_2.client.CoremodLightmap1122.GREEN_BYTE_1710, "1.7.10", "lessGreen", () -> assertEquals(100, org.kylebeep.legacyconnector.v1_12_2.client.CoremodLightmap1122.GREEN_BYTE_1710.modify(0, 200, null)));
        with(org.kylebeep.legacyconnector.v1_12_2.client.CoremodLightmap1122.WORLD_BRIGHTNESS_1710, "1.7.10", "sun", () -> assertEquals(0.25F, org.kylebeep.legacyconnector.v1_12_2.client.CoremodLightmap1122.brightness1710(null, 0.5F)));
        try (var pixels = new com.mojang.blaze3d.platform.NativeImage(16, 16, false)) {
            pixels.fillRect(0, 0, 16, 16, 0xFF30C8F0); // blue 48, green 200, red 240
            with(org.kylebeep.legacyconnector.v1_12_2.client.CoremodLightmap1122.GREEN_BYTE_1710, "1.7.10", "lessGreen",
                    () -> org.kylebeep.legacyconnector.v1_12_2.client.CoremodLightmap1122.channels1710(pixels));
            assertEquals(0xFF3064F0, pixels.getPixelRGBA(15, 15), "green alone is halved");
        }
        assertEquals(1, uses("LightTexture", "../client/renderer/", "updateLightTexture", 0.35F));
    }

    private static final class Window extends legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiContainer {
        Window() {
            super(new legacyconnector.v1_7_10.net.minecraft.inventory.Container() {
                @Override
                public boolean canInteractWith(legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player) {
                    return true;
                }
            });
        }

        @Override
        public void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {} // (public in the widened shim)

        /** Whether the press came as far as the slots. */
        boolean press(int button) {
            mcc$clicks.begin();
            mouseClicked(3, 4, button);
            return mcc$clicks.pressed(false);
        }
    }

    @Test
    void aClickInAnOldWindowEndsWhereTheHookSays() throws Exception {
        Window window = new Window();
        with(CoremodSitesClient.WINDOW_CLICK, "1.7.10", "windowClick", () -> {
            assertFalse(window.press(2), "the hook took it");
            assertTrue(window.press(0));
        });
        assertEquals(List.of("click 3 4 2", "click 3 4 0"), TOLD);
        assertTrue(window.press(2), "no hook");
    }

    @Test
    void theViewTakesWhatTheHooksAnswer() throws Exception {
        with(org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesView1122.FOV, "1.12.2", "wide", () -> {
            assertEquals(140.0, org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesView1122.fov(70.0, false));
            assertEquals(90.0, org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesView1122.fov(90.0, true), "the debug view is another place");
        });
        int[] own = new int[1];
        with(org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesView1122.HURT_OFF, "1.12.2", "stays", () -> {
            for (boolean off : new boolean[] {true, false}) {
                answer = off;
                org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesView1122.hurt(new com.mojang.blaze3d.vertex.PoseStack(), 0.5F, () -> own[0]++);
            }
        });
        assertEquals(1, own[0], "the tilt is left out only when the hook says so");
    }

    @Test
    void theTurnOfNauseaAsksTheHook() throws Exception {
        with(org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesView1122.DIZZY, "1.12.2", "stays", () -> {
            answer = false;
            assertFalse(org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesView1122.dizzy(0.5F));
            answer = true;
            assertTrue(org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesView1122.dizzy(0.5F));
        });
    }

    @Test
    void theLastPerspectiveIsTheHooks() throws Exception {
        assertEquals(2, org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesView1122.lastView());
        with(org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesView1122.LAST_VIEW, "1.12.2", "views", () -> assertEquals(-1, org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesView1122.lastView()));
    }

    /** What the view hooks hold on to in the modern game. */
    @Test
    void theGamesViewHasThePlaces() throws Exception {
        assertEquals(1, uses("Minecraft", "../client/", "tick", "handleKeybinds"));
        assertEquals(1, uses("Minecraft", "../client/", "handleKeybinds", "cycle"));
        assertEquals(1, uses("MouseHandler", "../client/", "turnPlayer", "turn"));
        assertEquals(1, uses("GameRenderer", "../client/renderer/", "renderLevel", "bobHurt"));
        assertEquals(2, uses("GameRenderer", "../client/renderer/", "renderLevel", "bobView"), "the option and the method");
        assertEquals(1, uses("ServerPlayer", "../server/level/", "tick", "absMoveTo"));
        assertEquals(1, uses("ChunkMap$TrackedEntity", "../server/level/", "updatePlayer", "broadcastToPlayer"));
    }

    @Test
    void leavingIsToldWithAndWithoutTheServer() throws Exception {
        TOLD.clear();
        with(org.kylebeep.legacyconnector.v1_12_2.client.CoremodClientTicks1122.LEAVES_SERVER, "1.12.2", "leaves",
                () -> org.kylebeep.legacyconnector.v1_12_2.client.CoremodClientTicks1122.leavesServer(false));
        with(org.kylebeep.legacyconnector.v1_12_2.client.CoremodClientTicks1122.LEFT, "1.12.2", "hasLeft",
                org.kylebeep.legacyconnector.v1_12_2.client.CoremodClientTicks1122::left);
        assertEquals(List.of("leaves null", "left"), TOLD);
    }

    @Test
    void leavingAWorldIsTold() throws Exception {
        TOLD.clear();
        with(org.kylebeep.legacyconnector.v1_12_2.client.CoremodClientTicks1122.WORLD_SET, "1.12.2", "left",
                () -> org.kylebeep.legacyconnector.v1_12_2.client.CoremodClientTicks1122.worldSet(null));
        assertEquals(List.of("world null"), TOLD);
    }

    @Test
    void aLivingEntityIsScaledWhereItStands() throws Exception {
        TOLD.clear();
        with(CoremodSites.Client.LIVING_PLACED, "1.7.10", "shrunk", () -> CoremodSites.Client.LIVING_PLACED.fire(new Object[] {null}));
        assertEquals(List.of("placed null"), TOLD);
    }

    @Test
    void aNetherPortalCanKeepAnEntityOut() throws Exception {
        TOLD.clear();
        with(CoremodSitesEnds1710.PORTAL_MAY, "1.7.10", "keptOut", () -> {
            assertTrue(CoremodSitesEnds1710.PORTAL_MAY.cancels(null, null, 1, 64, 3, null));
            assertFalse(CoremodSitesEnds1710.PORTAL_MAY.cancels(null, null, 2, 64, 3, null));
        });
        assertEquals(List.of("portal 1 64 3", "portal 2 64 3"), TOLD);
    }

    @Test
    void clicksOf1122TakeAnAnswerOrGoOn() throws Exception {
        TOLD.clear();
        var at = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(1, 2, 3);
        var up = legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.UP;
        for (var site : List.of(CoremodClicks1122.CLICK, CoremodClicks1122.DIG)) {
            for (boolean says : new boolean[] {true, false}) {
                answer = says;
                with(site, "1.12.2", "whole", () -> {
                    Object[] own = site.result(null, at, up);
                    assertEquals(says ? List.of(false) : null, own == null ? null : List.of(own));
                });
            }
        }
        var pickup = legacyconnector.v1_12_2.net.minecraft.inventory.ClickType.PICKUP;
        with(CoremodClicks1122.SLOT, "1.12.2", "locked", () -> {
            assertEquals(1, CoremodClicks1122.SLOT.result(null, 0, 36, 1, pickup, null).length, "the slot is locked");
            assertEquals(null, CoremodClicks1122.SLOT.result(null, 0, 37, 1, pickup, null));
        });
        assertEquals(List.of("1 2 3 up", "1 2 3 up", "1 2 3 up", "1 2 3 up", "0 36 1 PICKUP", "0 37 1 PICKUP"), TOLD);
    }

    @Test
    void aNameIsLeftOutByTheAnswer() throws Exception {
        with(CoremodNameTags1122.LABEL, "1.12.2", "name", () -> {
            assertTrue(CoremodNameTags1122.LABEL.cancels(null, null, "hidden", 1.0D, 2.0D, 3.0D, 64));
            assertFalse(CoremodNameTags1122.LABEL.cancels(null, null, "shown", 1.0D, 2.0D, 3.0D, 64));
        });
        assertEquals(List.of("hidden 1.0 2.0 3.0 64", "shown 1.0 2.0 3.0 64"), TOLD);
    }

    /** A mixin's handler takes every value of the method it was put in, and the object: each of these places offers them all. */
    @Test
    void aHandlerTakesAllValuesOfItsMethod() throws Exception {
        answer = false;
        with(CoremodSitesMore1122.BLOCK_CHANGED_ANSWER, "1.12.2", "blockSet",
                () -> assertEquals(false, CoremodSitesMore1122.BLOCK_CHANGED_ANSWER.modify(0, Boolean.TRUE, null, null, null, 3)));
        with(CoremodSitesMore1122.BLOCK_CHANGED, "1.12.2", "blockTold", () -> CoremodSitesMore1122.BLOCK_CHANGED.fire(null, null, null, 3));
        answer = true;
        with(CoremodSites1122.ENTITY_FIRE, "1.12.2", "flames", () -> assertTrue(CoremodSites1122.ENTITY_FIRE.cancels(null, 1.0D, 2.0D, 3.0D, 0.5F, null)));
        with(CoremodSitesBodies1122.ENTITY_HIDDEN, "1.12.2", "entityLeft",
                () -> assertTrue(CoremodSitesBodies1122.ENTITY_HIDDEN.cancels(null, 1.0D, 2.0D, 3.0D, 0.0F, 0.5F, false, null)));
        with(CoremodSitesBodies1122.ARMOR_LEFT, "1.12.2", "armourLeft",
                () -> assertTrue(CoremodSitesBodies1122.ARMOR_LEFT.cancels(null, null, 1.0F, 2.0F, 3.0F, 4.0F, 5.0F, 6.0F, 0.0625F)));
        assertEquals(List.of("true 3", "1.0 2.0 3.0 0.5", "1.0 0.0625"), TOLD);
        with(CoremodSitesRender1122.PLAYER_LAYERS, "1.12.2", "layers", () -> CoremodSitesRender1122.PLAYER_LAYERS.fire(null, null, true));
        with(CoremodSitesPictures1122.MODEL_LOADER, "1.12.2", "models", () -> CoremodSitesPictures1122.MODEL_LOADER.fire((Object) null));
        with(CoremodSitesWeather1122.FOG_SET, "1.12.2", "fog", () -> CoremodSitesWeather1122.FOG_SET.fire(-1, 0.5F, null));
        with(CoremodSitesModern1122.Client.JOIN_END, "1.12.2", "joined", () -> CoremodSitesModern1122.Client.JOIN_END.fire(null, null));
    }

    /** The rules of the world 1.12.2 coremods change: each place takes the edit's value with the method's own ones, and its answer is used. */
    @Test
    void theRulesOfTheWorldTakeTheirEdits() throws Exception {
        with(CoremodSitesLimits1122.CHUNK_SET, "1.12.2", "chunkSet", () -> CoremodSitesLimits1122.CHUNK_SET.fire(null, null, null));
        for (boolean says : new boolean[] {true, false}) {
            answer = says;
            with(CoremodSitesLimits1122.CHUNK_SET_REFUSED, "1.12.2", "chunkRefused", () -> assertEquals(says, CoremodSitesLimits1122.CHUNK_SET_REFUSED.cancels(null, null, null)));
            with(CoremodSitesLimits1122.CHUNK_SET_ANSWERED, "1.12.2", "chunkAnswered",
                    () -> assertEquals(says, CoremodSitesLimits1122.CHUNK_SET_ANSWERED.result(null, null, null) != null));
        }
        with(CoremodSitesLimits1122.CHUNK_SET_DONE, "1.12.2", "chunkSet", () -> CoremodSitesLimits1122.CHUNK_SET_DONE.fire(null, null, null));
        with(CoremodSitesLimits1122.CHUNK_SET_RESULT, "1.12.2", "chunkResult", () -> CoremodSitesLimits1122.CHUNK_SET_RESULT.modify(0, null, null, null, null));
        assertEquals(List.of("set", "set", "result"), TOLD);
        var limits = CoremodSitesLimits1122.class.getDeclaredField("PISTON_LIMIT");
        limits.setAccessible(true);
        for (int place = 0; place < 3; place++) {
            int at = place;
            with(((CoremodSites.Site[]) limits.get(null))[at], "1.12.2", "pushes", () -> {
                assertEquals(24, CoremodSitesLimits1122.pistonLimit(at, 12));
                assertEquals(12, CoremodSitesLimits1122.pistonLimit((at + 1) % 3, 12), "each place has its own edit");
            });
        }
        for (var site : List.of(CoremodSitesLimits1122.BOAT_THROWS_OUT, CoremodSitesLimits1122.BOAT_TAKES_NOBODY)) {
            with(site, "1.12.2", "drifts", () -> assertEquals(65.0F, CoremodSitesLimits1122.boatLimit(site, (legacyconnector.v1_12_2.net.minecraft.entity.item.EntityBoat) null, 60.0F)));
        }
        with(CoremodSitesLimits1122.CART_SPEED, "1.12.2", "rolls", () -> assertEquals(0.2D, CoremodSitesLimits1122.CART_SPEED.modify(0, 0.4D, null)));
        with(CoremodSitesLimits1122.TREE_ROOM, "1.12.2", "grows", () -> assertEquals(true, CoremodSitesLimits1122.TREE_ROOM.modify(0, false, null)));
    }

    /** Methods a mixin takes as a whole: looked at, left out, answered in their place or anew. */
    @Test
    void aWholeMethodAsksItsHandlers() throws Exception {
        TOLD.clear();
        var hit = new legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult(new legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d(1, 2, 3), legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.UP, new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(1, 2, 3));
        Object[] trace = {null, null, null, true, false, false};
        with(CoremodSitesWhole1122.RAY.leavesOut, "1.12.2", "rayLooks", () -> assertEquals(hit, CoremodSitesWhole1122.RAY.answer(hit, trace)));
        for (boolean says : new boolean[] {true, false}) {
            answer = says;
            with(CoremodSitesWhole1122.RAY.answers, "1.12.2", "rayInstead", () -> assertEquals(says ? null : hit, CoremodSitesWhole1122.RAY.answer(hit, trace)));
            with(CoremodSitesWhole1122.NEIGHBOUR.leavesOut, "1.12.2", "told", () -> assertEquals(says, CoremodSitesWhole1122.NEIGHBOUR.starts(null, null, null, null)));
        }
        with(CoremodSitesWhole1122.RAY.changes, "1.12.2", "rayAnswer", CoremodSites.RESULT, () -> assertEquals(null, CoremodSitesWhole1122.RAY.answer(hit, trace)));
        with(CoremodSitesWhole1122.WORLD_TICK.ends, "1.12.2", "ticked", () -> CoremodSitesWhole1122.WORLD_TICK.ends((Object) null));
        with(CoremodSitesWhole1122.FIRE.changes, "1.12.2", "immune", () -> assertEquals(true, CoremodSitesWhole1122.FIRE.answer(false, (Object) null)));
        with(CoremodSitesWhole1122.Client.OUTLINE.answers, "1.12.2", "colour", () -> assertEquals(0x123456, CoremodSitesWhole1122.Client.OUTLINE.answer(0xFFFFFF, null, null)));
        answer = true;
        with(CoremodSitesWhole1122.Saved.MOB_WRITES.leavesOut, "1.12.2", "keeps", () -> assertEquals(true, CoremodSitesWhole1122.Saved.MOB_WRITES.starts(null, null)));
        with(CoremodSitesWhole1122.Saved.SERVER_PLAYER_READS.ends, "1.12.2", "kept", () -> CoremodSitesWhole1122.Saved.SERVER_PLAYER_READS.ends(null, null));
        assertEquals(List.of("looks true false", "answers", "ticked", "kept"), TOLD);
    }

    /** The ends of 1.7.10's methods: the player's data, the ladder, the searches, and a neighbour update left out. */
    @Test
    void aClickOnABlockAndWhatItDigsAreTheHandlers() throws Exception {
        TOLD.clear();
        for (boolean says : new boolean[] {true, false}) {
            answer = says;
            with(CoremodSitesClient.BLOCK_CLICK, "1.7.10", "clicked", () -> assertEquals(says, CoremodSitesClient.BLOCK_CLICK.cancels(null, 1, 2, 3, 4)));
            with(CoremodSitesClient.BLOCK_LEFT, "1.7.10", "letGo", () -> assertEquals(says, CoremodSitesClient.BLOCK_LEFT.cancels((Object) null)));
        }
        assertEquals(List.of("1 2 3 4", "1 2 3 4"), TOLD);
        with(CoremodSitesClient.DIG_PROGRESS, "1.7.10", "keptDig", () -> assertEquals(-1F, CoremodSitesClient.DIG_PROGRESS.modify(0, 0.25F, 1, 2, 3, 4, null)));
    }

    @Test
    void theEndsOf1710TakeTheirHandlers() throws Exception {
        TOLD.clear();
        for (var site : List.of(CoremodSitesEnds1710.PLAYER_WRITTEN, CoremodSitesEnds1710.PLAYER_LOADED)) with(site, "1.7.10", "saved", () -> site.fire(null, null));
        with(CoremodSitesEnds1710.ON_LADDER, "1.7.10", "climbs", () -> assertEquals(true, CoremodSitesEnds1710.ON_LADDER.modify(0, false, null)));
        for (boolean says : new boolean[] {true, false}) {
            answer = says;
            with(CoremodSitesEnds1710.NEIGHBOR_MAY, "1.7.10", "quiet", () -> assertEquals(says, CoremodSitesEnds1710.NEIGHBOR_MAY.cancels(null, 1, 2, 3, null)));
        }
        List<Object> game = List.of("a");
        with(CoremodSitesEnds1710.ENTITIES_BUT_ONE, "1.7.10", "more", () -> assertEquals(List.of("a", "b"),
                CoremodSitesEnds1710.searched(CoremodSitesEnds1710.ENTITIES_BUT_ONE, () -> game, null, null, null, null), "what the game found already is there once"));
        List<Object> inner = new ArrayList<>();
        with(CoremodSitesEnds1710.ENTITIES_BUT_ONE, "1.7.10", "more", () -> CoremodSitesEnds1710.searched(CoremodSitesEnds1710.ENTITIES_BUT_ONE, () -> {
            inner.addAll(CoremodSitesEnds1710.searched(CoremodSitesEnds1710.ENTITIES_BUT_ONE, () -> game, null, null, null, null));
            return game;
        }, null, null, null, null));
        assertEquals(game, inner, "a search inside a search asks no hook");
        assertEquals(List.of("saved null", "saved null", "1 2 3", "1 2 3"), TOLD);
    }

    /** What the hooks in the modern game's methods hold on to is there, as often as they say. */
    @Test
    void theGameHasWhatTheHooksChange() throws Exception {
        assertEquals(1, uses("vehicle/Boat", "entity/", "tick", 60.0F));
        assertEquals(1, uses("vehicle/Boat", "entity/", "interact", 60.0F));
        assertEquals(3, uses("piston/PistonStructureResolver", "level/block/", "addBlockLine", 12));
        assertEquals(1, uses("feature/TreeFeature", "level/levelgen/", "getMaxFreeTreeHeight", "isFree"));
        assertEquals(1, uses("redstone/NeighborUpdater", "level/", "executeUpdate", "handleNeighborChanged"));
        assertEquals(1, uses("vehicle/AbstractMinecart", "entity/", "getMaxSpeed", "isInWater"));
    }

    /** How often a method of the game has a constant, or calls a method of that name. */
    private static int uses(String type, String in, String method, Object what) throws Exception {
        var n = new org.objectweb.asm.tree.ClassNode();
        try (var bytes = net.minecraft.world.level.Level.class.getClassLoader().getResourceAsStream(("net/minecraft/world/" + in + type + ".class").replace("world/../", ""))) {
            new org.objectweb.asm.ClassReader(bytes).accept(n, 0);
        }
        int found = 0;
        for (var m : n.methods) {
            if (!m.name.equals(method) || (m.access & org.objectweb.asm.Opcodes.ACC_BRIDGE) != 0) continue;
            for (var i : m.instructions) {
                if (i instanceof org.objectweb.asm.tree.LdcInsnNode l && l.cst.equals(what) || i instanceof org.objectweb.asm.tree.IntInsnNode c && what.equals(c.operand)
                        || i instanceof org.objectweb.asm.tree.MethodInsnNode c && c.name.equals(what)) found++;
            }
        }
        return found;
    }

    /** The keys a mixin's handler is listed under. */
    @Test
    void theKeysAreThoseOfTheGamesOwnMethods() throws Exception {
        var keys = CoremodSites.Site.class.getDeclaredField("keys");
        keys.setAccessible(true);
        assertTrue(List.of((String[]) keys.get(CoremodClientTicks1122.START)).contains("net/minecraft/client/Minecraft.func_71407_l()V#head-cancel"));
        assertTrue(List.of((String[]) keys.get(CoremodSitesModern1122.Client.CHUNK_DATA))
                .contains("net/minecraft/client/network/NetHandlerPlayClient.func_147263_a(Lnet/minecraft/network/play/server/SPacketChunkData;)V#tail"));
        assertTrue(List.of((String[]) keys.get(CoremodSitesNet.Client.CHUNK_DATA))
                .contains("net/minecraft/client/network/NetHandlerPlayClient.func_147263_a(Lnet/minecraft/network/play/server/S21PacketChunkData;)V#tail"));
    }
}
