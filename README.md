# CustomShop 2.1.0（Minecraft 1.21 ~ 26.4.x 适配版）

原始项目：https://github.com/JimySpirits/CustomShop （作者 Jimy_Spirits）

本工程在保持原有玩法与配置文件结构的前提下，将插件适配到 Paper/Spigot 1.21、1.21.x 以及 Paper 26.4.x（当前最新版本），并修复了原版中的若干缺陷。

## 一、运行环境

| 项目 | 要求 |
| --- | --- |
| 服务端 | Paper / Spigot 1.21 及以上（已在 Paper 1.21.1 build 133 与 Paper 26.4.1 build 84 实测） |
| Java | 1.21.x 需要 Java 21；Paper 26.x 需要服务端自身要求的 Java 25 |
| 编译 | JDK 21（`mvn package`，`--release 21`） |
| 硬依赖 | Vault（经济插件） |
| 软依赖 | PlayerPoints（点券，可选）、PlaceholderAPI（可选）、ItemsAdder（自定义物品，可选） |

已移除对 **ProtocolLib** 的依赖（原版用其序列化物品，1.21+ 已不兼容），也不再在编译期依赖 PlayerPoints 的 jar，改为反射调用。

## 二、适配与改动要点

1. **物品序列化重写（去掉 ProtocolLib）**
   - 优先使用 Paper 的 `ItemStack.serializeAsBytes()/deserializeBytes()`，写入 `shops.yml` 时带 `p1:` 前缀；
   - 非 Paper 环境回退到 `BukkitObjectOutputStream/InputStream`，带 `b1:` 前缀；
   - 内容均为 Base64。**旧的 ProtocolLib 格式物品串无法反序列化**，升级后请重新编辑/配置商店物品。
2. **GUI 识别不再依赖标题**
   - 使用自定义 `InventoryHolder`（`CSShopHolder`，类型 `SHOP` / `EDIT`）区分界面，移除 `[E]` 标题判断与 `cancelSet`，多人同时开店/编辑互不干扰；
   - 编辑界面禁止 SHIFT 和数字键放入物品，并拦截带 `b~` 条件的物品被误放入。
3. **颜色与旧材质兼容**
   - 自带 `CSColor`，不再使用已移除的 `ChatColor` 枚举写法；
   - 物品条件中的旧版数字 ID（如 `id~264~...`）通过 `legacy-material-ids.txt` 映射到现代 `Material`，并支持 `LEGACY_` 兜底。
4. **PlayerPoints 反射挂钩**
   - 同时兼容 PlayerPoints 3.x 与旧 2.x 的 API 形式（`getAPI()` / `look(UUID)` / `take(UUID,int)` / `give(UUID,int)`），未安装或调用失败只记录警告，不影响插件启动。
5. **Vault 经济**
   - 所有扣款/加款均检查 `EconomyResponse.transactionSuccess()`；修复原版扣款失败仍判定成功的问题。
6. **自定义货币（Costs）修复**
   - 修复 `takeCost` 未真正扣款、`checkCost` 条件分支写反等问题；
   - 本地数据按玩家去加载并清理余额为 0 的记录；MySQL 模式下异步访问后回主线程发送消息；
   - 权限提示消息键 `NoPermisson` 拼写错误统一改为 `NoPermission`（与 config.yml 一致）。
7. **MySQL 全面加固**
   - 连接全部 try-with-resources，杜绝连接泄漏；
   - 所有 SQL 改为 `PreparedStatement` 参数化，消除 SQL 注入风险；
   - 建表使用 `CREATE TABLE IF NOT EXISTS` 与 `utf8mb4` 字符集；数据库名做 URL 编码，连接串附带 `useSSL=false&allowPublicKeyRetrieval=true&characterEncoding=UTF-8`；
   - 自定义货币写入改为「先 UPDATE，影响 0 行再 INSERT」，不再依赖 `ON DUPLICATE KEY UPDATE`；
   - `/cshop upload shops|playerdata` 上传前需二次确认，防止误覆盖。
