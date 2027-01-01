package org.kylebeep.legacyconnector.v1_12_2;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import legacyconnector.v1_12_2.net.minecraft.client.resources.IResource;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraftforge.client.model.obj.OBJModel;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** Textures of 1.12.2 models as Forge read them: a material without a map is white, an unknown one changes nothing, ":blocks/x" is the game's. */
class ObjTextures1122Test {
    @Test
    void aMaterialWithoutAMapIsWhite() {
        var overrides = new JsonObject();
        overrides.addProperty("named", "testmod:blocks/y");
        String mtl = ObjAssets1122.withTextures("newmtl steel\nmap_Kd testmod:blocks/steel\nnewmtl none\nKd 1 0 0\nnewmtl named\nnewmtl old\nmap_Ka testmod:blocks/old\n",
                "testmod", overrides);
        assertEquals("newmtl steel\nmap_Kd testmod:blocks/steel\nnewmtl none\nmap_Kd legacyconnector:forge_white\nKd 1 0 0\nnewmtl named\nmap_Kd #named\n"
                + "newmtl old\nmap_Kd testmod:blocks/old", mtl.strip());
        assertTrue(ObjAssets1122.TEXTURES.contains("minecraft:builtin/white"), "stitched");
    }

    private static IResource file(String name, String text) {
        return new IResource() {
            @Override
            public ResourceLocation getResourceLocation() {
                return new ResourceLocation(name);
            }

            @Override
            public java.io.InputStream getInputStream() {
                return new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8));
            }

            @Override
            public boolean hasMetadata() {
                return false;
            }

            @Override
            public String getResourcePackName() {
                return "test";
            }

            @Override
            public void close() {}
        };
    }

    @Test
    void anUnknownMaterialLeavesTheOneBefore() throws Exception {
        GameForTests.boot();
        var manager = (legacyconnector.v1_12_2.net.minecraft.client.resources.IResourceManager) java.lang.reflect.Proxy.newProxyInstance(
                getClass().getClassLoader(), new Class<?>[] {legacyconnector.v1_12_2.net.minecraft.client.resources.IResourceManager.class},
                (p, m, a) -> m.getName().equals("getResource") ? file("testmod:x.mtl", "newmtl steel\nmap_Kd testmod:blocks/steel\n") : null);
        var model = new OBJModel.Parser(file("testmod:models/x.obj",
                "mtllib x.mtl\nv 0 0 0\nv 1 0 0\nv 1 1 0\ng a\nusemtl steel\nf 1 2 3\ng b\nusemtl nobody\nf 1 2 3\n"), manager).parse();
        for (String group : new String[] {"a", "b"}) {
            for (var face : model.getMatLib().getGroups().get(group).getFaces()) assertEquals("steel", face.getMaterialName(), group);
        }
    }

    /** A material may name a picture of the game: it is written with the name it has today, the mod's own keep theirs. */
    @Test
    void theGamesOwnPicturesHaveTheirNamesOfToday() {
        GameForTests.boot();
        String mtl = ObjAssets1122.withTextures("newmtl bars\nmap_Kd minecraft:blocks/iron_bars\nnewmtl wood\nmap_Kd minecraft:blocks/planks_oak\n"
                + "newmtl own\nmap_Kd testmod:blocks/iron_bars\n", "testmod", new com.google.gson.JsonObject());
        assertTrue(mtl.contains("newmtl bars\nmap_Kd minecraft:block/iron_bars\n"), mtl);
        assertTrue(mtl.contains("newmtl wood\nmap_Kd minecraft:block/oak_planks\n"), mtl);
        assertTrue(mtl.contains("newmtl own\nmap_Kd testmod:blocks/iron_bars\n"), mtl);
        assertEquals("minecraft:item/bucket", ObjAssets1122.sprite("minecraft:items/bucket_empty", "testmod"));
        // the game had these only after 1.7.10
        assertEquals("minecraft:block/diorite", ObjAssets1122.sprite("minecraft:blocks/stone_diorite", "testmod"));
        assertEquals("minecraft:item/totem_of_undying", ObjAssets1122.sprite("minecraft:items/totem.png", "testmod"));
    }

    /** Every name of the table leads to the picture it stands for, for a model's material and for a mod that asks the atlas. */
    @Test
    void everyPictureOfTheOldGameIsFound() throws Exception {
        GameForTests.boot();
        var wrong = new java.util.ArrayList<String>();
        int seen = 0;
        try (var in = VanillaTextures1122.class.getResourceAsStream("/legacyconnector/resource/vanilla-texture-renames.tsv")) {
            for (String line : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\\R")) {
                String[] f = line.split("\t");
                if (line.startsWith("#") || f.length < 3) continue;
                seen++;
                String old = f[0] + "s/" + f[1], sprite = VanillaTextures1122.sprite(old);
                boolean found = VanillaTextures1122.class.getResource("/assets/minecraft/textures/" + sprite.substring(sprite.indexOf(':') + 1) + ".png") != null;
                if (!found && !sprite.startsWith("legacyconnector:")) wrong.add(old + " -> " + sprite);
                if (!org.kylebeep.legacyconnector.v1_12_2.client.Sprites1122.modernName("minecraft:" + old).toString().equals(sprite)) wrong.add("asked by name: " + old);
            }
        }
        assertTrue(seen > 400, "names read: " + seen);
        assertEquals(java.util.List.of(), wrong);
    }

    @Test
    void aNameWithoutADomainIsTheGames() {
        GameForTests.boot();
        assertEquals("minecraft:block/iron_block", Assets1122.lowerRef(":blocks/iron_block"));
        assertEquals("minecraft:block/iron_block", Assets1122.lowerRef("blocks/iron_block"));
        assertEquals("testmod:blocks/iron_block", Assets1122.lowerRef("testmod:blocks/iron_block"));
        for (String name : new String[] {":blocks/x", "a:blocks/x", "ab:blocks/x", "blocks/x"}) {
            assertEquals(new ResourceLocation(name).getNamespace(), UnitIds1122.domainOf(name), name);
        }
    }
}
