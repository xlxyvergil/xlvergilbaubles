package com.xlxyvergil.xlvergilbaubles.items;

import java.util.List;
import java.util.UUID;

import javax.annotation.Nullable;

import com.xlxyvergil.tcclib.api.items.IBindable;
import com.xlxyvergil.tcclib.compat.maid.MaidCompat;
import com.xlxyvergil.tcclib.util.CurioSearchHelper;
import com.xlxyvergil.tcclib.util.ItemNbtHelper;
import com.xlxyvergil.tcclib.variant.CurioVariantItem;
import com.xlxyvergil.tcclib.variant.VariantDefinition;
import com.xlxyvergil.tcclib.variant.VariantModifier;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.config.XlvbConfig;
import com.xlxyvergil.xlvergilbaubles.growth.XlGrowthCounter;
import com.xlxyvergil.xlvergilbaubles.registry.KeyTier;

import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.registries.ForgeRegistries;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.type.capability.ICurio.DropRule;

/**
 * 神之键 / 逐火之蛾饰品的绑定语义层（本 mod 私有，tcclib 中没有这一层）。
 *
 * <p>继承链：{@code BaseCurioItem}（tcclib，属性引擎）→ {@code CurioVariantItem}（tcclib，变体机制）
 * → 本类（xlvb，绑定语义）→ 26 个具体饰品类。</p>
 *
 * <p>绑定语义四件事，缺一件就会出可玩性问题：</p>
 * <ol>
 *   <li><b>绑定标记</b>：装备时把 {@link #TAG_BOUND} / {@link #TAG_BOUND_PLAYER} /
 *       {@link #TAG_BOUND_PLAYER_NAME} 写进物品 NBT，此后只有该玩家能装；</li>
 *   <li><b>掉落规则</b>：玩家身上的绑定饰品绝不掉落（{@link DropRule#ALWAYS_KEEP}），
 *       女仆身上照常掉落（{@link DropRule#DEFAULT}）；</li>
 *   <li><b>卸载门禁</b>：只有档位被配置为可卸、或背包里有崩坏结晶、或创造模式才放行；</li>
 *   <li><b>绑定提示</b>：{@link IBindable#getBindHint(ItemStack)} 由 tcclib 的
 *       {@code LibClientTooltip} 在 {@code isBound} 为真时追加。</li>
 * </ol>
 *
 * <p><b>禁用清单</b>（本类内一律不出现）：{@code TccItems}、{@code com.xlxyvergil.tcc.} 的任何
 * import、硬编码档位数字、对具体饰品类（{@code Xiora}/{@code ZhenWo}…）的 {@code instanceof}。
 * 档位一律经 {@link KeyTier#tierOf(ItemStack)} 现读变体 JSON 的 {@code tier} 字段。</p>
 */
public class XlBoundCurioItem extends CurioVariantItem implements IBindable {

    // ------------------------------------------------------------------ NBT 键

    /** 是否已绑定（缺省视为未绑定）。 */
    public static final String TAG_BOUND = "IsBound";
    /** 绑定归属玩家的 UUID 字符串。 */
    public static final String TAG_BOUND_PLAYER = "BoundPlayer";
    /** 绑定归属玩家的名字，仅用于显示。 */
    public static final String TAG_BOUND_PLAYER_NAME = "BoundPlayerName";

    // ------------------------------------------------------------------ 常量

    /**
     * 受「需崩坏结晶」限制的槽位。
     *
     * <p>刻意<b>不含</b> {@code tcc_kb}：空白之键可以免费取回，其子类把 {@link #canUnequip}
     * 覆写成恒 {@code true}（见 {@link #isUnequipBlocked}）。</p>
     */
    private static final String[] BOUND_SLOT_IDS = {"tcc_3rd", "tcc_tdk"};

    /**
     * 崩坏结晶的注册名。
     *
     * <p>用注册名而不是类引用：崩坏结晶在本工程注册为 {@code xlvergilbaubles:collapse_crystal}
     * （{@code registry.XlItems}），按 id 判定可以让物品基类不依赖注册表，换注册名或换物品类时
     * 只改这一处。为了同时认旧工程仍在使用的 {@code tcc:collapse_crystal}，
     * 这里只比 path、不比命名空间。</p>
     */
    private static final String COLLAPSE_CRYSTAL_PATH = "collapse_crystal";

