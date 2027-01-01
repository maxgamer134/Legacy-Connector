package org.kylebeep.legacyconnector.v1_12_2;

import static org.junit.jupiter.api.Assertions.*;

import java.io.File;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import legacyconnector.v1_12_2.net.minecraft.launchwrapper.LogWrapper;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.util.WeightedRandom;
import legacyconnector.v1_12_2.net.minecraftforge.common.DungeonHooks;
import legacyconnector.v1_12_2.net.minecraftforge.common.config.Config;
import legacyconnector.v1_12_2.net.minecraftforge.common.config.Configuration;
import legacyconnector.v1_12_2.net.minecraftforge.common.config.FieldWrapper;
import legacyconnector.v1_12_2.net.minecraftforge.common.config.IFieldWrapper;
import legacyconnector.v1_12_2.net.minecraftforge.common.config.ITypeAdapter;
import legacyconnector.v1_12_2.net.minecraftforge.common.config.Property;
import legacyconnector.v1_12_2.net.minecraftforge.event.ForgeEventFactory;
import legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidStack;
import legacyconnector.v1_12_2.net.minecraftforge.fluids.capability.templates.VoidFluidHandler;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.FMLModContainer;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.MetadataCollection;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.MissingModsException;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.ModMetadata;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.asm.transformers.deobf.FMLRemappingAdapter;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.discovery.ContainerType;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.discovery.ModCandidate;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.EventBus;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.versioning.DefaultArtifactVersion;
import org.apache.logging.log4j.Level;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.GameForTests;

