# XLVerGilBaubles 1.20.1 — 事件饰品 / 特辛商店 / 祭坛阈值匹配 / 删除成就链 实施计划

- 项目根：`D:\Mods Engineering\XLVerGilBaubles\XLVerGilBaubles 1.20.1\xlvergilbaubles`
- 目标版本：Minecraft 1.20.1 / Forge 47.3.0 / ForgeGradle 6.0.54 / Gradle 8.8 / JDK 17（现代线，`META-INF/mods.toml`，mojmap）
- modid：`xlvergilbaubles`
- 文档状态：设计稿，未落地代码。所有「UNVERIFIED」条目必须由 D 在实机/编译器里确认。

---

## 0. 目标与成功标准

用「事件饰品（单 id + NBT 变体 + 数据包可扩展）」+「下界合金碎片结算的特辛式商店」+「祭坛数值阈值匹配」三者，**完全替代**旧的成就链系统，并把成就链代码整体删除。

成功标准（可验收）：

1. `/give` 或创造页能拿到 `xlvergilbaubles:event_charm`，8 个默认变体都能通过 NBT `tcc_variant` 切换，客户端模型谓词与 tooltip 名称正确。
2. 把饰品戴进 Curios 新槽 `tcc_event` 后，击杀/爆头/袭击/钓鱼会改变 `event_count`；**不佩戴时不计数**；`event_count` 随物品一起被交易/搬运。
3. 数据包新增 `data/xlvergilbaubles/curio_variants/event_*.json`（含 `eventType`/`eventGoal`/`shopPrice`）后，商店与 tooltip 自动出现新条目，无需改代码。
4. 祭坛配方可用 `nbt_min` 要求 `event_count >= N`，不满足则不启动仪式；满足则仪式照常消耗该饰品并产出结果。
5. 特辛工作台右键打开商店，用下界合金碎片购买「已达成阈值」的事件饰品（或按目录全量，见 §8），扣款与发货在服务端完成，客户端只发意图。
6. `gradlew build` 通过；`gradlew compileDebugJava` 通过；jar 内无 `debug/` 包（build.gradle 自带断言）。

---

## 1. 现状摘要（基于真实读码）

1. **变体体系已完备，缺口只在「自定义字段读取器」与「一个宿主物品」。** `VariantDefinition.fromJson` 硬性要求 6 个字段（`series`/`slot`/`translationKey`/`rarity`/`icon`/`modelPredicateValue`），**对未知字段一律忽略**；私有字段的唯一读取入口是 `VariantDatapackSource.rawJson(ResourceLocation)`。项目里 `variant/XlBoundVariantDefinition` 已用这个手法读 `tier`（含 `WARNED` 一次性告警集合），照抄即可。`registry/XlItems` 现有 26 个宿主 + `COLLAPSE_CRYSTAL`/`JIU_CHAN_ZHI_YUAN`/`KONGBAI_ZHIJIAN`，**没有任何事件饰品宿主**。
2. **祭坛的匹配门与销毁语义已经就位，只缺「≥N」比较。** `altar/ItemReq` 是 `record ItemReq(Item item, @Nullable CompoundTag nbt)`，`nbtSubset` 递归子集匹配，并对 `tcc_variant`/`tcc_series` 走 `qualifyVariantId` 归一化（`aomie` == `xlvergilbaubles:aomie`）；`altar/AltarRecipe.matchesPedestals` 用「贪心首个未用槽」指派；`block/AltarBlockEntity.consumeAt` 在仪式过程中 `extractAll()` 逐个抽空基座 —— 因此**「合成时销毁该饰品」天然成立**，本需求只需在 `ItemReq.test` 里加一条数值比较。
3. **成就链是一个高耦合子系统，共 ~20 个文件、跨 main/debug 两个源码集。** 它被三个「非成就」模块反向依赖：`event/XlvbImmunityEvents:304` 与 `highlight/HighlightSkillCurios:40,42,60` 用到 `XlAchievementMatcher.normalize/hasEquipped`；`event/XlvbMiscEvents:148` 用 `XlAchievementMachine.resetWornTimeOnDeath`；`evolution/XlEvolutionExecutor` 的 `give`/`variantStack` 是商店发货最现成的搬运逻辑。**删除前必须先迁走这三处**，否则编译断。
4. **商店侧没有任何现成基础设施**：无 `MenuType` 注册、无工作台方块、无 C2S/S2C 交易包。参考工程 `TaczCurios` 的 `tcc/shop/*` + `network/Shop*` + `client/menu/TeshinShopScreen` 是一套 1056 行纯代码绘制的完整实现（340×240 无贴图），可以对齐实现但**不能照抄「硬编码 37 条目录 + 可配置货币」**——本项目目录必须由数据包生成、货币硬编码为下界合金碎片。
5. **网络层对包序号敏感**：`network/XlvbNet.PROTOCOL_VERSION = "6"`，已占用 id 0–10。删两个成就包、加两个商店包会改变 id 映射，**必须同步 +1 到 7**，否则旧客户端会解码错位（后果是客户端崩溃而非「版本不符」提示）。

---

## 2. 新增文件清单

路径均相对 `src/main/java/com/xlxyvergil/xlvergilbaubles/`（资源文件另标）。

### 2.1 物品与变体

| 文件 | 职责 |
|---|---|
| `items/EventCharm.java` | 事件饰品的唯一物品类，`extends CurioVariantItem`；`stacksTo(1)`、不可堆叠；覆写 `appendVariantTooltip` 追加「事件进度 N/目标」与「事件类型」两行；覆写 `onEquip` 补 `event_count: 0`。 |
| `variant/XlEventVariantDefinition.java` | 从 `VariantDatapackSource.rawJson(id)` 读 `eventType`/`eventGoal`/`shopPrice`，缓存 + 未知值一次性 `warn`（照 `XlBoundVariantDefinition` 的 `WARNED` 形态）。提供 `of(ItemStack)`、`of(ResourceLocation)`、`eventTypeOf`、`goalOf`、`priceOf`。 |
| `event/XlvbEventCounter.java` | 事件计数的唯一写入口：`add(ServerPlayer, String eventType, int delta)`（找到玩家当前佩戴的匹配变体 → 写 `event_count`）、`count(ItemStack)`、`goalReached(ItemStack)`；内含 victim 去重表（见 §7）。 |

