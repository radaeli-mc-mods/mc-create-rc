package com.radaeli.create_rc.client.transmitter.config;

import com.radaeli.create_rc.client.transmitter.TransmitterUi;
import com.radaeli.create_rc.client.ui.RcPanel;
import com.radaeli.create_rc.client.ui.RcTheme;
import com.radaeli.create_rc.transmitter.bindings.AxisBinding;
import com.radaeli.create_rc.transmitter.control.AxisDriver;
import com.radaeli.create_rc.transmitter.control.AxisGroup;
import com.radaeli.create_rc.transmitter.control.AxisGroup.Drive;
import com.radaeli.create_rc.transmitter.control.AxisSource;
import com.radaeli.create_rc.transmitter.control.ControlLayout;
import com.radaeli.create_rc.transmitter.control.KeyRef;
import com.radaeli.create_rc.transmitter.control.Travel;
import com.radaeli.ruilib.ui.AbsoluteLayout;
import com.radaeli.ruilib.ui.Bounds;
import com.radaeli.ruilib.ui.Button;
import com.radaeli.ruilib.ui.SegmentedControl;
import com.radaeli.ruilib.ui.Slider;
import com.radaeli.ruilib.ui.Stepper;
import com.radaeli.ruilib.ui.Tooltip;
import com.radaeli.ruilib.ui.UiComponent;
import com.radaeli.ruilib.ui.UiTheme;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.DoubleFunction;
import java.util.function.Function;
import java.util.function.ToIntFunction;

/**
 * One stick, or the pair of triggers: every direction in its place around a pad to try it on, and beside them how it
 * moves. The settings are for both axes at once, or for the one picked; where the axes differ the screen says so, and
 * changing it makes them equal.
 */
final class StickTab extends ConfigTab {
    private static final int SIDE_W = 148;
    private static final int ROW = 14;
    private static final int SLIDER_X = 68;
    private static final int LINE = 9;
    private static final int BUTTONS_Y = 85;

    private final AxisGroup group;
    private final AbsoluteLayout board = new AbsoluteLayout();
    private final AbsoluteLayout side = new AbsoluteLayout();
    private final List<DirectionCell> cells = new ArrayList<>();
    private final Button pickSignal;
    private final Button clearSignal;
    private final Button clearKey;
    /** The settings as the side shows them, ahead of the server while an answer is on its way. */
    private final Map<String, AxisBinding> shown = new HashMap<>();
    /** The one axis the settings are for, or -1 for all of them. */
    private int scope = -1;

    StickTab(ConfigEditor editor, AxisGroup group) {
        super(editor, SIDE_W);
        this.group = group;
        for (ControlLayout.Axis axis : group.axes()) {
            shown.put(axis.id(), editor.axis(axis.id()));
        }
        if (group.isStick()) {
            cross();
        } else {
            triggers();
        }
        pickSignal = new Button(Component.translatable("gui.create_rc.transmitter.pick"), () -> {
            if (selectedCell() != null) {
                editor.pickSignal(selectedCell().slot);
            }
        });
        clearSignal = new Button(Component.translatable("gui.create_rc.transmitter.clear_signal"), () -> {
            if (selectedCell() != null) {
                editor.clearSignal(selectedCell().slot);
            }
        });
        clearKey = new Button(Component.translatable("gui.create_rc.transmitter.clear_key"), () -> {
            if (selectedCell() != null) {
                editor.setKey(selectedCell().slot, KeyRef.NONE);
            }
        });
        add(board);
        add(side);
        buildSide();
        refresh();
    }

    /* The directions. */

    private void cross() {
        ControlLayout.Axis across = group.axes().stream().filter(AxisGroup::isHorizontal).findFirst().orElseThrow();
        ControlLayout.Axis along = group.axes().stream().filter(axis -> !AxisGroup.isHorizontal(axis)).findFirst().orElseThrow();
        int wide = DirectionCell.WIDE_W;
        int tall = DirectionCell.TALL_W;
        direction(along, true, false, new Bounds(29, 0, wide, DirectionCell.WIDE_H));
        direction(across, false, true, new Bounds(0, 22, tall, DirectionCell.TALL_H));
        board.addAt(pad(), new Bounds(tall + 2, 22, 46, DirectionCell.TALL_H));
        direction(across, true, true, new Bounds(98, 22, tall, DirectionCell.TALL_H));
        direction(along, false, false, new Bounds(29, 61, wide, DirectionCell.WIDE_H));
    }

