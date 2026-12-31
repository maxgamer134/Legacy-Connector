package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;
import legacyconnector.v1_12_2.net.minecraft.entity.item.EntityPainting;
import legacyconnector.v1_12_2.net.minecraft.entity.item.EntityPainting.EnumArt;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraftforge.common.util.EnumHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.decoration.Painting;
import net.minecraft.world.entity.decoration.PaintingVariant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.EnumsForTests;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.PicturesForTests;

/** A painting that a mod adds to {@code EntityPainting.EnumArt} with Forge's EnumHelper. */
class AddedPaintings1122Test {
    private static final BlockPos AT = new BlockPos(3, 70, 5);
    private EnumArt[] before;
    private EnumArt row;
    private RegistryAccess world;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.entities();
    }

    @BeforeEach
    void add() {
        before = EnumArt.values();
        row = EnumHelper.addArt("TestRow", "Test Row", 80, 16, 16, 240);
        Map<String, Supplier<byte[]>> files = new LinkedHashMap<>();
        Pictures1122.data(files);
        world = PicturesForTests.world(files);
    }

    @AfterEach
    void takeOut() throws ReflectiveOperationException {
        EnumsForTests.putBack(EnumArt.class, before);
    }

    private static EntityPainting view(Painting painting) {
        return (EntityPainting) EntityBridge1122.wrap(painting);
    }

    private Painting kebab(BlocksLevel level) {
        return new Painting(level, AT, Direction.NORTH, world.registryOrThrow(Registries.PAINTING_VARIANT)
                .getHolder(net.minecraft.resources.ResourceLocation.withDefaultNamespace("kebab")).orElseThrow());
    }

    @Test
    void itIsAnEntryOfTheGame() {
        var variants = world.registryOrThrow(Registries.PAINTING_VARIANT);
        for (EnumArt art : EnumArt.values()) {
            PaintingVariant variant = variants.get(art.mcc$variant());
            assertTrue(variant != null, art.title);
            assertEquals(art.sizeX + "x" + art.sizeY, variant.width() * 16 + "x" + variant.height() * 16, art.title);
            assertEquals(art == row, art.mcc$added(), art.title);
        }
    }

    @Test
    void aPlayerHangsIt() throws ReflectiveOperationException {
        var hung = Painting.create(PicturesForTests.wall(world), AT, Direction.NORTH).orElseThrow();
        assertSame(row, EntityPainting.mcc$get$art(view(hung)), "the largest one for a wall of five blocks");
        assertEquals(80, view(hung).getWidthPixels());
    }

    @Test
    void aModSetsItAndItIsSaved() throws ReflectiveOperationException {
        var level = PicturesForTests.wall(world);
        var painting = kebab(level);
        var view = view(painting);
        assertSame(EnumArt.KEBAB, EntityPainting.mcc$get$art(view));
        EntityPainting.mcc$set$art(view, row);
        assertEquals(row.mcc$variant(), painting.getVariant().unwrapKey().orElseThrow().location());
        assertSame(row, EntityPainting.mcc$get$art(view));

        var saved = painting.saveWithoutId(new CompoundTag());
        var again = kebab(level);
        again.load(saved);
        assertSame(row, EntityPainting.mcc$get$art(view(again)));
    }

    @Test
    void theOldDataNamesItToo() throws ReflectiveOperationException {
        var level = PicturesForTests.wall(world);
        var painting = kebab(level);
        var view = view(painting);
        var tag = new NBTTagCompound();
        EntityPainting.mcc$set$art(view, row);
        call(view, "writeEntityToNBT", tag);
        assertEquals("Test Row", tag.getString("Motive"));
        EntityPainting.mcc$set$art(view, EnumArt.KEBAB);
        // a view reads and writes where it hangs through the game
        call(view, "readEntityFromNBT", tag);
        assertEquals(row.mcc$variant(), painting.getVariant().unwrapKey().orElseThrow().location());
        tag.setString("Motive", "Nobody's");
        call(view, "readEntityFromNBT", tag);
        assertEquals("minecraft:kebab", painting.getVariant().unwrapKey().orElseThrow().location().toString());
    }

    private static void call(EntityPainting painting, String method, NBTTagCompound tag) throws ReflectiveOperationException {
        var m = EntityPainting.class.getDeclaredMethod(method, NBTTagCompound.class);
        m.setAccessible(true);
        m.invoke(painting, tag);
    }

    @Test
    void theClientIsToldOfIt() throws ReflectiveOperationException {
        var variant = world.registryOrThrow(Registries.PAINTING_VARIANT).getHolder(row.mcc$variant()).orElseThrow();
        var wire = new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(), world,
                net.neoforged.neoforge.network.connection.ConnectionType.NEOFORGE);
        PaintingVariant.STREAM_CODEC.encode(wire, variant);
        assertEquals(variant.key(), PaintingVariant.STREAM_CODEC.decode(wire).unwrapKey().orElseThrow());
        assertFalse(wire.isReadable());
    }

    /** EntityPainting(World, BlockPos, EnumFacing) of 1.12.2 kept only the largest of the arts that fit. */
    @Test
    void theLargestOfThoseThatFit() throws ReflectiveOperationException {
        var largest = EntityPainting.class.getDeclaredMethod("mcc$largest", java.util.List.class);
        largest.setAccessible(true);
        var arts = new java.util.ArrayList<>(java.util.List.of(EnumArt.KEBAB, row, EnumArt.POOL, EnumArt.ALBAN));
        largest.invoke(null, arts);
        assertEquals(java.util.List.of(row), arts);
        arts = new java.util.ArrayList<>(java.util.List.of(EnumArt.KEBAB, EnumArt.POOL, EnumArt.WANDERER));
        largest.invoke(null, arts);
        assertEquals(java.util.List.of(EnumArt.POOL, EnumArt.WANDERER), arts);
    }
}
