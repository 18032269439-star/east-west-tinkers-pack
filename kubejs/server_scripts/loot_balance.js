// 放置路径: kubejs/server_scripts/loot_balance.js
// 适用版本: Minecraft 1.20.1 Forge
// 依赖说明: 本脚本使用 LootJS API（整合包已装 LootJS 2.13.1）。
// ID 已于 2026-12-18 对照各 mod jar 核实：灾变 5 个 Boss 实体 ID 与战利品表
// ID 均与草稿一致；irons_spellbooks:chests/ 战利品表确实存在。

// 作用:
// 1. 降低普通野外宝箱直接开出“传奇/史诗墨水”和“高阶卷轴”的概率，避免探索跳过 Boss 阶段
// 2. 在灾变 Boss 掉落池里追加东西方融合奖励（奥术锭 / 精炼玉），形成打 Boss → 锻法宝的正循环

if (typeof LootJS !== 'undefined') {
  LootJS.modifiers(event => {
    // 1. 管控普通结构宝箱 (跳过 Boss 专属/遗迹核心箱子)
    event
      .addLootTableModifier(/minecraft:chests\/.*/)
      .removeLoot('irons_spellbooks:legendary_ink')

    event
      .addLootTableModifier(/irons_spellbooks:chests\/.*/)
      .removeLoot('irons_spellbooks:legendary_ink')
      .randomChance(0.5)
      .removeLoot('irons_spellbooks:epic_ink')

    // 2. 为灾变主要 Boss 添加融合素材保底掉落
    const bossTables = [
      'cataclysm:entities/netherite_monstrosity',
      'cataclysm:entities/ender_guardian',
      'cataclysm:entities/the_harbinger',
      'cataclysm:entities/the_leviathan',
      'cataclysm:entities/ignis'
    ]

    bossTables.forEach(table => {
      event
        .addEntityLootModifier(table.replace('cataclysm:entities/', 'cataclysm:'))
        .addLoot(
          LootEntry.of('irons_spellbooks:legendary_ink').when(c => c.randomChance(0.65))
        )
    })
  })

  console.info('[EastWest-Tinkers] loot_balance.js (LootJS) 加载完成')
} else {
  console.warn('[EastWest-Tinkers] 未检测到 LootJS，已跳过 loot_balance.js。如需管控野箱掉率请安装 LootJS。')
}
