package com.xlxyvergil.xlvergilbaubles.registry;

import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.block.AltarBlock;
import com.xlxyvergil.xlvergilbaubles.block.AltarPedestalBlock;
import com.xlxyvergil.xlvergilbaubles.block.AltarStructureBlock;
import com.xlxyvergil.xlvergilbaubles.block.AltarStructureBlockEntity;
import com.xlxyvergil.xlvergilbaubles.block.XlCountingBenchBlock;
import com.xlxyvergil.xlvergilbaubles.block.XlCountingBenchBlockEntity;
import com.xlxyvergil.xlvlib.modding.LibBlockItem;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 方块注册。
 *
 * <p>祭坛系统三个方块：{@code altar}（结构核心）、{@code pedestal}（单物品基座）、
 * {@code altar_structure}（成型后每格的不可见占位），以及 {@code counting_bench}（泰辛商店）。</p>
 *
 * <p><b>为什么方块物品单独一条 {@code ITEMS}</b>：1.21.1 的 {@code DeferredRegister} 只能绑一个注册表，
 * 方块与方块物品分属 {@code minecraft:block} / {@code minecraft:item}。同命名空间下允许多条指向
 * 同一注册表的 DeferredRegister（{@link XlItems} 也有一条 {@code ITEMS}），互不冲突。</p>
 */
public final class XlBlocks {

    /** 方块注册器（{@code minecraft:block}）。 */
    public static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(Registries.BLOCK, Xlvergilbaubles.MODID);

    /** 方块物品注册器（{@code minecraft:item}），与 {@link XlItems#ITEMS} 并行存在。 */
    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(Registries.ITEM, Xlvergilbaubles.MODID);

    /** 方块实体类型注册器（{@code minecraft:block_entity_type}）。 */
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, Xlvergilbaubles.MODID);

    // ---------------------------------------------------------------- 祭坛

    /** 祭坛主机。 */
    public static final DeferredHolder<Block, Block> ALTAR =
            BLOCKS.register("altar", AltarBlock::new);

    /** 祭坛基座。 */
    public static final DeferredHolder<Block, Block> PEDESTAL =
            BLOCKS.register("pedestal", AltarPedestalBlock::new);

    public static final DeferredHolder<Item, Item> ALTAR_ITEM =
            ITEMS.register("altar", () -> new LibBlockItem(ALTAR.get(), new Item.Properties().rarity(Rarity.UNCOMMON)));

    public static final DeferredHolder<Item, Item> PEDESTAL_ITEM =
            ITEMS.register("pedestal", () -> new LibBlockItem(PEDESTAL.get(), new Item.Properties().rarity(Rarity.COMMON)));

    /**
     * 祭坛成型后每一格的占位方块：{@code ENTITYBLOCK_ANIMATED}，方块层不渲染，整座模型由核心的 BER 画。
     *
     * <p>不给它注册 {@code BlockItem} —— 玩家既拿不到也不该拿到。</p>
     */
    public static final DeferredHolder<Block, Block> ALTAR_STRUCTURE =
            BLOCKS.register("altar_structure", AltarStructureBlock::new);

    /** 占位方块的方块实体：每格存原方块 / 能否放物品 / 渲染宿主坐标。 */
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<AltarStructureBlockEntity>>
            ALTAR_STRUCTURE_BE =
            BLOCK_ENTITIES.register("altar_structure",
                    () -> BlockEntityType.Builder.of(AltarStructureBlockEntity::new, ALTAR_STRUCTURE.get())
                            .build(null));

    // ---------------------------------------------------------------- 计数台（泰辛工作台）

    /**
     * 泰辛工作台：右键打开事件改装件商店。
     *
     * <p>属性 {@code strength(3.0F, 6.0F) + lightLevel(8) + noOcclusion()}。
     * {@code noOcclusion} 是因为模型顶部要露出自旋核心，不能挡住后面。</p>
     */
    public static final DeferredHolder<Block, Block> COUNTING_BENCH =
            BLOCKS.register("counting_bench", () -> new XlCountingBenchBlock(
                    BlockBehaviour.Properties.of()
                            .strength(3.0F, 6.0F)
                            .lightLevel(state -> 8)
                            .noOcclusion()));

    public static final DeferredHolder<Item, Item> COUNTING_BENCH_ITEM =
            ITEMS.register("counting_bench",
                    () -> new LibBlockItem(COUNTING_BENCH.get(), new Item.Properties().rarity(Rarity.RARE)));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<XlCountingBenchBlockEntity>>
            COUNTING_BENCH_BE =
            BLOCK_ENTITIES.register("counting_bench",
                    () -> BlockEntityType.Builder.of(XlCountingBenchBlockEntity::new, COUNTING_BENCH.get())
                            .build(null));

    private XlBlocks() {
    }

    /** 挂 mod 总线（DeferredRegister 必须挂在 mod 事件总线上，不能挂 game 总线）。 */
    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
    }
}
