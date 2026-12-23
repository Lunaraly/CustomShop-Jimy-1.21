# CustomShop 2.1.0 命令速查表

> 适用版本：CustomShop 2.1.0（Paper / Spigot 1.21 ~ 26.4.x，硬依赖 Vault，软依赖 PlayerPoints / PlaceholderAPI / ItemsAdder）
>
> 主命令：`/cshop`（无别名）。本文档按源码 `CustomShop.java` 的实际行为整理。

## 一、命令总览

| 命令 | 说明 | 权限 | 执行者 |
| --- | --- | --- | --- |
| `/cshop` | 显示帮助（按权限显示玩家/管理员命令） | 无 | 玩家 / 控制台 |
| `/cshop open <商店名>` | 打开指定商店 | `customshop.open.<商店名>` | 玩家 |
| `/cshop open <商店名> <玩家名>` | 为指定在线玩家打开商店（目标仍需有该商店权限） | `customshop.admin` | 玩家（管理员）/ 控制台 |
| `/cshop costs` | 查看自己拥有的全部自定义货币 | 无 | 玩家 |
| `/cshop reload` | 重载 `config.yml` 与 `shops.yml` | `customshop.admin` | 玩家（管理员）/ 控制台 |
| `/cshop list` | 列出当前所有商店 | `customshop.admin` | 玩家（管理员）/ 控制台 |
| `/cshop edit <商店名>` | 打开商店编辑界面 | `customshop.admin` | 玩家（管理员） |
| `/cshop refresh <商店名>` | 刷新商店（重置每日限购/随机时段） | `customshop.admin` | 玩家（管理员）/ 控制台 |
| `/cshop create <商店名> <行数1-6>` | 创建新商店 | `customshop.admin` | 玩家（管理员）/ 控制台 |
| `/cshop delete <商店名>` | 删除商店并关闭相关界面 | `customshop.admin` | 玩家（管理员）/ 控制台 |
| `/cshop cost list` | 查看所有自定义货币 | `customshop.admin` | 玩家（管理员）/ 控制台 |
| `/cshop cost create <货币id> <显示名>` | 创建自定义货币 | `customshop.admin` | 玩家（管理员）/ 控制台 |
| `/cshop cost rename <货币id> <显示名>` | 修改货币显示名 | `customshop.admin` | 玩家（管理员）/ 控制台 |
| `/cshop cost delete <货币id> <true/false>` | 删除货币（`true` 同时清空玩家余额） | `customshop.admin` | 玩家（管理员）/ 控制台 |
| `/cshop cost clear <货币id>` | 清空所有玩家的该货币余额 | `customshop.admin` | 玩家（管理员）/ 控制台 |
| `/cshop givecost <玩家名> <货币id> <数量>` | 给予玩家自定义货币 | `customshop.admin` | 玩家（管理员）/ 控制台 |
| `/cshop takecost <玩家名> <货币id> <数量>` | 扣除玩家自定义货币 | `customshop.admin` | 玩家（管理员）/ 控制台 |
| `/cshop giveia <玩家名> <命名空间:物品id> [数量]` | 给予 ItemsAdder 物品（数量 1-2304，默认 1） | `customshop.admin` | 玩家（管理员）/ 控制台 |
| `/cshop upload shops\|playerdata` | 上传本地数据到 MySQL（玩家需 30 秒内二次确认） | `customshop.admin` | 玩家（管理员）/ 控制台 |

> 控制台没有权限判断，可直接执行所有管理员命令；`edit` 与 `costs` 必须由玩家执行；`open <商店名>` 单参数形式只能由玩家执行。

## 二、玩家命令

```text
/cshop                    显示帮助
/cshop open <商店名>       打开商店（需要 customshop.open.<商店名> 权限）
/cshop costs              查看自己的自定义货币余额
```

- 打开商店时会先检查 `customshop.open.<商店名>`，无权限提示 `Lang.NoPermission`（`<perm>` 替换为对应节点）。
- 商店名支持颜色代码（`&` / `&#RRGGBB`），但权限节点按原始商店名拼接。

