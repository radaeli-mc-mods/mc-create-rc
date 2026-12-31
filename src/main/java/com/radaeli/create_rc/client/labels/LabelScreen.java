package com.radaeli.create_rc.client.labels;

import com.radaeli.create_rc.client.ui.PairView;
import com.radaeli.create_rc.client.ui.RcPanel;
import com.radaeli.create_rc.client.ui.RcTheme;
import com.radaeli.create_rc.client.ui.TitlePlate;
import com.radaeli.create_rc.labels.LabelPayloads;
import com.radaeli.create_rc.labels.SignalLabel;
import com.radaeli.ruilib.ui.AbsoluteLayout;
import com.radaeli.ruilib.ui.Bounds;
import com.radaeli.ruilib.ui.Button;
import com.radaeli.ruilib.ui.TextField;
import com.radaeli.ruilib.ui.Tooltip;
import com.radaeli.ruilib.ui.UiComponent;
import com.radaeli.ruilib.ui.UiScreen;
import com.radaeli.ruilib.ui.UiTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/** What the Label Gun opens on a Redstone Link: the signal it is tuned to and what to call it. Enter keeps the label. */
public final class LabelScreen extends UiScreen {
    private static final int WIDTH = 204;
    private static final int PAD = 8;
    private static final int PREVIEW_Y = TitlePlate.HEIGHT + 7;
    private static final int FIELD_Y = PREVIEW_Y + PairView.SLOT + 7;
    private static final int FIELD_H = 18;
    private static final int BUTTONS_Y = FIELD_Y + FIELD_H + 6;
    private static final int HEIGHT = BUTTONS_Y + RcPanel.ROW_H + PAD + 2;

    private final LabelPayloads.Offer offer;
    private final UiComponent panel;
    private final TextField field = new TextField(Component.translatable("gui.create_rc.label.placeholder"));

    public LabelScreen(LabelPayloads.Offer offer) {
        this(offer, new AbsoluteLayout());
    }

    private LabelScreen(LabelPayloads.Offer offer, AbsoluteLayout root) {
        super(Component.translatable("gui.create_rc.label.title"), root, RcTheme.THEME);
        this.offer = offer;
        AbsoluteLayout body = new AbsoluteLayout();
        int inner = WIDTH - 2;
        int row = inner - 2 * PAD;
        boolean labelled = !offer.label().isEmpty();
        body.addAt(new TitlePlate(getTitle()).setState(Component.empty(), labelled ? RcTheme.GREEN : RcTheme.MUTED),
                new Bounds(0, 0, inner, TitlePlate.HEIGHT));
        body.addAt(new PairView(offer.pair()), new Bounds(PAD, PREVIEW_Y, PairView.WIDTH, PairView.SLOT));
        int textX = PAD + PairView.WIDTH + 6;
        for (int part = 0; part < 2; part++) {
            Component name = offer.pair().part(part).isEmpty() ? Component.translatable("gui.create_rc.label.no_item")
                    : offer.pair().part(part).getHoverName();
            body.addAt(RcPanel.line(name, RcTheme.MUTED, Tooltip.of(name)),
                    new Bounds(textX, PREVIEW_Y + part * 9, inner - PAD - textX, 9));
        }
        field.setMaxLength(SignalLabel.MAX_LENGTH);
        field.setValue(offer.label());
        body.addAt(field, new Bounds(PAD, FIELD_Y, row, FIELD_H));
        int half = (row - 4) / 2;
        Button remove = new Button(Component.translatable("gui.create_rc.label.remove"), () -> write(""));
        remove.setEnabled(labelled);
        body.addAt(remove, new Bounds(PAD, BUTTONS_Y, half, RcPanel.ROW_H));
        body.addAt(new Button(Component.translatable("gui.create_rc.label.save"), this::save),
                new Bounds(PAD + half + 4, BUTTONS_Y, half, RcPanel.ROW_H));
        panel = RcPanel.plate(body);
        root.addAt(panel, new Bounds(0, 0, WIDTH, HEIGHT));
    }

    /** Client handler of {@link LabelPayloads.Offer}, on the client thread. */
    public static void open(LabelPayloads.Offer offer) {
        Minecraft.getInstance().setScreen(new LabelScreen(offer));
    }

    @Override
    protected void init() {
        super.init();
        focusComponent(field);
    }

    @Override
    protected void layoutRoot(UiTheme theme) {
        root().layout(font, theme, new Bounds(0, 0, width, height));
        panel.layout(font, theme, new Bounds((width - WIDTH) / 2, (height - HEIGHT) / 2, WIDTH, HEIGHT));
    }

    @Override
    public Bounds jeiGuiBounds() {
        return panel.bounds();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if ((keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) && focusedComponent() == field) {
            save();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void save() {
        write(SignalLabel.clean(field.value()));
    }

    /** Sends the label when it is another one, and closes. */
    private void write(String label) {
        if (!label.equals(offer.label())) {
            PacketDistributor.sendToServer(new LabelPayloads.SetLabel(offer.link(), label));
        }
        onClose();
    }
}
