package legacyconnector.v1_7_10.net.minecraft.command;

import legacyconnector.v1_7_10.net.minecraft.command.server.ServerCommandDelegate;

/** {@code /gamerule}: run by the modern command of the same name. */
public class CommandGameRule extends ServerCommandDelegate {
    public CommandGameRule() {
        super("gamerule", 2);
    }

    /** The rules of 1.7.10 mods for the game's command. */
    public static final class Mcc$Table implements org.kylebeep.legacyconnector.core.commands.OldGameRules.Table {
        private static legacyconnector.v1_7_10.net.minecraft.world.GameRules rules(net.minecraft.server.MinecraftServer server) {
            return legacyconnector.v1_7_10.net.minecraft.world.GameRules.mcc$of(server.overworld());
        }

        @Override
        public java.util.Collection<String> names(net.minecraft.server.MinecraftServer server) {
            return java.util.List.of(rules(server).getRules());
        }

        @Override
        public String get(net.minecraft.server.MinecraftServer server, String name) {
            return rules(server).getGameRuleStringValue(name);
        }

        @Override
        public int number(net.minecraft.server.MinecraftServer server, String name) {
            String value = get(server, name);
            try {
                return Integer.parseInt(value);
            } catch (NumberFormatException e) {
                return Boolean.parseBoolean(value) ? 1 : 0;
            }
        }

        @Override
        public void set(net.minecraft.server.MinecraftServer server, String name, String value) {
            rules(server).setOrCreateGameRule(name, value);
        }
    }
}