## 三、管理员命令

### 商店管理

```text
/cshop create <商店名> <行数1-6>   创建一个空商店（名称不能包含 "."，行数超出 1-6 提示 LineNull）
/cshop edit <商店名>               打开编辑界面（仅玩家）
/cshop list                        列出所有商店
/cshop refresh <商店名>            刷新商店
/cshop delete <商店名>             删除商店
/cshop reload                      重载配置与商店数据
```

- 创建/删除/修改会立即保存（本地写 `shops.yml`，MySQL 模式异步写库）。
- 删除或重载时，正在查看该商店的玩家会被关闭界面并收到提示。
- `/cshop open <商店名> <玩家名>` 只是代替玩家发起打开，目标玩家仍需拥有 `customshop.open.<商店名>` 权限，否则会提示无权限。
- `/cshop refresh` 与打开商店共用跨天刷新逻辑：只有跨天（或首次记录）时才重置 `s~daylimit` 剩余数量并重新生成 `s~randomtime` 时段，同一天内执行不会额外重置。

### 货币管理

```text
/cshop cost list                       查看所有货币
/cshop cost create <货币id> <显示名>    创建货币
/cshop cost rename <货币id> <显示名>    修改显示名
/cshop cost delete <货币id> <true|false> 删除货币（true 清空玩家余额，false 保留）
/cshop cost clear <货币id>             清空所有玩家的该货币余额
/cshop costs                           玩家查看自己的余额
```

### 货币增减

```text
/cshop givecost <玩家名> <货币id> <数量>
/cshop takecost <玩家名> <货币id> <数量>
```

- 数量必须是正整数（≤0 会被拒绝）。
- 按玩家名记录，离线玩家也会写入；扣除数量大于余额时按余额扣到 0（不会变成负数）。
- 本地模式的结果提示返回给命令执行者；MySQL 模式的结果提示发送给目标玩家（目标需在线才能看到）。

### ItemsAdder 物品

```text
/cshop giveia <玩家名> <命名空间:物品id> [数量]
```

- 示例：`/cshop giveia Steve test:ruby 64`、`/cshop giveia @s test:ruby`。
- 目标必须在线；玩家给自己发放时可用 `@s` 或自己的名字。
- 数量范围 1-2304，超过单组上限会自动拆分堆叠；背包满时掉落在地上。
- 未安装 ItemsAdder 或物品 id 不存在时会给出提示。

### MySQL 上传

```text
/cshop upload shops       上传本地商店与货币定义到数据库
/cshop upload playerdata  上传本地玩家货币数据到数据库
```

- 仅在 `MySQL: true` 且连接可用时生效，否则提示「当前没有开启数据库功能」。
- 玩家执行时需要 30 秒内再次输入相同命令确认；控制台直接执行。
- 上传为异步单事务批量写入，失败会回滚并提示查看控制台日志。

## 四、TAB 补全

| 输入 | 补全内容 |
| --- | --- |
| `/cshop <TAB>` | `open`、`costs`；管理员额外有 `reload`、`list`、`edit`、`refresh`、`create`、`delete`、`givecost`、`takecost`、`giveia`、`upload`、`cost` |
| `/cshop open <TAB>` | 管理员：所有商店名；普通玩家：自己有权限打开的商店名 |
| `/cshop edit/refresh/delete <TAB>` | 商店名（仅管理员） |
| `/cshop cost <TAB>` | `list`、`create`、`rename`、`delete`、`clear` |
| `/cshop cost rename/delete/clear <TAB>` | 已有货币 id |
| `/cshop givecost/takecost <TAB>` | 在线玩家名 |
| `/cshop givecost/takecost <玩家> <TAB>` | 已有货币 id |
| `/cshop giveia <TAB>` | 在线玩家名 |
| `/cshop upload <TAB>` | `shops`、`playerdata` |
| `/cshop create <商店> <TAB>` | `1` ~ `6` |