8. **其他修复**
   - 创建/删除/关闭商店后立即写入 `shops.yml`，不再等待定时保存；
   - 修复 `daytime` / `randomtime` 时段判断误用 12 小时制 `Calendar.HOUR` 的问题；
   - `addItem` 背包满时掉落在地面并提示；商品购买数量解析更健壮（支持 `x` / `X` / `×`）；
   - 重载/删除商店时安全关闭所有已打开的相关界面；
   - 每日限购、刷新任务、定时保存逻辑完整保留。
9. **2.0.1 质量修复**
   - 售罄商品（`limit=0` / `daylimit=0`）在扣费前预检，不再先扣钱再提示无库存；
   - `/cshop givecost|takecost` 与所有条件数量拒绝非正数，防止负数反向刷货币或刷钱；
   - MySQL 扣自定义货币改为单条原子 `UPDATE ... WHERE costbal>=?`，并加入购买处理中的玩家锁，避免并发重复购买；
   - 移除每 1.5 秒全表读取 playerdata 的无用查询，`costs` 刷新失败时保留旧缓存；
   - 编辑界面关闭时保留无 Lore 的普通物品；编辑界面额外拦截 F 键交换与双击收集；
   - 修复 `b~perm~节点` 的 Lore 显示；日期键改为 `yyyyMMdd`（修复跨年每日限购不重置）；
   - 规则前缀严格匹配 `b~` / `m~` / `s~`，不再误伤普通描述文本；
   - 新增 `customshop.admin` 权限节点（默认 OP），管理命令支持控制台与权限插件，TAB 补全更完整；
   - PAPI 占位符支持带下划线的货币 id；关服前自动保存仍打开的编辑界面；`/cshop upload` 改为异步并带 30 秒确认窗口。
10. **2.0.2 性能与稳定性改进**
    - 内置 MySQL JDBC 驱动（mysql-connector-j 8.4.0 已打包进 jar），无需再手动把驱动放入服务端；
    - 数据库连接改为有界连接池复用（`connectTimeout=5000`、`socketTimeout=15000`），不再每次查询新建连接；
    - MySQL 模式下减少主线程查库：点击购买时异步预取商店与玩家余额、预检不再查库，扣款仍为单条原子 UPDATE；`/cshop cost create|rename|delete|clear` 命令异步执行；PAPI 余额读取内存缓存（首次加载、写入即时更新、每 15 秒刷新在线玩家）；
    - `GuiShop` 的库存改为惰性创建，异步线程从 `ResultSet` 构造商店时不再调用 `Bukkit.createInventory`；
    - `/cshop upload shops|playerdata` 改为单事务批量写入（失败回滚），同时上传刷新记录；
    - 定时保存改为脏标记，只写有改动的文件；YAML 写入采用「临时文件 + 原子替换」，避免写坏文件；
    - `playerdata.yml` 保存/加载不再丢弃 `config.yml` 中暂时缺失的货币余额；
    - 创建商店时禁止名称包含 `.`（避免破坏 YAML 路径）；
    - 颜色码支持 `&#RRGGBB` 十六进制写法；
    - MySQL 启动连接失败时输出 SEVERE 告警并回退本地数据，之后每分钟自动重试，连接恢复后自动切换到数据库。
