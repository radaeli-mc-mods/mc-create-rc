package com.radaeli.create_rc.client.fpv;

import com.radaeli.create_rc.client.transmitter.TransmitterLook;
import com.radaeli.create_rc.fpv.goggles.GogglesRig;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomModelData;

/**
 * How worn goggles are drawn: as they are, or as the preview under review (docs/PLANO-REMODELAGEM-VISUAL.md), asked for
 * on the stack like a controller's: {@code /give @s create_rc:fpv_goggles[custom_model_data=1]}. A preview changes the
 * models and where the optic rests, nothing else.
 */
public enum GogglesLook {
    ORIGINAL(GogglesRig.Fit.HINGED),
    PREVIEW(GogglesRig.Fit.SLIDING);

    private final GogglesRig.Fit fit;

    GogglesLook(GogglesRig.Fit fit) {
        this.fit = fit;
    }

    /** The look of a stack of goggles; an empty stack has the original's. */
    public static GogglesLook of(ItemStack stack) {
        CustomModelData data = stack.get(DataComponents.CUSTOM_MODEL_DATA);
        return data != null && data.value() == TransmitterLook.PREVIEW ? PREVIEW : ORIGINAL;
    }

    /** How the optic moves between the forehead and the eyes. */
    public GogglesRig.Fit fit() {
        return fit;
    }
}
