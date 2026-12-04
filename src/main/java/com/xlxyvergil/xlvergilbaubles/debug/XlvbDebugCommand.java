package com.xlxyvergil.xlvergilbaubles.debug;

import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.xlxyvergil.tcclib.variant.VariantDatapackSource;
import com.xlxyvergil.tcclib.variant.VariantDefinition;
import com.xlxyvergil.tcclib.variant.VariantStacks;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.items.ZhenWo;
import net.minecraft.commands.Commands;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.registries.ForgeRegistries;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.type.capability.ICuriosItemHandler;

import java.util.List;

/**
 * 仅在开发期使用的双端实测辅助命令（<b>默认不注册</b>）。
 *
 * <p><b>为什么需要它：</b>变体饰品靠物品 NBT 决定身份，原版 {@code /give} 写不出合法变体栈，
 * 而 {@code /curios} 之类的第三方命令在没有装对应 mod 时也不可用；手工把变体塞进饰品槽位
 * 只能靠代码。<b>本类因此只做两件事</b>：① 把变体栈装进/清出饰品槽位；② 读取玩家状态并把
 * 判定结果打成 {@code [XLVC] ...} 标记行 —— 它不改变任何玩法数值、不加效果、不改伤害。</p>
 *
 * <p><b>开关：</b>只有 JVM 参数 {@code -Dxlvb.debug=true} 时 {@link #isEnabled()} 才为真，
 * {@link #onRegisterCommands(RegisterCommandsEvent)} 直接返回，命令树里根本没有
 * {@code /xlvbdebug}。该参数由 {@code build.gradle} 的 runs 段按 {@code gradle.properties}
 * 的 {@code xlvb_debug} 注入，交付态为 {@code false}。</p>
 */
public final class XlvbDebugCommand {

    /** 系统属性名；与 build.gradle 里 jvmArgument 的字面量必须逐字一致。 */
    private static final String PROPERTY = "xlvb.debug";

    private XlvbDebugCommand() {
    }

    /** 调试命令是否启用（每次注册时读一次系统属性）。 */
    public static boolean isEnabled() {
        return Boolean.getBoolean(PROPERTY);
    }

