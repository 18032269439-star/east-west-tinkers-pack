// 放置路径: kubejs/startup_scripts/qimen_items.js
// 适用版本: Minecraft 1.20.1 Forge (KubeJS 2001.6.5)
// 说明: 注册「风后奇门·定盘」道具（Gemini 生成，我方整合）。
// 右键消耗解锁永久能力，之后用技能轮盘释放（见 server_scripts/qimen_logic.js）。

StartupEvents.registry('item', event => {
  event.create('qimen_compass')
    .displayName('§6§l风后奇门·定盘')
    .texture('kubejs:item/qimen_compass')
    .maxStackSize(1)
    .glow(true)
})
