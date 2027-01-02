// Pictures of items as the layer draws them in a slot when a mod's own renderer leaves the slot to the game: two passes, tinted, enchanted; plain, mirrored
// and turned. Names no mod; drawn over whatever screen is open while ICONS.on is true.
var ICONS = (function () {
    var J = Java.type, B = J('net.minecraft.world.item.Items'), S = J('net.minecraft.world.item.ItemStack'), DC = J('net.minecraft.core.component.DataComponents'), AX = J('com.mojang.math.Axis');
    var renderer = null, stacks = null, me = { on: false, error: 'none', drawn: 0 };
    var make = function () {
        var potion = new S(B.POTION), egg = new S(B.CREEPER_SPAWN_EGG), cap = new S(B.LEATHER_HELMET), sword = new S(B.IRON_SWORD);
        potion.set(DC.POTION_CONTENTS, new (J('net.minecraft.world.item.alchemy.PotionContents'))(J('net.minecraft.world.item.alchemy.Potions').HEALING));
        cap.set(DC.DYED_COLOR, new (J('net.minecraft.world.item.component.DyedItemColor'))(0x3366CC, true)); sword.set(DC.ENCHANTMENT_GLINT_OVERRIDE, J('java.lang.Boolean').TRUE);
        return [new S(B.IRON_INGOT), potion, egg, cap, new S(B.CLOCK), sword];
    };
    J('net.neoforged.neoforge.common.NeoForge').EVENT_BUS.addListener(J('net.neoforged.neoforge.client.event.ScreenEvent$Render$Post').class, function (e) {
        if (!me.on) return;
        try {
            if (renderer == null) { renderer = new (J('org.kylebeep.legacyconnector.v1_7_10.client.LegacyItemRenderer'))(); stacks = make(); }
            var g = e.getGuiGraphics(), p = g.pose();
            g.fill(0, 0, 150, 120, 0xFF777777 | 0); g.flush();
            for (var row = 0; row < 4; row++) for (var i = 0; i < stacks.length; i++) {
                p.pushPose(); p.translate(16 + i * 24, 16 + row * 28, 150); p.scale(row == 1 ? -20 : 20, -20, 20);
                if (row == 2) p.mulPose(AX.ZP.rotationDegrees(30)); if (row == 3) p.mulPose(AX.YP.rotationDegrees(50));
                p.translate(-0.5, -0.5, -0.5);
                renderer.renderByItem(stacks[i], J('net.minecraft.world.item.ItemDisplayContext').GUI, p, g.bufferSource(), 0xF000F0, 0xA0000); g.flush(); p.popPose();
            }
            me.drawn++;
        } catch (x) { me.error = String(x); }
    });
    me.say = function () { return 'icons ' + (me.drawn > 0) + ' error ' + me.error; };
    return me;
})();
