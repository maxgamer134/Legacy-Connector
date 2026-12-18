package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;

class ClientOnlyMods1201Test {
    private static final String CLIENT_ONLY = """
            modLoader="javafml"
            loaderVersion="[46,)"
            [[mods]] #mandatory
            modId="hidekeys" #mandatory
            version="1.0"
            [[dependencies.hidekeys]]
            modId="forge"
            mandatory=true
            side="CLIENT"
            [[dependencies.hidekeys]] #optional
            modId="minecraft"
            mandatory=true
            versionRange="[1.20,1.21)"
            side = "CLIENT"
            """;

    @Test
    void aModWhoseMinecraftDependencyIsClientSideIsClientOnly() {
        assertTrue(ClientOnlyMods1201.clientOnly(CLIENT_ONLY));
    }

    @Test
    void bothSidesOrNoSideIsNotClientOnly() {
        assertFalse(ClientOnlyMods1201.clientOnly(CLIENT_ONLY.replace("side = \"CLIENT\"", "side = \"BOTH\"")));
        assertFalse(ClientOnlyMods1201.clientOnly(CLIENT_ONLY.replace("side = \"CLIENT\"", "")));
        assertFalse(ClientOnlyMods1201.clientOnly("modLoader=\"javafml\"\n"));
        assertFalse(ClientOnlyMods1201.clientOnly(null));
    }

    @Test
    void aJarShippingDataPackContentIsNotClientOnly() {
        assertTrue(ClientOnlyMods1201.shipsServerData(List.of("assets/x/lang/en_us.json", "data/x/recipes/a.json")));
        assertTrue(ClientOnlyMods1201.shipsServerData(List.of("data/x/loot_tables/blocks/b.json")));
        assertFalse(ClientOnlyMods1201.shipsServerData(List.of("assets/x/lang/en_us.json", "pack.mcmeta", "META-INF/mods.toml")));
        assertFalse(ClientOnlyMods1201.shipsServerData(List.of("data/readme.json")));
    }

    @Test
    void everyModOfTheJarMustBeClientOnly() {
        String second = CLIENT_ONLY + """
                [[mods]]
                modId="server_part"
                [[dependencies.server_part]]
                modId="minecraft"
                side="BOTH"
                """;
        assertFalse(ClientOnlyMods1201.clientOnly(second));
    }

    @Test
    void modAndSubscriberAnnotationsAreLimitedToTheClientUnlessTheyNameSides() {
        ClassNode main = node("test/Main", new AnnotationNode("Lnet/neoforged/fml/common/Mod;"));
        main.visibleAnnotations.get(0).values = new ArrayList<>(List.of("value", "hidekeys"));
        AnnotationNode sided = new AnnotationNode("Lnet/neoforged/fml/common/EventBusSubscriber;");
        sided.values = new ArrayList<>(List.of("value", java.util.Collections.singletonList((Object) new String[] {"Lnet/neoforged/api/distmarker/Dist;", "DEDICATED_SERVER"})));
        ClassNode server = node("test/ServerEvents", sided);
        ClassNode events = node("test/Events", new AnnotationNode("Lnet/neoforged/fml/common/EventBusSubscriber;"));

        assertEquals(2, ClientOnlyMods1201.apply(List.of(main, server, events)));
        assertEquals("dist", main.visibleAnnotations.get(0).values.get(2));
        assertEquals("DEDICATED_SERVER", ((String[]) ((List<?>) sided.values.get(1)).get(0))[1]);
        assertEquals(2, sided.values.size());
        assertEquals("CLIENT", ((String[]) ((List<?>) events.visibleAnnotations.get(0).values.get(1)).get(0))[1]);
    }

    private static ClassNode node(String name, AnnotationNode a) {
        ClassNode n = new ClassNode();
        n.name = name;
        n.visibleAnnotations = new ArrayList<>(List.of(a));
        return n;
    }
}
