package com.radaeli.create_rc.client.rcu;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.radaeli.create_rc.loading.LoadingConfig;
import com.radaeli.create_rc.range.AntennaItem;
import com.radaeli.create_rc.range.AntennaRanges;
import com.radaeli.create_rc.range.LinkRange;
import com.radaeli.create_rc.rcu.RcuUpgradesMenu;
import com.radaeli.create_rc.rcu.RemoteControlUnitBlock;
import com.radaeli.create_rc.registry.ModContent;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;

import java.util.List;

/**
 * The RCU's upgrades (phase 10): a plain container screen, so JEI and other inventory mods see the antenna slot.
 * Drawn without a texture, in the HUD's colours: an andesite panel with a copper rim, the antenna socket in the
 * middle, what the fitted antenna gives on the left and a turning preview of the RCU wearing it on the right. The
 * preview plays the same drop-in animation as the block when the antenna changes.
 */
public final class RcuUpgradesScreen extends AbstractContainerScreen<RcuUpgradesMenu> {
    private static final int PANEL = 0xFF2B2B2B;
    private static final int PANEL_LIGHT = 0xFF3B3B3C;
    private static final int RIM = 0xFF9A5038;
    private static final int RIM_LIGHT = 0xFFC87456;
    private static final int WELL = 0xFF171B23;
    private static final int SLOT_EDGE_DARK = 0xFF13161D;
    private static final int SLOT_EDGE_LIGHT = 0xFF464C5F;
    private static final int TEXT = 0xFFF4EDE2;
    private static final int MUTED = 0xFFB5A796;
    private static final int COPPER = 0xFFE0895A;
    private static final int GREEN = 0xFF6BE06B;

    private static final int INFO_X = 8;
    private static final int INFO_W = 66;
    private static final int PREVIEW_X = 106;
    private static final int PREVIEW_Y = 14;
    private static final int PREVIEW_W = 62;
    private static final int PREVIEW_H = 60;

    private int shownTier = -1;
    private int previousTier;
    private long changedAt;

    public RcuUpgradesScreen(RcuUpgradesMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 176;
        imageHeight = 166;
        inventoryLabelY = RcuUpgradesMenu.INVENTORY_Y - 11;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int x = leftPos;
        int y = topPos;
        // Panel with a copper rim, lit from the top left.
        graphics.fill(x, y, x + imageWidth, y + imageHeight, RIM);
        graphics.fill(x + 1, y + 1, x + imageWidth, y + 2, RIM_LIGHT);
        graphics.fill(x + 1, y + 1, x + 2, y + imageHeight, RIM_LIGHT);
        graphics.fill(x + 2, y + 2, x + imageWidth - 2, y + imageHeight - 2, PANEL);
        graphics.fill(x + 2, y + 2, x + imageWidth - 2, y + 12, PANEL_LIGHT);
        // Wells behind the info column and the preview.
        graphics.fill(x + INFO_X - 2, y + 22, x + INFO_X + INFO_W + 2, y + 70, WELL);
        graphics.fill(x + PREVIEW_X, y + PREVIEW_Y, x + PREVIEW_X + PREVIEW_W, y + PREVIEW_Y + PREVIEW_H, WELL);
        for (Slot slot : menu.slots) {
            slotFrame(graphics, x + slot.x, y + slot.y, slot.index == RcuUpgradesMenu.ANTENNA_SLOT);
        }
        ItemStack antenna = menu.getSlot(RcuUpgradesMenu.ANTENNA_SLOT).getItem();
        if (antenna.isEmpty()) {
            // A faint antenna silhouette in the empty socket.
            int sx = x + RcuUpgradesMenu.ANTENNA_X;
            int sy = y + RcuUpgradesMenu.ANTENNA_Y;
            graphics.fill(sx + 7, sy + 2, sx + 9, sy + 12, 0x40B5A796);
            graphics.fill(sx + 5, sy + 12, sx + 11, sy + 14, 0x40B5A796);
        }
        info(graphics, antenna);
        preview(graphics, antenna, partialTick);
    }

