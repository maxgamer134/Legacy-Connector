package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.loader.shim.ShimIndex;

/** The loader only carries a mixin's handler over to a place its index names: every place a mixin can mean has to be in it. */
class CoremodPlacesInIndexTest {
    /** Places between two instructions, which only coremods that patch bytecode have. */
    private static final java.util.regex.Pattern INSTRUCTION = java.util.regex.Pattern.compile("#(cancel-)?(after|before):(?!invoke|getfield|getstatic|field_|func_)");

    @BeforeAll
    static void game() {
        GameForTests.boot();
    }

    /** Every class of the layer that declares places (Coremod...) makes its own when it starts. */
    private static void makeThemAll() throws Exception {
        String one = CoremodSites.class.getName().replace('.', '/') + ".class", layer = "org/kylebeep/legacyconnector/";
        String at = CoremodSites.class.getClassLoader().getResource(one).toString();
        Path root = Path.of(java.net.URI.create(at.substring(0, at.length() - one.length())));
        List<String> names;
        try (var all = Files.walk(root.resolve(layer))) {
            names = all.map(p -> root.relativize(p).toString().replace('\\', '/')).filter(n -> n.endsWith(".class") && !n.contains("/mixin/"))
                    .filter(n -> n.substring(n.lastIndexOf('/') + 1).startsWith("Coremod")).sorted().toList();
        }
        for (String n : names) Class.forName(n.substring(0, n.length() - 6).replace('/', '.'));
    }

    @Test
    void theIndexNamesEveryPlaceAMixinCanMean() throws Exception {
        Set<String> places;
        try (var in = CoremodPlacesInIndexTest.class.getClassLoader().getResourceAsStream(ShimIndex.RESOURCE)) {
            ShimIndex index = ShimIndex.read(in);
            places = new java.util.HashSet<>(index.places());
            places.addAll(index.places1122());
        }
        makeThemAll();
        Set<String> keys = CoremodSites.keysOfAllPlaces();
        assertTrue(keys.contains("net/minecraft/client/renderer/EntityRenderer.func_78472_g(F)V#local:20"), "the places of both versions are made");
        List<String> absent = new ArrayList<>();
        int asked = 0;
        for (String key : keys) {
            String site = key.startsWith("=") ? key.substring(1) : key;
            if (site.startsWith("swapped:") || INSTRUCTION.matcher(site).find()) continue;
            asked++;
            if (!places.contains(site)) absent.add(site);
        }
        assertTrue(asked > 500, "asked " + asked);
        assertEquals(List.of(), absent);
    }

    /**
     * A 1.12.2 mixin on a class the layer has keeps its handlers there unless the index lists their place as 1.12.2's: Rechiseled's message to a player who joins stayed
     * on the layer's empty PlayerList.initializeConnectionToPlayer, because the place is declared beside 1.7.10's.
     */
    @Test
    void aPlaceWith1122ValuesIsListedAs1122s() throws Exception {
        Set<String> places;
        try (var in = CoremodPlacesInIndexTest.class.getClassLoader().getResourceAsStream(ShimIndex.RESOURCE)) {
            places = ShimIndex.read(in).places1122();
        }
        makeThemAll();
        Set<String> keys = CoremodSites.keysOfPlacesFor1122();
        for (String own : List.of("net/minecraft/util/FoodStats.func_75122_a(IF)V#tail", "net/minecraft/entity/EntityLivingBase.func_70691_i(F)V#head-variable",
                "net/minecraft/tileentity/TileEntityFurnace.func_145954_b(Lnet/minecraft/item/ItemStack;)Z#head-result",
                "net/minecraft/client/particle/ParticleManager.func_78873_a(Lnet/minecraft/client/particle/Particle;)V#head-cancel",
                "net/minecraft/server/management/PlayerList.initializeConnectionToPlayer(Lnet/minecraft/network/NetworkManager;Lnet/minecraft/entity/player/EntityPlayerMP;"
                        + "Lnet/minecraft/network/NetHandlerPlayServer;)V#before:new net/minecraft/network/play/server/SPacketHeldItemChange(I)V")) {
            assertTrue(keys.contains(own), own);
        }
        List<String> absent = new ArrayList<>();
        for (String key : keys) {
            String site = key.startsWith("=") ? key.substring(1) : key;
            if (!site.startsWith("swapped:") && !INSTRUCTION.matcher(site).find() && !places.contains(site)) absent.add(site);
        }
        assertEquals(List.of(), absent);
    }
}
