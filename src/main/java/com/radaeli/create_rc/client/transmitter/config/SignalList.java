package com.radaeli.create_rc.client.transmitter.config;

import com.radaeli.create_rc.client.ui.RcTheme;
import com.radaeli.create_rc.transmitter.control.ControlLayout;
import com.radaeli.ruilib.ui.Bounds;
import com.radaeli.ruilib.ui.ScrollView;
import com.radaeli.ruilib.ui.UiContainer;
import com.radaeli.ruilib.ui.UiContext;
import com.radaeli.ruilib.ui.UiPaint;
import com.radaeli.ruilib.ui.UiSize;
import com.radaeli.ruilib.ui.UiTheme;
import net.minecraft.client.gui.Font;

import java.util.List;

/** Slots as rows in a dark well, scrolling when they do not fit. */
final class SignalList extends UiContainer {
    private final ScrollView view = new ScrollView(1);
    private final List<SignalRow> rows;

    SignalList(ConfigEditor editor, List<ControlLayout.Slot> slots) {
        rows = slots.stream().map(slot -> new SignalRow(editor, slot)).toList();
        rows.forEach(view::add);
        add(view);
    }

    List<SignalRow> rows() {
        return rows;
    }

    Bounds viewport() {
        return view.bounds();
    }

    void reveal(SignalCell row) {
        Bounds seen = view.bounds();
        if (row.bounds().y() < seen.y() || row.bounds().bottom() > seen.bottom()) {
            view.setScrollOffset(view.scrollOffset() + row.bounds().y() - seen.y());
        }
    }

    @Override
    protected UiSize measureIntrinsic(Font font, UiTheme theme, int maxWidth, int maxHeight) {
        return new UiSize(maxWidth, maxHeight);
    }

    @Override
    protected void layoutChildren(Font font, UiTheme theme) {
        Bounds b = bounds();
        view.layout(font, theme, new Bounds(b.x() + 1, b.y() + 1, Math.max(0, b.width() - 2), Math.max(0, b.height() - 2)));
    }

    @Override
    public void render(UiContext context) {
        UiPaint.rect(context, bounds(), RcTheme.WELL);
        super.render(context);
    }
}
