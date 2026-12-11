package com.radaeli.create_rc.fpv.camera;

import com.radaeli.create_rc.pairing.PairableItems;
import com.radaeli.create_rc.permissions.PermissionService;
import com.radaeli.create_rc.rcu.RcuEntry;
import com.radaeli.create_rc.rcu.RcuRegistry;
import com.radaeli.create_rc.registry.ModContent;
import dev.ryanhcode.sable.Sable;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

import java.util.Optional;
import java.util.UUID;

/**
 * Static association (ARQUITETURA D04). Shift + right-click on a camera with an item bound to an RCU links
 * the camera to that RCU when it is a static installation in the same dimension within
 * {@link CameraRegistry#STATIC_LINK_RANGE} blocks; Shift + right-click with both hands empty clears the link.
 * Cameras on a sublevel need no link: they belong to the RCUs on the same sublevel.
 *
 * <p>The click is claimed on both sides so the block and the item do nothing else; only the server changes
 * anything.
 */
public final class CameraLinkHandler {
    private CameraLinkHandler() {
    }

    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        Player player = event.getEntity();
        if (!player.isShiftKeyDown()) {
            return;
        }
        Level level = event.getLevel();
        BlockPos pos = event.getPos();
        if (!level.getBlockState(pos).is(ModContent.FPV_CAMERA.get())) {
            return;
        }
        InteractionHand hand = event.getHand();
        ItemStack inHand = player.getItemInHand(hand);
        boolean link = PairableItems.isPairable(inHand);
        // With nothing in either hand the main-hand event clears the link; a pairable item in the off hand
        // is handled by its own event, and any other item leaves the click alone.
        boolean clear = hand == InteractionHand.MAIN_HAND && inHand.isEmpty() && player.getOffhandItem().isEmpty();
        if (!link && !clear) {
            return;
        }
        // Cancelled with SUCCESS, not just denied: a denied use ends as PASS and the client would go on to Item.use.
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (level instanceof ServerLevel serverLevel && player instanceof ServerPlayer serverPlayer) {
            if (link) {
                link(serverPlayer, serverLevel, pos, inHand);
            } else {
                clear(serverPlayer, serverLevel, pos);
            }
        }
    }

    /** Applies a link attempt and reports the outcome in the action bar. */
    public static CameraLinkRules.Outcome link(ServerPlayer player, ServerLevel level, BlockPos pos, ItemStack stack) {
        FpvCameraBlockEntity camera = CameraRegistry.cameraAt(level, pos);
        if (camera == null) {
            return CameraLinkRules.Outcome.UNKNOWN_RCU;
        }
        UUID rcuId = RcuRegistry.resolve(level.getServer(), PairableItems.boundRcu(stack));
        Optional<RcuEntry> entry = rcuId == null ? Optional.empty() : PermissionService.entry(level.getServer(), rcuId);
        boolean allowed = entry.isPresent()
                && PermissionService.allowsExternally(player, level, pos)
                && PermissionService.mayUse(entry.get(), player.getUUID());
        boolean cameraOnSublevel = Sable.HELPER.getContaining(level, pos) != null;
        boolean rcuStatic = entry.isPresent() && entry.get().sublevelId() == null;
        boolean sameDimension = entry.isPresent()
                && entry.get().location().dimension().equals(level.dimension().location().toString());
        boolean inRange = entry.isPresent() && CameraSelection.withinRange(pos.getX(), pos.getY(), pos.getZ(),
                entry.get().location().x(), entry.get().location().y(), entry.get().location().z(),
                CameraRegistry.STATIC_LINK_RANGE);

        CameraLinkRules.Outcome outcome = CameraLinkRules.decide(rcuId != null, entry.isPresent(), allowed,
                cameraOnSublevel, rcuStatic, sameDimension, inRange);
        if (outcome == CameraLinkRules.Outcome.LINKED) {
            camera.setLinkedRcu(rcuId);
        }
        player.displayClientMessage(feedback(outcome, rcuId), true);
        return outcome;
    }

    /** Clears the link of the camera at {@code pos}. Returns whether there was one. */
    public static boolean clear(ServerPlayer player, ServerLevel level, BlockPos pos) {
        FpvCameraBlockEntity camera = CameraRegistry.cameraAt(level, pos);
        if (camera == null || camera.linkedRcu() == null) {
            player.displayClientMessage(Component.translatable("message.create_rc.camera.not_linked"), true);
            return false;
        }
        if (!PermissionService.allowsExternally(player, level, pos)) {
            player.displayClientMessage(Component.translatable("message.create_rc.camera.denied"), true);
            return false;
        }
        camera.setLinkedRcu(null);
        player.displayClientMessage(Component.translatable("message.create_rc.camera.unlinked"), true);
        return true;
    }

    private static Component feedback(CameraLinkRules.Outcome outcome, UUID rcuId) {
        return switch (outcome) {
            case LINKED -> Component.translatable("message.create_rc.camera.linked", shortId(rcuId));
            case UNBOUND_ITEM -> Component.translatable("message.create_rc.camera.unbound_item");
            case UNKNOWN_RCU -> Component.translatable("message.create_rc.camera.unknown_rcu");
            case DENIED -> Component.translatable("message.create_rc.camera.denied");
            case CAMERA_ON_SUBLEVEL -> Component.translatable("message.create_rc.camera.on_sublevel");
            case RCU_NOT_STATIC -> Component.translatable("message.create_rc.camera.rcu_not_static");
            case OTHER_DIMENSION -> Component.translatable("message.create_rc.camera.other_dimension");
            case TOO_FAR -> Component.translatable("message.create_rc.camera.too_far", CameraRegistry.STATIC_LINK_RANGE);
        };
    }

    private static String shortId(UUID id) {
        return id.toString().substring(0, 8);
    }
}
