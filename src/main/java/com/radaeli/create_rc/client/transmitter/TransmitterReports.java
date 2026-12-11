package com.radaeli.create_rc.client.transmitter;

import com.radaeli.create_rc.transmitter.net.ConfigPayloads;
import org.jetbrains.annotations.Nullable;

import java.util.function.Consumer;

/**
 * The last answers the server gave to the configuration screen: what an import left out and what a discovery
 * found. The screen reads them (or registers a listener) and calls {@link #clear()} when it closes. Client thread
 * only.
 */
public final class TransmitterReports {
    @Nullable
    private static ConfigPayloads.ImportReport importReport;
    @Nullable
    private static ConfigPayloads.DiscoveryResult discovery;
    @Nullable
    private static Consumer<Object> listener;

    private TransmitterReports() {
    }

    /** The last import report, or {@code null}. */
    @Nullable
    public static ConfigPayloads.ImportReport lastImport() {
        return importReport;
    }

    /** The last discovery result, or {@code null}. */
    @Nullable
    public static ConfigPayloads.DiscoveryResult lastDiscovery() {
        return discovery;
    }

    /** Called with the new {@code ImportReport} or {@code DiscoveryResult} when one arrives; {@code null} to remove. */
    public static void listen(@Nullable Consumer<Object> newListener) {
        listener = newListener;
    }

    public static void clear() {
        importReport = null;
        discovery = null;
    }

    static void importReport(ConfigPayloads.ImportReport report) {
        importReport = report;
        deliver(report);
    }

    static void discovery(ConfigPayloads.DiscoveryResult result) {
        discovery = result;
        deliver(result);
    }

    private static void deliver(Object what) {
        if (listener != null) {
            listener.accept(what);
        }
    }
}