    public XlBoundCurioItem(Properties properties) {
        // 所有神之键 / 逐火之蛾饰品都不被火/岩浆烧毁（旧版 T3 抗火，这里统一到基类）。
        super(properties.fireResistant());
    }

    // ================================================================== 1. 绑定标记

    /**
     * 首次装备时把归属玩家写进 NBT。
     *
     * <p>与旧 {@code tcc.items.BoundCurioItem#bindIfNeeded} 逐条对齐：</p>
     * <ul>
     *   <li>只对 {@link Player} 绑定 —— 女仆佩戴时<b>不</b>写绑定，所以女仆身上永远没有主人锁定；</li>
     *   <li>幂等：已经 {@code IsBound=true} 时直接返回，不覆盖原归属（换绑是独立逻辑）。</li>
     * </ul>
     *
     * <p>可被子类覆写以支持「空白之键」这类不绑定的特例；契约要求可见性至少 protected，
     * 这里取 protected 并在 {@link #onEquip} 调用。</p>
     */
    protected void bindIfNeeded(LivingEntity entity, ItemStack stack) {
        if (!(entity instanceof Player player) || stack.isEmpty()) {
            return;
        }
        if (isBound(stack)) {
            return;
        }
        String uuid = player.getStringUUID();
        String name = player.getGameProfile().getName();
        ItemNbtHelper.updateTag(stack, tag -> {
            if (tag.getBoolean(TAG_BOUND)) {
                return;
            }
            tag.putBoolean(TAG_BOUND, true);
            tag.putString(TAG_BOUND_PLAYER, uuid);
            tag.putString(TAG_BOUND_PLAYER_NAME, name);
        });
    }

    /** 装备钩子：先绑定，再交给父类施加属性与副作用（顺序与旧实现一致）。 */
    @Override
    public void onEquip(SlotContext slotContext, ItemStack prevStack, ItemStack stack) {
        bindIfNeeded(slotContext.entity(), stack);
        ensureCapCounters(stack);
        super.onEquip(slotContext, prevStack, stack);
    }

    /** 是否已被绑定。覆写 {@link IBindable} 的默认实现，真正读 NBT。 */
    @Override
    public boolean isBound(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        CompoundTag tag = ItemNbtHelper.getTag(stack);
        return tag != null && tag.getBoolean(TAG_BOUND);
    }

    /** 绑定的玩家 UUID 字符串；未绑定时为空串。 */
    public static String boundPlayerId(ItemStack stack) {
        CompoundTag tag = stack.isEmpty() ? null : ItemNbtHelper.getTag(stack);
        return tag == null ? "" : tag.getString(TAG_BOUND_PLAYER);
    }

    /** 绑定的玩家名；未绑定时为空串（tooltip / 提示用）。 */
    public static String boundPlayerName(ItemStack stack) {
        CompoundTag tag = stack.isEmpty() ? null : ItemNbtHelper.getTag(stack);
        return tag == null ? "" : tag.getString(TAG_BOUND_PLAYER_NAME);
    }

    // ================================================================== 2. 掉落规则

    /**
     * 死亡掉落规则：玩家身上的绑定饰品永不掉落，女仆身上的照常按原版规则掉落。
     *
     * <p>旧实现用 {@code MaidCompat.isMaid} 判定，这里按契约用
     * {@link MaidCompat#isPlayerOrMaid}：它等于 {@code instanceof Player || isMaid}，
     * 所以「是玩家/女仆之一但不是玩家」恰好等价于「持有者是女仆」，并且 TLM 未加载时
     * 稳定返回 false —— 不会因为反射失败把玩家饰品误判成女仆饰品。</p>
     */
    @Override
    public DropRule getDropRule(SlotContext slotContext, DamageSource source, int lootingLevel,
                                boolean recentlyHit, ItemStack stack) {
        LivingEntity wearer = slotContext == null ? null : slotContext.entity();
        if (wearer != null && !(wearer instanceof Player) && MaidCompat.isPlayerOrMaid(wearer)) {
            return DropRule.DEFAULT;
        }
        return DropRule.ALWAYS_KEEP;
    }

    // ================================================================== 3. 卸载门禁