/** Forge 1.12.2 members mods call or read directly: event bus failures, config field wrappers, mod containers, small helpers. */
class ForgeCommonMembers1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    public static class LightSleeper {
        @SubscribeEvent
        public void sleep(legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.PlayerSleepInBedEvent event) {
            if (event.getPos().getY() > 64) event.setResult(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer.SleepResult.NOT_SAFE);
        }
    }

    /** A mod that lies a player down itself asks the handlers first; without an answer the game decides. */
    @Test
    void theHandlersSayWhetherAPlayerMaySleep() {
        var bus = legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS;
        var handler = new LightSleeper();
        bus.register(handler);
        try {
            assertNull(ForgeEventFactory.onPlayerSleepInBed(null, new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(0, 64, 0)));
            assertEquals(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer.SleepResult.NOT_SAFE,
                    ForgeEventFactory.onPlayerSleepInBed(null, new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(0, 65, 0)));
        } finally {
            bus.unregister(handler);
        }
    }

    public static class Ping extends Event {}

    public static class Failing {
        @SubscribeEvent
        public void fail(Ping event) {
            throw new IllegalStateException("broken");
        }
    }

    @Test
    void aBusWithAHandlerTellsItAndFailsThePoster() {
        List<String> told = new ArrayList<>();
        EventBus bus = new EventBus((b, event, listeners, index, failure) -> told.add(event.getClass().getSimpleName() + " " + listeners.length + " " + index + " " + failure.getMessage()));
        bus.register(new Failing());
        assertEquals("broken", assertThrows(IllegalStateException.class, () -> bus.post(new Ping())).getMessage());
        // ListenerListInst.buildCache puts the priority itself before its listeners
        assertEquals(List.of("Ping 2 1 broken"), told);
    }

    @Test
    void theHandlerGetsTheEntriesTheListShows() {
        List<Object> failed = new ArrayList<>();
        EventBus bus = new EventBus((b, event, listeners, index, failure) -> failed.add(listeners[index]));
        bus.register(new Failing());
        assertThrows(IllegalStateException.class, () -> bus.post(new Ping()));
        org.junit.jupiter.api.Assertions.assertInstanceOf(legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.ASMEventHandler.class, failed.get(0));
    }

    @Test
    void aBusWithoutAHandlerGoesOnAndAShutDownOneIsSilent() {
        EventBus bus = new EventBus();
        bus.register(new Failing());
        assertFalse(bus.post(new Ping()));
        int[] seen = {0};
        EventBus closed = new EventBus((b, event, listeners, index, failure) -> seen[0]++);
        closed.register(new Failing());
        closed.shutdown();
        assertFalse(closed.post(new Ping()));
        assertEquals(0, seen[0]);
        assertThrows(NullPointerException.class, () -> new EventBus((legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.IEventExceptionHandler) null));
    }

    public enum Mode {
        FAST, SLOW;

        @Override
        public String toString() {
            return name().charAt(0) + name().substring(1).toLowerCase(java.util.Locale.ROOT);
        }
    }

    public static class Settings {
        @Config.RangeInt(min = 1, max = 9)
        public static int count = 4;
        public static Mode mode = Mode.SLOW;
        public static float[] parts = {0.5F, 2F};
        public static Map<String, Integer> Weights = new LinkedHashMap<>(Map.of("iron", 3));
        public static Object other = new Settings();
    }

    private static IFieldWrapper wrap(String field) throws Exception {
        return FieldWrapper.get(null, Settings.class.getField(field), "general");
    }

    @Test
    void configFieldsAreReadAndWrittenThroughTheirWrappers(@TempDir Path dir) throws Exception {
        IFieldWrapper count = wrap("count");
        assertArrayEquals(new String[] {"general.count"}, count.getKeys());
        assertEquals(4, count.getValue("general.count"));
        count.setValue("general.count", 6);
        assertEquals(6, Settings.count);
        assertThrows(IllegalArgumentException.class, () -> count.getValue("general.other"));

        Configuration cfg = new Configuration(new File(dir.toFile(), "t.cfg"));
        Property prop = new Property("count", "6", Property.Type.INTEGER);
        cfg.getCategory("general").put("count", prop);
        count.setupConfiguration(cfg, "How many", "lang.count", true, false, true);
        assertEquals("How many\nMin: 1\nMax: 9", prop.getComment());
        assertEquals("9", prop.getMaxValue());
        assertTrue(prop.requiresMcRestart());
        assertTrue(prop.hasSlidingControl());

        IFieldWrapper mode = wrap("mode");
        assertEquals("SLOW", mode.getValue("general.mode"));
        mode.setValue("general.mode", "FAST");
        assertSame(Mode.FAST, Settings.mode);
        Property modeProp = new Property("mode", "FAST", Property.Type.STRING);
        cfg.getCategory("general").put("mode", modeProp);
        mode.setupConfiguration(cfg, null, "lang.mode", false, false);
        assertArrayEquals(new String[] {"FAST", "SLOW"}, modeProp.getValidValues());
        assertArrayEquals(new String[] {"Fast", "Slow"}, modeProp.getValidValuesDisplay());
        assertEquals("Valid values:\nFAST\nSLOW", modeProp.getComment());

        IFieldWrapper weights = wrap("Weights");
        assertEquals("general.weights", weights.getCategory());
        assertArrayEquals(new String[] {"general.weights.iron"}, weights.getKeys());
        assertTrue(weights.handlesKey("general.weights.gold"));
        assertFalse(weights.hasKey("general.weights.gold"));
        weights.setValue("general.weights.gold", 7);
        assertEquals(7, Settings.Weights.get("gold"));
        assertEquals(Property.Type.INTEGER, weights.getTypeAdapter().getType());

        assertFalse(FieldWrapper.hasWrapperFor(Settings.class.getField("other")));
        assertThrows(RuntimeException.class, () -> wrap("other"));
    }

    @Test
    void anAdapterPutsArraysIntoAProperty() throws Exception {
        ITypeAdapter parts = wrap("parts").getTypeAdapter();
        assertTrue(parts.isArrayAdapter());
        Property prop = new Property("parts", new String[0], parts.getType());
        parts.setDefaultValue(prop, Settings.parts);
        parts.setValue(prop, new float[] {1F, 0.25F});
        assertArrayEquals(new String[] {"0.5", "2.0"}, prop.getDefaults());
        assertArrayEquals(new float[] {1F, 0.25F}, (float[]) parts.getValue(prop));
    }

    private static Map<String, Object> descriptor(String modid) {
        Map<String, Object> d = new HashMap<>();
        d.put("modid", modid);
        return d;
    }

    @Test
    void aModMakesAContainerForAFile(@TempDir Path dir) throws Exception {
        Files.writeString(dir.resolve("version.properties"), "extra.version=2.5\n");
        ModCandidate candidate = new ModCandidate(dir.toFile(), dir.toFile(), ContainerType.DIR);
        candidate.addClassEntry("a/b/Main.class");
        Map<String, Object> d = descriptor("extra");
        d.put("name", "Extra");
        d.put("dependencies", "required-after:base@[1.0,);before:late");
        FMLModContainer made = new FMLModContainer("a.b.Main", candidate, d);
        made.bindMetadata(MetadataCollection.from(null, ""));
        assertEquals("extra", made.getModId());
        assertEquals("Extra", made.getName());
        assertEquals("2.5", made.getVersion());
        assertEquals(dir.toFile(), made.getSource());
        assertNull(made.getMod());
        assertEquals(List.of("a.b"), made.getOwnedPackages());
        assertEquals("base", made.getRequirements().iterator().next().getLabel());
        assertEquals("late", made.getDependants().get(0).getLabel());
        assertEquals("FMLMod:extra{2.5}", made.toString());
        assertTrue(made.getCustomResourcePackClass() == null || made.getCustomResourcePackClass().getSimpleName().equals("FMLFolderResourcePack"));
        assertThrows(IllegalArgumentException.class, () -> new FMLModContainer("x", candidate, descriptor("Upper")));
        assertThrows(IllegalArgumentException.class, () -> new FMLModContainer("x", candidate, descriptor("")));
    }

    @Test
    void requiredModsAreASet() {
        ModMetadata md = new ModMetadata();
        assertTrue(ModMetadata.mcc$get$requiredMods(md).isEmpty());
        ModMetadata.mcc$set$requiredMods(md, Set.of(new DefaultArtifactVersion("base", "1.0")));
        assertEquals(1, ModMetadata.mcc$get$requiredMods(md).size());
    }

    @Test
    void missingModsAreNamed() {
        MissingModsException missing = new MissingModsException("late", "Late mod");
        missing.addMissingMod(new DefaultArtifactVersion("base", "2.0"), new DefaultArtifactVersion("base", "1.0"), true);
        assertTrue(missing.getMessage().startsWith("Mod late (Late mod) requires ["), missing.getMessage());
        assertEquals(1, missing.missingMods.size());
        assertEquals("1.0", missing.getMissingModInfos().get(0).getCurrentVersion().getVersionString());
        StringWriter out = new StringWriter();
        missing.printStackTrace(new PrintWriter(out, true));
        assertTrue(out.toString().contains("\t2.0 : need ") && out.toString().contains(": have 1.0"), out.toString());
        assertThrows(NullPointerException.class, () -> missing.addMissingMod(null, null, true));
    }

    @Test
    void aDungeonMobIsAWeightedItem() {
        DungeonHooks.DungeonMob mob = new DungeonHooks.DungeonMob(5, new ResourceLocation("zombie"));
        mob.itemWeight += 2;
        assertEquals(7, DungeonHooks.DungeonMob.mcc$get$weight(mob));
        assertEquals(7, WeightedRandom.getTotalWeight(List.of(mob)));
        assertEquals(mob, new DungeonHooks.DungeonMob(1, new ResourceLocation("zombie")));
    }

    @Test
    void aVoidTankTakesEverything() {
        VoidFluidHandler tank = new VoidFluidHandler();
        FluidStack stack = new FluidStack(legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidRegistry.WATER, 700);
        assertEquals(700, tank.fill(stack, true));
        assertNull(tank.drain(1000, true));
        assertEquals(Integer.MAX_VALUE, tank.getCapacity());
        assertEquals(0, tank.getInfo().capacity);
    }

    @Test
    void theLevelOfAnEnchantmentRowStaysWithoutHandlers() {
        assertEquals(12, ForgeEventFactory.onEnchantmentLevelSet(null, null, 1, 3, null, 12));
    }

    @Test
    void theRemappingVisitorLeavesATranslatedClassAsItIs() throws Exception {
        byte[] in = Ping.class.getResourceAsStream("ForgeCommonMembers1122Test$Ping.class").readAllBytes();
        var writer = new org.objectweb.asm.ClassWriter(0);
        new org.objectweb.asm.ClassReader(in).accept(new FMLRemappingAdapter(writer), 0);
        var out = new org.objectweb.asm.ClassReader(writer.toByteArray());
        assertEquals(Ping.class.getName().replace('.', '/'), out.getClassName());
        assertEquals(Event.class.getName().replace('.', '/'), out.getSuperName());
    }

    @Test
    void launchWrapperLogsWithAndWithoutAThrowable() {
        LogWrapper.log("SomeTweaker", Level.DEBUG, "%d of %s", 1, "x");
        LogWrapper.log("SomeTweaker", Level.DEBUG, new RuntimeException("x"), "100% sure");
        LogWrapper.info("done");
    }

    /** Log4j writes an exception by its message and frames: the missing mods must be in the message it gets. */
    @Test
    void theLogGetsTheDetailOfAnException() {
        MissingModsException missing = new MissingModsException("late", "Late mod");
        RuntimeException plain = new legacyconnector.v1_12_2.net.minecraftforge.fml.common.EnhancedRuntimeException("text") {
            @Override
            public void printStackTrace(WrappedPrintStream stream) {
                stream.println("detail");
            }
        };
        assertEquals("text", plain.getMessage());
        assertEquals("text\ndetail\n", new org.apache.logging.log4j.core.impl.ThrowableProxy(plain).getMessage());
        assertFalse(missing.getMessage().contains("Missing Mods:"), "it answers by itself, as in FML");
    }
}
