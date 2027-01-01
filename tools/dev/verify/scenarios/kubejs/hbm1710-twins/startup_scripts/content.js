// Blocks without an item, and items of their own under the same names: lc:twin is a plain item, lc:other is an item that places another block
StartupEvents.registry('block', event => {
  event.create('lc:twin').noItem()
  event.create('lc:other').noItem()
  event.create('lc:other_placed').noItem()
})
StartupEvents.registry('item', event => {
  const $BlockItem = Java.loadClass('net.minecraft.world.item.BlockItem')
  const $Properties = Java.loadClass('net.minecraft.world.item.Item$Properties')
  const $Registries = Java.loadClass('net.minecraft.core.registries.BuiltInRegistries')
  event.create('lc:twin')
  event.createCustom('lc:other', () => new $BlockItem($Registries.BLOCK.get('lc:other_placed'), new $Properties()))
})