    /** 挂在游戏总线上的注册入口；未启用时什么也不做。 */
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        if (!isEnabled()) {
            return;
        }
        event.getDispatcher().register(Commands.literal("xlvbdebug")
                .requires(source -> source.hasPermission(2))

                // 装变体：/xlvbdebug equip <itemId> <variantId>
                .then(Commands.literal("equip")
                        .then(Commands.argument("itemId", StringArgumentType.string())
                                .then(Commands.argument("variantId", StringArgumentType.string())
                                        .executes(ctx -> equip(ctx.getSource(),
                                                StringArgumentType.getString(ctx, "itemId"),
                                                StringArgumentType.getString(ctx, "variantId"))))))

                // 清空全部饰品槽位（阴性对照用）
                .then(Commands.literal("clear")
                        .executes(ctx -> clear(ctx.getSource())))

                // 触发真我结界：/xlvbdebug barrier
                .then(Commands.literal("barrier")
                        .executes(ctx -> barrier(ctx.getSource())))

                // 水面/岩浆行走判定：/xlvbdebug probe <water|lava|none> <surfaceY>
                .then(Commands.literal("probe")
                        .then(Commands.argument("kind", StringArgumentType.word())
                                .then(Commands.argument("surfaceY", DoubleArgumentType.doubleArg())
                                        .executes(ctx -> probe(ctx.getSource(),
                                                StringArgumentType.getString(ctx, "kind"),
                                                DoubleArgumentType.getDouble(ctx, "surfaceY"))))))

                // 半径内经验球计数：/xlvbdebug orbs <radius>
                .then(Commands.literal("orbs")
                        .then(Commands.argument("radius", DoubleArgumentType.doubleArg())
                                .executes(ctx -> orbs(ctx.getSource(),
                                        DoubleArgumentType.getDouble(ctx, "radius"))))));
    }

    // ------------------------------------------------------------------ 子命令

    private static int equip(CommandSourceStack source, String itemId, String variantId) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            return fail(source, "必须由玩家执行");
        }
        // 允许省略命名空间（aponia → xlvergilbaubles:aponia）；注意 Forge 对未知 id 返回
        // Items.AIR 而不是 null，只判 null 会把「拼错 id」误报成「变体未装载」。
        String fullItemId = itemId.indexOf(':') >= 0 ? itemId : "xlvergilbaubles:" + itemId;
        Item item = ForgeRegistries.ITEMS.getValue(new ResourceLocation(fullItemId));
        if (item == null || item == Items.AIR) {
            return fail(source, "未知物品: " + fullItemId);
        }
        ItemStack stack = VariantStacks.of(item, variantId);
        if (stack.isEmpty()) {
            return fail(source, "变体栈构造失败（变体未装载?）: " + variantId);
        }
        VariantDefinition definition = VariantDatapackSource.get(variantId);
        String slot = definition == null || definition.slot() == null ? "tcc_3rd" : definition.slot();

        final String finalSlot = slot;
        ICuriosItemHandler inv = CuriosApi.getCuriosInventory(player).orElse(null);
        if (inv == null) {
            return fail(source, "玩家没有 curios 能力");
        }
        // setEquippedCurio 会走 Curios 的装备流程（触发 canEquip / onEquip），
        // 因此这一步同时验证了「变体栈能不能装」这件业务事实。
        inv.setEquippedCurio(finalSlot, 0, stack);
        ItemStack now = inv.getStacksHandler(finalSlot)
                .map(handler -> handler.getStacks().getStackInSlot(0))
                .orElse(ItemStack.EMPTY);
        if (now.isEmpty()) {
            return fail(source, "装备被拒（canEquip 返回 false）：" + finalSlot);
        }
        Xlvergilbaubles.LOGGER.info("[XLVC] EQUIP slot={} item={} variant={} stack={}",
                finalSlot, itemId, variantId, now);
        player.displayClientMessage(Component.literal("[XLVC] EQUIP " + finalSlot + " " + variantId), false);
        source.sendSuccess(() -> Component.literal("[XLVC] EQUIP " + finalSlot + " " + variantId), true);
        return 1;
    }

    private static int clear(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            return fail(source, "必须由玩家执行");
        }
        ICuriosItemHandler inv = CuriosApi.getCuriosInventory(player).orElse(null);
        if (inv == null) {
            return fail(source, "玩家没有 curios 能力");
        }
        int cleared = 0;
        for (var entry : inv.getCurios().entrySet()) {
            var handler = entry.getValue().getStacks();
            for (int i = 0; i < handler.getSlots(); i++) {
                if (!handler.getStackInSlot(i).isEmpty()) {
                    handler.setStackInSlot(i, ItemStack.EMPTY);
                    cleared++;
                }
            }
        }
        final int finalCleared = cleared;
        Xlvergilbaubles.LOGGER.info("[XLVC] CLEAR removed={}", finalCleared);
        source.sendSuccess(() -> Component.literal("[XLVC] CLEAR removed=" + finalCleared), true);
        return 1;
    }

    private static int barrier(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            return fail(source, "必须由玩家执行");
        }
        ZhenWo.activateByKey(player);
        boolean active = ZhenWo.isInsideActiveBarrier(player);
        Xlvergilbaubles.LOGGER.info("[XLVC] BARRIER active={}", active);
        source.sendSuccess(() -> Component.literal("[XLVC] BARRIER active=" + active), true);
        return active ? 1 : 0;
    }

    /**
     * 延迟 40 tick 后判定水面/岩浆行走。
     *
     * <p>判定口径（明确写死，避免「跑一次就算过」）：
     * 站立成功 = {@code onGround} 为真且 {@code |y - surfaceY| < 0.35}；
     * 下沉 = {@code y < surfaceY - 0.8} 或 {@code isInWater}（岩浆用 {@code isInLava}）。</p>
     */
    private static int probe(CommandSourceStack source, String kind, double surfaceY) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            return fail(source, "必须由玩家执行");
        }
        double startY = player.getY();
        source.getServer().tell(new TickTask(40, () -> {
            boolean inWater = player.isInWater();
            boolean inLava = player.isInLava();
            double y = player.getY();
            boolean onGround = player.onGround();
            boolean floating = onGround && Math.abs(y - surfaceY) < 0.35D;
            boolean sank = y < surfaceY - 0.8D || inWater || inLava;
            String marker;
            if ("water".equals(kind)) {
                marker = floating && !inWater ? "[XLVC] OK_FLUID_WATER" : "[XLVC] FAIL_FLUID_WATER";
            } else if ("lava".equals(kind)) {
                marker = floating && !inLava ? "[XLVC] OK_FLUID_LAVA" : "[XLVC] FAIL_FLUID_LAVA";
            } else {
                marker = sank ? "[XLVC] OK_FLUID_NONE_SINKS" : "[XLVC] FAIL_FLUID_NONE_FLOATS";
            }
            Xlvergilbaubles.LOGGER.info(
                    "{} kind={} startY={} y={} surfaceY={} onGround={} inWater={} inLava={}",
                    marker, kind, startY, y, surfaceY, onGround, inWater, inLava);
            player.displayClientMessage(Component.literal(marker), false);
        }));
        source.sendSuccess(() -> Component.literal("[XLVC] probe scheduled kind=" + kind
                + " surfaceY=" + surfaceY + " (40 ticks)"), true);
        return 1;
    }

    /** 统计玩家半径内经验球数量，供结界「不落经验球」断言使用。 */
    private static int orbs(CommandSourceStack source, double radius) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            return fail(source, "必须由玩家执行");
        }
        AABB box = player.getBoundingBox().inflate(radius);
        List<ExperienceOrb> orbs = player.level().getEntitiesOfClass(ExperienceOrb.class, box);
        int count = orbs.size();
        Xlvergilbaubles.LOGGER.info("[XLVC] ORBS radius={} count={}", radius, count);
        source.sendSuccess(() -> Component.literal("[XLVC] ORBS " + count), false);
        return count;
    }

    private static int fail(CommandSourceStack source, String message) {
        Xlvergilbaubles.LOGGER.warn("[XLVC] FAIL {}", message);
        source.sendFailure(Component.literal("[XLVC] " + message));
        return 0;
    }
}