### 2.2 事件接线

| 文件 | 职责 |
|---|---|
| `event/XlvbEventCurioEvents.java` | 聚集全部 8 类事件监听的注册类（`gameBus.register(this)` 风格，与被 `XlvbEvents` 挂载的其它 `Xlvb*Events` 一致）；内部只做「识别玩家 + 识别事件类型 + 调 `XlvbEventCounter.add`」。 |

### 2.3 商店

| 文件 | 职责 |
|---|---|
| `shop/XlShopEntry.java` | `record XlShopEntry(Item host, String variantId, int cost)`；`stack()` 用 `VariantStacks.of(host, variantId)` 且 `event_count = 0`；`stack(int count)`。 |
| `shop/XlShopCatalog.java` | 由数据包生成目录：扫描全部变体定义 → 筛 `id.getNamespace().equals(MODID)` 且 `path.startsWith("event_")` 且 `priceOf > 0` → 按 `cost` 升序稳定排序；提供 `snapshot()`（服务端）、`writeTo(FriendlyByteBuf)` / `readFrom(FriendlyByteBuf)`（开屏同步用）、`rebuild()`。 |
| `shop/XlShopMenu.java` | `extends AbstractContainerMenu`；玩家背包槽全部移到屏幕外 `(-10000, -10000)`（只为同步）；`quickMoveStack` 返 `ItemStack.EMPTY`；`stillValid` = 距离 16 + 方块仍是工作台；`entries` 字段由开屏包填充。 |
| `shop/XlShopMenuProvider.java` | `MenuProvider`，持 `BlockPos`，`createMenu` 走 `IForgeMenuType` 的 `IContainerFactory` 重载。 |
| `shop/XlShopPurchaseHandler.java` | 服务端唯一结算点：校验菜单仍有效 → 合并同下标行 → 用 `long` 累加总价 → 数下界合金碎片 → 模拟背包空间 → **先扣后发** → `broadcastChanges()` + 回执包。 |
| `network/ShopBuyC2SPacket.java` | `record ShopBuyC2SPacket(List<Line> lines)`，`Line(int index, int count)` varint；服务端二次校验下标区间与 `count ∈ [1, 9999]`。 |
| `network/ShopResultS2CPacket.java` | `record ShopResultS2CPacket(boolean success, String messageKey)`；客户端经 `DistExecutor.unsafeRunWhenOn(Dist.CLIENT, ...)` 转给 `client/XlShopClientHandler`。 |
| `client/menu/XlTeshinShopScreen.java` | 340×240 纯代码绘制的 `AbstractContainerScreen<XlShopMenu>`：左侧条目列表 + 搜索框 + 右侧购物车 + 步进器 + 自绘滚动条；`renderBackground`/`renderLabels` 置空，`slotClicked` 拦截；`mouseClicked` 先处理自绘控件再 `super`。 |
| `client/XlShopClientHandler.java` | 客户端回执处理：成功 → `screen.onPurchaseSuccess()`（清购物车）+ 本地提示；失败 → 显示 `messageKey` 对应翻译。 |
| `registries` 侧 `registry/XlMenus.java` | `DeferredRegister<MenuType<?>>`，`DeferredRegister.create(ForgeRegistries.MENU_TYPES, MODID)`；`IForgeMenuType.create(XlShopMenu::new)`。 |
| `block/XlTeshinWorkbenchBlock.java` | `extends Block implements EntityBlock`；`use` 潜行 PASS / 客户端 SUCCESS / 服务端 `openScreen`；`animateTick` 粒子环；`newBlockEntity` 返回普通 `BlockEntity`（无容器逻辑，只占位）。 |

### 2.4 工具

| 文件 | 职责 |
|---|---|
| `util/XlCurioDelivery.java` | 从 `XlEvolutionExecutor#give` / `#variantStack` **逐字搬**过来的「把饰品放进空 Curios 槽，槽满进背包，背包满掉落」工具，脱离成就依赖。删 `XlEvolutionExecutor` 后商店与调试命令都改用它。 |
| `util/ItemVariantKey` 里新增 `normalize(String)` | 从 `XlAchievementMatcher` 迁出的裸路径归一化（§4 详述），**逐字搬，不重写**。 |

### 2.5 资源（`src/main/resources/`）

| 文件 | 职责 |
|---|---|
| `data/xlvergilbaubles/curio_variants/event_{gunkill,kill,kill_undead,kill_arthropod,kill_illager,headshot,raid,fishing}.json` | 8 个默认变体定义（§5）。 |
| `data/xlvergilbaubles/curio_variants/` 之外：`data/curios/tags/items/tcc_event.json` | `{"replace":false,"values":["xlvergilbaubles:event_charm"]}` —— **缺它则 `BaseCurioItem.isAllowedInSlot` 直接拒绝装备**。 |
| `data/xlvergilbaubles/curios/entities/tcc_event.json` | `{"entities":["player","touhou_little_maid:maid"],"slots":["tcc_event"]}`。 |
| `assets/xlvergilbaubles/models/item/event_charm.json` | `parent: item/generated` + `layer0`（复用 `invalid_variant` 或新贴图）+ 8 条 `tcclib:variant` 谓词 `override`（值 1–8 对应 8 个变体）。 |
| `assets/xlvergilbaubles/blockstates/teshin_workbench.json` + `models/block/teshin_workbench.json` + `models/item/teshin_workbench.json` | 工作台方块资源。 |
| `assets/xlvergilbaubles/lang/{zh_cn,en_us}.json` | 新增 `item.xlvergilbaubles.event_*`（8）、`block.xlvergilbaubles.teshin_workbench`、`tooltip.xlvergilbaubles.event.*`（进度/类型/已完成）、`xlvb.shop.*`（UI 文案/失败原因）、`itemGroup` 不变。 **同时删成就键段**（§4）。 |
| `data/xlvergilbaubles/recipes/altar_event_*.json` | 至少 1 条示例配方，示范 `nbt_min`（§6）。 |

---

## 3. 修改文件清单

