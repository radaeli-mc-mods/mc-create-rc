package com.radaeli.create_rc.mixin;

import com.radaeli.create_rc.labels.LinkLabelBehaviour;
import com.radaeli.create_rc.neoforge.CreateRcMod;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.content.redstone.link.RedstoneLinkBlockEntity;
import net.createmod.catnip.lang.LangBuilder;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;

import java.util.List;

/** Goggles read the label of a Redstone Link, as they read what Create's own machines have to say. */
@Mixin(value = RedstoneLinkBlockEntity.class, remap = false)
abstract class RedstoneLinkBlockEntityMixin implements IHaveGoggleInformation {
    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        String label = LinkLabelBehaviour.labelOf((BlockEntity) (Object) this);
        if (label.isEmpty()) {
            return false;
        }
        new LangBuilder(CreateRcMod.MOD_ID).translate("link.label").forGoggles(tooltip);
        new LangBuilder(CreateRcMod.MOD_ID).text(label).style(ChatFormatting.GOLD).forGoggles(tooltip, 1);
        return true;
    }
}