    /**
     * 能否卸下。六个放行分支，任一成立即放行：
     * <ol>
     *   <li>{@code slotContext} 为空（无上下文，别拦）；</li>
     *   <li>女仆且已濒死 —— 死亡流程必须能脱下，否则物品卡在尸体上；</li>
     *   <li>解析不到归属玩家 —— 非玩家/无主女仆载体，不施加限制；</li>
     *   <li>创造模式 —— 便于测试与搭建；</li>
     *   <li>不在 {@link #BOUND_SLOT_IDS} 内的槽位（空白之键的 {@code tcc_kb}）；</li>
     *   <li>当前档位允许直接卸下，或背包里有可用的崩坏结晶。</li>
     * </ol>
     *
     * <p><b>可见性说明</b>：契约要求本方法 {@code protected} 且不可 {@code final}，但
     * {@code ICurioItem#canUnequip} 是 <b>接口方法</b>（Curios 的 public default），Java 不允许
     * 实现方收窄可见性，因此这里只能是 {@code public}。保持 <b>非 final</b>，并把判定下沉到
     * {@link #isUnequipBlocked} 这个 protected 钩子：子类既可覆写本方法置恒 {@code true}，
     * 也可只覆写钩子。</p>
     */
    @Override
    public boolean canUnequip(SlotContext slotContext, ItemStack stack) {
        return !isUnequipBlocked(slotContext, stack);
    }

    /** 门禁判定（返回 true 表示「禁止卸下」），供子类覆写的 protected 钩子。 */
    protected boolean isUnequipBlocked(SlotContext slotContext, ItemStack stack) {
        if (slotContext == null) {
            return false;
        }
        LivingEntity wearer = slotContext.entity();
        // 女仆死亡时放行，否则饰品会卡在尸体上。
        if (wearer != null && MaidCompat.isMaid(wearer) && wearer.isDeadOrDying()) {
            return false;
        }
        Player owner = resolveOwner(slotContext);
        if (owner == null) {
            return false;
        }
        if (owner.isCreative()) {
            return false;
        }
        if (!isBoundSlot(slotContext)) {
            return false;
        }
        // 旧实现的例外：档位可卸，或持有崩坏结晶（卸下时消耗一个，见 onUnequip）。
        return !isTierRemovable(stack) && !hasCollapseCrystal(owner);
    }

    /**
     * 卸下钩子：走 {@link #canUnequip} 放行但<b>不是</b>靠档位豁免时，消耗一枚崩坏结晶。
     *
     * <p>必须与 {@link #isUnequipBlocked} 用同一套条件，否则会出现「门禁说要有结晶、真卸下却没扣」
     * 的免费开门。</p>
     */
    @Override
    public void onUnequip(SlotContext slotContext, ItemStack newStack, ItemStack stack) {
        if (slotContext != null) {
            LivingEntity wearer = slotContext.entity();
            boolean maidDying = wearer != null && MaidCompat.isMaid(wearer) && wearer.isDeadOrDying();
            Player owner = resolveOwner(slotContext);
            if (owner != null && !owner.isCreative() && isBoundSlot(slotContext)
                    && !maidDying && !isTierRemovable(stack)) {
                consumeCollapseCrystal(owner);
            }
        }
        super.onUnequip(slotContext, newStack, stack);
    }

    /**
     * 当前档位是否允许直接卸下（无需崩坏结晶）。
     *
     * <p>档位来自变体 JSON 的 {@code tier} 字段（经 {@link KeyTier}）。</p>
     *
     * <p><b>{@link KeyTier#NONE} 一律放行卸下。</b>取不到档位只可能是"变体定义没装载"——
     * 数据包缺失、JSON 写坏被整条拒绝、或有人绕开本模组注册的工厂。这几种情况该饰品<b>本来就没有任何效果</b>，
     * 再把它锁在槽位里只会让玩家拿着一件既没效果又卸不下来的东西，凑齐崩坏结晶也解不开；
     * 数据写错是我们的事故，不该由玩家承担。所以这里开闸并 warn 一次，把缺口暴露在日志里。</p>
     */
    protected static boolean isTierRemovable(ItemStack stack) {
        return switch (KeyTier.tierOf(stack)) {
            case T1 -> XlvbConfig.TIER1_CURIO_REMOVABLE.get();
            case T2 -> XlvbConfig.TIER2_CURIO_REMOVABLE.get();
            case T3 -> XlvbConfig.TIER3_CURIO_REMOVABLE.get();
            case SPECIAL -> XlvbConfig.SPECIAL_CURIO_REMOVABLE.get();
            case NONE -> {
                KeyTier.warnUnknownVariant(stack);
                yield true;
            }
        };
    }

