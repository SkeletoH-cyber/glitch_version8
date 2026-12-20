package com.ruslan.glitch.item;

import com.ruslan.glitch.world.GlitchDirector;
import com.ruslan.glitch.world.GlitchState;
import com.ruslan.glitch.world.Msg;
import net.minecraft.block.Blocks;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/**
 * Reality Anchor.
 * Right-click the center (crying obsidian) of a cross to set the anchor.
 * Right-click in the air to see which way the nearest cross is (some of them float in the sky).
 */
public class RealityAnchorItem extends Item {
    public RealityAnchorItem(Settings settings) {
        super(settings);
    }

    @Override
    public ActionResult useOnBlock(ItemUsageContext ctx) {
        World world = ctx.getWorld();
        BlockPos pos = ctx.getBlockPos();
        boolean crying = world.getBlockState(pos).isOf(Blocks.CRYING_OBSIDIAN);
        if (!(world instanceof ServerWorld sw)) {
            return crying ? ActionResult.SUCCESS : ActionResult.PASS;
        }
        if (!crying) return ActionResult.PASS;

        PlayerEntity player = ctx.getPlayer();
        ServerPlayerEntity sp = player instanceof ServerPlayerEntity s ? s : null;
        GlitchState st = GlitchState.get(sw.getServer());
        if (st.banished || st.destroyed || !st.removeCross(pos)) {
            if (sp != null) Msg.bar(sp, "§7The anchor is silent. Wrong cross.");
            return ActionResult.SUCCESS;
        }

        GlitchDirector.eraseCross(sw, pos);
        st.ritualProgress++;
        st.markDirty();
        sw.playSound(null, pos, SoundEvents.BLOCK_BEACON_ACTIVATE, SoundCategory.BLOCKS, 1.2f, 0.6f);
        sw.spawnParticles(ParticleTypes.END_ROD, pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5, 60, 0.6, 1.2, 0.6, 0.05);
        if (sp != null) {
            Msg.bar(sp, "§5The anchor settles. §7(" + st.ritualProgress + "/" + GlitchState.ANCHORS_NEEDED + ")");
            GlitchDirector.onAnchor(sw.getServer(), sp, st.ritualProgress); // Глич реагирует
            if (!sp.isCreative()) ctx.getStack().decrement(1);
        }
        return ActionResult.SUCCESS;
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (!(world instanceof ServerWorld sw) || !(user instanceof ServerPlayerEntity sp)) {
            return TypedActionResult.success(stack);
        }

        GlitchState st = GlitchState.get(sw.getServer());
        BlockPos near = st.nearestCross(user.getBlockPos());
        if (near == null) {
            Msg.bar(sp, "§7The anchor is silent.");
        } else {
            int dx = near.getX() - user.getBlockX();
            int dz = near.getZ() - user.getBlockZ();
            int dy = near.getY() - user.getBlockY();
            String dir = Math.abs(dx) > Math.abs(dz) ? (dx > 0 ? "east" : "west") : (dz > 0 ? "south" : "north");
            int dist = (int) Math.sqrt(dx * dx + dz * dz);
            String vert = Math.abs(dy) > 12 ? (dy > 0 ? ", high above you" : ", far below you") : "";
            Msg.bar(sp, "§5The anchor trembles: a cross lies to the " + dir + ", about " + dist + " blocks away" + vert);
        }
        user.getItemCooldownManager().set(this, 40);
        return TypedActionResult.success(stack);
    }
}
