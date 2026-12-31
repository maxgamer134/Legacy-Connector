package org.kylebeep.legacyconnector;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.block.material.MapColor;
import legacyconnector.v1_12_2.net.minecraft.item.EnumDyeColor;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagFloat;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagList;
import legacyconnector.v1_12_2.net.minecraft.network.PacketBuffer;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.util.registry.RegistryNamespaced;
import legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent;
import org.junit.jupiter.api.Test;

/** Answers of 1.12.2 the check "original against ours" (docs/wiki/Development.md) found different in the shim. Values only. */
class OriginalValues1122Test {
    @Test
    void mapColoursOfDyes() {
        assertEquals(MapColor.SNOW, MapColor.getBlockColor(EnumDyeColor.WHITE));
        assertEquals(MapColor.BLACK, MapColor.getBlockColor(EnumDyeColor.BLACK));
    }

    @Test
    void namespaces() {
        assertEquals("minecraft:b", new ResourceLocation("a:b").toString());
        assertEquals("ab:c", new ResourceLocation("ab:c").toString());
    }

    @Test
    void aBoxIsWalkedXFirst() {
        List<String> walked = new ArrayList<>();
        for (BlockPos p : BlockPos.getAllInBox(new BlockPos(0, 0, 0), new BlockPos(1, 1, 1))) walked.add(p.getX() + "" + p.getY() + p.getZ());
        assertEquals(List.of("000", "100", "010", "110", "001", "101", "011", "111"), walked);
    }

    @Test
    void aTagInAPacketIsATagFile() throws Exception {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("a", 5);
        PacketBuffer buffer = new PacketBuffer(Unpooled.buffer());
        buffer.writeCompoundTag(tag);
        assertEquals(10, buffer.getByte(0));
        assertEquals(0, buffer.getShort(1)); // an empty name
        assertEquals(tag, buffer.readCompoundTag());
        assertEquals(0, buffer.readableBytes());
        buffer.writeCompoundTag(null);
        assertNull(buffer.readCompoundTag());
    }

    @Test
    void aListOfFloatsHasNoDoubles() {
        NBTTagList list = new NBTTagList();
        list.appendTag(new NBTTagFloat(1.5F));
        assertEquals(0.0, list.getDoubleAt(0));
        assertEquals(1.5F, list.getFloatAt(0));
    }

    @Test
    void textThatIsNoJsonIsRefused() {
        assertThrows(com.google.gson.JsonSyntaxException.class, () -> ITextComponent.Serializer.jsonToComponent("Some Mod:Big Thing"));
        assertNull(ITextComponent.Serializer.jsonToComponent(" "));
        assertEquals("x", ITextComponent.Serializer.jsonToComponent("{\"text\":\"x\"}").getUnformattedText());
    }

    @Test
    void aRegistryIsWalkedByNumber() {
        RegistryNamespaced<String, String> registry = new RegistryNamespaced<>();
        registry.register(6, "b", "second");
        registry.register(3, "a", "first");
        List<String> all = new ArrayList<>();
        registry.iterator().forEachRemaining(all::add);
        assertEquals(List.of("first", "second"), all);
    }

    @Test
    void mapColoursAreRedFirst() {
        var sand = legacyconnector.v1_12_2.net.minecraft.block.material.MapColor.SAND;
        assertEquals(-2766452, sand.getMapColor(64)); // beyond the four shades: the second one
        assertEquals(sand.getMapColor(1), sand.getMapColor(64));
        assertEquals(0xFF000000 | sand.colorValue, sand.getMapColor(2));
    }

    /** Terrain mods read these by reflection. */
    @Test
    void theNoiseTablesHaveTheirOldNames() throws Exception {
        var octaves = legacyconnector.v1_12_2.net.minecraft.world.gen.NoiseGeneratorOctaves.class.getDeclaredField("generatorCollection");
        octaves.setAccessible(true);
        var made = (Object[]) octaves.get(new legacyconnector.v1_12_2.net.minecraft.world.gen.NoiseGeneratorOctaves(new java.util.Random(1), 4));
        assertEquals(4, made.length);
        for (String name : List.of("GRAD_X", "GRAD_Y", "GRAD_Z", "GRAD_2X", "GRAD_2Z")) {
            var table = legacyconnector.v1_12_2.net.minecraft.world.gen.NoiseGeneratorImproved.class.getDeclaredField(name);
            table.setAccessible(true);
            assertEquals(16, ((double[]) table.get(null)).length, name);
        }
    }
}