| 文件 | 改什么 |
|---|---|
| `Xlvergilbaubles.java` | 删 `XlAchievementDataStore` 四条监听（`:110/:136/:137/:139`）；`intermodStuff` 增 `registerCurioType("tcc_event", 1, false, id("item/event_charm"))`；构造器增 `XlMenus.register(modBus)`（需把 `IEventBus` 参数接进来或改 `register(IEventBus)` 签名）；`XlvbEvents` 已自动带动新事件类。 |
| `registry/XlItems.java` | 新增 `EVENT_CHARM = ITEMS.register("event_charm", () -> new EventCharm(new Item.Properties().stacksTo(1)))`；把它追加进 `orderedHosts()`（27 项）——它是真正的变体宿主，必须进列表，否则创造页/客户端谓词/JEI 子类型都漏掉。 |
| `registry/XlBlocks.java` | 新增 `TESHIN_WORKBENCH` 方块 + `TESHIN_WORKBENCH_ITEM` + `TESHIN_WORKBENCH_BE`，形态照抄 `ALTAR`/`PEDESTAL`。 |
| `registry/XlCreativeTab.java` | 加一条 `SeriesFill(EVENT_CHARM, "event", List.of(8 个变体 id))`；把工作台方块物品单独 `registerStacks`。 |
| `altar/ItemReq.java` | record 扩成 3 分量：`(Item item, @Nullable CompoundTag nbt, Map<String, Double> nbtMin)`；`test` 增数值门槛；`fromJson` 增 `nbt_min` 解析；**`exampleStack()` 把 nbtMin 写成示例 NBT（JEI 才看得出阈值需求）**；`toNetwork`/`fromNetwork` 增一段编码。 |
| `altar/AltarRecipe.java` | 序列化/网络透传新字段（`target` 必填逻辑不变）；清理 `LOGGER.warn("[altar] ...")` 调试日志。 |
| `network/XlvbNet.java` | `PROTOCOL_VERSION` `"6"` → `"7"`；删 id 5/6 两个成就包注册与 `sendAchievements`/`sendAchievementProgress`；追加 `ShopBuyC2SPacket`/`ShopResultS2CPacket` 注册与 `sendShopBuy`/`sendShopResult`。 |
| `event/XlvbEvents.java` | 增 `gameBus.register(new XlvbEventCurioEvents())`（或静态注册），位置在 `XlvbGunEvents` 之后。 |
| `event/XlvbGunEvents.java` | `:151` 的 `XlAchievementHandler.onGunKill(...)` 改为「把事件转发给 `XlvbEventCurioEvents`」；`lastKilledEntity` 去重表保留。 |
| `event/XlvbMiscEvents.java` | `:103` 死亡转发、`:244` 钓鱼转发、`:148` 删 `resetWornTimeOnDeath`、`:642` 删 `onAdvancementEarned`；`:271-279` 的吃鱼逻辑若只服务成就则整段删（**需 D 确认 `XlvbMiscEvents` 里是否还有非成就用途的鱼/料理逻辑**，UNVERIFIED）。 |
| `event/XlvbTickEvents.java` | 删 `:61` 每 20 tick 的 `XlAchievementHandler.onPlayerTick` 与每 10 tick 的 `XlAchievementDataStore.flushDirtyProgress`。 |
| `event/XlvbImmunityEvents.java` | `:304` 的 `XlAchievementMatcher.normalize` 改 `ItemVariantKey.normalize`。 |
| `highlight/HighlightSkillCurios.java` | `:40,42,60` 的 `normalize` 改 `ItemVariantKey.normalize`；`hasEquipped` 改用 `CurioSearchHelper` + 变体比较（不要再依赖被删的 matcher）。 |
| `mixin/RaidMixin.java` | `:50` 的 `handleRaidVictory` 改为转发「玩家完成袭击」事件；mixin 本体（`@Inject` 到 `Raid.tick` 的 status 字段写入）保留。 |
| `client/XlvbTooltipExtension.java` | 删 `:58` 的 `XlvbAchievementTooltip.append(...)` 一行，其余分支不动。 |
| `client/SkillInput.java` | 删 `:79-80` 的 `XlvbClientAchievementProgress.clear()` / `XlvbClientAchievements.clear()`。 |
| `client/XlClientInit.java` | `onClientSetup` 里加 `event.enqueueWork(() -> MenuScreens.register(XlMenus.TESHIN_SHOP.get(), XlTeshinShopScreen::new))`。**1.20.1 Forge 没有 `RegisterMenuScreensEvent`**，只能放这里。 |
| `util/ItemVariantKey.java` | 新增 `normalize`；`:28` 注释里「与 XlvbClientAchievements#normalize 同口径」改指向本方法。 |
| `block/AltarBlockEntity.java` | `:387` 注释提到 `XlItemAchievements`，改文案。 |
| `capability/XlPlayerDataCapability.java` | 删成就专用快照字段与方法（`progressSnapshot`/`counterSnapshot`/`visitedBiomeSnapshot`/`visitedDimensionSnapshot`）及其 `saveNBTData` 分支；**能力本体与注册保留**。 |
| `client/jei/AltarRecipeCategory.java` | 若 `toIngredient` 用 `exampleStack()`，检查阈值 NBT 显示；必要时加一行「≥N」提示。 |

---

## 4. 删除文件清单（含删除前必须先处理的引用）

### 4.1 直接删除

