package legacyconnector.v1_12_2.net.minecraft.client.audio;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.ByteArrayInputStream;
import java.lang.reflect.Proxy;
import java.net.URL;
import legacyconnector.v1_12_2.net.minecraft.client.resources.IReloadableResourceManager;
import legacyconnector.v1_12_2.net.minecraft.client.resources.IResource;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** 1.12.2's sound addresses: {@code mcsounddomain:<namespace>:<path>}, opened through the resource manager. */
class SoundUrl1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void aSoundsAddressNamesItsNamespaceAndPath() throws Exception {
        var method = SoundManager.class.getDeclaredMethod("getURLForSoundResource", ResourceLocation.class);
        method.setAccessible(true);
        URL url = (URL) method.invoke(null, new ResourceLocation("some_namespace", "sounds/a/b.ogg"));
        assertEquals("mcsounddomain", url.getProtocol());
        assertEquals("mcsounddomain:some_namespace:sounds/a/b.ogg", url.toString());
    }

    /** 1.12: the address opens as resourceManager.getResource(location).getInputStream(). */
    @Test
    void openingTheAddressReadsThatResource() throws Exception {
        var client = legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft();
        var field = legacyconnector.v1_12_2.net.minecraft.client.Minecraft.class.getDeclaredField("resourceManager");
        field.setAccessible(true);
        Object before = field.get(client);
        var location = new ResourceLocation("some_namespace", "sounds/a/b.ogg");
        var asked = new java.util.ArrayList<Object>();
        var resource = (IResource) Proxy.newProxyInstance(IResource.class.getClassLoader(), new Class<?>[] {IResource.class},
                (proxy, method, args) -> method.getName().equals("getInputStream") ? new ByteArrayInputStream(new byte[] {4, 2, 7}) : null);
        var manager = Proxy.newProxyInstance(IReloadableResourceManager.class.getClassLoader(), new Class<?>[] {IReloadableResourceManager.class},
                (proxy, method, args) -> {
                    if (!method.getName().equals("getResource")) return null;
                    asked.add(args[0]);
                    return resource;
                });
        Allocated.set(client, legacyconnector.v1_12_2.net.minecraft.client.Minecraft.class, "resourceManager", manager);
        try {
            var method = SoundManager.class.getDeclaredMethod("getURLForSoundResource", ResourceLocation.class);
            method.setAccessible(true);
            URL url = (URL) method.invoke(null, location);
            try (var in = url.openStream()) {
                assertArrayEquals(new byte[] {4, 2, 7}, in.readAllBytes());
            }
            assertEquals(java.util.List.of(location), asked);
        } finally {
            Allocated.set(client, legacyconnector.v1_12_2.net.minecraft.client.Minecraft.class, "resourceManager", before);
        }
    }
}