11. **2.0.3 修复与加固**
    - 修复 MySQL 模式 `/cshop cost delete <id> false` 仍清空玩家余额的问题（`deleteCosts` 不再无条件清理余额）；
    - 修复 `s~daylimit` 每日重置把剩余数量写成时段导致限购失效的问题：新增第 5 段保存原始上限（`s~daylimit~<时段>~<剩余>~<上限>`），旧 4 段格式自动兼容；
    - MySQL 购买扣款全面移出主线程：购买预检后异步执行多货币事务扣款（全成功或全回滚），再回主线程扣其他条件并发货；若后续条件失败自动异步退还；
    - MySQL 模式 `checkCost` 主线程缓存未命中时立即返回 0 并在后台加载，不再阻塞主线程；玩家进服时异步预热余额缓存；
    - 修复 MySQL 自动重连在切换失败后仍取消重试任务的问题，切换前先保存本地数据；
    - 修复 `selectRefresh` 无法区分「无记录」与「查库失败」的问题，数据库异常不再误重置每日限购；
    - 修复 MySQL 模式关服时关闭编辑界面触发异步任务异常导致最后编辑丢失的问题；
    - `giveCost` / `delCost` 改为数据库原子增减（`ON DUPLICATE KEY UPDATE`），避免并发读改写丢更新；新增多货币事务扣款与批量退还；
    - `CustomShopAPI` 写入 `config.yml` 改为原子替换，本地 `costMap` 改为写时复制；货币创建/改名/删除改用单行存在性查询，不再全表扫描；
    - 连接池增加并发信号量上限（最多 16 个借出连接），避免异步任务突增时连接数失控；
    - `costs` 刷新间隔调整为 3 秒（在线玩家余额仍每 15 秒刷新）；PAPI 扩展版本号改为读取插件实际版本；
    - 货币物品使用：优先匹配最长货币名，按触发时的快捷栏槽位扣除，避免切槽位白嫖。
12. **命令增强与补全**
   - 原单命令 `/cshop` 扩展为 `help | reload | list | open <商店> [玩家] | edit <商店> | refresh | create <商店> <行数1-6> | delete <商店> | costs | cost list|create|rename|delete|clear | givecost | takecost | giveia | upload shops|playerdata`，并带 TAB 补全；
   - 控制台可用 `reload` / `open` / `givecost` / `takecost`；
   - 打开商店会校验 `customshop.open.<商店名>` 权限（无权限发送 `NoPermission` 提示）。
13. **2.0.4 并发购买修复**
    - MySQL 模式下同一商店的购买按队列串行处理（`shopPurchaseQueues`）：每次购买都重新读取最新商店数据，扣减库存并等待写库完成后才放行下一笔，修复多人同 tick 抢购限购/每日限购商品时的超卖问题；
    - 修复同一商店不同槽位同时购买时的丢失更新（后写覆盖先写导致某个槽位库存未扣减）；
    - 退款完成后才释放队列，保证下一笔购买读到已退还的余额；队列任务异常或插件关闭时也会正确释放玩家点击锁，不会卡死后续购买；
    - 压测结果：MariaDB 模式 22/22 通过（30 人抢 5 件、30 人抢 4 次日限、双槽位并发、同玩家连点 10 次、40 并发加余额、50 并发扣余额）；本地模式 17/17 通过；回归 Paper 1.21.1 72/72、Paper 26.4.1 72/72、MySQLHarness 70/70。
    - 已知边界：队列只保证**单个服务端进程内**的并发正确性；若多个服务端同时连接同一个 MySQL 库并售卖同一商店，仍可能在库层面发生竞争，建议同一商店只由一个服务端负责售卖。
14. **2.0.5 刷新持久化修复**
    - 修复 MySQL 模式打开商店触发每日重置（`s~daylimit` 恢复上限）或执行 `/cshop refresh` 时只修改了内存副本、没有写回 `shops` 表的问题：此前刷新后的库存不会持久化，玩家界面看到已刷新但点击仍提示无库存，且当天不会再次刷新；
    - 打开商店与命令刷新也进入同一商店操作队列，避免与并发购买互相覆盖库存；
    - 购买任务完成回调增加幂等保护，异常路径不会重复放行队列；
    - 压测更新：MariaDB 27/27 通过（新增每日刷新持久化与命令刷新持久化用例）、本地模式 24/24 通过；回归 Paper 1.21.1 72/72、Paper 26.4.1 72/72、MySQLHarness 70/70。