| 文件 | 删除前必须先处理 |
|---|---|
| `evolution/XlAchievementHandler.java` | 5 个调用点：`event/XlvbGunEvents:151`、`event/XlvbMiscEvents:103,244,642`、`event/XlvbTickEvents:61`、`mixin/RaidMixin:50`。句柄能力里 `grantItem` 若被 debug/商店需要，迁 `XlCurioDelivery`。 |
| `evolution/XlAchievementMachine.java` | `event/XlvbMiscEvents:148` 的 `resetWornTimeOnDeath`；`XlAchievementDataStore` 的 `isDone`/`statValue`。 |
| `evolution/XlAchievementDefinition.java` / `XlAchievementDefinitions.java` | `XlAchievementDataStore.reload`、`XlEvolutionRegistry.applyFromRewards`。 |
| `evolution/XlAchievementDataStore.java` | 主类 4 条监听（`:110/:136/:137/:139`）、`XlvbTickEvents` 的 flush、`network/XlvbNet:87-95,179-206`。 |
| `evolution/XlAchievementMatcher.java` | **`normalize` 必须先迁到 `util/ItemVariantKey` 并保留逐字语义**（trim → 含 `:` 原样返回 → 否则补 `xlvergilbaubles:`）；`hasEquipped` 迁到 `highlight/HighlightSkillCurios` 内部或用 `CurioSearchHelper` 重写。 |
| `altar/XlItemAchievements.java` | `block/AltarBlockEntity:387` 注释；`XlAchievementHandler` 内的拾取钩子。 |
| `network/SyncAchievementDefinitionsS2CPacket.java` / `SyncAchievementProgressS2CPacket.java` | `XlvbNet` 注册与发送方法；`PROTOCOL_VERSION` +1；客户端 `XlvbClientAchievement{View,Progress}` 先删或先断开。 |
| `client/XlvbAchievementTooltip.java` | `client/XlvbTooltipExtension:56-58` 唯一钩子。 |
| `client/XlvbClientAchievementProgress.java` / `XlvbClientAchievements.java` / `XlvbClientAchievementView.java` | `client/SkillInput:79-80`；`util/ItemVariantKey:28` 注释。 |
| `debug/.../XlvbAchievementSelfTest.java` | `debug/XlvbDebugCommand` 的子命令注册（`:706-825` 一整段分支 + `:17-20` import）。 |
| `evolution/XlEvolutionRegistry.java` / `XlEvolutionDefinition.java` | 已被 `XlAchievementDataStore:196`、`XlAchievementHandler:87` 独占引用；`XlEvolutionExecutor.DEFAULT_MATERIAL_PATH` 被 Registry 引用，删执行器前先删 Registry。 |
| `evolution/XlEvolutionExecutor.java` | **先**把 `give`/`variantStack` 迁进 `util/XlCurioDelivery`（商店发货要用），再删；`XlGrowthCounter.reset` 的唯一调用点（`buildTarget:134`）随之消失 —— 确认没有别的路径需要 reset（进化功能已废，UNVERIFIED 是否有外部依赖）。 |

### 4.2 资源与语言

- `src/main/resources/data/xlvergilbaubles/advancements/*_grant.json`（60+ 个「拿到物品发成就」文件）及被成就系统消费的其余 progress 文件。
- `src/main/resources/xlvergilbaubles_defaults/achievement_definitions.json` 种子资源（连目录一起，若无其它种子文件）。
- `assets/xlvergilbaubles/lang/*.json` 里 `tooltip.xlvergilbaubles.achievement.*` 整段（zh_cn 约 445-457 行）与成就界面文案。
- `assets/.../achievement*`（若存在贴图/模型）。

### 4.3 保留、不要删

- `evolution/XlGrowthCounter.java` —— `items/XlBoundCurioItem:465 onEquip` 用它，与成就无关。
- `items/XlBoundCurioItem` 的 `hasCollapseCrystal`/`consumeCollapseCrystal`/`requires_collapse_crystal` tooltip —— 取下饰品消耗结晶，属佩戴门禁，**不是成就**。
- `capability/XlPlayerDataCapability` 能力本体、`mixin/*`、`highlight/*`、`event/XlvbImmunityEvents`。
- `XlEvolutionExecutor` 删掉不等于删「进化」数据：`curio_variants/*.json` 里的 `evolutionTarget` 字段由共用库解析，留着无害，不要批量清理。

---

## 5. 变体 JSON 字段契约（事件饰品）

文件：`src/main/resources/data/xlvergilbaubles/curio_variants/event_kill.json`
变体 id 即文件路径：`xlvergilbaubles:event_kill`。

```json
{
  "series": "event",
  "slot": "tcc_event",
  "translationKey": "item.xlvergilbaubles.event_kill",
  "rarity": "minecraft:rare",
  "icon": "xlvergilbaubles:event_charm",
  "modelPredicateValue": 2,

  "eventType": "kill",
  "eventGoal": 64,
  "shopPrice": 8
}
```

字段语义：

| 字段 | 类型 | 必需 | 语义 |
|---|---|---|---|
| `series` | string | 是 | 变体系列标签，`tcc_series` 写入此值。8 个事件变体统一 `"event"`。 |
| `slot` | string | 是 | Curios 槽 id，必须 `"tcc_event"`，且该槽位物品标签里要有 `event_charm`。 |
| `translationKey` | string | 是 | 变体显示名。 |
| `rarity` | id | 是 | `minecraft:rare`（价格高的变体可用 `epic`）。 |
| `icon` | id | 是 | **必须是宿主物品** `xlvergilbaubles:event_charm`（共用库用它取模型/物品）。 |
| `modelPredicateValue` | number | 是 | 客户端 `tcclib:variant` 谓词值，8 个变体分别取 1–8，**必须唯一**，与 `models/item/event_charm.json` 的 8 条 override 一一对应。 |
| `eventType` | string 枚举 | 是 | `gunkill` / `kill` / `kill_undead` / `kill_arthropod` / `kill_illager` / `headshot` / `raid` / `fishing`。非法值 → 该变体视为「无事件类型」，不计数、不进商店，并一次性 warn。 |
| `eventGoal` | int ≥1 | 是 | 目标次数。tooltip 显示 `count / goal`；达到后显示完成态。**计数本身不封顶**（见 §7 上界策略）。 |
| `shopPrice` | int ≥0 | 是 | 下界合金碎片个数。`0` = 不进商店（用于纯奖励型变体）。 |

JSON 只需这 10 个键；多写的键共用库会忽略，但**本模组的读取器会一次性 warn** 以提示拼写错误（照 `XlBoundVariantDefinition` 的 `WARNED` 集合，避免刷屏）。

命名决策：自定义字段用 camelCase，与同文件里既有的 `modelPredicateValue` / `evolutionTarget` 保持一致；`tier` 保持 snake 是因为共用库先占位。（备选：接受 `event_type`/`event_goal`/`shop_price` 作为别名 —— 若不希望解析器分叉，就只保留 camelCase。）

8 个默认变体的建议取值（`modelPredicateValue` 与价格可按平衡调整，但必须唯一/正数）：

