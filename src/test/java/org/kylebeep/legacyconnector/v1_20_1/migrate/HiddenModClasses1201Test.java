package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.Event$Result;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.Connection;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Items;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_18_2.migrate.RegistryNames1182;
import testentries.HiddenModClasses;

/** What a mod's class answers counts whether or not the class is public: the game called it through an interface or a super class. */
class HiddenModClasses1201Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        ((MappedRegistry<?>) BuiltInRegistries.TRIGGER_TYPES).unfreeze();
    }

    private static Object call(Class<?> owner, String name, Class<?>[] types, Object... args) throws Exception {
        var method = owner.getDeclaredMethod(name, types);
        method.setAccessible(true);
        return method.invoke(null, args);
    }

    /** The lines the layer logged meanwhile. */
    private static List<String> logged(Runnable work) {
        List<String> lines = new ArrayList<>();
        var appender = new AbstractAppender("hidden classes", null, null, true, Property.EMPTY_ARRAY) {
            @Override
            public void append(LogEvent event) {
                lines.add(event.getMessage().getFormattedMessage());
            }
        };
        appender.start();
        var logger = (org.apache.logging.log4j.core.Logger) LogManager.getLogger("LegacyConnector");
        logger.addAppender(appender);
        try {
            work.run();
        } finally {
            logger.removeAppender(appender);
        }
        return lines;
    }

    @SuppressWarnings("unchecked")
    private static Codec<Object> codec(Object trigger) {
        return (Codec<Object>) CritCompat.directCodec(trigger);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void aTriggerReadsAndWritesItsConditions(boolean nested) {
        Object trigger = HiddenModClasses.trigger(nested, ResourceLocation.parse("hiddentest:used"));
        assertEquals("4 of hiddentest:used", codec(trigger).parse(JsonOps.INSTANCE, JsonParser.parseString("{\"count\":4}")).getOrThrow());
        assertEquals(JsonParser.parseString("{\"written\":true}"), codec(trigger).encodeStart(JsonOps.INSTANCE, trigger).getOrThrow());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void aTriggerThatCannotTellItsIdIsToldAndNotRenamed(boolean nested) {
        for (Object id : new Object[] {new IllegalStateException("asked too early"), null}) {
            Object trigger = HiddenModClasses.trigger(nested, id);
            String reason = id == null ? "getId() answered null" : "asked too early";
            List<String> lines = logged(() -> {
                String error = codec(trigger).parse(JsonOps.INSTANCE, JsonParser.parseString("{\"count\":4}")).error().orElseThrow().message();
                assertTrue(error.contains("mod unknown") && error.contains(trigger.getClass().getName()) && error.contains(reason), error);
            });
            // one line for each class, whichever reason came first
            if (id != null) {
                assertEquals(1, lines.size(), lines.toString());
                String line = lines.getFirst();
                assertTrue(line.contains("Mod unknown") && line.contains(trigger.getClass().getName()) && line.contains(reason), line);
            }
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void aTriggerIsRegisteredUnderItsId(boolean nested) {
        var trigger = HiddenModClasses.registered(nested);
        MiscCompat.registerTrigger(trigger);
        assertEquals(ResourceLocation.parse("hiddentest:" + trigger.getClass().getSimpleName().toLowerCase(java.util.Locale.ROOT)),
                BuiltInRegistries.TRIGGER_TYPES.getKey(trigger));
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void aVertexIsEndedByItsConsumer(boolean nested) {
        var vertices = HiddenModClasses.vertices(nested);
        VertexCompat.normal(vertices, 0, 1, 0);
        VertexCompat.endVertex(vertices);
        assertEquals(List.of("own normal", "end"), ((HiddenModClasses.Asked) vertices).calls());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void aRecipeExtensionIsAsked(boolean nested) {
        var extension = HiddenModClasses.extension(nested);
        assertTrue(JeiCraftingExtensions.call(extension, "drawInfo", new Class<?>[] {String.class}, "text"));
        assertEquals(List.of("text"), extension.calls());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void aPacketWritesItself(boolean nested) {
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        VanillaPackets1201.write(HiddenModClasses.ownPacket(nested), buf);
        assertEquals(77, buf.readInt());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void anEntryKeepsTheNameItWasGiven(boolean nested) {
        Object unnamed = HiddenModClasses.entry(nested);
        List<String> lines = logged(() -> assertEquals(null, RegistryNames1182.getRegistryName(unnamed)));
        assertEquals(1, lines.size(), lines.toString());
        assertTrue(lines.getFirst().contains(unnamed.getClass().getName()) && lines.getFirst().contains("no name yet"), lines.toString());

        Object entry = HiddenModClasses.entry(nested);
        ResourceLocation id = ResourceLocation.parse("hiddentest:entry");
        RegistryNames1182.nameDeferredEntry(entry, id);
        assertEquals(id, RegistryNames1182.getRegistryName(entry));
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void aPacketListenerTellsItsConnection(boolean nested) {
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        assertSame(connection, org.kylebeep.legacyconnector.v1_19_2.migrate.ProbeGaps1192.connection(HiddenModClasses.listener(nested, connection)));
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void anEventTakesAndTellsItsResultAndItsPose(boolean nested) throws Exception {
        Object event = HiddenModClasses.event(nested);
        CitadelCompat.setResult(event, Event$Result.DENY);
        assertEquals(Event$Result.DENY, CitadelCompat.getResult(event));
        assertNotNull(call(org.kylebeep.legacyconnector.core.client.EventPoseGuard.class, "poseOf", new Class<?>[] {Object.class}, event));
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void aLibrarysClassIsAsked(boolean nested) {
        Object library = HiddenModClasses.library(nested);
        LegacyFuel1201.set(Items.STICK, 0);
        MoonlightCompat.woodItemBurnTime(Items.STICK, library, 300);
        assertEquals(0, LegacyFuel1201.get(Items.STICK), "its wood does not burn");
        assertEquals(5, BalmNetworkCompat.containerSerialize(library).getInt("own"));
        assertEquals("own loader", PuzzlesLibCompat.modLoader(library));
        var role = mezz.jei.api.recipe.RecipeIngredientRole.INPUT;
        assertEquals(List.of("own", role), JeiCompat.supplierIngredients(library, role));
        assertEquals(InteractionResult.SUCCESS, BridgeHelpers.placeInWorld(library, null, null, null, null, null));
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void aConstantTellsItsName(boolean nested) throws Exception {
        Object constant = HiddenModClasses.oldEnum(nested);
        Class<?> type = constant.getClass();
        var versions = org.kylebeep.legacyconnector.core.crossversion.CrossVersion.class;
        assertEquals("FIRST", call(versions, "enumName", new Class<?>[] {Object.class}, constant));
        Object first = call(versions, "enumConstant", new Class<?>[] {Object.class, Class.class}, constant, type);
        assertSame(type, first.getClass());
        assertSame(first, org.kylebeep.legacyconnector.compat.jdk.EnumCompat.valueOf(type, "FIRST"));
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void aConfigurationIsWrittenByItsCodec(boolean nested) throws Exception {
        var written = (com.mojang.serialization.DataResult<?>) call(org.kylebeep.legacyconnector.v1_15_2.migrate.Worldgen1152.class, "write",
                new Class<?>[] {Object.class, DynamicOps.class, Object.class}, HiddenModClasses.configuration(nested), JsonOps.INSTANCE, JsonOps.INSTANCE.empty());
        assertFalse(written.isError(), written.toString());
        assertEquals("9", written.getOrThrow().toString());
    }
}
