package com.xlxyvergil.xlvergilbaubles.client;
import net.minecraft.core.registries.BuiltInRegistries;

import net.neoforged.neoforge.common.NeoForge;
import net.minecraft.world.entity.EntityType;
import java.util.List;

import com.xlxyvergil.tcclib.client.TooltipBuilder;
import com.xlxyvergil.xlvergilbaubles.evolution.XlAchievementDefinition;
import com.xlxyvergil.xlvergilbaubles.util.ItemVariantKey;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/**
 * 饰品 tooltip 里的「成就进度」段（旧工程 {@code AchievementProgressRenderer} 的本工程移植）。
 *
 * <p><b>为什么放在客户端</b>：tooltip 渲染在客户端，而进度账本（capability）只存在于服务端；
 * 定义表经 {@code SyncAchievementDefinitionsS2CPacket}、进度经
 * {@code SyncAchievementProgressS2CPacket} 下发，二者都源自服务端的
 * {@link com.xlxyvergil.xlvergilbaubles.evolution.XlAchievementMachine} ——
 * 因此这里显示的 {@code 当前/目标} 与「成就到底会不会发」是同一份数据，不存在第二套计数。</p>
 *
 * <p><b>显示规则（对齐旧工程 {@code doAppendProgress}/{@code appendConditionProgress}）</b>：</p>
 * <ul>
 *   <li>物品 → 成就的索引优先级：{@code reward.item} → {@code evolve 的 reward.to}
 *       → {@code linkedEvolves[].to} → {@code conditions.equippedCurios}，
 *       照抄旧 {@code TaczCuriosClientTooltip#getRewardMap}，保证「变形链上的物品」也能看到前置进度。</li>
 *   <li>已经达成的成就整段跳过（旧工程 {@code isAchievementCompleted} 早退；已达成的条件在
 *       原版成就界面里可查，不再占据 tooltip）。</li>
 *   <li>标题一行「达成条件：」，随后每个条件一行两空格缩进；数值用绿色、未知项用红色，
 *       与旧工程的配色一致。</li>
 *   <li>进度未同步时整段显示「进度尚未同步」，而不是把 0 当真值显示。</li>
 * </ul>
 *
 * <p><b>为什么不用 {@code XlAchievementMatcher}</b>：匹配器是服务端判定逻辑（要 {@code LivingEntity}），
 * 客户端只需要「把条件翻译成人话」，故这里自带轻量的实体/属性/群系名字解析。</p>
 */
@OnlyIn(Dist.CLIENT)
public final class XlvbAchievementTooltip {

    /** 与 {@link LocaleKeys#PREFIX} 同源，集中维护键前缀。 */
    private static final String PREFIX = "tooltip.xlvergilbaubles.achievement.";
    /** tcclib 的枪械类型译名前缀：{@code gun_type.tcclib.pistol} 等七个键（见 tcclib 的 lang）。 */
    private static final String GUN_TYPE_PREFIX = "gun_type.tcclib.";

    /**
     * 固定句单行允许多宽（像素），超过就按旧实现拆成「标题行 + 缩进描述行」。
     *
     * <p>数值照抄旧工程 {@code CurioFusionTooltipHandler#MAX_TOOLTIP_WIDTH}（160），
     * 旧 {@code TaczCuriosClientTooltip#appendAchievementCondition} 就是拿它与
     * {@code Minecraft#font} 量出来的宽度比较。用 160 而非原版 tooltip 的 240，
     * 是因为这句常与其它 mod 的长 tooltip 并排，旧版在 160 处折行。</p>
     */
    private static final int MAX_TOOLTIP_WIDTH = 160;

    private XlvbAchievementTooltip() {
    }

