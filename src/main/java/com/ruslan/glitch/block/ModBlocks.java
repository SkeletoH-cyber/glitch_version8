package com.ruslan.glitch.block;

import com.ruslan.glitch.GlitchMod;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.PillarBlock;
import net.minecraft.block.SlabBlock;
import net.minecraft.block.StairsBlock;
import net.minecraft.block.TransparentBlock;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.BlockSoundGroup;

import java.util.ArrayList;
import java.util.List;

/** Новые блоки в стиле Глича. Все они доступны в креативе (вкладка Glitch и Building Blocks). */
public final class ModBlocks {
    public static final List<Block> ALL = new ArrayList<>();

    public static final Block GLITCH_BLOCK = reg("glitch_block", new Block(
            AbstractBlock.Settings.create().strength(0.5f).luminance(s -> 8).sounds(BlockSoundGroup.AMETHYST_BLOCK)));
    public static final Block CORRUPTED_STONE = reg("corrupted_stone", new Block(
            AbstractBlock.Settings.create().strength(1.5f, 6.0f).sounds(BlockSoundGroup.STONE)));
    public static final Block CORRUPTED_BRICKS = reg("corrupted_bricks", new Block(
            AbstractBlock.Settings.create().strength(2.0f, 6.0f).sounds(BlockSoundGroup.STONE)));
    public static final Block CORRUPTED_PLANKS = reg("corrupted_planks", new Block(
            AbstractBlock.Settings.create().strength(1.5f, 3.0f).sounds(BlockSoundGroup.WOOD)));
    public static final Block VOID_BLOCK = reg("void_block", new Block(
            AbstractBlock.Settings.create().strength(50.0f, 1200.0f).sounds(BlockSoundGroup.DEEPSLATE)));
    public static final Block GLITCH_LAMP = reg("glitch_lamp", new Block(
            AbstractBlock.Settings.create().strength(0.3f).luminance(s -> 15).sounds(BlockSoundGroup.GLASS)));
    public static final Block STATIC_GLASS = reg("static_glass", new TransparentBlock(
            AbstractBlock.Settings.create().strength(0.3f).sounds(BlockSoundGroup.GLASS).nonOpaque()
                    .solidBlock((s, w, p) -> false).suffocates((s, w, p) -> false).blockVision((s, w, p) -> false)));
    public static final Block ERROR_BLOCK = reg("error_block", new Block(
            AbstractBlock.Settings.create().strength(1.0f, 3.0f).sounds(BlockSoundGroup.STONE)));
    public static final Block GLITCH_PILLAR = reg("glitch_pillar", new PillarBlock(
            AbstractBlock.Settings.create().strength(2.0f, 6.0f).sounds(BlockSoundGroup.STONE)));

    public static final Block STATIC_NOISE = reg("static_noise", new Block(
            AbstractBlock.Settings.create().strength(0.5f).luminance(s -> 4).sounds(BlockSoundGroup.AMETHYST_BLOCK)));
    public static final Block RUNE_BLOCK = reg("rune_block", new Block(
            AbstractBlock.Settings.create().strength(2.0f, 6.0f).luminance(s -> 10).sounds(BlockSoundGroup.STONE)));
    public static final Block DATA_BLOCK = reg("data_block", new Block(
            AbstractBlock.Settings.create().strength(1.5f, 4.0f).luminance(s -> 6).sounds(BlockSoundGroup.COPPER)));
    public static final Block SCANLINE_BLOCK = reg("scanline_block", new Block(
            AbstractBlock.Settings.create().strength(1.0f, 3.0f).sounds(BlockSoundGroup.STONE)));
    public static final Block CORRUPTED_DIRT = reg("corrupted_dirt", new Block(
            AbstractBlock.Settings.create().strength(0.6f).sounds(BlockSoundGroup.GRAVEL)));
    public static final Block CORRUPTED_GRASS = reg("corrupted_grass", new Block(
            AbstractBlock.Settings.create().strength(0.6f).sounds(BlockSoundGroup.GRASS)));
    public static final Block HAZARD_BLOCK = reg("hazard_block", new Block(
            AbstractBlock.Settings.create().strength(1.5f, 6.0f).sounds(BlockSoundGroup.METAL)));
    public static final Block CHISELED_CORRUPTED = reg("chiseled_corrupted", new Block(
            AbstractBlock.Settings.create().strength(1.5f, 6.0f).sounds(BlockSoundGroup.STONE)));
    public static final Block VOID_GLASS = reg("void_glass", new TransparentBlock(
            AbstractBlock.Settings.create().strength(0.3f).sounds(BlockSoundGroup.GLASS).nonOpaque()
                    .solidBlock((s, w, p) -> false).suffocates((s, w, p) -> false).blockVision((s, w, p) -> false)));

    public static final Block CORRUPTED_BRICKS_STAIRS = reg("corrupted_bricks_stairs",
            new StairsBlock(CORRUPTED_BRICKS.getDefaultState(), AbstractBlock.Settings.copy(CORRUPTED_BRICKS)));
    public static final Block CORRUPTED_BRICKS_SLAB = reg("corrupted_bricks_slab",
            new SlabBlock(AbstractBlock.Settings.copy(CORRUPTED_BRICKS)));
    public static final Block CORRUPTED_STONE_STAIRS = reg("corrupted_stone_stairs",
            new StairsBlock(CORRUPTED_STONE.getDefaultState(), AbstractBlock.Settings.copy(CORRUPTED_STONE)));
    public static final Block CORRUPTED_STONE_SLAB = reg("corrupted_stone_slab",
            new SlabBlock(AbstractBlock.Settings.copy(CORRUPTED_STONE)));
    public static final Block CORRUPTED_PLANKS_STAIRS = reg("corrupted_planks_stairs",
            new StairsBlock(CORRUPTED_PLANKS.getDefaultState(), AbstractBlock.Settings.copy(CORRUPTED_PLANKS)));
    public static final Block CORRUPTED_PLANKS_SLAB = reg("corrupted_planks_slab",
            new SlabBlock(AbstractBlock.Settings.copy(CORRUPTED_PLANKS)));

    private ModBlocks() {}

    private static Block reg(String name, Block block) {
        Registry.register(Registries.BLOCK, GlitchMod.id(name), block);
        Registry.register(Registries.ITEM, GlitchMod.id(name), new BlockItem(block, new Item.Settings()));
        ALL.add(block);
        return block;
    }

    /** Вызов нужен только для того, чтобы класс загрузился и блоки зарегистрировались. */
    public static void register() {
    }
}
