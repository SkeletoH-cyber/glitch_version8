package com.ruslan.glitch.world;

import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.item.BlockItem;
import net.minecraft.item.BucketItem;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.util.ActionResult;

/**
 * Защита: в мирах Глича блоки нельзя ломать и ставить НИКОМУ (даже в креативе), а во время разговора с Гличем
 * игрок вообще ничего не может ломать, ставить и бить. Сундуки и двери открываются.
 */
public final class Protection {
    private Protection() {}

    public static void register() {
        PlayerBlockBreakEvents.BEFORE.register((world, player, pos, state, blockEntity) ->
                !Dreams.isGlitchWorld(world) && !Intro.isActive(player.getUuid()));
        AttackBlockCallback.EVENT.register((player, world, hand, pos, direction) ->
                (Dreams.isGlitchWorld(world) || Intro.isActive(player.getUuid())) ? ActionResult.FAIL : ActionResult.PASS);
        AttackEntityCallback.EVENT.register((player, world, hand, entity, hit) ->
                Intro.isActive(player.getUuid()) ? ActionResult.FAIL : ActionResult.PASS);
        UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            if (!Dreams.isGlitchWorld(world) && !Intro.isActive(player.getUuid())) return ActionResult.PASS;
            Item item = player.getStackInHand(hand).getItem();
            if (item instanceof BlockItem || item instanceof BucketItem || item == Items.FLINT_AND_STEEL || item == Items.FIRE_CHARGE) {
                return ActionResult.FAIL;
            }
            return ActionResult.PASS;
        });
    }
}