> MySQL 模式下为避免主线程查库，商店名补全返回空；`giveia` 的物品 id 不做补全。

## 五、界面操作

### 商店界面

- **点击商品**即可购买（代码不区分左键/右键），每次点击有约 0.3 秒冷却，连点提示 `NoClick`。
- 购买流程：先校验所有 `b~` 条件与库存（`s~limit` / `s~daylimit` 剩余为 0 直接提示无库存且不扣任何条件），全部满足后扣除条件、发放商品、执行 `s~` 效果。
- 商品 Lore 显示时由插件格式化：保留物品原有材质、模型数据、PDC 和普通 Lore，把 `b~` 转为条件行、`m~` 转为描述、`s~limit` / `s~daylimit` 转为库存行；普通 Lore 中的 `<player>` 会替换为 `Lang.PlayerString`。
- 不满足条件时提示 `NoNeed`；背包满时多余物品掉落在地上并提示 `MaxItem`。

### 编辑界面

- 用 `/cshop edit <商店名>` 打开，界面大小为商店行数 × 9。
- 把写好规则 Lore 的物品放入/取出，**关闭界面时保存**（服务器关闭时也会自动保存仍打开的编辑界面）。
- 编辑界面禁止 SHIFT 点击、数字键、F 键交换副手、双击收集；带有 `b~` 前缀 Lore 的物品不能放入编辑界面（提示 `NoShopItem`）。
- 关闭后物品的 Lore 规则会被解析为商店商品，再次打开编辑时保留原始规则 Lore。

## 六、商品 Lore 规则

规则必须写在物品 Lore 的**行首**，严格以 `b~`、`m~`、`s~` 开头（普通描述文本不受影响）。

### 购买条件 `b~`

| 格式 | 含义 |
| --- | --- |
| `b~eco~<数量>` | 需要游戏币（Vault） |
| `b~point~<数量>` | 需要点券（PlayerPoints） |
| `b~item~<显示名>~<数量>` | 需要指定显示名的物品（自动排除 ItemsAdder 自定义物品） |
| `b~ia~<命名空间:物品id>~<数量>` | 需要指定 ItemsAdder 物品（按 PDC/IA id 匹配） |
| `b~id~<材质或旧数字ID>~<data>~<数量>` | 需要指定原版材质（自动排除 ItemsAdder 自定义物品）；第三段写成 `命名空间:物品id` 时按 ItemsAdder 物品处理 |
| `b~cost~<货币id>~<数量>` | 需要自定义货币 |
| `b~perm~<权限节点>` | 需要拥有指定权限 |
| `b~none` | 无条件 |

### 商品描述 `m~`

```text
m~这里是商品描述文本
```

### 效果与限制 `s~`

| 格式 | 含义 |
| --- | --- |
| `s~limit~<数量>` | 总库存，每次购买 -1，为 0 时售罄 |
| `s~daylimit~<日期>~<剩余>~<上限>` | 每日限购，跨天刷新时恢复为上限；第 3 段为日期标识（不参与判断），手写可直接用 `s~daylimit~0~5~5` |
| `s~close` | 购买后关闭商店界面 |
| `s~open~<商店名>` | 购买后打开另一个商店（同样校验 `customshop.open.<商店名>`） |
| `s~cmd~p~<命令>` | 以玩家身份执行命令，`<player>` 替换为玩家名 |
| `s~cmd~c~<命令>` | 以控制台身份执行命令，`<player>` 替换为玩家名 |
| `s~take` | 只消耗条件，不发放商品 |
| `s~daytime~<HH.mm>~<HH.mm>` | 仅在指定时间段内展示该商品，时间段外隐藏 |
| `s~randomtime~<时长HH.mm>~<开始>~<结束>` | 每日刷新时生成随机时间段展示（后两段由插件生成） |

> 条件可以写多行，必须全部满足才能购买。`s~cmd` 的命令里不要带开头的 `/`。

## 七、ItemsAdder 相关

