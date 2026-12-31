package com.radaeli.create_rc.labels;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

/**
 * The signals a player can pick from, out of the links that were found. Links that share a signal and a label are one
 * entry. A signal with two labels has an entry for each, and its links without one count for nothing more, since the
 * signal is already named. Pure.
 */
public final class SignalCatalog {
    /** Most blocks an entry tells. */
    public static final int MAX_BLOCKS = 8;

    /**
     * A link.
     *
     * @param signal what it is tuned to
     * @param label  its label, or empty
     * @param block  the name (a translation key) of the block it is placed on, or empty; what tells links without a label apart
     * @param aboard it is on the vehicle the transmitter is bound to
     */
    public record Found<S>(S signal, String label, String block, boolean aboard) {
    }

    /**
     * A signal to pick.
     *
     * @param blocks the blocks its links are placed on, each once
     * @param links  how many links stand behind the entry
     * @param aboard whether any of them is on the bound vehicle
     */
    public record Entry<S>(S signal, String label, List<String> blocks, int links, boolean aboard) {
        private static <S> Entry<S> of(Found<S> link) {
            return new Entry<>(link.signal(), link.label(), link.block().isEmpty() ? List.of() : List.of(link.block()), 1,
                    link.aboard());
        }

        private Entry<S> and(Entry<S> other) {
            return new Entry<>(signal, label, Stream.concat(blocks.stream(), other.blocks.stream()).distinct().sorted()
                    .limit(MAX_BLOCKS).toList(), links + other.links, aboard || other.aboard);
        }
    }

    private record Key<S>(S signal, String label) {
    }

    private SignalCatalog() {
    }

    /** The labelled signals by label, then the ones without a label; in both, the vehicle's own come first on a tie. */
    public static <S> List<Entry<S>> of(List<Found<S>> links) {
        Set<S> named = new HashSet<>();
        links.stream().filter(link -> !link.label().isEmpty()).forEach(link -> named.add(link.signal()));
        Map<Key<S>, Entry<S>> entries = new LinkedHashMap<>();
        for (Found<S> link : links) {
            if (link.label().isEmpty() && named.contains(link.signal())) {
                continue;
            }
            entries.merge(new Key<>(link.signal(), link.label()), Entry.of(link), Entry::and);
        }
        List<Entry<S>> sorted = new ArrayList<>(entries.values());
        sorted.sort(Comparator.<Entry<S>, Boolean>comparing(entry -> entry.label().isEmpty())
                .thenComparing(Entry::label, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(entry -> !entry.aboard()));
        return List.copyOf(sorted);
    }
}
