package com.radaeli.create_rc.pairing;

import com.radaeli.create_rc.client.rcu.RcuNames;
import com.radaeli.create_rc.rcu.RemoteControlUnitBlock;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

import java.util.UUID;

/**
 * Shift + right-click on an RCU with a pairable item in hand. This runs on both sides, and the choice
 * of block and item must agree on both, so the interaction is claimed on both sides. Only the server
 * changes anything.
 */
public final class PairingHandler {
    private PairingHandler() {
    }

    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        Player player = event.getEntity();
        InteractionHand hand = event.getHand();
        if (!player.isShiftKeyDown() || !PairableItems.isPairable(player.getItemInHand(hand))) {
            return;
        }
        Level level = event.getLevel();
        BlockPos pos = event.getPos();
        if (!(level.getBlockState(pos).getBlock() instanceof RemoteControlUnitBlock)) {
            return;
        }
        // Create's own handler would open the controller's menu for this click, the block would also react, and
        // with the use denied the interaction would still end as PASS, so the client would go on to Item.use (a
        // transmitter opens its configuration on sneak + use). Cancelling with SUCCESS ends the click here on both
        // sides: nothing else runs, and the hand swings.
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (level instanceof ServerLevel serverLevel && player instanceof ServerPlayer serverPlayer) {
            PairingService.pair(serverPlayer, serverLevel, pos, hand);
        }
    }

    /** The binding status, without any promise that the installation is loaded or available. */
    public static void onItemTooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        if (!PairableItems.isPairable(stack)) {
            return;
        }
        UUID bound = PairableItems.boundRcu(stack);
        String name = bound == null || !FMLEnvironment.dist.isClient() ? "" : RcuNames.of(bound);
        Component line = bound == null
                ? Component.translatable("tooltip.create_rc.pairing.unbound").withStyle(ChatFormatting.GRAY)
                : (name.isEmpty() ? Component.translatable("tooltip.create_rc.pairing.bound")
                : Component.translatable("tooltip.create_rc.pairing.bound.name", name)).withStyle(ChatFormatting.AQUA);
        event.getToolTip().add(line);
        if (bound != null && event.getFlags().isAdvanced()) {
            event.getToolTip().add(Component.translatable("tooltip.create_rc.pairing.bound.id", PairingService.shortId(bound))
                    .withStyle(ChatFormatting.DARK_GRAY));
        }
    }
}