    private void triggers() {
        int y = 0;
        for (ControlLayout.Axis axis : group.axes()) {
            Component name = Component.translatable("transmitter.create_rc.input." + axis.id());
            board.addAt(RcPanel.line(name, RcTheme.MUTED, Tooltip.of(name)), new Bounds(0, y, 146, LINE));
            direction(axis, true, false, new Bounds(0, y + LINE, 146, DirectionCell.WIDE_H));
            y += LINE + DirectionCell.WIDE_H + 2;
        }
        board.addAt(pad(), new Bounds(0, y, 146, 81 - y));
    }

    private TestPad pad() {
        return new TestPad(group, axis -> shown.get(axis.id()));
    }

    private void direction(ControlLayout.Axis axis, boolean positive, boolean tall, Bounds place) {
        ControlLayout.Slot slot = editor.layout.slots().stream()
                .filter(each -> each.isAxis() && each.id().equals(axis.id())
                        && (each.kind() == ControlLayout.SlotKind.AXIS_POSITIVE) == positive)
                .findFirst().orElseThrow();
        DirectionCell cell = new DirectionCell(editor, slot, tall);
        cells.add(cell);
        board.addAt(cell, place);
    }

    @Override
    List<DirectionCell> cells() {
        return cells;
    }

    @Override
    Bounds viewport() {
        return board.bounds();
    }

    @Override
    void refresh() {
        cells.forEach(SignalCell::refresh);
        SignalCell cell = selectedCell();
        pickSignal.setEnabled(cell != null && editor.swapping() == null);
        clearSignal.setEnabled(cell != null && !editor.pair(cell.slot).isEmpty());
        clearKey.setEnabled(cell != null && !editor.key(cell.slot).isNone());
        boolean differs = false;
        for (ControlLayout.Axis axis : group.axes()) {
            AxisBinding now = editor.axis(axis.id());
            differs |= !sameSettings(now, shown.put(axis.id(), now));
        }
        // Rebuilding would take a slider out of the player's hand: only for a change that did not come from here.
        if (differs) {
            buildSide();
        }
    }

    private static boolean sameSettings(AxisBinding a, AxisBinding b) {
        return a.source().equals(b.source()) && a.travel() == b.travel() && a.sensitivity() == b.sensitivity()
                && a.deadZone() == b.deadZone() && a.springBack() == b.springBack() && a.springDelayMs() == b.springDelayMs();
    }

    /* The settings. */

    private List<ControlLayout.Axis> scoped() {
        return scope < 0 ? group.axes() : List.of(group.axes().get(scope));
    }

    /** The setting's value over the scope, {@code null} when the axes differ. */
    private <T> T shared(Function<AxisBinding, T> read) {
        return AxisGroup.shared(scoped(), axis -> read.apply(shown.get(axis.id())));
    }

    /** Changes the axes of the scope: at once here, and for real on the server. */
    private void apply(Function<ControlLayout.Axis, AxisBinding> change) {
        for (ControlLayout.Axis axis : scoped()) {
            AxisBinding next = change.apply(axis);
            if (!sameSettings(next, shown.put(axis.id(), next))) {
                editor.setAxis(axis.id(), next);
            }
        }
    }

    private void rebuildSide() {
        buildSide();
        editor.select(editor.selected());
    }

