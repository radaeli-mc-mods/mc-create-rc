package com.radaeli.create_rc.fpv.hud;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The layout file: round trips, bad values, unknown versions and the reticle's move out of the client config. */
class HudLayoutFileTest {
    @TempDir
    Path directory;

    private static HudLayout edited() {
        HudLayout layout = new HudLayout();
        layout.set(HudElement.SPEED, new HudPlacement(true, Anchor.TOP, -12, 40, 1.5F));
        layout.setEnabled(HudElement.LINK, false);
        layout.setEnabled(HudElement.RETICLE, true);
        return layout;
    }

    @Test
    void aSavedLayoutIsReadBack() throws IOException {
        Path file = directory.resolve("config").resolve("hud.json");
        HudLayoutFile.save(file, edited());
        HudLayoutFile.Loaded loaded = HudLayoutFile.load(file, () -> false);
        assertNull(loaded.problem());
        assertEquals(edited(), loaded.layout());
    }

    @Test
    void theDefaultLayoutWritesOnlyTheVersion() {
        String text = HudLayoutFile.encode(new HudLayout()).replaceAll("\\s", "");
        assertEquals("{\"version\":1,\"elements\":{}}", text);
        assertTrue(HudLayoutFile.decode("{\"version\":1}").layout().isDefault());
    }

    @Test
    void anUnusableValueDropsOnlyItsElement() {
        HudLayoutFile.Loaded loaded = HudLayoutFile.decode("""
                {"version": 1, "elements": {
                  "speed": {"anchor": "nowhere", "offsetX": 3},
                  "link": {"offsetX": "far"},
                  "mode": {"scale": null},
                  "altitude": {"enabled": "yes"},
                  "camera_status": {"offsetY": 3.5},
                  "camera_hint": 4,
                  "compass": {"enabled": false},
                  "controller": {"enabled": false}
                }}""");
        assertNull(loaded.problem());
        HudLayout expected = new HudLayout();
        expected.setEnabled(HudElement.CONTROLLER, false);
        assertEquals(expected, loaded.layout());
    }

    @Test
    void scalesAreRoundedAndMissingFieldsKeepTheDefault() {
        HudLayout layout = HudLayoutFile.decode("""
                {"version": 1, "elements": {"speed": {"scale": 7}, "mode": {"scale": 1.3}}}""").layout();
        assertEquals(HudElement.SPEED.defaultPlacement().withScale(2F), layout.placement(HudElement.SPEED));
        assertEquals(HudElement.MODE.defaultPlacement().withScale(1.25F), layout.placement(HudElement.MODE));
    }

    @Test
    void anUnknownVersionOrAnUnreadableFileIsTheDefault() throws IOException {
        for (String text : new String[]{"", "not json {", "[1, 2]", "{\"elements\": {}}",
                "{\"version\": 2, \"elements\": {\"link\": {\"enabled\": false}}}", "{\"version\": \"1\"}"}) {
            HudLayoutFile.Loaded loaded = HudLayoutFile.decode(text);
            assertNotNull(loaded.problem(), text);
            assertTrue(loaded.layout().isDefault(), text);
        }
        Path file = directory.resolve("hud.json");
        Files.write(file, new byte[]{(byte) 0xC3, 0x28, 0x00});
        HudLayoutFile.Loaded loaded = HudLayoutFile.load(file, () -> true);
        assertNotNull(loaded.problem());
        // A file that exists has already taken the reticle over from the old setting.
        assertFalse(loaded.layout().enabled(HudElement.RETICLE));
    }

    @Test
    void theReticleComesFromTheOldSettingOnlyWithoutAFile() throws IOException {
        Path file = directory.resolve("hud.json");
        HudLayout migrated = HudLayoutFile.load(file, () -> true).layout();
        assertTrue(migrated.enabled(HudElement.RETICLE));
        assertFalse(HudLayoutFile.load(file, () -> false).layout().enabled(HudElement.RETICLE));
        HudLayoutFile.save(file, new HudLayout());
        assertFalse(HudLayoutFile.load(file, () -> true).layout().enabled(HudElement.RETICLE));
        Files.writeString(file, HudLayoutFile.encode(migrated), StandardCharsets.UTF_8);
        assertTrue(HudLayoutFile.load(file, () -> false).layout().enabled(HudElement.RETICLE));
    }
}
