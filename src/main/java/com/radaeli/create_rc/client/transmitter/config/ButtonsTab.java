package com.radaeli.create_rc.client.transmitter.config;

import com.radaeli.create_rc.client.transmitter.TransmitterUi;
import com.radaeli.create_rc.client.ui.RcPanel;
import com.radaeli.create_rc.client.ui.RcTheme;
import com.radaeli.create_rc.transmitter.bindings.FrequencyPair;
import com.radaeli.create_rc.transmitter.control.ControlLayout;
import com.radaeli.create_rc.transmitter.control.KeyRef;
import com.radaeli.ruilib.ui.AbsoluteLayout;
import com.radaeli.ruilib.ui.Bounds;
import com.radaeli.ruilib.ui.Button;
import com.radaeli.ruilib.ui.Stepper;
import com.radaeli.ruilib.ui.Tooltip;
import com.radaeli.ruilib.ui.UiComponent;
import com.radaeli.ruilib.ui.UiTheme;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;

import java.util.List;

/** The buttons of the body, or the keys of the T3's keypad, with what can be done to the picked one beside them. */
final class ButtonsTab extends ConfigTab {
    private static final int SIDE_W = 120;
    /** Four buttons and a pixel between them fit the lowest window. */
    private static final int BUTTON_H = 14;

    private final SignalList list;
    private final AbsoluteLayout details = new AbsoluteLayout();

    ButtonsTab(ConfigEditor editor, List<ControlLayout.Slot> slots) {
        super(editor, SIDE_W);
        this.list = new SignalList(editor, slots);
        add(list);
        add(details);
        refresh();
    }

    @Override
    List<SignalRow> cells() {
        return list.rows();
    }

    @Override
    Bounds viewport() {
        return list.viewport();
    }

    @Override
    void reveal(SignalCell row) {
        list.reveal(row);
    }

    @Override
    void refresh() {
        cells().forEach(SignalCell::refresh);
        for (UiComponent child : List.copyOf(details.children())) {
            details.remove(child);
        }
        SignalCell cell = selectedCell();
        if (cell == null) {
            return;
        }
        ControlLayout.Slot slot = cell.slot;
        FrequencyPair pair = editor.pair(slot);
        KeyRef key = editor.key(slot);
        Component name = TransmitterUi.slotName(slot);
        Component sends = pair.isEmpty() ? Component.translatable("gui.create_rc.transmitter.sends.nothing")
                : Component.translatable("gui.create_rc.transmitter.sends", TransmitterUi.pairName(pair));
        details.addAt(RcPanel.line(name, RcTheme.COPPER, Tooltip.of(name)), new Bounds(0, 1, SIDE_W, 9));
        details.addAt(RcPanel.line(sends, RcTheme.MUTED, Tooltip.of(sends)), new Bounds(0, 11, SIDE_W, 9));
        Stepper<Boolean> press = Stepper.ofOptions(Component.translatable("gui.create_rc.transmitter.press"),
                List.of(false, true), editor.bindings().button(editor.layout, slot.id()).toggle(),
                latched -> Component.translatable("gui.create_rc.transmitter.press." + (latched ? "toggle" : "hold")),
                Component.empty(), true, latched -> editor.toggle(slot));
        press.tooltip(Tooltip.of(Component.translatable("gui.create_rc.transmitter.press.hold.hint"),
                Component.translatable("gui.create_rc.transmitter.press.toggle.hint")));
        details.addAt(press, new Bounds(0, 21, SIDE_W, RcPanel.ROW_H));
        boolean picking = editor.swapping() != null;
        button(38, "pick", !picking, () -> editor.pickSignal(slot));
        button(53, picking ? "cancel" : "swap", picking || !pair.isEmpty(),
                () -> editor.startSwap(picking ? null : slot.ref()));
        button(68, "clear_signal", !pair.isEmpty(), () -> editor.clearSignal(slot));
        button(83, "clear_key", !key.isNone(), () -> editor.setKey(slot, KeyRef.NONE));
    }

    private void button(int y, String key, boolean enabled, Runnable action) {
        Button button = new Button(Component.translatable("gui.create_rc.transmitter." + key), action);
        button.setEnabled(enabled);
        details.addAt(button, new Bounds(0, y, SIDE_W, BUTTON_H));
    }

    @Override
    protected void layoutChildren(Font font, UiTheme theme) {
        list.layout(font, theme, left());
        details.layout(font, theme, side());
    }
}