| 变体 | eventType | eventGoal | shopPrice | 谓词值 |
|---|---|---|---|---|
| `event_gunkill` | `gunkill` | 64 | 8 | 1 |
| `event_kill` | `kill` | 128 | 6 | 2 |
| `event_kill_undead` | `kill_undead` | 64 | 6 | 3 |
| `event_kill_arthropod` | `kill_arthropod` | 64 | 6 | 4 |
| `event_kill_illager` | `kill_illager` | 32 | 10 | 5 |
| `event_headshot` | `headshot` | 32 | 12 | 6 |
| `event_raid` | `raid` | 3 | 16 | 7 |
| `event_fishing` | `fishing` | 32 | 4 | 8 |

NBT 契约（`tcc_variant` 裸路径归一化已由 `ItemReq.nbtSubset` 处理，玩家侧可以只写 `event_kill`）：

```
{tcc_variant:"xlvergilbaubles:event_kill", tcc_series:"event", event_count:64}
```

- `event_count`：`IntTag`，根 tag 平铺，缺省视为 0（tooltip 显示 `0/goal`，`nbt_min` 视为不满足）。
- 计数随物品走（交易/掉落/进箱子都带），这是需求 6 的直接结果。

---

## 6. 祭坛阈值匹配 JSON 语法

### 6.1 语法

`ItemReq` 的 JSON 形态从「item + 可选 nbt」扩展为「item + 可选 nbt + 可选 nbt_min」：

```json
{
  "type": "xlvergilbaubles:altar",
  "target": { "item": "xlvergilbaubles:collapse_crystal" },
  "advancement": "xlvergilbaubles:event_kill_done",
  "require_owner": false,
  "ingredients": [
    { "item": "xlvergilbaubles:event_charm",
      "nbt": "{tcc_variant:\"event_kill\"}",
      "nbt_min": { "event_count": 64 } },
    { "item": "minecraft:netherite_scrap", "nbt_min": { "Count": 8 } }
  ],
  "result": { "item": "xlvergilbaubles:xiora", "count": 1 }
}
```

### 6.2 语义（必须与 `nbt` 严格分开）

- `nbt`：**精确子集匹配**（现状不变），支持嵌套 CompoundTag、ListTag，且 `tcc_variant`/`tcc_series` 走命名空间归一化。
- `nbt_min`：**数值下限匹配**，`Map<String, Double>`，键是**根 tag 下的字段名**（单层，不做路径表达式），值是该字段的数值下限 `N`：
  - 字段必须存在且为数值型（BYTE/SHORT/INT/LONG/FLOAT/DOUBLE 统一按 `double` 比较），`actual >= N` 才算通过；
  - **缺字段 = 不满足**（即使 `N <= 0`）。理由：把「没更新过 NBT 的旧饰品」明确判为不达标，避免误配；这条与 `nbt` 的「缺失即不匹配」策略一致。
  - 非数值型字段（如 `StringTag`）= 不满足，并一次性 warn 指出配方 id + 键名。
- `nbt` 与 `nbt_min` **可以同时出现，语义为 AND**；也可单独出现。
- 两条互不覆盖：`nbt` 里写 `{event_count:64}` 仍是**精确相等**，不是阈值。这正是「语义分开」的意义，文档与 tooltip 都要说清。
- 阈值命中后的销毁由祭坛既有机制保证：`AltarBlockEntity.consumeAt` 会 `extractAll()` 抽空该基座（每个材料一个 tick），无需新代码。

### 6.3 网络与 JEI 影响

- `ItemReq.toNetwork`/`fromNetwork` 追加：`VarInt size` + 每条 `writeUtf(key)` + `writeDouble(value)`。两端必须同版本（`PROTOCOL_VERSION` 已因商店 +1，这里复用同一次 bump）。
- `ItemReq.exampleStack()` 在示例 Stack 上写入 `nbt_min` 的数值（如 `event_count: 64`），使 `client/jei/AltarRecipeCategory.toIngredient` 生成的 `Ingredient` 与 tooltip 能显示「需要 64 次」而不是「需要恰好 64 次」的误导。建议 `AltarRecipeCategory` 增一行灰字 `≥ N`（可选）。
- `matchesPedestals` 无需改动（`req.test(stack)` 内聚了新语义）。

---

## 7. 事件累积接线表

统一入口：`XlvbEventCounter.add(ServerPlayer player, String eventType, int delta)`。
它做三件事：① 用 `CurioSearchHelper.equippedStacks(player)` 找**当前佩戴**的 `EventCharm`；② 读该 stack 的 `XlEventVariantDefinition.eventType()`，**只有当它等于传入的 `eventType` 时才写**；③ 写 `event_count = old + delta`（`IntTag`）。

| 触发点 | 事件 | 计数变体 | 归属/去重 |
|---|---|---|---|
| 生物死亡 | `LivingDeathEvent`（LOWEST） | `kill` | killer = `event.getSource().getEntity()`，仅当 `instanceof ServerPlayer`。 |
| 同上 | 同上 | `kill_undead` | 若 `mob.getMobType() == MobType.UNDEAD`（1.20.1 有 `LivingEntity#getMobType`）。 |
| 同上 | 同上 | `kill_arthropod` | 若 `getMobType() == MobType.ARTHROPOD`。 |
| 同上 | 同上 | `kill_illager` | 若 `mob instanceof net.minecraft.world.entity.raid.Raider`（覆盖 Vindicator/Evoker/Pillager/Illusioner/Witch/Ravager）。 |
| TACZ 枪杀 | `EntityKillByGunEvent`（LOWEST，与现有 `XlvbGunEvents.onGunKill` 同优先级、同一监听器内转发） | `gunkill` | attacker = `event.getAttacker()`，仅 `instanceof ServerPlayer`。 |
| 同上 | 同上 | `headshot` | 仅当 `event.isHeadShot()`。 |
| 钓鱼收杆 | `ItemFishedEvent`（NORMAL） | `fishing` | `event.getEntity() instanceof ServerPlayer`。 |
| 袭击胜利 | `RaidMixin`（`Raid.tick` status → VICTORY 之后） | `raid` | 遍历 `heroesOfTheVillage` 对应在线玩家，每人 +1。 |

**去重策略（三条，全部必须实现）**