    private void buildSide() {
        for (UiComponent child : List.copyOf(side.children())) {
            side.remove(child);
        }
        List<SegmentedControl.Option<Integer>> scopes = new ArrayList<>();
        scopes.add(new SegmentedControl.Option<>(-1, text("scope.both")));
        for (int i = 0; i < group.axes().size(); i++) {
            ControlLayout.Axis axis = group.axes().get(i);
            scopes.add(new SegmentedControl.Option<>(i, group.isStick()
                    ? Component.literal(AxisGroup.isHorizontal(axis) ? "↔" : "↕")
                    : text(axis.id().endsWith("left") ? "scope.left" : "scope.right")));
        }
        SegmentedControl<Integer> picker = new SegmentedControl<>(scopes, scope, picked -> {
            scope = picked;
            rebuildSide();
        });
        picker.tooltip(text("scope.hint"));
        side.addAt(picker, new Bounds(0, 0, SIDE_W, ROW));
        int y = ROW + 1;
        y = source(y);
        if (scope >= 0 && group.isStick()) {
            stepper(y, "travel", List.of(Travel.values()), shared(AxisBinding::travel),
                    travel -> text("travel." + travel.name().toLowerCase(Locale.ROOT)),
                    travel -> apply(axis -> with(axis, travel, null, null, null, null)));
            y += ROW;
        }
        slider(y, "sensitivity", AxisDriver.MIN_SENSITIVITY, AxisDriver.MAX_SENSITIVITY, 1, AxisBinding::sensitivity, 1,
                value -> Integer.toString((int) Math.round(value)),
                value -> axis -> with(axis, null, value, null, null, null));
        y += ROW;
        // Keys have no dead zone, and an axis that stays where it is left has nothing to wait for.
        if (scoped().stream().anyMatch(axis -> shown.get(axis.id()).source().kind() != AxisSource.Kind.KEYS)) {
            slider(y, "dead_zone", 0, AxisDriver.MAX_DEAD_ZONE, 1, AxisBinding::deadZone, 1,
                    value -> Integer.toString((int) Math.round(value)),
                    value -> axis -> with(axis, null, null, value, null, null));
            y += ROW;
        }
        Boolean spring = shared(AxisBinding::springBack);
        RcPanel.toggle(side, new Bounds(0, y, SIDE_W, ROW), text("setting.spring"), Boolean.TRUE.equals(spring),
                spring == null ? Tooltip.of(text("setting.spring.hint"), differ()) : Tooltip.of(text("setting.spring.hint")),
                on -> {
                    apply(axis -> with(axis, null, null, null, on, null));
                    rebuildSide();
                });
        y += ROW;
        if (scoped().stream().anyMatch(axis -> shown.get(axis.id()).springBack())) {
            slider(y, "spring_delay", 0, AxisDriver.MAX_SPRING_DELAY_MS, 100, AxisBinding::springDelayMs, 1000,
                    value -> Component.translatable("gui.create_rc.transmitter.setting.seconds",
                            String.format(Locale.ROOT, "%.1f", value)).getString(),
                    value -> axis -> with(axis, null, null, null, null, value));
        }
    }

    /** What moves the scope: one choice for the whole stick, or any single source for one axis. */
    private int source(int y) {
        if (scope < 0) {
            Drive drive = AxisGroup.shared(group.axes(), axis -> AxisGroup.drive(axis, shown.get(axis.id()).source()));
            List<Drive> drives = List.of(Drive.values());
            stepper(y, "source", drives, drive, each -> text("drive." + each.name().toLowerCase(Locale.ROOT)),
                    picked -> {
                        apply(axis -> withSource(axis, AxisGroup.source(axis, picked)));
                        rebuildSide();
                    });
        } else {
            List<AxisSource> sources = new ArrayList<>(List.of(AxisSource.KEYS,
                    AxisSource.of(AxisSource.Kind.MOUSE_X.ordinal(), 0), AxisSource.of(AxisSource.Kind.MOUSE_Y.ordinal(), 0)));
            for (int i = 0; i < AxisSource.GAMEPAD_AXES; i++) {
                sources.add(AxisSource.of(AxisSource.Kind.GAMEPAD_AXIS.ordinal(), i));
            }
            stepper(y, "source", sources, shared(AxisBinding::source), TransmitterUi::sourceName, picked -> {
                apply(axis -> withSource(axis, picked));
                rebuildSide();
            });
        }
        return y + ROW;
    }

