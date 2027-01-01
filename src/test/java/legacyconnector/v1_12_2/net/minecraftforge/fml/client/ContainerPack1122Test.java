package legacyconnector.v1_12_2.net.minecraftforge.fml.client;

import static org.junit.jupiter.api.Assertions.*;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import legacyconnector.v1_12_2.net.minecraft.client.resources.FolderResourcePack;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.DummyModContainer;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.Loader;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.ModContainer;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.ModMetadata;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.GameForTests;

/** FML made the pack of every mod from its container's {@code getCustomResourcePackClass()}, a coremod's container included. */
class ContainerPack1122Test {
    static File files;
    static int asked;

    public static class Fetched extends FolderResourcePack {
        public Fetched(ModContainer container) {
            super(files);
        }

        /** The place where such a pack fetches its files. */
        @Override
        public Set<String> getResourceDomains() {
            asked++;
            return super.getResourceDomains();
        }
    }

    static class Container extends DummyModContainer {
        private final Class<?> pack;

        Container(String id, Class<?> pack) {
            super(new ModMetadata());
            getMetadata().modId = id;
            this.pack = pack;
        }

        @Override
        public File getSource() {
            return files;
        }

        @Override
        public Class<?> getCustomResourcePackClass() {
            return pack;
        }
    }

    @BeforeAll
    static void game() {
        GameForTests.boot();
    }

    @Test
    void aContainersOwnPackIsMadeAndServes(@TempDir Path dir) throws Exception {
        Path texture = Files.createDirectories(dir.resolve("assets/fetched/textures")).resolve("a.png");
        Files.write(texture, new byte[] {1, 2, 3});
        Files.writeString(dir.resolve("pack.mcmeta"), "{\"pack\":{\"pack_format\":3,\"description\":\"\"}}");
        files = dir.toFile();
        Loader.mcc$addCoreModContainer(new Container("packowner", Fetched.class));
        Loader.mcc$addCoreModContainer(new Container("plainowner", null));
        FMLClientHandler.mcc$addModPacks();
        var pack = FMLClientHandler.instance().getResourcePackFor("packowner");
        assertInstanceOf(Fetched.class, pack);
        assertTrue(asked > 0, "asked for its domains before the mods' preInit");
        assertTrue(FMLClientHandler.mcc$isAddedPack(pack));
        assertTrue(pack.resourceExists(new ResourceLocation("fetched", "textures/a.png")));
        assertFalse(FMLClientHandler.mcc$isAddedPack(FMLClientHandler.instance().getResourcePackFor("plainowner")));
    }
}
