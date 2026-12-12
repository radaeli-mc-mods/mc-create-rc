package com.radaeli.create_rc.fpv.hud;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.function.BooleanSupplier;

/**
 * The JSON file of the HUD layout. Only the elements that differ from their default are written, so the default layout
 * is just the version. A value that cannot be used drops its element back to the default; a file that cannot be read at
 * all, or of a version this code does not know, drops the whole layout to it.
 *
 * <pre>{"version": 1, "elements": {"speed": {"enabled": true, "anchor": "top_left", "offsetX": 4, "offsetY": 4,
 * "scale": 1.5}}}</pre>
 */
public final class HudLayoutFile {
    public static final int VERSION = 1;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    /** A loaded layout, and why it is the default one when the file could not be used. */
    public record Loaded(HudLayout layout, @Nullable String problem) {
    }

    private HudLayoutFile() {
    }

    /**
     * Reads {@code path}. Without the file, the layout is the default one with the reticle as {@code legacyReticle} has
     * it: the setting it replaces, read once.
     */
    public static Loaded load(Path path, BooleanSupplier legacyReticle) {
        if (!Files.exists(path)) {
            HudLayout layout = new HudLayout();
            layout.setEnabled(HudElement.RETICLE, legacyReticle.getAsBoolean());
            return new Loaded(layout, null);
        }
        try {
            return decode(Files.readString(path, StandardCharsets.UTF_8));
        } catch (IOException failure) {
            return new Loaded(new HudLayout(), failure.toString());
        }
    }

    public static void save(Path path, HudLayout layout) throws IOException {
        Path parent = path.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Files.writeString(path, encode(layout), StandardCharsets.UTF_8);
    }

    public static String encode(HudLayout layout) {
        JsonObject elements = new JsonObject();
        for (HudElement element : HudElement.values()) {
            if (layout.isDefault(element)) {
                continue;
            }
            HudPlacement placement = layout.placement(element);
            JsonObject json = new JsonObject();
            json.addProperty("enabled", placement.enabled());
            if (element.adjustable()) {
                json.addProperty("anchor", placement.anchor().name().toLowerCase(Locale.ROOT));
                json.addProperty("offsetX", placement.offsetX());
                json.addProperty("offsetY", placement.offsetY());
                json.addProperty("scale", placement.scale());
            }
            elements.add(element.id(), json);
        }
        JsonObject root = new JsonObject();
        root.addProperty("version", VERSION);
        root.add("elements", elements);
        return GSON.toJson(root);
    }

    public static Loaded decode(String text) {
        HudLayout layout = new HudLayout();
        JsonObject root;
        try {
            JsonElement parsed = JsonParser.parseString(text);
            if (!parsed.isJsonObject()) {
                return new Loaded(layout, "not a JSON object");
            }
            root = parsed.getAsJsonObject();
        } catch (JsonParseException failure) {
            return new Loaded(layout, failure.getMessage());
        }
        if (!(root.get("version") instanceof JsonPrimitive version) || !version.isNumber()
                || version.getAsDouble() != VERSION) {
            return new Loaded(layout, "unknown layout version " + root.get("version"));
        }
        if (root.get("elements") instanceof JsonObject elements) {
            for (HudElement element : HudElement.values()) {
                if (elements.get(element.id()) instanceof JsonObject json) {
                    HudPlacement placement = placement(json, element.defaultPlacement());
                    if (placement != null) {
                        layout.set(element, placement);
                    }
                }
            }
        }
        return new Loaded(layout, null);
    }

    /** The placement in {@code json}, missing fields taken from {@code fallback}; {@code null} if one is unusable. */
    @Nullable
    private static HudPlacement placement(JsonObject json, HudPlacement fallback) {
        boolean enabled = fallback.enabled();
        Anchor anchor = fallback.anchor();
        int offsetX = fallback.offsetX();
        int offsetY = fallback.offsetY();
        float scale = fallback.scale();
        if (json.has("enabled")) {
            if (!(json.get("enabled") instanceof JsonPrimitive value) || !value.isBoolean()) {
                return null;
            }
            enabled = value.getAsBoolean();
        }
        if (json.has("anchor")) {
            if (!(json.get("anchor") instanceof JsonPrimitive value) || !value.isString()) {
                return null;
            }
            try {
                anchor = Anchor.valueOf(value.getAsString().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException unknown) {
                return null;
            }
        }
        if (json.has("offsetX")) {
            Integer value = integer(json.get("offsetX"));
            if (value == null) {
                return null;
            }
            offsetX = value;
        }
        if (json.has("offsetY")) {
            Integer value = integer(json.get("offsetY"));
            if (value == null) {
                return null;
            }
            offsetY = value;
        }
        if (json.has("scale")) {
            if (!(json.get("scale") instanceof JsonPrimitive value) || !value.isNumber()
                    || !Float.isFinite(value.getAsFloat())) {
                return null;
            }
            scale = value.getAsFloat();
        }
        return new HudPlacement(enabled, anchor, offsetX, offsetY, scale);
    }

    /** A whole number no screen is larger than, or {@code null}. */
    @Nullable
    private static Integer integer(JsonElement element) {
        if (!(element instanceof JsonPrimitive value) || !value.isNumber()) {
            return null;
        }
        double number = value.getAsDouble();
        return number == Math.rint(number) && Math.abs(number) <= 1_000_000 ? (int) number : null;
    }
}
