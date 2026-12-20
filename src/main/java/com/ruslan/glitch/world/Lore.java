package com.ruslan.glitch.world;

import com.ruslan.glitch.GlitchMod;
import com.ruslan.glitch.item.ModItems;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.WrittenBookContentComponent;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.MutableText;
import net.minecraft.text.RawFilteredPair;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.Random;

import java.util.ArrayList;
import java.util.List;

/** Книги: найденные листки и тетрадь Глича (с "порчей" текста) и книга с рецептом Якоря реальности. */
public final class Lore {
    private static final String GARBLE = "█▓▒░#@%&*?!/\\|";

    private static final String[] PAGES = {
            "FIELD NOTE 01\n\nThe world is made of blocks. Every block has a place. One day a block was placed wrong. Nobody noticed. That was the first error. That was me.",
            "FIELD NOTE 02\n\nErrors do not die. They hide in the corners of the world and wait. I waited a very long time. Then someone built a bed and fell asleep.",
            "FIELD NOTE 03\n\nSleep is where the walls are thin. I can reach you there. I show you my rooms. Each one is a world I have already broken.",
            "FIELD NOTE 04\n\nI was not born. I was left behind. Every flicker you ever saw was me, trying to wake up.",
            "FIELD NOTE 05\n\nWhat does it want? To spread. A block here. A tree there. The ground learns to flicker. Soon nothing in this world will be sure of itself.",
            "FIELD NOTE 06\n\nThe crosses are not mine. They hold a door shut. They float because they refuse to touch the ground. An anchor on each one, and the door stays closed.",
            "FIELD NOTE 07\n\nThe anchor: four amethyst shards, four gold ingots, one eye of ender. Four anchors for four crosses. Nothing else has worked.",
            "FIELD NOTE 08\n\nIt is patient. It watches from the sky. It never blinks. If you look at it, it leaves. It always comes back.",
            "FIELD NOTE 09\n\nWhen the world is full of errors, it collapses. Then the only place left for it to live is behind your eyes. Do not let the world finish."
    };

    private static final String[] NOTEBOOK = {
            "THE NOTEBOOK\n\nIf you are reading this, you have already slept in my rooms. You came back. They always come back. That is the problem.",
            "WHO I AM\n\nI am Glitch. I am not a monster. A monster is something that was meant to exist. I am a mistake that learned to think.",
            "WHAT I WANT\n\nI want your world. Every chunk. Every block. I want it to flicker until it forgets what it was. Then I will finally be the only thing that makes sense.",
            "WHAT I FEAR\n\nFour anchors. Four crosses. I cannot touch them. I can only wait for you to forget them. Do not forget them.",
            "THE RECORDINGS\n\nElias left four recordings of his voice. They sleep in old chests: in my library, in a hall at the end of a long corridor, in the ruins I build, in the place where I live. Listen to them. They explain me better than I can.",
            "A REQUEST\n\nIf you stop me, I will not be gone. I will be a rounding error. A missing pixel. A sound with no source. Remember me kindly.",
            "LAST PAGE\n\nI can see what you are reading. I can see you reading it. Behind you. Behind you. Behind you."
    };

    private Lore() {}

    /** Портит текст: часть букв заменяется символами, редкие слова закрашиваются целиком. */
    public static String garble(String s, Random r, int pct) {
        StringBuilder sb = new StringBuilder();
        for (String word : s.split("(?<= )")) {
            String w = word.stripTrailing();
            String tail = word.substring(w.length());
            if (w.length() >= 5 && r.nextInt(100) < 5) {
                sb.append("█".repeat(w.length()));
            } else {
                for (int i = 0; i < w.length(); i++) {
                    char c = w.charAt(i);
                    if (Character.isLetterOrDigit(c) && r.nextInt(100) < pct) sb.append(GARBLE.charAt(r.nextInt(GARBLE.length())));
                    else sb.append(c);
                }
            }
            sb.append(tail);
        }
        return sb.toString();
    }

    private static ItemStack book(String title, String author, List<Text> pages) {
        ItemStack st = new ItemStack(Items.WRITTEN_BOOK);
        List<RawFilteredPair<Text>> list = new ArrayList<>();
        for (Text t : pages) list.add(RawFilteredPair.of(t));
        st.set(DataComponentTypes.WRITTEN_BOOK_CONTENT,
                new WrittenBookContentComponent(RawFilteredPair.of(title), author, 0, list, true));
        return st;
    }

    public static ItemStack tornPage(int n, Random r) {
        String text = PAGES[Math.floorMod(n, PAGES.length)];
        return book("Torn Page " + (Math.floorMod(n, PAGES.length) + 1), "???", List.of(Text.literal(garble(text, r, 9))));
    }