1. **「一个 eventType 只由一个事件源写」**——`gunkill` 只在 `EntityKillByGunEvent` 累加，`kill` 只在 `LivingDeathEvent` 累加。枪杀会同时触发两个事件，但它们命中**两个不同的变体**，因此不会「一枪加两次 `kill`」。这是根治方案，优于任何时间窗去重。
2. **victim 级幂等表（防同一死亡被二次 post）**：`LivingDeathEvent` 在部分整合包里可能被二次投递。用 `Map<UUID, Integer>` 记 `victim.getUUID() -> victim.tickCount`（或全局 `gameTime`），命中即跳过；表超 256 条时清掉 40 tick 前的旧值（照 `XlAchievementHandler.COUNTED_KILLS` 的做法）。TACZ 侧同理，用 `Map<UUID, Integer>` 记 victim。
3. **同一物品只写一次**：`BaseCurioItem` 保证同物品不可重复佩戴，`tcc_event` 槽位 size = 1，因此「多件同变体同时算」不成立；`equippedStacks` 返回的是**活跃引用**，可直接原地改 NBT，不需要 `setStackInSlot` 回写（但写完后调 `CurioSearchHelper.invalidate(player)` 保守一些，若性能敏感可省，UNVERIFIED 是否需要）。

**计数上界**：不设业务上限（否则数据包把 `eventGoal` 调高就废档），但写入时若 `count >= 1_000_000` 则停止增长（防 `int` 溢出到负数导致 `nbt_min` 误判）。tooltip 显示 `Math.min(count, goal) + " / " + goal`，达到后追加完成态文案。

**只在槽内佩戴时累积**：所有写入路径都先经过 `CurioSearchHelper.equippedStacks(player)`，背包里的饰品不计数 —— 与需求 6 一致。玩家离线/未戴时不写。

---

## 8. 商店数据流

### 8.1 目录来源（数据包驱动，不硬编码）

```
数据包 data/xlvergilbaubles/curio_variants/event_*.json
  → VariantDatapackSource 解析出 VariantDefinition（8 个必填字段）
  → XlEventVariantDefinition.rawJson(id) 取 shopPrice / eventGoal
  → XlShopCatalog.rebuild()：筛 namespace=xlvergilbaubles 且 path 以 event_ 开头 且 shopPrice>0
  → 按 cost 升序（同价按 variantId 字典序，保证两端一致）
```

`rebuild()` 的触发时机：`AddReloadListenerEvent`（数据包重载）与 `XlvbNetSync.onDatapackSync`（客户端登录同步）各调一次；结果缓存在静态字段，`snapshot()` 返回不可变副本。

**两端一致性靠「开屏包」而非各自扫描**：目录随菜单打开包从服务端下发（见 8.2），客户端**不自行构建**目录。这样即使客户端 datapack 不同步也不会出现「列表看到一个价、扣另一个价」。

### 8.2 打开菜单

```
XlTeshinWorkbenchBlock.use()
  ├─ player.isShiftKeyDown() → InteractionResult.PASS
  ├─ level.isClientSide()    → InteractionResult.SUCCESS
  └─ 服务端：NetworkHooks.openScreen(serverPlayer, new XlShopMenuProvider(pos),
                                     buf -> XlShopCatalog.writeTo(buf))
             → InteractionResult.CONSUME
```