    /**
     * 入口：把该物品关联的成就条件与进度追加进 tooltip。
     *
     * <p>由 {@link XlvbTooltipExtension#append} 统一调用（全工程只有这一处 tooltip 钩子）。</p>
     *
     * <p><b>一个物品只显示一条成就</b>：旧工程用单值 {@code Map}（{@code getRewardMap}）表达
     * 「一个物品一个成就」，本工程的索引是 {@code List}（保留了多候选的插入顺序），
     * 若逐个遍历就会出现两块「达成条件：」（希奥拉：{@code xiora_mission} 经 grant 命中 +
     * {@code xiora_to_raven} 经 equippedCurios 命中）。这里在 tooltip 侧收口成单值，
     * 选择规则见 {@link #selectAchievement}。</p>
     *
     * <p><b>查表键是变体 id，不是物品 id</b>：本工程 26 个宿主物品各承载多份 NBT 变体，
     * {@code xiora} 与 {@code raven} 共用宿主 {@code xlvergilbaubles:xiora}。用物品 id 查表会让
     * 两件不同的饰品显示同一段成就（现场缺陷），因此身份键统一走
     * {@link ItemVariantKey#of}（有变体 NBT 取变体 id，没有才回落物品注册名）。</p>
     *
     * <p><b>段的顺序照抄旧工程 {@code TaczCuriosClientTooltip#onItemTooltip}（:32-56）</b>（旧版四段里
     * 本工程只有前三段，第四段见下）：</p>
     * <ol>
     *   <li>固定句「达成「标题」：描述」——{@link #appendObtainLine}，对应旧
     *       {@code appendAchievementCondition}；已达成也照旧显示。</li>
     *   <li>「达成条件：」标题 + 条件行——{@link #appendProgressBlock}，对应旧
     *       {@code AchievementProgressRenderer#appendProgress}；已达成整段跳过。</li>
     *   <li>进化提示（未按 Shift 只给一行提示，按住 Shift 换成描述）——{@link #appendNextEvolutionHint}，
     *       对应旧 {@code appendNextEvolutionCondition}。</li>
     * </ol>
     * <p>旧工程的第四段（{@code appendEvolutionCondition}，「成长条件：」+ 成长规则描述）本工程没有：
     * 那 25 条成长规则（{@code tcc_defaults/evolution_rules.json}）已按设计舍弃，见
     * {@link com.xlxyvergil.xlvergilbaubles.util.ImaginaryResistanceHelper} 的类注释 ——
     * 没有数据就整段不出现，不拿硬编码文案冒充。</p>
     */
    public static void append(ItemStack stack, List<Component> tooltip) {
        if (stack == null || stack.isEmpty()) {
            return;
        }
        // 身份键必须是变体 id（希奥拉 / 渡鸦共用宿主物品，物品 id 会让两者命中同一份索引）
        String variantId = ItemVariantKey.of(stack);
        if (variantId == null) {
            return;
        }
        XlvbClientAchievements.ensureLoaded();
        String selected = selectAchievement(XlvbClientAchievements.achievementsForItem(variantId));
        // 先把要显示的行算出来：一行都算不出（无定义/无描述/无进化链）时不插入空段
        java.util.List<Component> lines = new java.util.ArrayList<>();
        if (selected != null) {
            // ① 固定句「达成「标题」：描述」——旧 appendAchievementCondition 不看达成状态
            appendObtainLine(selected, lines);
            // ② 「达成条件：」段——旧 doAppendProgress 在已达成时整段早退；
            //    另：神之键 T3 那批自动成就（judgement_key / *_grant）本身没有任何 conditions，
            //    硬渲染只剩一个「达成条件：」标题加一行 0 进度，属于噪声，这里直接不出现。
            if (!isCompleted(selected) && hasConditions(selected)) {
                appendProgressBlock(selected, lines);
            }
        }
        // ③ 进化提示
        appendNextEvolutionHint(variantId, lines);
        if (lines.isEmpty()) {
            return;
        }
        TooltipBuilder builder = TooltipBuilder.of(stack, tooltip);
        builder.blank();
        for (Component line : lines) {
            builder.line(line);
        }
        if (!builder.isDone()) {
            builder.done();
        }
    }