    /**
     * 是否是可当「钥匙」用的崩坏结晶：注册名 path 匹配，且<b>不带任何 NBT</b>。
     *
     * <p>带 NBT 的结晶可能是玩家的收藏品或被别的模组标记过的物品，不能拿来当消耗品
     * （旧实现同样要求 {@code tag == null || tag.isEmpty()}）。</p>
     */
    protected static boolean isConsumableCrystal(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        ResourceLocation id = ForgeRegistries.ITEMS.getKey(stack.getItem());
        if (id == null || !COLLAPSE_CRYSTAL_PATH.equals(id.getPath())) {
            return false;
        }
        CompoundTag tag = ItemNbtHelper.getTag(stack);
        return tag == null || tag.isEmpty();
    }

    /** 背包里只要有一个未附加 NBT 的崩坏结晶就算持有。 */
    protected static boolean hasCollapseCrystal(Player player) {
        return findCrystalSlot(player) >= 0;
    }

    /** 卸下时消耗一个崩坏结晶。 */
    protected static void consumeCollapseCrystal(Player player) {
        int slot = findCrystalSlot(player);
        if (slot >= 0) {
            player.getInventory().getItem(slot).shrink(1);
        }
    }

    /**
     * 找第一个可消耗的崩坏结晶所在槽位；找不到返回 -1。
     *
     * <p>用 {@code getContainerSize()/getItem()} 而不是 {@code items} 字段：前者覆盖主背包、
     * 护甲与副手，与旧实现的扫描范围逐格一致。</p>
     */
    private static int findCrystalSlot(Player player) {
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            if (isConsumableCrystal(player.getInventory().getItem(slot))) {
                return slot;
            }
        }
        return -1;
    }

    // ================================================================== 4. 绑定提示

    /**
     * 绑定提示：由 tcclib 的 {@code LibClientTooltip} 在 {@link #isBound} 为真时追加一行。
     *
     * <p>未绑定的物品不会被调用（tcclib 先判 {@code isBound}），但为了防住外部直接调用，
     * 这里也返回「需要崩坏结晶才能卸下」那条提示。</p>
     */
    @Nullable
    @Override
    public Component getBindHint(ItemStack stack) {
        if (!isBound(stack)) {
            return Component.translatable("tooltip.xlvergilbaubles.requires_collapse_crystal")
                    .withStyle(ChatFormatting.RED);
        }
        String name = boundPlayerName(stack);
        if (name.isEmpty()) {
            return Component.translatable("tooltip.xlvergilbaubles.bound_unknown")
                    .withStyle(ChatFormatting.RED);
        }
        return Component.translatable("tooltip.xlvergilbaubles.bound", name)
                .withStyle(ChatFormatting.RED);
    }

    /**
     * 补一行「使用后，需要拥有崩坏结晶，才可卸下」。
     *
     * <p>只在「绑定且当前档位不可直接卸」时出现 —— 档位可卸的物品不该吓唬玩家。已绑定的
     * 归属信息不在这里追加：库的 {@code LibClientTooltip} 会读 {@link #getBindHint} 画那一行，
     * 这里再写一次会重复。</p>
     */
    @Override
    protected void appendVariantTooltip(ItemStack stack, @Nullable Level level, List<Component> tooltip,
                                        TooltipFlag flag, VariantDefinition definition) {
        super.appendVariantTooltip(stack, level, tooltip, flag, definition);
        if (requiresCollapseCrystal(stack)) {
            tooltip.add(Component.translatable("tooltip.xlvergilbaubles.requires_collapse_crystal")
                    .withStyle(ChatFormatting.RED));
        }
    }

    /** 卸下是否必须消耗崩坏结晶（供 tooltip 与门禁共用同一判据）。 */
    public boolean requiresCollapseCrystal(ItemStack stack) {
        return isBound(stack) && !isTierRemovable(stack);
    }

    // ================================================================== 5. 归属校验

    /**
     * 装备前置：已绑定且归属不是当前载体玩家时拒绝。
     *
     * <p>顺序是「归属判定 <b>与</b> 父类判定」—— 父类负责无效变体、槽位标识、同物品去重与互斥表，
     * 不能被这里的返回值短路掉。</p>
     */
    @Override
    public boolean canEquip(SlotContext slotContext, ItemStack stack) {
        return canEquipOwner(slotContext, stack) && super.canEquip(slotContext, stack);
    }

    /** 归属校验：未绑定 / 无归属玩家 → 放行；已绑定但归属不同 → 拒绝。 */
    protected static boolean canEquipOwner(SlotContext slotContext, ItemStack stack) {
        CompoundTag tag = stack.isEmpty() ? null : ItemNbtHelper.getTag(stack);
        if (tag == null || !tag.getBoolean(TAG_BOUND)) {
            return true;
        }
        Player owner = resolveOwner(slotContext);
        if (owner == null) {
            return true;
        }
        String boundPlayer = tag.getString(TAG_BOUND_PLAYER);
        return boundPlayer.isEmpty() || boundPlayer.equals(owner.getStringUUID());
    }

    /**
     * 解析「归属玩家」：玩家本人，或女仆的主人。
     *
     * <p>与 tcclib 枪械触发器的约定一致 —— 女仆身上发生的一切都记在主人名下。</p>
     */
    @Nullable
    protected static Player resolveOwner(SlotContext slotContext) {
        LivingEntity wearer = slotContext == null ? null : slotContext.entity();
        if (wearer == null) {
            return null;
        }
        return MaidCompat.resolveOwnerPlayer(wearer);
    }

    /** 当前槽位是否受「需崩坏结晶」限制。 */
    protected static boolean isBoundSlot(SlotContext slotContext) {
        String identifier = slotContext.identifier();
        if (identifier == null) {
            return false;
        }
        for (String slotId : BOUND_SLOT_IDS) {
            if (slotId.equals(identifier)) {
                return true;
            }
        }
        return false;
    }

    // ================================================================== 共用工具

    /** 「效果名 + 罗马数字等级」一行（旧 {@code formatEffectTooltip} 的等价实现）。 */
    protected static MutableComponent effectLine(MobEffect effect, int amplifier) {
        int level = amplifier + 1;
        Component levelText = level <= 10
                ? Component.translatable("enchantment.level." + level)
                : Component.literal(String.valueOf(level));
        return Component.translatable(effect.getDescriptionId()).append(" ").append(levelText);
    }

    /** 找出佩戴在身上（任意槽位）的这一件饰品；未佩戴返回 {@link ItemStack#EMPTY}。 */
    protected ItemStack findWornStack(LivingEntity entity) {
        return CurioSearchHelper.findFirstEquippedStack(entity, stack -> stack.getItem() == this);
    }

    /** 是否佩戴着（任意槽位）。 */
    protected boolean isWorn(LivingEntity entity) {
        return !findWornStack(entity).isEmpty();
    }

    /**
     * 变体 + 属性 → 稳定 UUID（RFC 4122 v3，同一组合在任何运行/机器上恒定）。
     *
     * <p>本工程不兼容旧存档，因此不再照抄旧工程的魔数 UUID；唯一要求是「同一
     * (变体, 属性) 永远得到同一个 UUID」—— 否则卸下时摘不掉、重装时叠出第二份修饰符。
     * 派生走 tcclib 的 {@link VariantModifier#derive}（{@code nameUUIDFromBytes("变体id|属性id")}），
     * 只用它的派生能力，<b>不用</b> {@code apply/remove}（那是数据驱动属性表走的另一条路）。</p>
     */
    protected static UUID uuidFor(String variantId, Attribute attribute) {
        ResourceLocation attrId = BuiltInRegistries.ATTRIBUTE.getKey(attribute);
        return VariantModifier.derive(new ResourceLocation(Xlvergilbaubles.MODID, variantId), attrId);
    }

    // ================================================================== 扩展点

    /**
     * 装备时确保「本档成长闸门计数」NBT 存在。
     *
     * <p><b>成长规则已按设计决定舍弃</b>（旧 25 条「击杀 / 生存天数 / 维度停留 / 附魔 → 虚数抗性」
     * 规则不移植），因此本档闸门键<b>没有任何写入方</b>，这里补进去的只是 {@code 0.0} 占位。
     * 保留它的理由只有一个：进化时目标档要能明确地「从 0 开始」，而
     * {@code XlEvolutionExecutor} 进化后会调 {@link XlGrowthCounter#reset} 清旧键 ——
     * 「先建再清」比「什么都不做、让旧存档的残留键跟着整份 NBT 复制过去」可控。</p>
     *
     * <p>键的形状由 {@link XlGrowthCounter} 统一定义：进度键跨档共用
     * {@code Progress_<item_id>}、闸门键每档一份 {@code CapCounter_<item_id>_<tier>_imaginary}。
     * 已有值不动（旧 {@code BoundCurioItem:192-196} 同款）。</p>
     */
    protected void ensureCapCounters(ItemStack stack) {
        XlGrowthCounter.ensure(stack);
    }
}
