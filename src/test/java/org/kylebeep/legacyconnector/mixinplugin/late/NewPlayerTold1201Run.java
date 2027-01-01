package org.kylebeep.legacyconnector.mixinplugin.late;

import com.mojang.authlib.GameProfile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import legacyconnector.v1_20_1.net.minecraftforge.event.entity.player.PlayerEvent$LoadFromFile;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.storage.PlayerDataStorage;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime;

/** {@link NewPlayerTold1201MixinTest}'s process. Arguments: the file for the lines, an empty folder of players. */
public final class NewPlayerTold1201Run {
    static final UUID ID = new UUID(3, 5);

    private NewPlayerTold1201Run() {}

    public static void main(String[] args) {
        try {
            GameForTests.living();
            Path players = Path.of(args[1]);
            var storage = Allocated.of(PlayerDataStorage.class);
            Allocated.set(storage, PlayerDataStorage.class, "playerDir", players.toFile());
            Player player = new Player(BlocksLevel.of(Map.of()), BlockPos.ZERO, 0.0F, new GameProfile(ID, "Somebody")) {
                @Override
                public boolean isSpectator() {
                    return false;
                }

                @Override
                public boolean isCreative() {
                    return false;
                }
            };
            List<String> heard = new ArrayList<>(), lines = new ArrayList<>();
            Consumer<PlayerEvent$LoadFromFile> mod = e -> heard.add((e.getEntity() == player ? "the player" : "another") + ", "
                    + (players.toFile().equals(e.getPlayerDirectory()) ? "his folder" : "another folder") + ", " + e.getPlayerFile("mod").getName());
            NeoForge.EVENT_BUS.start();
            NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, PlayerEvent$LoadFromFile.class, mod);
            var active = Forge1201Runtime.class.getDeclaredField("active"); // what the start of the game sets when it finds such a mod
            active.setAccessible(true);
            for (boolean inPlace : new boolean[] {false, true}) {
                active.setBoolean(null, inPlace);
                heard.clear();
                if (storage.load(player).isPresent()) throw new AssertionError("the folder has a file for the player");
                lines.add((inPlace ? "mods" : "no mods") + " in place: " + heard);
            }
            Files.write(Path.of(args[0]), lines);
        } catch (Throwable t) {
            t.printStackTrace();
            System.exit(3);
        }
        System.exit(0);
    }
}
