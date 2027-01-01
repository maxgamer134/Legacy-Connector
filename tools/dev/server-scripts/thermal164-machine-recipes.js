// Thermal Expansion 3 (1.6.4) fills its machine recipe managers in loadComplete, which it hears only through FML's private container bus
// (FMLModContainer.eventBus). Prints one "TE164:" line per manager. Run: -PserverTickScript=<this file> -PserverTickScriptFrom=20 -PautostopTicks=100
if (typeof te164Done === "undefined") {
    te164Done = true;
    (function () {
        function say(s) { log.info("TE164: " + s); }
        var loader = java.lang.Thread.currentThread().getContextClassLoader();
        function manager(n) { return java.lang.Class.forName("thermalexpansion.util.crafting." + n + "Manager", true, loader); }
        var IS = Java.type("legacyconnector.v1_7_10.net.minecraft.item.ItemStack"), Blocks = Java.type("legacyconnector.v1_7_10.net.minecraft.init.Blocks");
        try { say("control: " + manager("Pulverizer").getName() + " is loaded"); } catch (e) { say("control FAILED " + e); return; }
        ["Furnace", "Pulverizer", "Sawmill", "Smelter", "Crucible"].forEach(function (n) {
            try { say(n + " recipes " + java.lang.reflect.Array.getLength(manager(n).getMethod("getRecipeList").invoke(null))); }
            catch (e) { say(n + " FAILED " + e); }
        });
        try { say("iron ore in the pulverizer: " + manager("Pulverizer").getMethod("recipeExists", IS.class).invoke(null, new IS(Blocks.iron_ore, 1, 0))); }
        catch (e) { say("iron ore FAILED " + e); }
    })();
}
