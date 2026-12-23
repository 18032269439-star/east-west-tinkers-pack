// 放置路径: kubejs/server_scripts/destiny_recipes.js
// 适用版本: Minecraft 1.20.1 Forge (KubeJS)
// 说明: 【洗髓丹】与【太初至宝】的合成配方（均带 Item.exists() 安全校验）

function canCraft(ids) {
  return ids.every(id => Item.exists(id))
}

ServerEvents.recipes(event => {
  // ---------------------------------------------------------------------------
  // 1. 洗髓丹 (中期可量产，但受脚本逻辑限制最高只能洗到【史诗】)
  //    配方: 奥术精华 + 精炼玉 + 紫水晶碎片 + 金粒
  // ---------------------------------------------------------------------------
  if (canCraft([
    'kubejs:marrow_wash_pill',
    'irons_spellbooks:arcane_essence',
    'iss_magicfromtheeast:refined_jade_ingot',
    'minecraft:amethyst_shard',
    'minecraft:gold_nugget'
  ])) {
    event.shaped('kubejs:marrow_wash_pill', [
      ' G ',
      'EJE',
      ' A '
    ], {
      G: 'minecraft:gold_nugget',
      E: 'irons_spellbooks:arcane_essence',
      J: 'iss_magicfromtheeast:refined_jade_ingot',
      A: 'minecraft:amethyst_shard'
    }).id('modpack:destiny/marrow_wash_pill')
  }

  // ---------------------------------------------------------------------------
  // 2. 太初至宝 (终局唯一晋升【极致】道具，强制集齐双阵营高阶素材 + 灾变终局 Boss 战利品)
  //    配方: 传奇墨水 + 灵魂结晶 + 焰钢锭 + 凋灵合金锭 + 下界之星
  //    (如果灾变物品ID有差异，请手持物品输入 /kubejs hand 核对修改)
  // ---------------------------------------------------------------------------
  if (canCraft([
    'kubejs:supreme_treasure',
    'irons_spellbooks:legendary_ink',
    'iss_magicfromtheeast:crystallized_soul',
    'cataclysm:ignitium_ingot',
    'cataclysm:witherite_ingot',
    'minecraft:nether_star',
    'irons_spellbooks:mithril_ingot' // 修正: 配方图案用到秘银锭，守卫原先漏检
  ])) {
    event.shaped('kubejs:supreme_treasure', [
      'ILI',
      'CSC',
      'WNW'
    ], {
      I: 'cataclysm:ignitium_ingot',
      L: 'irons_spellbooks:legendary_ink',
      C: 'iss_magicfromtheeast:crystallized_soul',
      S: 'minecraft:nether_star',
      W: 'cataclysm:witherite_ingot',
      N: 'irons_spellbooks:mithril_ingot'
    }).id('modpack:destiny/supreme_treasure')
  }

  console.info('[EastWest-Tinkers] destiny_recipes.js 加载完成')
})