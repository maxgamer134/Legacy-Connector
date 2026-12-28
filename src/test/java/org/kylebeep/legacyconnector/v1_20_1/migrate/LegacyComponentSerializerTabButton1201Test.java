package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** {@code new Component.Serializer()} as a Gson adapter, and the {@code TabButton.TEXTURE_LOCATION} stand-in. */
class LegacyComponentSerializerTabButton1201Test {
    @BeforeAll
    static void bootstrapMinecraft() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(
                java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @BeforeEach
    void provideRegistryContext() {
        MigrateContext.remember(RegistryAccess.EMPTY);
    }

    /** Dark Mode Everywhere: {@code registerTypeAdapter(MutableComponent.class, new Component.Serializer())} on its config Gson, then reads components. */
    @Test
    void serializerRegistersAsAGsonAdapterAndRoundTrips() {
        Gson gson = new GsonBuilder().registerTypeAdapter(MutableComponent.class, LegacyComponentSerializer.create())
                .registerTypeHierarchyAdapter(Component.class, LegacyComponentSerializer.create()).create();
        MutableComponent read = gson.fromJson("{\"text\":\"Dark\",\"bold\":true}", MutableComponent.class);
        assertEquals("Dark", read.getString());
        assertEquals(true, read.getStyle().isBold());
        MutableComponent again = gson.fromJson(gson.toJson(read, Component.class), MutableComponent.class);
        assertEquals(read, again);
    }

    /** {@code new Style.Serializer()}: an object reads as the style, a non-object as null, an empty style writes as null. */
    @Test
    void styleSerializerKeepsThe1201Answers() {
        Gson gson = new GsonBuilder().registerTypeAdapter(net.minecraft.network.chat.Style.class, LegacyComponentSerializer.createStyle()).create();
        net.minecraft.network.chat.Style style = gson.fromJson("{\"italic\":true,\"color\":\"red\"}", net.minecraft.network.chat.Style.class);
        assertEquals(true, style.isItalic());
        assertEquals(net.minecraft.network.chat.TextColor.fromLegacyFormat(net.minecraft.ChatFormatting.RED), style.getColor());
        assertEquals(null, gson.fromJson("\"red\"", net.minecraft.network.chat.Style.class));
        assertEquals("null", gson.toJson(net.minecraft.network.chat.Style.EMPTY, net.minecraft.network.chat.Style.class));
        assertEquals(style, gson.fromJson(gson.toJson(style, net.minecraft.network.chat.Style.class), net.minecraft.network.chat.Style.class));
    }

    /** The 1.20.1 field read as its value until a mod sets its own sheet; null resets it. */
    @Test
    void tabButtonTextureLocationKeepsWhatAModSets() {
        assertEquals(Identifier.withDefaultNamespace("textures/gui/tab_button.png"), TabButtonCompat.textureLocation());
        Identifier own = Identifier.fromNamespaceAndPath("m", "textures/gui/tabs.png");
        TabButtonCompat.textureLocation(own);
        try {
            assertSame(own, TabButtonCompat.textureLocation());
        } finally {
            TabButtonCompat.textureLocation(null);
        }
        assertEquals(TabButtonCompat.DEFAULT, TabButtonCompat.textureLocation());
    }

    /** 1.20.1 {@code GuiGraphics.slices}: near-equal parts no wider than the source, summing to the target. */
    @Test
    void slicesSplitLikeMojangsDivisor() {
        assertArrayEquals(new int[] {126}, TabButtonCompat.slices(126, 126));
        assertArrayEquals(new int[] {63, 63}, TabButtonCompat.slices(126, 100));
        assertArrayEquals(new int[] {3, 4, 3, 4}, TabButtonCompat.slices(14, 4));
        assertArrayEquals(new int[0], TabButtonCompat.slices(0, 4));
    }
}
