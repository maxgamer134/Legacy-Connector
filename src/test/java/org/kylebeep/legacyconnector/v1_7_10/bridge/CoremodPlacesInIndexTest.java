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

    /** 1.12.2 draws an armour piece twice, and turns the player at one of two calls: each place asks for its own ({@code @2} without {@code =} finds nothing). */
    @Test
    void theSecondOfTwoCallsIsAPlaceOfItsOwn() throws Exception {
        makeThemAll();
        Set<String> keys = CoremodSites.keysOfAllPlaces();
        for (String call : List.of("net/minecraft/client/renderer/entity/layers/LayerArmorBase.func_188361_a(Lnet/minecraft/entity/EntityLivingBase;FFFFFFF"
                + "Lnet/minecraft/inventory/EntityEquipmentSlot;)V#replace:func_78088_a(Lnet/minecraft/entity/Entity;FFFFFF)V",
                "net/minecraft/client/renderer/EntityRenderer.func_181560_a(FJ)V#replace:func_70082_c(FF)V",
                "net/minecraft/client/renderer/EntityRenderer.func_181560_a(FJ)V#after:fmul")) {
            CoremodHookIndex index = new CoremodHookIndex();
            index.add(call + "\tmod/Hooks\tfirst\t()V");
            index.add(call + "@2\tmod/Hooks\tsecond\t()V");
            assertEquals(List.of("first"), taken(index, keys, call), call);
            assertEquals(List.of("second"), taken(index, keys, call + "@2"), call);
        }
    }

    private static List<String> taken(CoremodHookIndex index, Set<String> keys, String site) {
        return index.take(keys.stream().filter(k -> k.equals(site) || k.equals("=" + site)).toArray(String[]::new), new java.util.HashSet<>())
                .stream().map(CoremodSites.Listed::name).toList();
    }
}
