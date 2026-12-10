package com.radaeli.create_rc.transmitter;

/**
 * The transmitter tiers of DESIGN-CONTROLE.md that exist as items. Each tier has its own model, and so its own parts,
 * antenna and hand placement ({@link TransmitterShape}) and its own way of opening ({@link TransmitterMotion}).
 */
public enum TransmitterTier {
    /** T1: one stick on the left, the d-pad on the right, a copper mast folded along the back. */
    BASIC("basic_controller", TransmitterShape.BASIC),
    /** T2: two sticks under the thumbs, one telescopic antenna at the back right corner. */
    INTERMEDIATE("intermediate_controller", TransmitterShape.INTERMEDIATE),
    /** T3: the T2 body with an antenna at each back corner and a keypad folding out to both sides. */
    ADVANCED("advanced_controller", TransmitterShape.ADVANCED);

    private final String modelId;
    private final TransmitterShape shape;

    TransmitterTier(String modelId, TransmitterShape shape) {
        this.modelId = modelId;
        this.shape = shape;
    }

    /** The item id, which is also the folder of its part models under {@code models/item}. */
    public String modelId() {
        return modelId;
    }

    public TransmitterShape shape() {
        return shape;
    }
}