15. **2.1.0 ItemsAdder 适配**
    - 软依赖 ItemsAdder，通过反射调用 `dev.lone.itemsadder.api.CustomStack`（`getInstance` / `byItemStack` / `getItemStack` / `getNamespacedID`），未安装 ItemsAdder 时完全不受影响；
    - 自定义物品通过 `itemsadder:item` PDC 标记识别，`byItemStack` 作为兜底；商店物品的保存/加载/编辑界面/发放全程保留 ItemsAdder 的 PDC 与自定义数据（使用 Paper 字节序列化）；
    - 新增购买条件 `b~ia~<命名空间:物品id>~<数量>`，按 ItemsAdder 物品 ID 检查并扣除玩家背包中的对应物品；`b~id~<命名空间:物品id>~<data>~<数量>` 也会自动识别为 ItemsAdder 物品；
    - 原版材质条件 `b~id~PAPER~...` 与显示名条件 `b~item~...` 会排除 ItemsAdder 自定义物品，避免用自定义纸冒充普通纸或按显示名误判；
    - 新增货币兑换映射 `ItemsAdder.CostItems`：配置 `'命名空间:物品id': 货币id` 后，右键该物品按 Lore 中的 `x数量`（如 `x5`）发放对应货币并消耗 1 个物品（无数量标记时按 1 计算）；
    - 新增管理员命令 `/cshop giveia <玩家名> <命名空间:物品id> [数量]`，支持 `@s` / 自己名字给自己发放，数量 1-2304 自动拆分堆叠；
    - 新增 `Lang.IaString` 显示文本（旧配置缺失时自动使用默认值）；
    - 测试：ItemsAdder 测试插件模拟环境下，Paper 1.21.1 34/34、Paper 26.4.1 34/34、MariaDB MySQL 模式 35/35；回归 Paper 1.21.1 74/74、Paper 26.4.1 74/74、MySQLHarness 70/70（含未安装 ItemsAdder 时的降级用例）。

## 三、玩法与配置规则（保持原版）

- 商店存于 `shops.yml`：`<商店名>.Line` 为行数（1-6），`<商店名>.Items.<槽位>` 为序列化物品。
- 物品 Lore 规则前缀：
  - `b~` 购买条件：`eco` 游戏币、`point` 点券、`item` 物品（按显示名）、`ia` ItemsAdder 物品（`b~ia~<命名空间:物品id>~<数量>`）、`cost` 自定义货币、`id` 原版材质/旧数字 ID 物品（第三段写成 `命名空间:物品id` 时自动按 ItemsAdder 物品处理）、`perm` 权限节点、`none` 无条件；
  - `m~` 商品描述文本；
  - `s~` 购买效果/限制：`close` 关闭界面、`open` 打开另一商店、`limit` 总库存、`daylimit` 每日限购、`cmd` 执行命令（`<player>` 替换为玩家名）、`take` 消耗条件但不发货。
- `config.yml` 中 `Costs` 定义自定义货币，`Lang` 定义全部提示文本；`daytime` / `randomtime` 用于定时时间段展示商品。
- ItemsAdder 适配：
  - 商店商品本身可以直接使用 ItemsAdder 自定义物品（在编辑界面放入即可，PDC 会随物品一起保存与发放）；
  - 购买条件 `b~ia~<命名空间:物品id>~<数量>`，例如 `b~ia~iasurvival:ruby~3`；
  - 货币兑换：在 `config.yml` 的 `ItemsAdder.CostItems` 下配置 `'命名空间:物品id': 货币id`，右键该物品按 Lore 中的 `x数量` 发放货币；
  - 管理命令：`/cshop giveia <玩家名> <命名空间:物品id> [数量]`。
- PlaceholderAPI 扩展：`%cshop_cost_<货币id>_name%`、`%cshop_cost_<货币id>_bal%`。
- 公开 API（`CustomShopAPI`）：`giveCost / takeCost / delCost / checkCost / createCost / renameCost / deleteCost / clearCost / getCostName / getCostId`。

完整命令、权限节点、Lore 规则与示例见 [COMMANDS.md](COMMANDS.md)。

## 四、构建

```bash
mvn package
```

产物：`target/CustomShop-Jimy-1.21.jar`，放入服务端 `plugins/` 目录即可。
