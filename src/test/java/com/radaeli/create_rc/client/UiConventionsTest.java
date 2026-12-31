package com.radaeli.create_rc.client;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Keeps the screens one system (docs/GUIA-VISUAL.md, "Telas"): colours in RcTheme, controls from the library. */
class UiConventionsTest {
    private static final Path CLIENT = Path.of("src/main/java/com/radaeli/create_rc/client");
    /** Where the screens and their parts live. */
    private static final List<String> SCREENS = List.of("ui", "rcu", "labels", "transmitter/config",
            "transmitter/TransmitterLearnScreen.java", "transmitter/TransmitterUi.java", "fpv/HudEditorScreen.java");
    /** The canvas behind the HUD editor is drawn over the game, in the HUD's own white and at its half pixels. */
    private static final Set<String> CANVAS = Set.of("HudEditorScreen.java");
    /** Not screens: the block's renderers, in the same package as the RCU's screen. */
    private static final Pattern RENDERER = Pattern.compile(".*Renderer\\.java");
    private static final Pattern COLOUR = Pattern.compile("0x[0-9A-Fa-f]{8}\\b");
    private static final Pattern RAW_DRAWING = Pattern.compile("\\.(fill|drawString|drawCenteredString|blit)\\(");

    private static List<Path> sources() throws IOException {
        List<Path> files = new ArrayList<>();
        for (String place : SCREENS) {
            Path path = CLIENT.resolve(place);
            assertTrue(Files.exists(path), "the screens moved from " + path);
            try (Stream<Path> found = Files.walk(path)) {
                found.filter(file -> file.toString().endsWith(".java"))
                        .filter(file -> !RENDERER.matcher(file.getFileName().toString()).matches()).forEach(files::add);
            }
        }
        return files;
    }

    private static List<String> lines(Pattern pattern, Set<String> except) throws IOException {
        List<String> found = new ArrayList<>();
        for (Path file : sources()) {
            String name = file.getFileName().toString();
            if (except.contains(name)) {
                continue;
            }
            List<String> lines = Files.readAllLines(file);
            for (int i = 0; i < lines.size(); i++) {
                if (pattern.matcher(lines.get(i)).find()) {
                    found.add(name + ":" + (i + 1) + " " + lines.get(i).strip());
                }
            }
        }
        return found;
    }

    @Test
    void coloursComeFromTheTheme() throws IOException {
        assertEquals(List.of(), lines(COLOUR, Set.of("RcTheme.java", "HudEditorScreen.java")));
    }

    @Test
    void screensDrawWithTheLibrary() throws IOException {
        assertEquals(List.of(), lines(RAW_DRAWING, CANVAS));
    }

    @Test
    void noScreenHasASideStripeOrItsOwnScrollbarRoom() throws IOException {
        assertEquals(List.of(), lines(Pattern.compile("setAccentStripe|SCROLLBAR"), Set.of()));
    }

    /** The library's screens are the only base: a screen of its own would lose dragging, toasts and the layout audit. */
    @Test
    void screensExtendTheLibrarys() throws IOException {
        assertEquals(List.of(), lines(Pattern.compile("extends (Screen|AbstractContainerScreen)\\b"), Set.of()));
    }
}
