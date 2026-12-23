package com.radaeli.create_rc.client.rcu;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.radaeli.create_rc.permissions.RcuAccessPayloads;
import com.radaeli.create_rc.range.AntennaItem;
import com.radaeli.create_rc.rcu.AntennaMotion;
import com.radaeli.create_rc.rcu.DipoleMotion;
import com.radaeli.create_rc.rcu.RcuUpgradesMenu;
import com.radaeli.create_rc.rcu.RemoteControlUnitBlock;
import com.radaeli.create_rc.rcu.UpgradeImpact;
import com.radaeli.create_rc.rcu.UpgradeType;
import com.radaeli.create_rc.registry.ModContent;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * The RCU's upgrades (phase 10), a flow screen of the home: a plain container screen, so JEI and other inventory
 * mods see the antenna slot. Drawn without a texture in the home's look ({@link RcuTheme}): a slate panel with the
 * copper stripe, the antenna and GPS sockets in the middle, what the fitted antenna (or the hovered socket's upgrade)
 * gives on the left and a turning preview of the RCU wearing them on the right, which plays the block's drop-in
 * animation when the antenna changes. What an upgrade gives comes from the server (the range is the admin's config),
 * in the same snapshot the home reads; the back button returns to the home.
 */
public final class RcuUpgradesScreen extends AbstractContainerScreen<RcuUpgradesMenu> implements RcuSnapshotView {
    private static final int PANEL = 0xFF141619;
    private static final int PANEL_LIGHT = 0xFF1A1D22;
    private static final int BORDER = 0xFF2B3038;
    private static final int STRIPE = RcuTheme.ACCENT_IDLE;
    private static final int WELL = RcuTheme.WELL;
    private static final int SLOT_EDGE_DARK = 0xFF08090B;
    private static final int SLOT_EDGE_LIGHT = 0xFF2B3038;
    private static final int TEXT = 0xFFECEFF4;
    private static final int MUTED = 0xFF8A93A2;
    private static final int COPPER = 0xFFD67B5B;
    private static final int BUTTON = 0xFF20242B;
    private static final int BUTTON_HOVER = 0xFF292E37;

    private static final int INFO_X = 8;
    private static final int INFO_W = 66;
    private static final int PREVIEW_X = 106;
    private static final int PREVIEW_Y = 22;
    private static final int PREVIEW_W = 62;
    private static final int PREVIEW_H = 48;

    @Nullable
    private RcuAccessPayloads.Snapshot latest;
    private final AntennaMotion.Rotor hoop = new AntennaMotion.Rotor();
    private int shownTier = -1;
    private int previousTier;
    private long changedAt;
    /** Whether the preview's dipoles are down, null before the first frame, and since when (milliseconds). */
    private Boolean shownRetracted;
    private long retractedAt;

    public RcuUpgradesScreen(RcuUpgradesMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 176;
        imageHeight = 166;
        inventoryLabelY = RcuUpgradesMenu.INVENTORY_Y - 11;
        titleLabelX = 10;
    }

    @Override
    protected void init() {
        super.init();
        Component back = Component.translatable("screen.create_rc.rcu.back");
        int w = font.width(back) + 14;
        addRenderableWidget(new BackButton(leftPos + imageWidth - w - 5, topPos + 4, w, 11, back));
    }

    @Override
    public boolean isFor(UUID rcuId) {
        return menu.rcuId().equals(rcuId);
    }

    @Override
    public void update(RcuAccessPayloads.Snapshot snapshot) {
        latest = snapshot;
    }

    /**
     * Back to the home. With a snapshot already here the home opens at once and the server's answer refreshes it;
     * otherwise the menu closes and the home opens when the answer arrives.
     */
    private void back() {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }
        if (latest != null) {
            backToHome(latest);
        } else {
            player.closeContainer();
        }
        PacketDistributor.sendToServer(new RcuAccessPayloads.OpenHome(menu.rcuId()));
    }

    /** Closes this menu on both sides and opens the home in its place, without passing through the game. */
    void backToHome(RcuAccessPayloads.Snapshot snapshot) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null) {
            return;
        }
        player.connection.send(new ServerboundContainerClosePacket(menu.containerId));
        minecraft.setScreen(new RcuHomeScreen(snapshot));
        player.containerMenu = player.inventoryMenu;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
        UpgradeType socket = hoveredSocket();
        if (socket != null && !hoveredSlot.hasItem() && menu.getCarried().isEmpty()) {
            graphics.renderTooltip(font, Component.translatable("container.create_rc.rcu_upgrades."
                    + socket.name().toLowerCase(Locale.ROOT)), mouseX, mouseY);
        }
    }

    /** The upgrade whose slot is under the pointer, or {@code null}. */
    @Nullable
    private UpgradeType hoveredSocket() {
        return hoveredSlot == null || hoveredSlot.index >= UpgradeType.values().length
                ? null : UpgradeType.values()[hoveredSlot.index];
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int x = leftPos;
        int y = topPos;
        // Slate panel with a hairline border and the copper stripe on the left, as on the home.
        graphics.fill(x, y, x + imageWidth, y + imageHeight, BORDER);
        graphics.fill(x + 1, y + 1, x + imageWidth - 1, y + imageHeight - 1, PANEL);
        graphics.fill(x + 1, y + 1, x + imageWidth - 1, y + 18, PANEL_LIGHT);
        graphics.fill(x + 1, y + 18, x + imageWidth - 1, y + 19, BORDER);
        graphics.fill(x + 1, y + 1, x + 3, y + imageHeight - 1, STRIPE);
        // Wells behind the info column and the preview.
        graphics.fill(x + INFO_X - 2, y + 22, x + INFO_X + INFO_W + 2, y + 70, WELL);
        graphics.fill(x + PREVIEW_X, y + PREVIEW_Y, x + PREVIEW_X + PREVIEW_W, y + PREVIEW_Y + PREVIEW_H, WELL);
        for (Slot slot : menu.slots) {
            slotFrame(graphics, x + slot.x, y + slot.y, slot.index < UpgradeType.values().length);
        }
        ItemStack antenna = menu.getSlot(RcuUpgradesMenu.ANTENNA_SLOT).getItem();
        if (antenna.isEmpty()) {
            // A faint antenna silhouette in the empty socket.
            int sx = x + RcuUpgradesMenu.UPGRADE_X;
            int sy = y + RcuUpgradesMenu.ANTENNA_Y;
            graphics.fill(sx + 7, sy + 2, sx + 9, sy + 12, 0x40B5A796);
            graphics.fill(sx + 5, sy + 12, sx + 11, sy + 14, 0x40B5A796);
        }
        ItemStack gps = menu.getSlot(RcuUpgradesMenu.GPS_SLOT).getItem();
        if (gps.isEmpty()) {
            // A faint map pin in the empty socket.
            int sx = x + RcuUpgradesMenu.UPGRADE_X;
            int sy = y + RcuUpgradesMenu.GPS_Y;
            graphics.fill(sx + 5, sy + 2, sx + 11, sy + 4, 0x40B5A796);
            graphics.fill(sx + 4, sy + 4, sx + 6, sy + 8, 0x40B5A796);
            graphics.fill(sx + 10, sy + 4, sx + 12, sy + 8, 0x40B5A796);
            graphics.fill(sx + 5, sy + 8, sx + 11, sy + 10, 0x40B5A796);
            graphics.fill(sx + 7, sy + 10, sx + 9, sy + 14, 0x40B5A796);
        }
        UpgradeType shown = hoveredSocket() == UpgradeType.GPS ? UpgradeType.GPS : UpgradeType.ANTENNA;
        info(graphics, shown, shown == UpgradeType.GPS ? gps : antenna);
        preview(graphics, antenna, !gps.isEmpty(), partialTick);
    }

    private void slotFrame(GuiGraphics graphics, int sx, int sy, boolean socket) {
        if (socket) {
            graphics.fill(sx - 4, sy - 4, sx + 20, sy + 20, COPPER);
            graphics.fill(sx - 3, sy - 3, sx + 19, sy + 19, PANEL_LIGHT);
        }
        graphics.fill(sx - 1, sy - 1, sx + 17, sy + 17, SLOT_EDGE_DARK);
        graphics.fill(sx, sy, sx + 17, sy + 17, SLOT_EDGE_LIGHT);
        graphics.fill(sx, sy, sx + 16, sy + 16, WELL);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, title, titleLabelX, 6, TEXT, false);
        graphics.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, MUTED, false);
    }

    /**
     * What an installed upgrade gives: its name in copper, then the first line of the server's report (the antenna's
     * range), or what the empty slot leaves. The whole report is on the home.
     */
    private void info(GuiGraphics graphics, UpgradeType type, ItemStack installed) {
        int x = leftPos + INFO_X;
        int y = topPos + 26;
        RcuAccessPayloads.ImpactLine first = firstLine(type);
        if (installed.isEmpty()) {
            if (first != null) {
                for (FormattedCharSequence line : font.split(lineText(first), INFO_W)) {
                    graphics.drawString(font, line, x, y, MUTED, false);
                    y += font.lineHeight + 1;
                }
            }
            return;
        }
        List<FormattedCharSequence> name = font.split(installed.getHoverName(), INFO_W);
        for (FormattedCharSequence line : name) {
            graphics.drawString(font, line, x, y, COPPER, false);
            y += font.lineHeight + 1;
        }
        y += 3;
        // The report can lag one round trip behind the slot; it only shows when it describes an installed upgrade.
        if (first != null && !first.labelKey().isEmpty()) {
            int color = RcuTheme.color(UpgradeImpact.Emphasis.ofOrdinal(first.emphasis()));
            for (FormattedCharSequence line : font.split(lineText(first), INFO_W)) {
                graphics.drawString(font, line, x, y, color, false);
                y += font.lineHeight + 1;
            }
        }
        // The tier mark of DESIGN-CONTROLE D4: one pin per tier.
        if (installed.getItem() instanceof AntennaItem item) {
            for (int i = 0; i < item.tier().level(); i++) {
                graphics.fill(x + i * 4, y + 3, x + i * 4 + 2, y + 6, COPPER);
            }
        }
    }

    @Nullable
    private RcuAccessPayloads.ImpactLine firstLine(UpgradeType type) {
        if (latest == null || latest.upgrades().size() <= type.slot()) {
            return null;
        }
        List<RcuAccessPayloads.ImpactLine> lines = latest.upgrades().get(type.slot()).lines();
        return lines.isEmpty() ? null : lines.get(0);
    }

    private static Component lineText(RcuAccessPayloads.ImpactLine line) {
        Component value = Component.translatable(line.valueKey(), line.args().toArray());
        return line.labelKey().isEmpty()
                ? value
                : Component.translatable("container.create_rc.rcu_upgrades.line", Component.translatable(line.labelKey()), value);
    }

    /** A flat button in the panel's colours, so the vanilla widget does not break the look. */
    private final class BackButton extends AbstractButton {
        BackButton(int x, int y, int width, int height, Component message) {
            super(x, y, width, height, message);
        }

        @Override
        public void onPress() {
            back();
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            graphics.fill(getX(), getY(), getX() + width, getY() + height, BORDER);
            graphics.fill(getX() + 1, getY() + 1, getX() + width - 1, getY() + height - 1,
                    isHoveredOrFocused() ? BUTTON_HOVER : BUTTON);
            int textY = getY() + (height - font.lineHeight) / 2 + 1;
            graphics.drawString(font, "\u2039", getX() + 4, textY, COPPER, false);
            graphics.drawString(font, getMessage(), getX() + 10, textY, isHoveredOrFocused() ? TEXT : MUTED, false);
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }

    /** The RCU wearing its upgrades, turning slowly, with the drop-in animation when the antenna changes. */
    private void preview(GuiGraphics graphics, ItemStack antenna, boolean gps, float partialTick) {
        Minecraft minecraft = Minecraft.getInstance();
        int tier = antenna.getItem() instanceof AntennaItem item ? item.tier().level() : 0;
        long now = Util.getMillis();
        if (shownTier < 0) {
            shownTier = tier;
            changedAt = Long.MIN_VALUE / 2;
        } else if (tier != shownTier) {
            previousTier = shownTier;
            shownTier = tier;
            changedAt = now;
        }
        float age = (now - changedAt) / 50F;
        double ticks = now / 50.0;

        Block unit = minecraft.level != null && minecraft.level.getBlockState(menu.pos()).getBlock()
                instanceof RemoteControlUnitBlock placed ? placed : ModContent.REMOTE_CONTROL_UNIT.get();
        BlockState state = unit.defaultBlockState()
                .setValue(RemoteControlUnitBlock.ANTENNA, 0)
                .setValue(RemoteControlUnitBlock.GPS, gps);
        PoseStack pose = graphics.pose();
        graphics.enableScissor(leftPos + PREVIEW_X, topPos + PREVIEW_Y, leftPos + PREVIEW_X + PREVIEW_W,
                topPos + PREVIEW_Y + PREVIEW_H);
        pose.pushPose();
        // Small enough for the whole antenna, two blocks up, to show.
        float scale = RcuAntennaRenderer.isPreview(state) ? 18F : 26F;
        pose.translate(leftPos + PREVIEW_X + PREVIEW_W / 2F, topPos + PREVIEW_Y + PREVIEW_H - 12F, 150F);
        pose.scale(scale, -scale, scale);
        pose.mulPose(Axis.XP.rotationDegrees(22F));
        pose.mulPose(Axis.YP.rotationDegrees((float) (ticks * 1.5 % 360.0)));
        pose.translate(-0.5F, 0F, -0.5F);
        Lighting.setupFor3DItems();
        var buffer = graphics.bufferSource();
        minecraft.getBlockRenderer().renderSingleBlock(state, pose, buffer, LightTexture.FULL_BRIGHT,
                OverlayTexture.NO_OVERLAY, ModelData.EMPTY, null);
        RcuAntennaRenderer.Parts parts = null;
        if (RcuAntennaRenderer.isPreview(state)) {
            // The block turns under the dish, which keeps facing whoever looks at the screen, a little to the side.
            double speed = shownTier == 4 ? AntennaMotion.hoopSpeed(RcuAntennaRenderer.seated(previousTier, age), false) : 0.0;
            parts = new RcuAntennaRenderer.Parts((float) (150.0 - ticks * 1.5 % 360.0), 0F,
                    (float) hoop.advance(ticks, speed));
        }
        RcuAntennaRenderer.drawChange(pose, buffer, previousTier, shownTier, age, false, ticks, LightTexture.FULL_BRIGHT, parts);
        boolean retracted = DipoleMotion.retracted(tier);
        if (shownRetracted == null || shownRetracted != retracted) {
            retractedAt = shownRetracted == null ? Long.MIN_VALUE / 2 : now;
            shownRetracted = retracted;
        }
        RcuAntennaRenderer.drawDipoles(pose, buffer, state, DipoleMotion.extension(retracted, (now - retractedAt) / 50F),
                LightTexture.FULL_BRIGHT);
        if (gps) {
            // The block turns under the needle, which keeps pointing the same way: a compass.
            RcuAntennaRenderer.drawNeedle(pose, buffer, state, (float) -(ticks * 1.5 % 360.0), LightTexture.FULL_BRIGHT);
        }
        graphics.flush();
        pose.popPose();
        graphics.disableScissor();
        Lighting.setupForFlatItems();
    }
}
