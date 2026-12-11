package com.radaeli.create_rc.client.rcu;

import com.radaeli.create_rc.permissions.RcuAccessPayloads;
import com.radaeli.ruilib.ui.Alignment;
import com.radaeli.ruilib.ui.Button;
import com.radaeli.ruilib.ui.ButtonVariant;
import com.radaeli.ruilib.ui.Column;
import com.radaeli.ruilib.ui.Label;
import com.radaeli.ruilib.ui.Row;
import com.radaeli.ruilib.ui.Spacer;
import com.radaeli.ruilib.ui.UiIcons;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

/**
 * The two header rows of the RCU's R-UI screens: the title (with a back button on a flow screen) and the owner, then
 * the installation's short id and kind and whether it is in use.
 */
final class RcuHeader {
    private final Label ownerLabel = new Label(Component.empty(), RcuTheme.PALETTE.mutedText());
    private final Label shortIdLabel = new Label(Component.empty(), RcuTheme.PALETTE.accent());
    private final Label kindLabel = new Label(Component.empty(), RcuTheme.PALETTE.mutedText());
    private final Label liveLabel = new Label(Component.empty());
    private final Row top = new Row(4, Alignment.START, Alignment.CENTER);
    private final Row meta = new Row(0, Alignment.START, Alignment.CENTER);

    /** @param back what the back button does; {@code null} on the home, which has none */
    RcuHeader(Component title, @Nullable Runnable back) {
        if (back != null) {
            Button button = new Button(Component.empty(), back).setVariant(ButtonVariant.GHOST).setIcon(UiIcons.LEFT);
            button.setPreferredSize(14, 12);
            button.tooltip(Component.translatable("screen.create_rc.rcu.back"));
            top.add(button);
        }
        top.add(new Label(title, RcuTheme.PALETTE.text()));
        top.add(Spacer.flex());
        top.add(ownerLabel);
        meta.add(shortIdLabel);
        meta.add(kindLabel);
        meta.add(Spacer.flex());
        meta.add(liveLabel);
    }

    void addTo(Column column) {
        column.add(top);
        column.add(meta);
    }

    void sync(RcuAccessPayloads.Snapshot data) {
        boolean active = isActive(data);
        ownerLabel.setText(Component.translatable("screen.create_rc.rcu_access.owner", data.ownerName()));
        shortIdLabel.setText(Component.literal("#" + data.shortId()));
        Component kind = Component.translatable(data.isSublevel()
                ? "screen.create_rc.rcu_access.kind.sublevel"
                : "screen.create_rc.rcu_access.kind.static");
        kindLabel.setText(Component.literal(" · ").append(kind));
        liveLabel.setText((active
                ? Component.translatable("screen.create_rc.rcu_access.live", data.activePilots(), data.activeObservers())
                : Component.translatable("screen.create_rc.rcu_access.idle"))
                .withColor(active ? RcuTheme.PALETTE.success() : RcuTheme.PALETTE.mutedText()));
    }

    static boolean isActive(RcuAccessPayloads.Snapshot data) {
        return data.activePilots() > 0 || data.activeObservers() > 0;
    }
}