    /**
     * 追加旧工程 {@code appendAchievementCondition}（{@code TaczCuriosClientTooltip.java:107-135}）
     * 的那句固定文案：{@code §7§o达成「<标题>」：<描述>}。
     *
     * <p><b>两个占位都来自定义表</b>：标题 {@code display.title}、描述 {@code display.description}
     * （{@link XlvbClientAchievements#title} / {@link XlvbClientAchievements#description}）。
     * 成就界面用的 {@code advancement.<id>.description} 是另一套短句，不能替代。</p>
     *
     * <p><b>折行规则照抄旧实现</b>：先把标题与描述拼成一整行，宽度超过
     * {@link #MAX_TOOLTIP_WIDTH}（160）时拆成两行 —— 首行只有「达成「标题」：」、次行缩进两格只放描述，
     * 两行同为灰色斜体。描述缺失时整句不显示（连空行也不留，旧代码同样在取文案前就 return）；
     * 标题缺失时回落成成就 id（旧 {@code AchievementDefinitions#title} 的 {@code return id} 行为）。</p>
     *
     * <p>这也正是「进度」块上方那一行：旧版把成就标题藏在句子里，不单独占一行标题栏。</p>
     */
    private static void appendObtainLine(String id, List<Component> lines) {
        Component description = XlvbClientAchievements.description(id);
        if (description == null) {
            return;
        }
        Component title = XlvbClientAchievements.title(id);
        if (title == null) {
            title = Component.literal(id);
        }
        separate(lines);
        Component oneLine = Component.translatable(PREFIX + "how_to_obtain", title, description)
                .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC);
        if (Minecraft.getInstance().font.width(oneLine) <= MAX_TOOLTIP_WIDTH) {
            lines.add(oneLine);
            return;
        }
        lines.add(Component.translatable(PREFIX + "how_to_obtain_title", title)
                .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        lines.add(Component.translatable(PREFIX + "how_to_obtain_body", description)
                .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
    }

    /**
     * 从该物品的候选成就里选出唯一要显示的那条。
     *
     * <p><b>依据（旧工程两段代码合成一条规则）</b>：</p>
     * <ul>
     *   <li>候选顺序即索引优先级：{@code TaczCuriosClientTooltip#getRewardMap}（
     *       {@code TaczCuriosClientTooltip.java:76-96}）里 grant 的 {@code reward.item()}
     *       （:76-78）与 evolve 的 {@code reward.to()}（:80-82）用 {@code put} 先占位，
     *       {@code linkedEvolves[].to}（:84-90）与 {@code conditions.equippedCurios}（:92-96）用
     *       {@code putIfAbsent} 只能补空位 —— 即「自身成就（发放/进化目标）优先于佩戴条件命中」。</li>
     *   <li>已达成的不显示：{@code AchievementProgressRenderer.java:120}
     *       {@code if (isAchievementCompleted(def)) return;}。</li>
     * </ul>
     * <p>合起来：按候选顺序取第一条<b>尚未达成</b>的；全部已达成时仍取第一条（旧工程
     * 的固定句与进化提示不随达成状态消失，只有「进度」块早退，见 {@link #append}）。</p>
     *
     * @return 选中的成就 id；该物品没有任何候选成就时 {@code null}
     */
    private static String selectAchievement(List<String> candidates) {
        String first = null;
        for (String id : candidates) {
            if (XlvbClientAchievements.definition(id) == null) {
                continue;
            }
            if (first == null) {
                first = id;
            }
            if (!isCompleted(id)) {
                return id;
            }
        }
        return first;
    }

    /**
     * 段间空行：块与块之间空一行；第一块之前不加（外层 {@code builder.blank()} 已经给过）。
     *
     * <p>旧工程每个 append 方法自己 {@code tooltip.add("")}，因此「达成句 / 进度块 / 进化提示」
     * 之间各有一行空白；这里把这件事收口成一个调用，避免空行数量随分支漂移。</p>
     */
    private static void separate(List<Component> lines) {
        if (!lines.isEmpty()) {
            lines.add(Component.literal(""));
        }
    }

    /** 追加进度块（标题 + 条件行）；全工程的「达成条件：」标题只在 {@link #headerLine()} 的调用点产生。 */
    private static void appendProgressBlock(String id, List<Component> lines) {
        XlAchievementDefinition definition = XlvbClientAchievements.definition(id);
        if (definition == null) {
            return;
        }
        separate(lines);
        lines.add(headerLine());
        if (!XlvbClientAchievementProgress.isSynced()) {
            lines.add(indent(Component.translatable(PREFIX + "awaiting_sync").withStyle(ChatFormatting.GRAY)));
            return;
        }
        int shown = appendConditions(definition, lines);
        if (shown == 0) {
            // 条件全部无法本地描述（例如只剩 stat）时，至少给出总进度
            lines.add(indent(Component.translatable(PREFIX + "cond_progress").withStyle(ChatFormatting.GRAY)
                    .append(Component.literal(": " + XlvbClientAchievementProgress.progress(id))
                            .withStyle(ChatFormatting.GREEN))));
        }
    }

    /**
     * 该变体是某条进化的<b>源</b>时，在进度块之后追加「下一次进化」提示。
     *
     * <p>照旧工程 {@code AchievementProgressRenderer#appendNextEvolutionCondition}
     * （{@code AchievementProgressRenderer.java:46-76}）：空一行后，<b>不按 Shift 只给一行灰色斜体提示</b>，
     * 按住 Shift 换成该进化成就的<b>描述</b>一行灰字——文案取自定义表的
     * {@code display.description}（长句，例如「佩戴希奥拉，隐身后使用狙击枪击杀末影龙」，
     * 见 {@link XlvbClientAchievements#description}）。
     * 成就界面的 lang 短句（{@code advancement.<命名空间>.<路径>.description}）不是这条文案的来源。
     * 这里不打印任何「达成条件：」标题，也不打印条件进度行。</p>
     *
     * <p>与旧代码的唯一差别：旧代码先 {@code tooltip.add("")} 再判断 Shift，Shift 且无描述时会留下
     * 一行悬空空行；这里只在确实要追加一行时才补空行（见 {@link #separate}）。</p>
     *
     * @param variantId {@link ItemVariantKey#of} 给出的身份键（进化源索引按变体 id 建键）
     */
    private static void appendNextEvolutionHint(String variantId, List<Component> lines) {
        String id = XlvbClientAchievements.evolveSourceForItem(variantId);
        if (id == null) {
            return;
        }
        if (!Screen.hasShiftDown()) {
            separate(lines);
            lines.add(Component.translatable(LocaleKeys.NEXT_EVOLUTION_HINT)
                    .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
            return;
        }
        Component description = XlvbClientAchievements.description(id);
        if (description == null) {
            return;
        }
        separate(lines);
        // Component 是接口，withStyle 在 MutableComponent 上：copy() 拿可变副本再染灰
        lines.add(description.copy().withStyle(ChatFormatting.GRAY));
    }

    /**
     * 该成就是否有可描述的条件块。
     *
     * <p>自动成就（{@code trigger = auto}，例如神之键 T3 的 {@code shesha_grant}）在定义表里没有
     * {@code conditions} 对象，{@link #appendProgressBlock} 会打成「达成条件：」+ 一行 0 进度；
     * 那种段落对玩家没有信息量，所以整块跳过，只保留「达成「标题」：描述」那一行。</p>
     */
    private static boolean hasConditions(String id) {
        XlAchievementDefinition definition = XlvbClientAchievements.definition(id);
        return definition != null && definition.conditions() != null;
    }

    private static Component headerLine() {
        return Component.translatable(PREFIX + "header").withStyle(ChatFormatting.DARK_GRAY);
    }

    /**
     * 逐条追加显示得出来的条件行。
     *
     * @return 实际追加的行数（0 表示没有可描述条件）
     */
    private static int appendConditions(XlAchievementDefinition definition, List<Component> lines) {
        XlAchievementDefinition.Conditions conditions = definition.conditions();
        if (conditions == null) {
            return 0;
        }
        int count = 0;
        // ① 统计条件：标签 + 绿色当前值/目标
        if (conditions.stat() != null) {
            lines.add(conditionLine(statLabel(conditions.stat()),
                    Component.literal(XlvbClientAchievementProgress.stat(conditions.stat()) + "/"
                            + definition.targetCount()).withStyle(ChatFormatting.GREEN)));
            count++;
        }
        for (XlAchievementDefinition.ExtraStat extra : conditions.extraStats()) {
            if (extra == null || extra.stat() == null) {
                continue;
            }
            lines.add(conditionLine(statLabel(extra.stat()),
                    Component.literal(XlvbClientAchievementProgress.stat(extra.stat()) + "/"
                            + Math.max(1, extra.criteriaCount())).withStyle(ChatFormatting.GREEN)));
            count++;
        }
        // ② 击杀条件：单条显示总进度，多条按「每种 当前/目标」（旧工程同款）
        List<XlAchievementDefinition.KillCondition> kills = conditions.kills();
        if (!kills.isEmpty()) {
            if (kills.size() == 1) {
                lines.add(conditionLine(entityLabel(kills.get(0).entity()), Component
                        .literal(XlvbClientAchievementProgress.progress(definition.id().toString()) + "/"
                                + Math.max(1, kills.get(0).criteriaCount()))
                        .withStyle(ChatFormatting.GREEN)));
                count++;
            } else {
                for (XlAchievementDefinition.KillCondition kill : kills) {
                    String key = definition.id() + "|" + kill.entity();
                    lines.add(conditionLine(entityLabel(kill.entity()), Component
                            .literal(XlvbClientAchievementProgress.counter(key) + "/"
                                    + Math.max(1, kill.criteriaCount()))
                            .withStyle(ChatFormatting.GREEN)));
                    count++;
                }
            }
        }
        // ③ 群系条件：到访过给绿色群系名，没到访给红色 ???
        if (conditions.biome() != null) {
            String biomeId = conditions.biome();
            boolean visited = XlvbClientAchievementProgress.hasVisitedBiome(biomeId);
            Component value = visited
                    ? Component.literal(biomeDisplayName(biomeId)).withStyle(ChatFormatting.GREEN)
                    : Component.translatable(PREFIX + "cond_unknown").withStyle(ChatFormatting.RED);
            lines.add(conditionLine(Component.translatable(PREFIX + "cond_biome").withStyle(ChatFormatting.GRAY),
                    value));
            count++;
        }
        // ④ 维度条件（旧工程在同段里以 dimension 键输出）
        if (conditions.dimension() != null) {
            String dimensionId = conditions.dimension();
            boolean visited = XlvbClientAchievementProgress.hasVisitedDimension(dimensionId);
            Component value = visited
                    ? Component.literal(dimensionDisplayName(dimensionId)).withStyle(ChatFormatting.GREEN)
                    : Component.translatable(PREFIX + "cond_unknown").withStyle(ChatFormatting.RED);
            lines.add(conditionLine(Component.translatable(PREFIX + "cond_dimension").withStyle(ChatFormatting.GRAY),
                    value));
            count++;
        }
        // ⑤ 手持枪械类型条件：没有数值只有「拿什么武器」，仍然列出以免漏条件
        if (!conditions.holdingGunTypes().isEmpty()) {
            lines.add(conditionLine(Component.translatable(PREFIX + "cond_weapon").withStyle(ChatFormatting.GRAY),
                    gunTypesValue(conditions.holdingGunTypes())));
            count++;
        }
        return count;
    }

    /**
     * 「手持武器」条件的取值：逐个枪型 id 走 tcclib 的 {@code gun_type.tcclib.<id>} 翻译键，
     * 段间仍用 {@code " / "} 拼接，整段绿色（与其它条件的数值同色）。
     *
     * <p>未知 id（tcclib 的 lang 里没有该键，例如第三方枪包新加的类型）直接显示裸 id，
     * 不抛异常；判定沿用 {@link #statLabel} 的写法——{@code Component#getString()} 回退到 key
     * 本身即说明没有译文。分隔符用 {@link Component#literal} 生成，随后父组件统一上绿色，
     * 译文段与分隔符同色，不会出现「名字绿、斜杠白」的断层。</p>
     */
    private static Component gunTypesValue(List<String> gunTypes) {
        MutableComponent out = Component.empty();
        for (int i = 0; i < gunTypes.size(); i++) {
            if (i > 0) {
                out.append(Component.literal(" / "));
            }
            String gunType = gunTypes.get(i);
            String key = GUN_TYPE_PREFIX + gunType;
            Component label = Component.translatable(key);
            out.append(label.getString().equals(key) ? Component.literal(gunType) : label);
        }
        return out.withStyle(ChatFormatting.GREEN);
    }

    private static boolean isCompleted(String achievementId) {
        // 已达成判定由服务端下发（见 XlvbClientAchievementProgress#isCompleted）：
        // 客户端 ClientAdvancements 的 progress 表是 private，1.20.1 没有公开读取口。
        return XlvbClientAchievementProgress.isCompleted(achievementId);
    }

    private static Component indent(Component line) {
        return Component.literal("  ").append(line).withStyle(ChatFormatting.DARK_GRAY);
    }

    private static Component conditionLine(Component label, Component value) {
        return Component.literal("  ").append(label).append(Component.literal(": ")).append(value)
                .withStyle(ChatFormatting.DARK_GRAY);
    }

    /** 统计条件标签：{@code stat.xlvergilbaubles.xxx}，缺键回落原始 id。 */
    private static Component statLabel(String statId) {
        if (statId == null || statId.isBlank()) {
            return Component.translatable(PREFIX + "cond_progress");
        }
        String key = "stat." + statId.replace(':', '.');
        // 用翻译键渲染：服务端下发的是 id 而非文案，语言切换即时生效
        Component translated = Component.translatable(key);
        return translated.getString().equals(key) ? Component.literal(statId) : translated;
    }

    /** 击杀实体标签：{@code *} → 任意实体；{@code #tag} → 标签名；其余走 EntityType 翻译。 */
    private static Component entityLabel(String entity) {
        if (entity == null || entity.isEmpty() || "*".equals(entity)) {
            return Component.translatable(PREFIX + "cond_any_entity");
        }
        if (entity.startsWith("#")) {
            ResourceLocation tag = ResourceLocation.tryParse(entity.substring(1));
            if (tag != null && tag.getPath().endsWith("undead")) {
                return Component.translatable(PREFIX + "cond_undead");
            }
            return Component.literal(entity);
        }
        ResourceLocation id = ResourceLocation.tryParse(entity);
        var type = id == null ? null
                : net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.get(id);
        return type == null ? Component.literal(entity) : type.getDescription();
    }

    /** 群系名：{@code biome.} 描述键，缺键回落原始 id。 */
    private static String biomeDisplayName(String biomeId) {
        ResourceLocation id = ResourceLocation.tryParse(biomeId);
        if (id == null) {
            return biomeId;
        }
        String key = net.minecraft.Util.makeDescriptionId("biome", id);
        String translated = Component.translatable(key).getString();
        return translated.equals(key) ? biomeId : translated;
    }

    /** 维度名：{@code dimension.} 描述键，缺键回落原始 id。 */
    private static String dimensionDisplayName(String dimensionId) {
        ResourceLocation id = ResourceLocation.tryParse(dimensionId);
        if (id == null) {
            return dimensionId;
        }
        String key = net.minecraft.Util.makeDescriptionId("dimension", id);
        String translated = Component.translatable(key).getString();
        return translated.equals(key) ? dimensionId : translated;
    }

    /** 供其他客户端类复用的键前缀。 */
    public static String keyPrefix() {
        return PREFIX;
    }

    /** 语言键集合（避免拼写漂移；lang 文件里必须有对应项）。 */
    public static final class LocaleKeys {
        public static final String PREFIX = XlvbAchievementTooltip.PREFIX;
        /** 固定句「达成「%1$s」：%2$s」（旧工程 {@code tcc.tooltip.how_to_obtain}）。 */
        public static final String HOW_TO_OBTAIN = PREFIX + "how_to_obtain";
        /** 固定句折行后的首行「达成「%1$s」：」（旧工程 {@code tcc.tooltip.how_to_obtain_title}）。 */
        public static final String HOW_TO_OBTAIN_TITLE = PREFIX + "how_to_obtain_title";
        /** 固定句折行后的描述行（旧工程 {@code tcc.tooltip.how_to_obtain_body}）。 */
        public static final String HOW_TO_OBTAIN_BODY = PREFIX + "how_to_obtain_body";
        /** 进化源物品上、未按住 Shift 时的提示行（旧工程 {@code tcc.tooltip.next_evolution_hint}）。 */
        public static final String NEXT_EVOLUTION_HINT = PREFIX + "next_evolution_hint";

        private LocaleKeys() {
        }
    }
}
