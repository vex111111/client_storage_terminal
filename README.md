# Client Storage Terminal

A client-side Minecraft Fabric mod that turns a nearby crafting table into one unified storage terminal.

Right-click a crafting table to open a single screen that aggregates every nearby chest, barrel and shulker box. Take items out, put items in, defragment partial stacks, and jump to the vanilla crafting screen — without opening each container one by one.

No server-side installation required. The mod only uses vanilla container interactions, so it works on any server that allows normal chest access.

## Features

### Aggregated view
- Right-click a crafting table to open the terminal
- Automatically scans nearby chests (including double chests), barrels and shulker boxes
- Same item from different containers is merged into one entry with a total count
- Search box to filter items by name
- Mouse wheel to scroll the item grid
- Hover an item to see its tooltip and total count

### Take and deposit
- Terminal grid: left / right click to take 1, Shift + left click to take a whole stack
- Player inventory: left / right click to deposit 1, Shift + left click to deposit a whole stack
- Automatically picks a mergeable slot or an empty slot
- Status messages when an item is gone, the inventory is full, or containers have no room

### Defragment ("整理碎片")
One click merges partial stacks of the same item across the container group into full stacks, freeing up slots. Only items that actually have partial stacks are touched; your player inventory is left alone.

### Vanilla crafting table
A button at the top of the terminal switches straight to the vanilla crafting screen — no need to close the terminal and right-click the table again.

## Commands

| Command | Description |
|---|---|
| `/cst config` | Show current configuration |
| `/cst config radius <1-8>` | Horizontal scan radius (blocks) |
| `/cst config vertical <0-4>` | Vertical scan range (±blocks) |
| `/cst config timeout <5-1200>` | Read timeout (ticks) |
| `/cst config enabled true\|false` | Enable/disable right-click-to-open |
| `/cst config reset` | Restore defaults |

Configuration is stored locally in `config/client_storage_terminal.json`. Nothing is uploaded.

## Compatibility
- Client-side only — no server installation needed
- Works with chests (single and double), barrels and shulker boxes
- Uses vanilla container clicks; does not rely on any server mod
- The mod briefly opens each container while scanning; if a read times out it aborts automatically with a status message
- Built for Minecraft 1.21.x Fabric (fill in your exact supported versions here)

## Notes
- Due to vanilla click mechanics, taking and depositing work in units of 1 item or a whole stack
- Some server anti-cheats may be sensitive to rapidly opening and closing containers — test in a singleplayer world or on a trusted server first
- The defragment result depends on where empty slots are; you may need to click it more than once to fully converge

## Disclaimer & Server Use

This mod is a client-side convenience tool and is not affiliated with, endorsed by, or approved by any server or its administration.

- **Follow server rules first.** Many servers prohibit automation, macro-like behaviour, or third-party tools that interact with containers. Before using this mod on a server, confirm that it is allowed by the server's rules and/or ask an administrator.
- **Anti-cheat risk.** The mod opens and closes containers rapidly while scanning. Some server anti-cheats may flag this as suspicious behaviour and could kick, mute, or ban your account. Test in a singleplayer world or on a trusted test server first.
- **No guarantee of compatibility.** Server plugins, custom containers, inventory restrictions, and region/claim protections may break the mod or cause unexpected behaviour.
- **Use at your own risk.** The author provides this mod "as is" without warranty of any kind. The author is not responsible for any account penalties, bans, item loss, data loss, or other damages resulting from use of this mod.
- **You are responsible for your own actions.** If you are unsure whether a server permits this mod, do not use it there.

## License

MIT
# 客户端存储终端

纯客户端 Minecraft Fabric 模组：把附近的工作台变成一个统一的存储终端。

右键工作台即可打开统一界面，把附近所有箱子、木桶、潜影盒聚合到一起，直接取出、存入、整理碎片，还能一键切回原版合成界面，不用一个个开箱子。

服务端无需安装，仅使用原版容器交互，任何允许正常开箱的服务器都能用。

## 功能

- **聚合查看**：自动扫描附近的箱子（含大箱子）、木桶、潜影盒；同种物品合并显示总数；搜索框过滤；滚轮翻页；悬停查看详情
- **取出与存入**：终端格子左键/右键取 1 个，Shift+左键取一组；背包左键/右键存 1 个，Shift+左键存一组；自动找可合并槽位或空位；物品不存在、背包满、容器满时给出提示
- **整理碎片**：一键把容器群里的半堆同类物品合并成整组，腾出空位，不动玩家背包
- **原版工作台**：顶部按钮直接切回原版合成界面

## 命令

| 命令 | 说明 |
|---|---|
| `/cst config` | 查看配置 |
| `/cst config radius <1-8>` | 扫描半径 |
| `/cst config vertical <0-4>` | 垂直范围 |
| `/cst config timeout <5-1200>` | 读取超时 |
| `/cst config enabled true\|false` | 启用/禁用右键触发 |
| `/cst config reset` | 恢复默认 |

配置保存在本地 `config/client_storage_terminal.json`，不上传。

## 注意事项

- 受原版操作限制，取放以「1 个」或「整组」为单位
- 部分服务器反作弊可能对频繁开关容器敏感，建议先在单人存档测试
- 整理碎片的结果取决于空位分布，可能需多次点击才能完全收敛

## 免责声明与服务器使用说明

本模组是纯客户端便利工具，与任何服务器及其管理方均无关联，也未获得其认可或授权。

- **请优先遵守服务器规则。** 许多服务器禁止自动化、宏操作或与容器交互的第三方工具。在服务器上使用前，请确认服务器规则允许，或询问管理员。
- **反作弊风险。** 扫描时会快速开关容器，部分反作弊可能判定为异常行为，导致踢出、禁言或封禁。建议先在单人存档或可信任的测试服验证。
- **不保证兼容性。** 服务器插件、自定义容器、背包限制、领地保护等都可能使模组失效或产生意外行为。
- **使用风险自负。** 本模组按「现状」提供，不附带任何担保。因使用导致的账号处罚、封禁、物品丢失、数据损坏或其他损失，作者概不负责。
- **你对自身行为负责。** 不确定服务器是否允许时，请不要在该服务器使用。

## 许可证

MIT
