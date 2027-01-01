// Written for this check in the style of KubeJS 6 for Minecraft 1.19.2
StartupEvents.registry('item', event => {
  event.create('lc_gear').displayName('Check Gear').maxStackSize(16)
})
StartupEvents.registry('block', event => {
  event.create('lc_casing').material('metal').displayName('Check Casing').hardness(3).resistance(6).requiresTool(true).tagBlock('minecraft:mineable/pickaxe')
})
