package com.radaeli.create_rc.client.transmitter.config;

import com.radaeli.ruilib.ui.Bounds;
import com.radaeli.ruilib.ui.UiContainer;
import com.radaeli.ruilib.ui.UiSize;
import com.radaeli.ruilib.ui.UiTheme;
import net.minecraft.client.gui.Font;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** One tab of the configuration: slots on the left, what belongs to the picked one on the right. */
abstract class ConfigTab extends UiContainer {
    private static final int GAP = 6;

    protected final ConfigEditor editor;
    private final int sideWidth;

    ConfigTab(ConfigEditor editor, int sideWidth) {
        this.editor = editor;
        this.sideWidth = sideWidth;
    }

    /** Every slot of the tab, shown or scrolled away. */
    abstract List<? extends SignalCell> cells();

    /** Where the slots show; a cell scrolled out of it is not there for the pointer. */
    abstract Bounds viewport();

    /** Brings a cell into view. */
    void reveal(SignalCell cell) {
    }

    /** Follows the editor: a fresh view of the transmitter, or another slot picked. */
    abstract void refresh();

    @Nullable
    final SignalCell cellAt(double mouseX, double mouseY) {
        if (!viewport().contains(mouseX, mouseY)) {
            return null;
        }
        return cells().stream().filter(cell -> cell.bounds().contains(mouseX, mouseY)).findFirst().orElse(null);
    }

    @Nullable
    final SignalCell selectedCell() {
        return cells().stream().filter(cell -> cell.ref().equals(editor.selected())).findFirst().orElse(null);
    }

    @Override
    protected UiSize measureIntrinsic(Font font, UiTheme theme, int maxWidth, int maxHeight) {
        return new UiSize(maxWidth, maxHeight);
    }

    /** The tabs lay the pages that are not shown out empty. */
    private boolean isHidden() {
        return bounds().width() < sideWidth + GAP;
    }

    protected final Bounds left() {
        return isHidden() ? Bounds.EMPTY : new Bounds(bounds().x(), bounds().y() + 3, bounds().width() - sideWidth - GAP, Math.max(0, bounds().height() - 3));
    }

    protected final Bounds side() {
        return isHidden() ? Bounds.EMPTY : new Bounds(bounds().right() - sideWidth, bounds().y() + 3, sideWidth, Math.max(0, bounds().height() - 3));
    }
}
