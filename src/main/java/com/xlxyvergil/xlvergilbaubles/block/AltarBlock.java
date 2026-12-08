package com.xlxyvergil.xlvergilbaubles.block;

import com.xlxyvergil.xlvergilbaubles.altar.AltarDiagnostics;
import com.xlxyvergil.xlvergilbaubles.altar.AltarPedestals;
import com.xlxyvergil.xlvergilbaubles.altar.AltarRecipe;
import com.xlxyvergil.xlvergilbaubles.altar.AltarStructure;
import com.xlxyvergil.xlvergilbaubles.altar.XlAltarRecipes;
import com.xlxyvergil.xlvergilbaubles.items.XlBoundCurioItem;
import com.mojang.serialization.MapCodec;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Vector3f;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 祭坛方块。
 *
 * <p>模型是三层八边形台座，总高 {@value #MODEL_HEIGHT_PX}/16 格。碰撞箱按三层轮廓逐层拼出，
 * 不用整格 —— 否则玩家站在旁边会被一层看不见的墙挡住。</p>
 *
 * <p>上方法阵由客户端渲染器画在方块上方，不参与碰撞（阶段 5 迁入
 * {@code client/block}；本阶段方块侧只保留 {@code RenderShape.MODEL}）。</p>
 *
 * <p>粒子走 {@code animateTick}（纯客户端、只在玩家附近调用），不为一点光尘开每 tick
 * 跑的服务端任务。</p>
 *
 * <p><b>1.21.1 改写点</b>：{@code Block#use} → {@link #useItemOn} / {@link #useWithoutItem}；
 * 配方查询改为 {@link RecipeHolder}（1.20.5 起 {@code RecipeManager} 一律返回 holder，
 * 配方 id 从 {@code holder.id()} 取，配方本体不再持有 id）。</p>
 */
public class AltarBlock extends BaseEntityBlock {

    /** 模型总高（像素）。四层台座收顶到整格高度。 */
    private static final double MODEL_HEIGHT_PX = 16.0;

    /** 与 {@code models/block/altar.json} 的三段 elements 一一对应：底盘、拉高的柱身、顶端面板。 */
    private static final VoxelShape SHAPE = Shapes.or(
            Block.box(2.0, 0.0, 2.0, 14.0, 3.0, 14.0),
            Block.box(4.0, 3.0, 4.0, 12.0, 13.0, 12.0),
            Block.box(2.0, 13.0, 2.0, 14.0, MODEL_HEIGHT_PX, 14.0));

    /** 法阵金 0xFFD27A，转成 0~1 的分量。 */
    private static final Vector3f GOLD_DUST = new Vector3f(1.0F, 0.824F, 0.478F);

    public AltarBlock() {
        // 不设 noOcclusion：祭坛要当不透明方块用，信标光柱才会被它挡住，
        // 否则光柱会从祭坛中间穿出来、再穿过上方的法阵。
        super(BlockBehaviour.Properties.of()
                .strength(3.0F, 6.0F)
                .lightLevel(state -> 12));
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    /** 1.21.1 起 {@code BaseEntityBlock} 强制交出方块编解码器；祭坛没有可序列化状态。 */
    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return simpleCodec(properties -> new AltarBlock());
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return SHAPE;
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        // 碰撞箱保持矮的，玩家照旧能走上祭坛 —— 挡光柱靠的是下面的 getLightBlock，
        // 和碰撞形状无关。
        return SHAPE;
    }

    /**
     * 遮挡光照：返回 15 表示「完全不透明」，光穿不过去。
     *
     * <p>这是信标光柱在头顶被截断的真正判据 —— 光柱是渲染层的光束，它查的是
     * {@code getLightBlock} 而不是 {@code isSolid}。祭坛的模型只有一整格高，
     * 默认的遮挡值和矮模型一起让光柱直接从顶部穿出去。</p>
     *
     * <p>它同时影响面剔除，所以下面把遮挡形状设成空，避免相邻方块的面被误剔。</p>
     */
    @Override
    public int getLightBlock(BlockState state, BlockGetter level, BlockPos pos) {
        return 15;
    }

    /**
     * 遮挡形状：空。
     *
     * <p>{@link #getLightBlock} 返回 15 会让渲染器把祭坛当成完全不透明，
     * 进而剔除相邻方块朝向它的面、并在它后面剔除别的几何。这里明确声明「不遮挡任何形状」，
     * 面剔除回到按模型判断，祭坛周围的方块和实体不再出现缺面。</p>
     */
    @Override
    public VoxelShape getOcclusionShape(BlockState state, BlockGetter level, BlockPos pos) {
        return Shapes.empty();
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new AltarBlockEntity(pos, state);
    }

    /**
     * 服务端 tick：驱动仪式状态机。客户端不需要 ticker —— 动画由
     * {@link AltarBlockEntity#getTimer()} 推算，该值每 tick 经 block entity update 同步。
     */
    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
                                                                 BlockEntityType<T> type) {
        if (level.isClientSide) {
            return null;
        }
        return (lvl, pos, st, be) -> {
            if (be instanceof AltarBlockEntity altar) {
                altar.serverTick();
            }
        };
    }

    /**
     * 右手持物右键祭坛：放入目标物，并在放入那一刻做全部条件检测。
     *
     * <p>流程（全部在服务端）：</p>
     * <ol>
     *   <li>仪式进行中 → 提示忙，拒绝；</li>
     *   <li>槽里已有目标物 → 提示满，拒绝；</li>
     *   <li>否则 {@link #tryInsert}：信标 → 材料 → 目标物 → 成就，全过才放进去并启动仪式。</li>
     * </ol>
     *
     * <p>检测放在放入时做，玩家立刻能拿到拒绝原因，而不是放进去后看着信标亮了却什么都没发生。</p>
     */
    @Override
    public ItemInteractionResult useItemOn(ItemStack held, BlockState state, Level level, BlockPos pos,
                                           Player player, InteractionHand hand, BlockHitResult hit) {
        // 设计图要自己处理右键（开关这座祭坛的虚影），不能被当成目标物塞进祭坛
        if (held.getItem() instanceof com.xlxyvergil.xlvergilbaubles.items.AltarBlueprintItem) {
            return com.xlxyvergil.xlvergilbaubles.items.AltarBlueprintItem.toggle(level, player, pos);
        }
        if (level.isClientSide) {
            // 空手时把交互让给 useWithoutItem（取回产物走那条路）。若这里回 SUCCESS，
            // 客户端会认为右键已被消费，根本不会发 ServerboundUseItemPacket，
            // 服务端的 useWithoutItem 永远得不到调用 —— 表现就是「祭坛上的东西拿不下来」。
            return held.isEmpty()
                    ? ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION
                    : ItemInteractionResult.SUCCESS;
        }
        if (!(level.getBlockEntity(pos) instanceof AltarBlockEntity altar)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (altar.isRunning()) {
            player.displayClientMessage(Component.translatable(
                            "message.xlvergilbaubles.altar.busy")
                    .withStyle(ChatFormatting.YELLOW), true);
            return ItemInteractionResult.CONSUME;
        }
        if (altar.hasTarget()) {
            // 空手：1.21 的约定是 useItemOn 先于 useWithoutItem 被调用。这里必须放行，
            // 让 useWithoutItem 负责取回产物；只有手里真的拿着东西时才提示「满了」。
            if (held.isEmpty()) {
                return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            }
            player.displayClientMessage(Component.translatable(
                            "message.xlvergilbaubles.altar.slot_full")
                    .withStyle(ChatFormatting.RED), true);
            return ItemInteractionResult.CONSUME;
        }
        if (held.isEmpty()) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        return tryInsert(altar, player, held);
    }

    /**
     * 空手右键祭坛：取回目标物（仪式没跑时才能取）。
     */
    @Override
    public InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                            Player player, BlockHitResult hit) {
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (!(level.getBlockEntity(pos) instanceof AltarBlockEntity altar)) {
            return InteractionResult.PASS;
        }
        if (altar.isRunning()) {
            player.displayClientMessage(Component.translatable(
                            "message.xlvergilbaubles.altar.busy")
                    .withStyle(ChatFormatting.YELLOW), true);
            return InteractionResult.CONSUME;
        }
        if (altar.hasTarget()) {
            ItemStack out = altar.getTarget();
            altar.setTarget(ItemStack.EMPTY);
            if (!player.addItem(out)) {
                player.drop(out, false);
            }
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.PASS;
    }

    /**
     * 玩家要把 {@code held} 放进祭坛时做的全套检测。
     *
     * <p>顺序是「信标 → 目标物 → 材料 → 成就」：前三个玩家能立刻改，成就最后判，
     * 免得玩家以为材料摆错了。</p>
     */
    private static ItemInteractionResult tryInsert(AltarBlockEntity altar, Player player, ItemStack held) {
        Level level = altar.getLevel();
        BlockPos pos = altar.getBlockPos();
        if (level == null) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }

        // ① 必须有一个满级（4 层）且已被玩家激活的信标
        int levels = AltarStructure.pyramidLevels(level, pos.below());
        if (levels < AltarStructure.FULL_LEVEL) {
            player.displayClientMessage(Component.translatable(
                            "message.xlvergilbaubles.altar.need_beacon", levels, AltarStructure.FULL_LEVEL)
                    .withStyle(ChatFormatting.RED), true);
            return ItemInteractionResult.CONSUME;
        }
        if (!AltarStructure.isBeaconActive(level, pos)) {
            player.displayClientMessage(Component.translatable(
                            "message.xlvergilbaubles.altar.need_beacon_lit")
                    .withStyle(ChatFormatting.RED), true);
            return ItemInteractionResult.CONSUME;
        }

        if (altar.hasTarget()) {
            player.displayClientMessage(Component.translatable(
                            "message.xlvergilbaubles.altar.slot_full")
                    .withStyle(ChatFormatting.RED), true);
            return ItemInteractionResult.CONSUME;
        }

        // ② 按「目标物 + 基座材料」找配方
        // require_owner：配方要求目标物「绑在操作者身上」时，别人绑过的饰品不算候选。
        // 源工程在扫描循环里对不合格的配方静默 continue（不提示），这里用等价的 filter 表达：
        // 全部候选都被这一条筛掉时，玩家看到的是「无匹配配方」，与源工程观感一致。
        List<AltarPedestals.Slot> filled = AltarPedestals.filled(level, pos);
        List<RecipeHolder<AltarRecipe>> recipes = level.getRecipeManager()
                .getAllRecipesFor(XlAltarRecipes.ALTAR_TYPE.get());
        List<RecipeHolder<AltarRecipe>> candidates = recipes.stream()
                .filter(r -> r.value().matchesTarget(held))
                .filter(r -> r.value().matchesPedestals(filled))
                .filter(r -> !r.value().requireOwner() || ownerMatches(held, player))
                .toList();

        if (candidates.isEmpty()) {
            // 原来的提示只说「不构成任何配方」，玩家无从下手。这里改走聊天栏，给出
            // 最接近的那条配方、缺什么、哪一格数据不对、哪些是多放的。
            List<AltarRecipe> plain = recipes.stream().map(RecipeHolder::value).toList();
            player.displayClientMessage(AltarDiagnostics.explain(held, filled, plain, player), false);
            return ItemInteractionResult.CONSUME;
        }

        RecipeHolder<AltarRecipe> locked = null;
        for (RecipeHolder<AltarRecipe> candidate : candidates) {
            if (!candidate.value().advancementMet(player)) {
                if (locked == null) {
                    locked = candidate;
                }
                continue;
            }

            // ③ 全过：放进去 + 启动
            altar.setTarget(held.copyWithCount(1));
            held.shrink(1);
            altar.start(candidate.id());
            level.playSound(null, pos, net.minecraft.sounds.SoundEvents.BEACON_ACTIVATE,
                    net.minecraft.sounds.SoundSource.BLOCKS, 2.0F, 1.2F);
            return ItemInteractionResult.SUCCESS;
        }

        player.displayClientMessage(Component.translatable(
                        "message.xlvergilbaubles.altar.locked",
                        Component.translatable("advancement.xlvergilbaubles." + locked.id().getPath()))
                .withStyle(ChatFormatting.YELLOW), true);
        return ItemInteractionResult.CONSUME;
    }

    /**
     * 目标物是否绑在「这个人」身上（配方开了 {@code require_owner} 才问）。
     *
     * <p>绑定信息由 {@link XlBoundCurioItem} 在装备时写入；没绑定、绑的是别人、
     * 或者没有触发者，一律算不匹配 —— 与源工程 {@code AltarBlockEntity#ownerMatches} 同口径。
     * 阶段 2 把 {@code start} 的配方扫描搬到了 {@link #useItemOn}，这条校验也随之搬来。</p>
     */
    private static boolean ownerMatches(ItemStack targetStack, @Nullable Player player) {
        return AltarDiagnostics.ownerMatches(targetStack, player);
    }

    /**
     * 光尘粒子：在台面上方 0.5~8.5 格、半径 4.5 格的柱体里向上飘。
     *
     * <p>数量压到每 tick 0~2 个：法阵本体已有 14 层透明面，再堆粒子会把 8 格外的观感弄糊。</p>
     */
    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        double cx = pos.getX() + 0.5;
        double cy = pos.getY() + 1.0;
        double cz = pos.getZ() + 0.5;

        int count = random.nextInt(3);
        for (int i = 0; i < count; i++) {
            double angle = random.nextDouble() * Math.PI * 2;
            double radius = Math.sqrt(random.nextDouble()) * 4.5;
            double x = cx + Math.cos(angle) * radius;
            double z = cz + Math.sin(angle) * radius;
            double y = cy + random.nextDouble() * 8.0;

            // 上升速度 0.02~0.07 格/tick，横向几乎不动。
            // 用 DustParticleOptions 而不是 END_ROD：END_ROD 是白色，法阵是金色，
            // 白粒子飘过去会把整体色调拉冷。
            level.addParticle(new DustParticleOptions(GOLD_DUST, 0.75F),
                    x, y, z,
                    0.0, 0.012 + random.nextDouble() * 0.028, 0.0);
        }

        // 台面固定一圈微光，强调「能量从台座往上报」
        if (random.nextInt(4) == 0) {
            double angle = random.nextDouble() * Math.PI * 2;
            level.addParticle(new DustParticleOptions(GOLD_DUST, 0.5F),
                    cx + Math.cos(angle) * 3.2,
                    cy + 0.2,
                    cz + Math.sin(angle) * 3.2,
                    0.0, 0.05, 0.0);
        }
    }
}