- `NetworkHooks.openScreen(ServerPlayer, MenuProvider, Consumer<FriendlyByteBuf>)` 在 1.20.1 存在（已验证：[NetworkHooks 1.20.1 javadoc](https://lexxie.dev/forge/1.20.1/net/minecraftforge/network/NetworkHooks.html)、[Forge Menus 文档](https://docs.minecraftforge.net/en/1.20.1/gui/menus/)），但官方文档明确该重载**只应配合 `IContainerFactory` 使用** —— 所以 `XlMenus` 必须用 `IForgeMenuType.create((id, inv, buf) -> new XlShopMenu(id, inv, buf))`，`XlShopMenu` 也要有 `(int, Inventory, FriendlyByteBuf)` 构造器读 `BlockPos` + 目录。
- 写入上限 32600 字节；8–64 条目录远低于此。若将来条目数暴涨，改为「只下发 variantId + price，客户端按本地资源补图标」，并在 PLAN 后续更新。

### 8.3 网络三件套

| 方向 | 包 | 内容 | 处理 |
|---|---|---|---|
| C2S | `ShopBuyC2SPacket(List<Line(index,count)>)` | 只发意图：目录下标 + 数量，**不发价格** | 服务端 `enqueueWork` → `XlShopPurchaseHandler.buy(player, lines)`；行数 > 目录大小或 `count ∉ [1,9999]` 直接拒。 |
| S2C | `ShopResultS2CPacket(boolean success, String messageKey)` | 结果 + 失败原因翻译键 | 客户端 `DistExecutor` → `XlShopClientHandler.handle(...)`；成功清购物车，失败弹提示。 |
| — | 开屏 | `FriendlyByteBuf` 里的目录 | 由 `NetworkHooks.openScreen` 的 `extraDataWriter` 携带，不占包 id。 |

`XlvbNet` 变更：`PROTOCOL_VERSION` `"6"` → `"7"`；删除 id 5/6（成就两包），**新包从 id 11、12 追加**（不要复用 5/6，避免与旧客户端混淆）。

### 8.4 结算规则（`XlShopPurchaseHandler.buy`）

1. `player.containerMenu instanceof XlShopMenu && menu.stillValid(player)`，否则静默丢弃。
2. 合并同下标行（`TreeMap<Integer,Integer>`），过滤非法下标/数量。
3. `long totalCost += entry.cost() * count`；`countCurrency(player, Items.NETHERITE_SCRAP)`（只数背包主栏 + 副手，**不含** Curios 槽，与参考工程一致 —— UNVERIFIED 是否要算副手，参考工程用 `inventory` 全量扫描）。
4. `countCurrency < totalCost` → `fail(player, "xlvb.shop.not_enough")`（不下发任何物品）。
5. 背包容量预演：在 `Inventory` 副本上先并堆再占空槽；不足 → `fail(player, "xlvb.shop.full")`。
6. **先扣款**（从大格子开始扣，扣到 0 的 stack 直接 `setCount(0)`），再逐条 `inventory.add(entry.stack(count))`。
7. `player.containerMenu.broadcastChanges(); inventory.setChanged();` → 成功提示（`displayClientMessage(..., true)`）+ `sendShopResult(player, true, "xlvb.shop.bought")`。

发货的物品 `event_count` 初始化为 0（`EventCharm` 的 NBT 契约），**不做绑定**（事件饰品不受 `BoundPlayer` 限制，否则交易/搬运与「进度随物品走」冲突）。是否允许「未达阈值也买」→ **允许**，阈值只影响祭坛配方，商店不设门槛（用户规格里价格与阈值是两类独立字段）。

---

## 9. 实现顺序（每步都能独立编译）

| 步骤 | 内容 | 完成判据 |
|---|---|---|
| **S0 基线** | 不写代码，先记录基线：`gradlew build` 与 `gradlew compileDebugJava` 现状 | 两条命令状态被记录（若基线本来就红，先报告再动手） |
| **S1 数据契约 + 宿主物品** | `XlEventVariantDefinition` + `EventCharm` + `XlCurioDelivery`（先搬 give）+ `XlItems.EVENT_CHARM` + `orderedHosts` + `tcc_event` 槽位（IMC + 两个 json + lang + model + 8 个变体 json） | `build` 通过；进游戏创造页能看到 8 个变体、能戴进新槽、tooltip 显示 0/goal |
| **S2 祭坛阈值** | `ItemReq` 三分量 + `nbt_min` 解析/网络/exampleStack + `AltarRecipe` 透传 + 清日志 + 1 条示例配方 | `build` 通过；JEI 里示例配方的材料显示 `event_count:64`；不满足的饰品无法启动仪式 |
| **S3 事件计数** | `XlvbEventCounter` + `XlvbEventCurioEvents` + `XlvbEvents` 挂载 + `XlvbGunEvents`/`XlvbMiscEvents`/`RaidMixin` 转发 + tooltip 进度 | `build` 通过；实机验证「枪杀只加 gunkill、剑杀只加 kill」 |
| **S4 商店** | `shop/*` + 两个网络包 + `XlMenus` + `XlTeshinShopScreen` + `XlShopClientHandler` + `XlTeshinWorkbenchBlock` + `XlBlocks` + 创造页 + 方块资源 + `XlClientInit` 注册屏幕 + `PROTOCOL_VERSION` → 7 | `build` 通过；服务端开服 + 客户端能开界面、能买、扣下界合金碎片 |
| **S5 删成就链** | 先迁 `normalize`/`hasEquipped`/`give`，再删 §4 全部类 + 改 8 个调用点 + 删 debug 侧引用 + 删资源与 lang | `build` 通过 **且** `compileDebugJava` 通过（debug 源码集不影响 `build`，必须单独跑） |
| **S6 收尾** | 清 `AltarRecipe` 剩余调试日志、`XlPlayerDataCapability` 瘦身、README 更新、`curio_variants` 与 lang 键一致性检查、jar 内容断言 | `build` 绿 + jar 内无 `debug/`、无 `achievement` 字样 |

S5 放在 S4 之后是有意的：**先把替代系统跑通，再拆旧系统**，任何一步失败都能回到「两套并存」的可用状态（代价仅是成就链多活一会儿）。

---

## 10. 文件归属（B / C / D）

| 归属 | 范围 |
|---|---|
| **B（骨架）** | `registry/XlMenus.java`（空 `DeferredRegister` + `register`）、`block/XlTeshinWorkbenchBlock.java`（空壳 + `EntityBlock` 签名）、`block/XlTeshinWorkbenchBlockEntity`（若需）、`shop/XlShopMenu`/`XlShopMenuProvider`/`XlShopEntry`/`XlShopCatalog`（record + 空方法体 + TODO）、`network/ShopBuyC2SPacket`/`ShopResultS2CPacket`（record + 空 encode/decode/handle）、`client/menu/XlTeshinShopScreen`（空 `AbstractContainerScreen` 子类骨架）、`client/XlShopClientHandler`（空方法）、`items/EventCharm`（`extends CurioVariantItem` 空类）、`variant/XlEventVariantDefinition`（空静态方法签名）、`event/XlvbEventCounter`/`XlvbEventCurioEvents`（空类 + 注册签名）、`util/XlCurioDelivery`（方法签名）、8 个变体 JSON + 标签/模型/blockstate/lang 骨架键 |
| **C（内容）** | 上述每个空方法体：阈值比较与序列化、计数与去重、目录构建、结算、界面绘制与交互、事件转发、tooltip 渲染、删除旧成就链（含 8 处调用点改写与资源清理） |
| **D（复核/构建）** | 跑 §11 的构建与实机验证；复核 `nbt_min` 语义与 `nbt` 不串味；复核 `PROTOCOL_VERSION` 与包 id；复核 `tcc_event` 槽位两处 json；复核 jar 不含 debug/achievement 残留；复核「枪杀只加一次」 |

---

## 11. 构建与验证步骤（交给 D）

1. `gradlew build`（超时 10 分钟；首次需下载 Forge/Curios/TACZ 依赖，可能 5–15 分钟）。
2. `gradlew compileDebugJava`（**必跑**：`runs.client/server` 都 `source sourceSets.debug`，删 main 类后这里最容易漏）。
3. 网络不畅时先 `mc_network init <projectDir>`，再以 `mirrors=true` 跑 `mc_gradle`；Paper/Forge 仓库保持直连。
4. 实机顺序：`gradlew runServer` 起服 → `gradlew runClient`（`--quickPlayMultiplayer 127.0.0.1:25565`）→ 创造页拿事件饰品 → 戴进 `tcc_event` → 打怪/钓鱼验证计数 → `/setblock` 工作台验证商店（`/give @s minecraft:netherite_scrap 64`）→ 放祭坛 + 基座验证 `nbt_min` 与销毁。
5. 数据包扩展性验证：临时加一个 `event_test.json`（`eventType: "kill"`, `eventGoal: 1`, `shopPrice: 1`），`/reload` 后确认商店与 tooltip 自动出现，再删掉。
6. 收尾检查：`jar tf build/libs/xlvergilbaubles-*.jar | grep -E "debug/|achievement"` 应为空。

---

## 12. 风险与未决点

### 12.1 必须踩过坑（用户已点名，这里给出落地方案）

| 坑 | 落地方案 |
|---|---|
| `new ItemStack(item, count, CompoundTag)` 在 Forge 1.20.1 把 tag 写进 `capNBT`，`getTag()` 读不到 | 所有新建 Stack 一律 `new ItemStack(item, count)` + `setTag(tag)`；`XlShopEntry.stack()`、`XlCurioDelivery`、`ItemReq.exampleStack()`、`ItemReq.fromNetwork` 四处统一。`AltarRecipe.assembleWithTarget` 已是正确写法，照抄。 |
| 变体 id 裸路径与全 id 不互通 | `nbt_min` **不参与**命名空间归一化（它只比数字），`nbt` 分支原样保留 `VARIANT_KEYS` 归一化；`XlShopEntry.variantId` 与 `XlEventVariantDefinition` 内部一律存**全 id 字符串**（`id.toString()`），只在比对时调 `ItemVariantKey.normalize`。禁止在商店/事件侧另写一套裸路径比较。 |
| 枪杀同时触发 `LivingDeathEvent` 与 `EntityKillByGunEvent` | 「一个 eventType 只允许一个事件源」：`gunkill`/`headshot` 仅 TACZ 事件写，`kill*` 仅 `LivingDeathEvent` 写；再加 victim 级幂等表兜住重复投递。 |

### 12.2 环境与依赖

1. **必需 mod**：Curios 5.14.1+1.20.1、TACZ（`EntityKillByGunEvent` 来源）。TACZ 缺失时 `XlvbGunEvents` 整个类都编译不过 —— 它是 `implementation` 依赖，不能降级为 `compileOnly`。UNVERIFIED：整合包环境里 `EntityKillByGunEvent.getAttacker()` 是否会返回女仆/炮塔等代理实体；本方案只认 `ServerPlayer`，代理击杀不计数（可接受，需在文档写明）。
2. **tcclib 版本**：`VariantDatapackSource.rawJson` / `VariantStacks.of` / `CurioSearchHelper` 均为当前 `tcclib_version` 已提供（项目内 `XlBoundVariantDefinition` 与 `XlAchievementHandler` 已在用），但 `VariantDatapackSource.all()`（若要用「遍历全部变体」）需确认签名 —— **UNVERIFIED**。若没有 `all()`，用 `VariantDatapackSource.get(String)` + 自己的 `event_*` 文件名清单兜底（退化方案：仍能工作，但新增变体需登记）。
3. **JDK 17 / Gradle 8.8** 无需干预（foojay 自动 provision）。

### 12.3 未决点（需要用户或 D 拍板）

1. **`nbt_min` 是否允许嵌套路径**（如 `{ "event_count": 64 }` vs `{ "nested.count": 64 }`）。本计划只支持单层根键，够用且无歧义；若要把阈值打到 `Progress_t1` 这类共用库键上，需要再议。
2. **`XlvbMiscEvents:271-279` 的「吃鱼」条目**是否只服务成就系统 —— 若还参与料理/免疫逻辑，删成就链时不能整段删。需 D 读码确认（UNVERIFIED）。
3. **`XlEvolutionExecutor` 全删 vs 保留 `give`/`variantStack`**：本计划选择「搬进 `util/XlCurioDelivery` 后全删」，因为其余方法都只服务成就/铁砧。若后续还想要铁砧进化（`buildTarget`），则改为「保留 `buildTarget` 与 `XlGrowthCounter.reset` 调用」。
4. **商店是否设购买门槛**（如「必须先达成一次阈值才能买」）。本计划：不设。若用户想要「只能买已达成的变体」，在 `XlShopCatalog` 里加一个 `predicate` 字段并同步进开屏包即可（改动可控）。
5. **`XlShopCatalog` 是否会随数据包热重载而重建** —— 依赖 `AddReloadListenerEvent` 时机的正确性；若发现重建时机早于变体解析完成，改为「每次开屏现算」（开销极小）。
6. **旧存档迁移**：已存在的 `event_charm`（若测试期产生）没有 `event_count`，`nbt_min` 判不满足、tooltip 显示 0/goal，无崩溃风险；不做迁移脚本。
7. **`XlPlayerDataCapability` 瘦身后的 NBT 兼容**：删字段后旧存档多出的键会被 `CompoundTag` 忽略（Forge capability 反序列化不校验多余键），安全；但要确认 `copyFrom` 不再引用被删字段。

### 12.4 其他风险

- **`PROTOCOL_VERSION` 忘记 +1**：删成就包后旧客户端 id 5/6 会解成别的包 → 客户端崩溃。上表把它列进 S4 的完成判据。
- **`tcc_event` 槽位资源漏配**：`BaseCurioItem.isAllowedInSlot` 依赖 `curios:<slot>` 物品标签，漏了 `data/curios/tags/items/tcc_event.json` 就「右键没反应、无法装备」，且**静默无日志**。
- **模型谓词冲突**：`modelPredicateValue` 重复会让两个变体共用同一模型；`assets/.../models/item/event_charm.json` 的 override 必须与 8 个 JSON 一一对应。
- **祭坛 `consumeAt` 吃的是 `filled.get(0)`**（既有 quirk，非本次引入）：多基座时消耗顺序与匹配槽无关。材料总数不变，但「玩家把阈值饰品和普通材料混放」时会出现「先吃普通材料、阈值饰品最后吃」，中途破坏方块时退还的物品集合可能不是玩家预期。**建议 D 复核 `AltarBlockEntity` 的退还逻辑**，如需修正另开任务，不塞进本次改动。
- **`assembleWithTarget` 的 NBT 合并顺序**是 `merged = target.tag.copy(); merged.merge(shell.tag)` —— 即 `shell`（配方 result）覆盖 target。若某个配方把 `target` 写成事件饰品，`event_count` 会被带进产物（可能正是想要的「升级保值」，也可能造成意外）。文档标注：**默认 target 用 `collapse_crystal`**。
- **`XlShopPurchaseHandler` 的扣款顺序**：先扣后发是参考工程的选择；若 `inventory.add` 意外失败（理论上已被容量预演挡住），玩家会「钱没了东西没到」。可接受（与参考工程一致），但要在回执里区分 `full` / `not_enough` / `invalid`。
