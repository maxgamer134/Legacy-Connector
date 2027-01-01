// The settings screen of a mod with several @Config classes (config-screen1122-classes): one button per class, as Forge 1.12.2's GuiConfig listed them.
(function () {
    var J = Java.type;
    return {
        list: function (mc, id) {
            var CM = J('legacyconnector.v1_12_2.net.minecraftforge.common.config.ConfigManager'), GC = J('legacyconnector.v1_12_2.net.minecraftforge.fml.client.config.GuiConfig');
            var classes = CM.getModConfigClasses(id), g = new GC(null, id, id), l = [], it = g.configElements.iterator();
            while (it.hasNext()) { var e = it.next(); l.push(e.getName() + (e.isProperty() ? ' (entry)' : ' (' + e.getChildElements().size() + ' inside)')); }
            return 'screen of ' + classes.length + ' classes: ' + l.join(', ');
        },
        open: function (mc, id) {
            var out = 'not open';
            mc.executeBlocking(function () {
                try {
                    var GC = J('legacyconnector.v1_12_2.net.minecraftforge.fml.client.config.GuiConfig');
                    J('legacyconnector.v1_12_2.net.minecraft.client.Minecraft').getMinecraft().displayGuiScreen(new GC(null, id, id));
                    out = mc.screen == null ? 'no screen' : 'open';
                } catch (e) { out = 'error ' + e; }
            });
            return out;
        }
    };
})()
