# XiYingBagEffect — 背包物品药水效果插件

XiYing 服务器自研的 Minecraft 插件（Purpur/Paper 1.20+）：**背包里携带特定物品（护符）就持续获得药水效果**，物品拿走效果立即消失。

**作者：xxhh.**

市面上的插件只有"穿在身上生效"（如 CMI armoreffect），没有"放背包里就生效"的机制，所以自己写了一个。

## 原理

- 每 20 tick（1 秒，可配置）扫描所有在线玩家的背包（不含末影箱）
- 物品带 NBT 标记（默认 key `xiying_effect`）即视为护符，标记由 `/bagitem give` 自动生成，**玩家无法伪造**
- 有标记 → 按配置上对应药水效果并每秒刷新时长；物品拿走 → 对应效果立即移除（`remove-on-absence`，可关）
- 基岩版（Geyser）玩家同样生效，无需额外适配

## 命令与权限

| 命令 | 说明 | 权限 |
|---|---|---|
| `/bagitem give <玩家> <类型>` | 生成护符给玩家 | `bagEffect.admin`（默认 OP） |
| `/bagitem check <玩家>` | 调试：列出该玩家当前药水效果 | `bagEffect.admin` |
| `/bagitem reload` | 重载配置 | `bagEffect.admin` |

## 默认护符（config.yml 可自由增改）

| 类型 | 物品 | 效果 |
|---|---|---|
| `night_vision` | 绿宝石 | 夜视 I |
| `water_breathing` | 海晶碎片 | 水下呼吸 I |
| `speed` | 羽毛 | 速度 II |

护符的种类、材质、名字、Lore、效果与等级全部在 `config.yml` 的 `items` 段配置，改完 `/bagitem reload` 热生效。

> 注意：`settings.nbt-key` 不要随便改，改了已有护符会失效。

## 依赖

- **NBT-API**（item-nbt-api，softdepend）
- Java 17+

## 安装

把 `jars/BagEffect-1.0.0.jar` 放进服务器 `plugins/` 目录，重启即可。首次启动会生成默认 `config.yml`。

## 源码与构建

- 源码：`src/main/java/com/xiying/bageffect/BagEffect.java`（单文件）
- 编译：`javac --release 17`，classpath 需 spigot-api + NBT-API jar，打包时把 `src/main/resources` 一并放入