- **商品**：在编辑界面直接放入 ItemsAdder 自定义物品即可，PDC 与自定义数据会随 Paper 字节序列化完整保存与发放。
- **条件**：`b~ia~<命名空间:物品id>~<数量>`，或 `b~id~<命名空间:物品id>~<data>~<数量>`。
- **货币兑换**：在 `config.yml` 配置：

  ```yaml
  ItemsAdder:
    CostItems:
      'test:token': merits
  ```

  玩家主手右键该物品时触发：按物品 Lore 中的 `x数量`（支持 `x` / `X` / `×`，如 `x5`）发放对应货币并消耗 1 个物品；Lore 没有数量标记时按 1 计算。
- **显示文本**：`Lang.IaString` 控制条件行的显示格式（旧配置缺失时自动使用默认值）。
- 需要 Paper 服务端才能完整保留 ItemsAdder 物品的 PDC/组件；Spigot 回退序列化可能丢失 PDC。
- 旧版 ProtocolLib 格式保存的物品串无法反序列化，升级后需重新放入物品。

## 八、配置、占位符与 API

### 关键配置项（`config.yml`）

| 配置项 | 作用 |
| --- | --- |
| `MySQL` / `MySQLHost` / `MySQLPort` / `MySQLUsername` / `MySQLPassword` / `MySQLDatabase` | MySQL 连接设置；`MySQL: false` 时使用本地 YAML |
| `Costs` | 自定义货币定义：`<货币id>: <显示名>` |
| `Lang` | 全部提示文本，支持颜色代码与 `&#RRGGBB` |
| `ItemsAdder.CostItems` | ItemsAdder 物品兑换自定义货币的映射 |

### PlaceholderAPI 占位符

```text
%cshop_cost_<货币id>_name%   货币显示名
%cshop_cost_<货币id>_bal%    玩家余额（MySQL 模式读内存缓存，每 15 秒刷新）
```

### 公开 API（`CustomShopAPI`）

```text
giveCost / takeCost / delCost / checkCost
createCost / renameCost / deleteCost / clearCost
getCostName / getCostId
```

## 九、快速上手示例

```text
# 1. 创建 3 行商店
/cshop create example 3

# 2. 打开编辑界面，放入已写好 Lore 的商品
/cshop edit example

# 3. 商品 Lore 示例（在物品编辑器里写入后再放入编辑界面）
b~eco~100
b~ia~test:ruby~2
m~用 100 金币和 2 个 Ruby 兑换钻石
s~limit~10
s~daylimit~20260101~5~5
s~cmd~p~say <player> 购买了钻石

# 4. 给玩家打开商店的权限，然后打开
#    权限插件执行: lp user Steve permission set customshop.open.example true
/cshop open example

# 5. 给玩家发放 ItemsAdder 物品
/cshop giveia Steve test:ruby 16
```

## 十、常见问题

| 现象 | 排查 |
| --- | --- |
| 控制台执行 `/cshop open example` 提示使用三参数 | 控制台需写成 `/cshop open <商店名> <玩家名>` |
| 玩家打开商店提示无权限 | 授予 `customshop.open.<商店名>`，或直接授予 `customshop.open.*` |
| 编辑界面放不进物品 | 物品 Lore 含 `b~` 前缀行会被拦截；去掉或改用普通物品重新添加 |
| 商品显示但没有库存行 | 未写 `s~limit` / `s~daylimit` 表示不限购 |
| 每日限购不重置 | 需跨天后打开商店或执行 `/cshop refresh <商店名>` |
| `/cshop upload` 提示未开启数据库 | 检查 `config.yml` 的 `MySQL: true` 与连接配置 |
| 升级后旧商品打不开/显示异常 | 旧 ProtocolLib 物品串不兼容，用 `/cshop edit` 重新放入物品 |
| `giveia` 提示未找到物品 | 确认 ItemsAdder 已加载且 id 为 `命名空间:物品id` 格式 |
| 商店名无法创建 | 名称不能包含 `.`，行数需为 1-6 |
