package com.radaeli.create_rc.client.hud;

import com.radaeli.create_rc.client.fpv.FpvHud;
import com.radaeli.create_rc.client.transmitter.TransmitterPoses;
import java.util.OptionalInt;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;

import java.util.Map;

/**
 * Slides the bottom of the vanilla HUD out of the screen while the transmitter is in use or an FPV view is on, and
 * back when neither is ({@link HudRetraction}). Changing the selected slot, or anything held in the hands, and taking
 * damage bring it up for a moment. The crosshair goes with it while an FPV view is on, and stays away for those moments.
 *
 * <p>Each vanilla layer of the bottom HUD is drawn moved down by its row's offset; a row out of the screen is not drawn
 * at all. Other layers (chat, titles, the action bar, the FPV HUD) stay where they are.
 */
public final class RetractingHud {
    private static final Map<ResourceLocation, Integer> ROWS = Map.ofEntries(
            Map.entry(VanillaGuiLayers.HOTBAR, 0),
            Map.entry(VanillaGuiLayers.EXPERIENCE_BAR, 1),
            Map.entry(VanillaGuiLayers.JUMP_METER, 1),
            Map.entry(VanillaGuiLayers.EXPERIENCE_LEVEL, 1),
            Map.entry(VanillaGuiLayers.PLAYER_HEALTH, 2),
            Map.entry(VanillaGuiLayers.ARMOR_LEVEL, 2),
            Map.entry(VanillaGuiLayers.FOOD_LEVEL, 2),
            Map.entry(VanillaGuiLayers.AIR_LEVEL, 2),
            Map.entry(VanillaGuiLayers.VEHICLE_HEALTH, 2),
            Map.entry(VanillaGuiLayers.SELECTED_ITEM_NAME, 2));

    private static final HudRetraction RETRACTION = new HudRetraction();
    /** The vanilla crosshair is gone: an FPV view is on, or its HUD has not come back yet. */
    private static boolean crosshairHidden;
    /** How many layer poses this mod pushed and has not popped yet this frame. */
    private static int pushed;

    /* What the player had, to see it change. */
    private static int selected = -1;
    private static ItemStack mainHand = ItemStack.EMPTY;
    private static ItemStack offHand = ItemStack.EMPTY;
    private static float health = -1F;
    private static int hurtTime;

    private RetractingHud() {
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, RetractingHud::onLayerPre);
        NeoForge.EVENT_BUS.addListener(RetractingHud::onLayerPost);
        NeoForge.EVENT_BUS.addListener(RetractingHud::onGuiPost);
        NeoForge.EVENT_BUS.addListener(RetractingHud::onClientTick);
        NeoForge.EVENT_BUS.addListener(RetractingHud::onLoggingOut);
    }

    /**
     * How far down the hotbar's row is now, in GUI pixels, for what is drawn beside the hotbar and has to move with it
     * ({@link EquipmentIndicators}); empty when the row is out of the screen and nothing of it should be drawn.
     */
    static OptionalInt hotbarPlace() {
        return RETRACTION.place(0, Util.getMillis());
    }

    /** Whether something wants the HUD out of the way now. */
    private static boolean wanted() {
        return TransmitterPoses.ownCaptures() || FpvHud.hasSession();
    }

    private static void onClientTick(ClientTickEvent.Post event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }
        long now = Util.getMillis();
        RETRACTION.update(now, wanted());
        // The camera is not aimed with the crosshair. It comes back with the HUD, or at once if the HUD stays away for
        // the transmitter, with which the player does aim.
        crosshairHidden = FpvHud.hasSession()
                || crosshairHidden && RETRACTION.hiding() && !TransmitterPoses.ownCaptures();
        int slot = player.getInventory().selected;
        ItemStack main = player.getMainHandItem();
        ItemStack off = player.getOffhandItem();
        float hp = player.getHealth() + player.getAbsorptionAmount();
        boolean changed = selected >= 0 && (slot != selected || !sameInHand(main, mainHand) || !sameInHand(off, offHand));
        boolean hurt = health >= 0F && hp < health || player.hurtTime > hurtTime;
        if (changed || hurt) {
            RETRACTION.peek(now);
            RETRACTION.update(now, wanted());
        }
        selected = slot;
        mainHand = main.copy();
        offHand = off.copy();
        health = hp;
        hurtTime = player.hurtTime;
    }

    private static boolean sameInHand(ItemStack a, ItemStack b) {
        return ItemStack.isSameItem(a, b) && a.getCount() == b.getCount();
    }

    private static void onLayerPre(RenderGuiLayerEvent.Pre event) {
        if (crosshairHidden && event.getName().equals(VanillaGuiLayers.CROSSHAIR)) {
            event.setCanceled(true);
            return;
        }
        Integer row = ROWS.get(event.getName());
        if (row == null) {
            return;
        }
        long now = Util.getMillis();
        if (RETRACTION.resting(now)) {
            return;
        }
        if (RETRACTION.gone(row, now)) {
            event.setCanceled(true);
            return;
        }
        event.getGuiGraphics().pose().pushPose();
        event.getGuiGraphics().pose().translate(0F, RETRACTION.offset(row, now), 0F);
        pushed++;
    }

    private static void onLayerPost(RenderGuiLayerEvent.Post event) {
        if (pushed > 0 && ROWS.containsKey(event.getName())) {
            event.getGuiGraphics().pose().popPose();
            pushed--;
        }
    }

    /** Pops what a layer cancelled by someone else after this mod moved it left behind. */
    private static void onGuiPost(RenderGuiEvent.Post event) {
        while (pushed > 0) {
            event.getGuiGraphics().pose().popPose();
            pushed--;
        }
    }

    private static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        RETRACTION.reset();
        crosshairHidden = false;
        selected = -1;
        health = -1F;
        hurtTime = 0;
        mainHand = ItemStack.EMPTY;
        offHand = ItemStack.EMPTY;
    }
}