    private void slotFrame(GuiGraphics graphics, int sx, int sy, boolean socket) {
        if (socket) {
            graphics.fill(sx - 4, sy - 4, sx + 20, sy + 20, RIM);
            graphics.fill(sx - 3, sy - 3, sx + 19, sy + 19, PANEL_LIGHT);
        }
        graphics.fill(sx - 1, sy - 1, sx + 17, sy + 17, SLOT_EDGE_DARK);
        graphics.fill(sx, sy, sx + 17, sy + 17, SLOT_EDGE_LIGHT);
        graphics.fill(sx, sy, sx + 16, sy + 16, WELL);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, title, titleLabelX, titleLabelY, TEXT, false);
        graphics.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, MUTED, false);
        Component socket = Component.translatable("container.create_rc.rcu_upgrades.antenna");
        graphics.drawString(font, socket, RcuUpgradesMenu.ANTENNA_X + 8 - font.width(socket) / 2,
                RcuUpgradesMenu.ANTENNA_Y - 14, MUTED, false);
    }

    /** What the fitted antenna gives: its name in copper, then the range it adds, from the local config. */
    private void info(GuiGraphics graphics, ItemStack antenna) {
        int x = leftPos + INFO_X;
        int y = topPos + 26;
        if (!(antenna.getItem() instanceof AntennaItem item)) {
            for (FormattedCharSequence line : font.split(Component.translatable("container.create_rc.rcu_upgrades.empty"), INFO_W)) {
                graphics.drawString(font, line, x, y, MUTED, false);
                y += font.lineHeight + 1;
            }
            return;
        }
        List<FormattedCharSequence> name = font.split(antenna.getHoverName(), INFO_W);
        for (FormattedCharSequence line : name) {
            graphics.drawString(font, line, x, y, COPPER, false);
            y += font.lineHeight + 1;
        }
        y += 3;
        LinkRange range = AntennaRanges.of(item.tier().level(), LoadingConfig.rangeSettings());
        Component text = range.isUnlimited()
                ? Component.translatable("container.create_rc.rcu_upgrades.unlimited")
                : Component.translatable("container.create_rc.rcu_upgrades.range", range.blocks());
        for (FormattedCharSequence line : font.split(text, INFO_W)) {
            graphics.drawString(font, line, x, y, GREEN, false);
            y += font.lineHeight + 1;
        }
        // The tier mark of DESIGN-CONTROLE D4: one pin per tier.
        for (int i = 0; i < item.tier().level(); i++) {
            graphics.fill(x + i * 4, y + 3, x + i * 4 + 2, y + 6, COPPER);
        }
    }

    /** The RCU wearing the fitted antenna, turning slowly, with the drop-in animation when it changes. */
    private void preview(GuiGraphics graphics, ItemStack antenna, float partialTick) {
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

        BlockState state = ModContent.REMOTE_CONTROL_UNIT.get().defaultBlockState()
                .setValue(RemoteControlUnitBlock.ANTENNA, 0);
        PoseStack pose = graphics.pose();
        graphics.enableScissor(leftPos + PREVIEW_X, topPos + PREVIEW_Y, leftPos + PREVIEW_X + PREVIEW_W,
                topPos + PREVIEW_Y + PREVIEW_H);
        pose.pushPose();
        float scale = 26F;
        pose.translate(leftPos + PREVIEW_X + PREVIEW_W / 2F, topPos + PREVIEW_Y + PREVIEW_H - 12F, 150F);
        pose.scale(scale, -scale, scale);
        pose.mulPose(Axis.XP.rotationDegrees(22F));
        pose.mulPose(Axis.YP.rotationDegrees((float) (ticks * 1.5 % 360.0)));
        pose.translate(-0.5F, 0F, -0.5F);
        Lighting.setupFor3DItems();
        var buffer = graphics.bufferSource();
        minecraft.getBlockRenderer().renderSingleBlock(state, pose, buffer, LightTexture.FULL_BRIGHT,
                OverlayTexture.NO_OVERLAY, ModelData.EMPTY, null);
        RcuAntennaRenderer.drawChange(pose, buffer, previousTier, shownTier, age, false, ticks, LightTexture.FULL_BRIGHT);
        graphics.flush();
        pose.popPose();
        graphics.disableScissor();
        Lighting.setupForFlatItems();
    }
}
