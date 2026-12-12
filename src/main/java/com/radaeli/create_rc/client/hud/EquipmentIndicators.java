package com.radaeli.create_rc.client.hud;

import com.mojang.blaze3d.systems.RenderSystem;
import com.radaeli.create_rc.client.fpv.FpvHud;
import com.radaeli.create_rc.client.fpv.GogglesPoses;
import com.radaeli.create_rc.client.transmitter.TransmitterPoses;
import com.radaeli.create_rc.fpv.goggles.FpvGoggles;
import com.radaeli.create_rc.neoforge.CreateRcMod;
import com.radaeli.create_rc.pairing.PairableItems;
import com.radaeli.create_rc.transmitter.Transmitters;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.AttackIndicatorStatus;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * The equipment indicators of the game HUD (A4.2): right of the hotbar, level with its slots (past the off-hand slot
 * and the attack indicator when vanilla draws them on that side), one framed icon for the worn FPV Goggles and one for
 * the worn transmitter. They slide out and back with the hotbar ({@link RetractingHud}). Dimmed while the item is
 * bound to no RCU, plain once bound, with a copper frame and a mint light while in use (the transmitter raised, the
 * FPV view on). They belong to the game HUD, not to the FPV one: they hide while the FPV HUD is up, with F1, and
 * when nothing is worn.
 */
public final class EquipmentIndicators {
    private static final ResourceLocation LAYER = ResourceLocation.fromNamespaceAndPath(CreateRcMod.MOD_ID, "equipment");
    private static final int SIZE = 20;
    private static final int GAP = 3;
    /** Half the vanilla hotbar's width: the hotbar is 182 wide, centred. */
    private static final int HOTBAR_HALF = 91;
    /** Gap between the hotbar and the first indicator. */
    private static final int HOTBAR_GAP = 4;
    /** The off-hand slot takes this much beside the hotbar when the main arm is the left one. */
    private static final int OFFHAND_ROOM = 29;
    /** The hotbar-style attack indicator takes this much beside the hotbar. */
    private static final int ATTACK_ROOM = 22;
    private static final int BACK = 0xB0141619;
    private static final int EDGE = 0xFF2B3038;
    private static final int EDGE_DIM = 0xFF1E2228;
    private static final int EDGE_ACTIVE = 0xFFD67B5B;
    private static final int LIGHT = 0xFF6BE06B;
    private static final int DIM = 0xA0141619;

    private record Indicator(ItemStack stack, IndicatorState state) {
    }

    private EquipmentIndicators() {
    }

    public static void register(RegisterGuiLayersEvent event) {
        event.registerAboveAll(LAYER, EquipmentIndicators::render);
    }

    private static void render(GuiGraphics graphics, DeltaTracker delta) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null || minecraft.options.hideGui) {
            return;
        }
        if (FpvHud.hasSession() && !GogglesPoses.holdsOwnView()) {
            return;
        }
        // They are part of the hotbar's row: they slide out with it and come back with it.
        int offset = RetractingHud.hotbarOffset();
        if (offset < 0) {
            return;
        }
        List<Indicator> shown = new ArrayList<>(2);
        ItemStack goggles = FpvGoggles.worn(player);
        add(shown, goggles, FpvHud.hasSession());
        ItemStack transmitter = Transmitters.worn(player);
        add(shown, transmitter, TransmitterPoses.ownCaptures());
        if (shown.isEmpty()) {
            return;
        }
        // Right of the hotbar, level with its slots, clear of whatever vanilla draws on that side.
        int x = graphics.guiWidth() / 2 + HOTBAR_HALF + HOTBAR_GAP;
        if (minecraft.options.mainHand().get() == HumanoidArm.LEFT) {
            x += OFFHAND_ROOM;
        }
        if (minecraft.options.attackIndicator().get() == AttackIndicatorStatus.HOTBAR) {
            x += ATTACK_ROOM;
        }
        int y = graphics.guiHeight() - SIZE - 1 + offset;
        for (Indicator indicator : shown) {
            draw(graphics, indicator, x, y);
            x += SIZE + GAP;
        }
    }

    private static void add(List<Indicator> shown, ItemStack stack, boolean inUse) {
        IndicatorState state = IndicatorState.of(!stack.isEmpty(), PairableItems.boundRcu(stack) != null, inUse);
        if (state != IndicatorState.HIDDEN) {
            shown.add(new Indicator(stack, state));
        }
    }

    private static void draw(GuiGraphics graphics, Indicator indicator, int x, int y) {
        RenderSystem.enableBlend();
        int edge = switch (indicator.state()) {
            case ACTIVE -> EDGE_ACTIVE;
            case UNBOUND -> EDGE_DIM;
            default -> EDGE;
        };
        graphics.fill(x, y, x + SIZE, y + SIZE, edge);
        graphics.fill(x + 1, y + 1, x + SIZE - 1, y + SIZE - 1, BACK);
        graphics.renderItem(indicator.stack(), x + 2, y + 2);
        graphics.pose().pushPose();
        graphics.pose().translate(0F, 0F, 200F);
        if (indicator.state() == IndicatorState.UNBOUND) {
            graphics.fill(x + 1, y + 1, x + SIZE - 1, y + SIZE - 1, DIM);
        } else if (indicator.state() == IndicatorState.ACTIVE) {
            graphics.fill(x + SIZE - 4, y + 1, x + SIZE - 1, y + 4, LIGHT);
        }
        graphics.pose().popPose();
    }
}
