PlayerEvents.loggedIn(event => {
  event.player.tell(Text.gold('welcome'))
  event.player.addTag('lc_logged_in')
})
BlockEvents.rightClicked('minecraft:gold_block', event => {
  if (event.hand != 'MAIN_HAND') return
  event.block.popItem(Item.of('minecraft:potion', '{Potion:"minecraft:strong_healing"}'))
  event.player.addTag('lc_clicked')
})
ServerEvents.blockLootTables(event => {
  event.addBlock('minecraft:hay_block', table => {
    table.addPool(pool => { pool.rolls = 1; pool.addItem('minecraft:diamond', 1, 3); pool.survivesExplosion() })
  })
  event.modifyBlock('minecraft:melon', table => { table.addPool(pool => { pool.addItem(LC_GEAR) }) })
  event.addSimpleBlock('minecraft:glass', 'minecraft:glass')
})
