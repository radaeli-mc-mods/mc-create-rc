package com.radaeli.create_rc.client.transmitter;

import com.mojang.blaze3d.systems.RenderSystem;
import com.radaeli.create_rc.client.fpv.FpvHud;
import com.radaeli.create_rc.client.fpv.GogglesPoses;
import com.radaeli.create_rc.client.fpv.HudContent;
import com.radaeli.create_rc.client.fpv.HudEditorScreen;
import com.radaeli.create_rc.client.fpv.HudLayoutStore;
import com.radaeli.create_rc.fpv.hud.HudElement;
import com.radaeli.create_rc.fpv.hud.HudLayout;
import com.radaeli.create_rc.integration.Integrations;
import com.radaeli.create_rc.integration.tweaked.client.TweakedClientMode;
import com.radaeli.create_rc.neoforge.CreateRcMod;
import com.radaeli.create_rc.pilot.ControllerKind;
import com.radaeli.create_rc.transmitter.TransmitterSchematic;
import com.radaeli.create_rc.transmitter.TransmitterTier;
import com.radaeli.create_rc.transmitter.Transmitters;
import com.radaeli.create_rc.transmitter.control.ControlLayout;
import com.simibubi.create.content.redstone.link.controller.LinkedControllerClientHandler;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * The controller in use in the FPV HUD (A4.3, D5): its flat schematic ({@link TransmitterSchematic}), by default in
 * the bottom left corner just above the speed, placed by the HUD layout ({@link HudElement#CONTROLLER}), as line art: white outlines only, a key, trigger or stick direction turning green
 * while it is held. A transmitter of any tier shows its own layout, the T3 with its keypad open; Create's Linked
 * Controller shows its six keys as Create reports them; a Tweaked Controller its gamepad, from the outputs that mod
 * computes.
 */
public final class TransmitterHud {
    private static final ResourceLocation LAYER = ResourceLocation.fromNamespaceAndPath(CreateRcMod.MOD_ID, "fpv_controller");
    /**
     * Sub-pixels to a model pixel: the drawing is made at twice the pixels of the screen
     * ({@link SchematicPainter#drawOutline}), so this is 3.5 GUI pixels to a model pixel for every controller, half of
     * the 7 the HUD drew at before the line art.
     */
    private static final int SCALE = 7;
    /** Create's order of the Linked Controller's keys. */
    private static final List<String> LINKED_KEYS = List.of("up", "down", "left", "right", "jump", "sneak");

    private TransmitterHud() {
    }

    public static void register(RegisterGuiLayersEvent event) {
        event.registerAboveAll(LAYER, TransmitterHud::render);
    }

    private static void render(GuiGraphics graphics, DeltaTracker delta) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null || minecraft.options.hideGui || minecraft.screen instanceof HudEditorScreen) {
            return;
        }
        if (!FpvHud.hasSession() || GogglesPoses.holdsOwnView()) {
            return;
        }
        HudLayout layout = HudLayoutStore.get();
        if (!layout.enabled(HudElement.CONTROLLER)) {
            return;
        }
        HudContent content = content(false);
        if (content != null) {
            RenderSystem.enableBlend();
            content.draw(graphics, layout, HudElement.CONTROLLER);
        }
    }

    /**
     * The controller in use, or {@code null} without one. In the HUD editor ({@code preview}) there is always a
     * drawing to place: the worn or held controller at rest, the Linked Controller when there is none.
     */
    @Nullable
    public static HudContent content(boolean preview) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            return null;
        }
        TransmitterTier tier = Transmitters.wornTier(player);
        if (tier != null && TransmitterPoses.inUse(player.getUUID())) {
            return drawing(TransmitterSchematic.of(tier), transmitterLook(player.getUUID(), tier));
        }
        if (holds(player, ControllerKind.LINKED)) {
            if (LinkedControllerClientHandler.MODE != LinkedControllerClientHandler.Mode.IDLE) {
                Collection<Integer> pressed = LinkedControllerClientHandler.currentlyPressed;
                return drawing(TransmitterSchematic.LINKED, new SchematicPainter.Look() {
                    @Override
                    public float lit(String slotRef) {
                        return pressed.contains(LINKED_KEYS.indexOf(slotRef)) ? 1F : 0F;
                    }
                });
            }
        } else if (holds(player, ControllerKind.TWEAKED) && Integrations.tweaked() && TweakedClientMode.activeInHand()) {
            return drawing(TransmitterSchematic.TWEAKED, new SchematicPainter.Look() {
                @Override
                public float lit(String slotRef) {
                    if (slotRef.startsWith("button_")) {
                        return TweakedClientMode.button(Integer.parseInt(slotRef.substring(7))) ? 1F : 0F;
                    }
                    return TweakedClientMode.axis(Integer.parseInt(slotRef.substring(5)));
                }
            });
        }
        if (!preview) {
            return null;
        }
        TransmitterSchematic resting = tier != null ? TransmitterSchematic.of(tier)
                : holds(player, ControllerKind.TWEAKED) ? TransmitterSchematic.TWEAKED : TransmitterSchematic.LINKED;
        return drawing(resting, new SchematicPainter.Look() {
        });
    }

    private static boolean holds(LocalPlayer player, ControllerKind kind) {
        return kind.matches(player.getMainHandItem()) || kind.matches(player.getOffhandItem());
    }

    /** The live input of the local player's transmitter: buttons as pressed, stick directions by their sign. */
    private static SchematicPainter.Look transmitterLook(UUID player, TransmitterTier tier) {
        ControlLayout layout = ControlLayout.of(tier);
        return new SchematicPainter.Look() {
            @Override
            public float lit(String slotRef) {
                return layout.slot(slotRef).map(slot -> switch (slot.kind()) {
                    case BUTTON -> TransmitterPoses.press(player, slot.id());
                    case AXIS_POSITIVE -> Math.max(0F, TransmitterPoses.axis(player, slot.id()));
                    case AXIS_NEGATIVE -> Math.max(0F, -TransmitterPoses.axis(player, slot.id()));
                }).orElse(0F);
            }
        };
    }

    private static HudContent drawing(TransmitterSchematic schematic, SchematicPainter.Look look) {
        return new HudContent(SchematicPainter.outlineWidth(schematic, SCALE),
                SchematicPainter.outlineHeight(schematic, SCALE),
                (graphics, anchor) -> SchematicPainter.drawOutline(graphics, schematic, 0, 0, SCALE, look));
    }
}