    private AxisBinding withSource(ControlLayout.Axis axis, AxisSource source) {
        AxisBinding now = shown.get(axis.id());
        return now.withSettings(source, now.travel(), now.sensitivity(), now.deadZone(), now.springBack(), now.springDelayMs());
    }

    /** The axis' settings with the given ones changed. */
    private AxisBinding with(ControlLayout.Axis axis, Travel travel, Integer sensitivity, Integer deadZone, Boolean spring,
                             Integer delay) {
        AxisBinding now = shown.get(axis.id());
        return now.withSettings(now.source(), travel == null ? now.travel() : travel,
                sensitivity == null ? now.sensitivity() : sensitivity, deadZone == null ? now.deadZone() : deadZone,
                spring == null ? now.springBack() : spring, delay == null ? now.springDelayMs() : delay);
    }

    private <T> void stepper(int y, String key, List<T> options, T value, Function<T, Component> format,
                             java.util.function.Consumer<T> onChange) {
        Stepper<T> stepper = Stepper.ofOptions(text("setting." + key), options, value, format, differ(), true, onChange);
        stepper.tooltip(text("setting." + key + ".hint"));
        side.addAt(stepper, new Bounds(0, y, SIDE_W, ROW));
    }

    /** A setting as a slider, sent when let go; {@code unit} is how much of the setting one shown unit is. */
    private void slider(int y, String key, int min, int max, int step, ToIntFunction<AxisBinding> read, int unit,
                        DoubleFunction<String> format, Function<Integer, Function<ControlLayout.Axis, AxisBinding>> change) {
        Integer value = shared(read::applyAsInt);
        boolean[] differs = {value == null};
        int start = value != null ? value : read.applyAsInt(shown.get(scoped().get(0).id()));
        Slider slider = new Slider(min / (double) unit, max / (double) unit, start / (double) unit, step / (double) unit,
                moved -> differs[0] = false);
        slider.setValueFormatter(shownValue -> differs[0] ? "≠" : format.apply(shownValue));
        slider.setOnCommit(picked -> apply(change.apply((int) Math.round(picked * unit))));
        Component hint = text("setting." + key + ".hint");
        Tooltip tooltip = differs[0] ? Tooltip.of(hint, differ()) : Tooltip.of(hint);
        slider.tooltip(tooltip);
        side.addAt(RcPanel.line(text("setting." + key), RcTheme.MUTED, tooltip), new Bounds(0, y + 3, SLIDER_X - 2, LINE));
        side.addAt(slider, new Bounds(SLIDER_X, y, SIDE_W - SLIDER_X, ROW));
    }

    private static Component differ() {
        return text("differs").copy().withColor(RcTheme.AMBER);
    }

    private static Component text(String key) {
        return Component.translatable("gui.create_rc.transmitter." + key);
    }

    /**
     * What can be done to the picked direction, under the cross. A window too low for two rows has no button to clear the
     * key, which its box does with Delete.
     */
    private void placeButtons(Font font, int height) {
        boolean two = height >= BUTTONS_Y + 2 * ROW + 2;
        // Side by side, each language gives the longer of the two texts its room.
        int clear = font.width(text("clear_signal")) + 4;
        for (Button button : List.of(pickSignal, clearSignal, clearKey)) {
            board.remove(button);
        }
        board.addAt(pickSignal, new Bounds(0, BUTTONS_Y, two ? 146 : 144 - clear, ROW));
        board.addAt(clearSignal, two ? new Bounds(0, BUTTONS_Y + ROW + 2, 72, ROW) : new Bounds(146 - clear, BUTTONS_Y, clear, ROW));
        if (two) {
            board.addAt(clearKey, new Bounds(74, BUTTONS_Y + ROW + 2, 72, ROW));
        }
    }

    @Override
    protected void layoutChildren(Font font, UiTheme theme) {
        placeButtons(font, left().height());
        board.layout(font, theme, left());
        side.layout(font, theme, side());
    }
}
