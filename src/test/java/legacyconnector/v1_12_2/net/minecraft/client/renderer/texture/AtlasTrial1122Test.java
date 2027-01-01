package legacyconnector.v1_12_2.net.minecraft.client.renderer.texture;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.client.resources.IResourceManager;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The game stitches the block atlas; the code a mod put into 1.12.2's loading of it runs on a trial, and its sprites stay. */
class AtlasTrial1122Test {
    /** Sprites of the mod's own. */
    private static final class Own extends TextureAtlasSprite {
        Own(String name) {
            super(name);
        }
    }

    private static final class Atlas extends TextureMap {
        boolean fails, uploaded, trying;

        Atlas() {
            super("textures");
        }

        @Override
        public void loadTextureAtlas(IResourceManager manager) {
            trying = mcc$trying();
            // what a mod's mixin does at the head: its sprite in the place of the one that is registered
            mapRegisteredSprites.put("trialtest:blocks/asked", new Own("trialtest:blocks/asked"));
            mapRegisteredSprites.put("trialtest:blocks/before", new Own("trialtest:blocks/before"));
            if (fails) throw new IllegalStateException("the mod's");
            super.loadTextureAtlas(manager);
        }

        @Override
        public void mcc$sheet(int width, int height) {
            uploaded = true;
        }

        @Override
        public void mcc$place(TextureAtlasSprite sprite) {
            uploaded = true;
        }
    }

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void whatTheModMadeStaysAndTheRestIsForgotten() {
        var map = new Atlas();
        var plain = new TextureAtlasSprite("trialtest:blocks/plain");
        map.mapRegisteredSprites.put("trialtest:blocks/before", new TextureAtlasSprite("trialtest:blocks/before"));
        map.mapRegisteredSprites.put("trialtest:blocks/plain", plain);
        map.mapUploadedSprites.put("trialtest:blocks/plain", plain);
        List<TextureAtlasSprite> made = map.mcc$trial(null, List.of("trialtest:blocks/asked", "trialtest:blocks/nobody"));
        assertTrue(map.trying);
        assertFalse(TextureMap.mcc$trying());
        assertEquals(2, made.size());
        assertTrue(made.stream().allMatch(s -> s instanceof Own));
        assertTrue(map.mapRegisteredSprites.get("trialtest:blocks/asked") instanceof Own);
        assertTrue(map.mapRegisteredSprites.get("trialtest:blocks/before") instanceof Own);
        assertSame(plain, map.mapRegisteredSprites.get("trialtest:blocks/plain"));
        assertNull(map.mapRegisteredSprites.get("trialtest:blocks/nobody"), "a name nobody changed");
        assertEquals(Map.of("trialtest:blocks/plain", plain), map.mapUploadedSprites);
        assertFalse(map.uploaded, "nothing goes to the graphics card");
    }

    @Test
    void aFailureLeavesTheMapAsItWas() {
        var map = new Atlas();
        map.fails = true;
        var before = new TextureAtlasSprite("trialtest:blocks/before");
        map.mapRegisteredSprites.put("trialtest:blocks/before", before);
        assertThrows(IllegalStateException.class, () -> map.mcc$trial(null, List.of("trialtest:blocks/asked")));
        assertFalse(TextureMap.mcc$trying());
        assertEquals(Map.of("trialtest:blocks/before", before), map.mapRegisteredSprites);
        assertNotNull(map.getMissingSprite());
    }
}
