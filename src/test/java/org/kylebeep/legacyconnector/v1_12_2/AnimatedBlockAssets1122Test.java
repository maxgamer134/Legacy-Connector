package org.kylebeep.legacyconnector.v1_12_2;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Supplier;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.block.properties.IProperty;
import legacyconnector.v1_12_2.net.minecraft.block.state.BlockStateContainer;
import legacyconnector.v1_12_2.net.minecraftforge.common.property.ExtendedBlockState;
import legacyconnector.v1_12_2.net.minecraftforge.common.property.IUnlistedProperty;
import legacyconnector.v1_12_2.net.minecraftforge.common.property.Properties;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The chunk's model of a block whose still part is empty: its renderer draws the rest, so the chunk must not. */
class AnimatedBlockAssets1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static class Still extends Block {
        Still() {
            super(Material.ROCK);
        }

        @Override
        public BlockStateContainer createBlockState() {
            return new BlockStateContainer(this, Properties.StaticProperty);
        }

        @Override
        public int getMetaFromState(legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state) {
            return 0;
        }
    }

    private static class Animated extends Still {
        @Override
        public BlockStateContainer createBlockState() {
            return new ExtendedBlockState(this, new IProperty<?>[] {Properties.StaticProperty}, new IUnlistedProperty<?>[] {Properties.AnimationProperty});
        }
    }

    @SuppressWarnings("unchecked")
    private static String blockstate(Block block, String name) throws Exception {
        var files = Assets1122.class.getDeclaredField("JSON_FILES");
        files.setAccessible(true);
        ((Map<String, Optional<JsonObject>>) files.get(null)).put("assets/modx/blockstates/" + name + ".json", Optional.of(JsonParser.parseString(
                "{'forge_marker':1,'defaults':{'model':'minecraft:stone'},'variants':{'static':{'true':{'model':'builtin/generated'},'false':{'model':'minecraft:stone'}}}}"
                        .replace('\'', '"')).getAsJsonObject()));
        Map<String, Supplier<byte[]>> out = new TreeMap<>();
        for (var m : Assets1122.class.getDeclaredMethods()) {
            if (!m.getName().equals("translate") || m.getParameterCount() != 4) continue;
            m.setAccessible(true);
            var stats = m.getParameterTypes()[3].getDeclaredConstructor();
            stats.setAccessible(true);
            m.invoke(null, block, ResourceLocation.fromNamespaceAndPath("modx", name), out, stats.newInstance());
        }
        return new String(out.get("assets/modx/blockstates/" + name + ".json").get(), StandardCharsets.UTF_8);
    }

    @Test
    void theStillPartOfAnAnimatedBlockStaysEmpty() throws Exception {
        String json = blockstate(new Animated(), "pillar");
        assertTrue(json.contains("builtin_empty"), json);
        assertFalse(json.contains("stone"), json);
    }

    @Test
    void anotherBlockIsDrawnByAStateThatHasAModel() throws Exception {
        String json = blockstate(new Still(), "door");
        assertTrue(json.contains("stone"), json);
        assertFalse(json.contains("builtin_empty"), json);
    }
}