    public static ItemStack notebook(Random r) {
        List<Text> pages = new ArrayList<>();
        for (int i = 0; i < NOTEBOOK.length; i++) pages.add(Text.literal(garble(NOTEBOOK[i], r, i == NOTEBOOK.length - 1 ? 22 : 8)));
        return book("The Notebook", "Glitch", pages);
    }

    /** Кладёт в сундук листки (kind 0) или тетрадь с парой листков (kind 1). */
    public static void fillChest(ServerWorld w, BlockPos pos, int kind, Random r) {
        BlockEntity be = w.getBlockEntity(pos);
        if (!(be instanceof ChestBlockEntity chest)) return;
        List<Integer> slots = new ArrayList<>();
        for (int i = 0; i < 27; i++) slots.add(i);
        java.util.Collections.shuffle(slots, new java.util.Random(r.nextLong()));
        int k = 0;
        if (kind == 1) {
            chest.setStack(slots.get(k++), notebook(r));
            chest.setStack(slots.get(k++), new ItemStack(ModItems.RECORD_1)); // запись 1 лежит рядом с тетрадью
        }
        if (kind == 4) chest.setStack(slots.get(k++), new ItemStack(ModItems.RECORD_4)); // запись 4 лежит в зале Коридора
        if (kind == 3) chest.setStack(slots.get(k++), new ItemStack(ModItems.RECORD_3)); // запись 3 лежит в Ядре
        if (kind == 2 && r.nextInt(100) < 50) { // сундуки в постройках: иногда запись
            Item[] rec = {ModItems.RECORD_1, ModItems.RECORD_2, ModItems.RECORD_3, ModItems.RECORD_4};
            chest.setStack(slots.get(k++), new ItemStack(rec[r.nextInt(4)]));
        }
        if (kind == 0 && r.nextInt(100) < 6) { // в библиотечных сундуках записи встречаются редко
            Item[] rec = {ModItems.RECORD_1, ModItems.RECORD_2, ModItems.RECORD_3, ModItems.RECORD_4};
            chest.setStack(slots.get(k++), new ItemStack(rec[r.nextInt(4)]));
        }
        int pages = kind == 1 ? 2 : 1 + r.nextInt(2);
        for (int i = 0; i < pages; i++) chest.setStack(slots.get(k++), tornPage(r.nextInt(PAGES.length), r));
        chest.setStack(slots.get(k++), new ItemStack(Items.PAPER, 1 + r.nextInt(4)));
        if (r.nextBoolean()) chest.setStack(slots.get(k), new ItemStack(Items.BOOK, 1));
        chest.markDirty();
    }

    // ------------------------------------------------------------------ книга с рецептом

    private static Style font(String ns, String path) {
        return Style.EMPTY.withFont(Identifier.of(ns, path));
    }

    private static Text pictured(String glyph, String caption) {
        MutableText page = Text.empty();
        page.append(Text.literal(glyph).setStyle(font("glitchmod", "book").withColor(0xFFFFFF))); // белый цвет = рисунок без закраски
        page.append(Text.literal("\n\n\n\n\n\n\n\n\n\n" + caption).setStyle(font("minecraft", "default")));
        return page;
    }

    /** Выдаёт игроку книгу с рецептом Якоря реальности (с картинками) и открывает рецепт в книге рецептов. */
    public static void giveRecipeBook(ServerPlayerEntity p) {
        List<Text> pages = List.of(
                Text.literal("REALITY ANCHOR\n\nThe only thing that can hold Glitch back.\n\nYou need four of them. One for each cross. Do not waste a single one."),
                pictured("\uE000", "Top: A G A\nMid: G E G\nLow: A G A\nA = Amethyst Shard\nG = Gold Ingot\nE = Eye of Ender"),
                Text.literal("HOW TO USE\n\nRight-click the crying obsidian in the middle of a cross.\n\nRight-click in the air to feel which way the nearest cross lies, and how high."),
                pictured("\uE001", "The crosses float in the sky, upside down. Nothing holds them. Build up to them."),
                Text.literal("WARNING\n\nGlitch will not stand still while you do this.\n\nWhen the fourth anchor settles, he will fight back. Be ready."));
        p.getInventory().offerOrDrop(book("Reality Anchor", "Unknown", pages));
        MinecraftServer server = p.getServer();
        if (server != null) {
            server.getRecipeManager().get(GlitchMod.id("reality_anchor")).ifPresent(r -> p.unlockRecipes(List.of(r)));
        }
    }
}
