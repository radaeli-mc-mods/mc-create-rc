package com.radaeli.create_rc.transmitter;

/**
 * The transmitter tiers of DESIGN-CONTROLE.md that exist as items. Each tier has its own model (and so its own
 * parts, antenna and hand placement); only the intermediate one, T2, is implemented so far. The basic (T1, a
 * folding mast and the right hand by the d-pad) and the advanced (T3, two antennas) come with their own rigs.
 */
public enum TransmitterTier {
    /** T2: two sticks under the thumbs, one telescopic antenna at the back right corner. */
    INTERMEDIATE("intermediate_controller");

    private final String modelId;

    TransmitterTier(String modelId) {
        this.modelId = modelId;
    }

    /** The item id, which is also the folder of its part models under {@code models/item}. */
    public String modelId() {
        return modelId;
    }
}
