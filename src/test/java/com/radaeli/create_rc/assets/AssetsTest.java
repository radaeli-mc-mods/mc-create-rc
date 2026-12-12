package com.radaeli.create_rc.assets;

import com.radaeli.create_rc.transmitter.TransmitterTier;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Automated verification of Create: RC visual assets, 1:1 texel density, camera clearance/FOV backing,
 * texture-only state variants, audio files, and translation parity.
 */
final class AssetsTest {
    private static final Path ASSETS = Path.of("src", "main", "resources", "assets", "create_rc");

    @Test
    void blockAndWornModelsHaveStrictOneToOneTexelDensity() throws IOException {
        assertModel1to1("models/block/remote_control_unit.json", 64);
        assertModel1to1("models/block/remote_control_unit_powered.json", 64);
        assertModel1to1("models/block/fpv_camera.json", 64);
        assertModel1to1("models/block/fpv_camera_observing.json", 64);
        for (String part : List.of("strap", "optic")) {
            assertModel1to1("models/item/fpv_goggles_worn_" + part + ".json", 64);
            assertModel1to1("models/item/fpv_goggles_worn_" + part + "_bound.json", 64);
        }
    }

    @Test
    void poweredAndObservingVariantsOnlySwapTextures() throws IOException {
        assertOnlySwapsTexture("models/block/remote_control_unit.json", "models/block/remote_control_unit_powered.json");
        assertOnlySwapsTexture("models/block/fpv_camera.json", "models/block/fpv_camera_observing.json");
        for (String part : List.of("strap", "optic")) {
            assertOnlySwapsTexture("models/item/fpv_goggles_worn_" + part + ".json",
                    "models/item/fpv_goggles_worn_" + part + "_bound.json");
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void fpvCameraRespectsLensClearanceAndFlatRearFovPlate() throws IOException {
        Map<String, Object> model = asObject(readJson(ASSETS.resolve("models/block/fpv_camera.json")));
        List<Object> elements = (List<Object>) model.get("elements");
        boolean hasFlatRearPlate = false;
        for (Object item : elements) {
            Map<String, Object> el = asObject(item);
            List<Object> from = (List<Object>) el.get("from");
            List<Object> to = (List<Object>) el.get("to");
            double z1 = ((Number) from.get(2)).doubleValue();
            double z2 = ((Number) to.get(2)).doubleValue();
            double x1 = ((Number) from.get(0)).doubleValue();
            double x2 = ((Number) to.get(0)).doubleValue();
            double y1 = ((Number) from.get(1)).doubleValue();
            double y2 = ((Number) to.get(1)).doubleValue();
            assertTrue(z1 >= 0.0, "FPV camera geometry must stay at z >= 0 so LENS_OFFSET is unobstructed");
            if (z2 == 16.0 && (x2 - x1) >= 8.0 && (y2 - y1) >= 8.0) {
                hasFlatRearPlate = true;
            }
        }
        assertTrue(hasFlatRearPlate, "FPV camera needs a flat rear backing plate at z=16 for Create's FOV value box");
    }

    @Test
    void itemGogglesGuiIconsAndModIconHaveExpectedDimensions() throws IOException {
        assertPngSize("textures/item/fpv_goggles.png", 16, 16);
        assertPngSize("textures/item/fpv_goggles_bound.png", 16, 16);
        assertPngSize("textures/gui/rc_icons.png", 64, 16);
        assertPngSize("icon.png", 512, 512);
    }

    @Test
    @SuppressWarnings("unchecked")
    void soundsJsonReferencesExistingOggFiles() throws IOException {
        Map<String, Object> sounds = asObject(readJson(ASSETS.resolve("sounds.json")));
        assertTrue(sounds.containsKey("pairing_bind"));
        assertTrue(sounds.containsKey("fpv_engage"));
        assertTrue(sounds.containsKey("camera_switch"));
        for (Object entryObj : sounds.values()) {
            Map<String, Object> entry = asObject(entryObj);
            List<Object> list = (List<Object>) entry.get("sounds");
            for (Object soundObj : list) {
                String name = (String) asObject(soundObj).get("name");
                String pathPart = name.startsWith("create_rc:") ? name.substring("create_rc:".length()) : name;
                Path ogg = ASSETS.resolve("sounds/" + pathPart + ".ogg");
                assertTrue(Files.isRegularFile(ogg), "Missing sound file: " + ogg);
            }
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void curiosGogglesSlotHasIconTagsAndName() throws IOException {
        Path data = Path.of("src", "main", "resources", "data");
        Map<String, Object> slot = asObject(readJson(data.resolve("create_rc/curios/slots/fpv_goggles.json")));
        assertEquals("create_rc:slot/fpv_goggles", slot.get("icon"));
        assertPngSize("textures/slot/fpv_goggles.png", 16, 16);
        Map<String, Object> entities = asObject(readJson(data.resolve("create_rc/curios/entities/fpv_goggles.json")));
        assertEquals(List.of("player"), entities.get("entities"));
        assertEquals(List.of("fpv_goggles"), entities.get("slots"));
        for (String tag : List.of("fpv_goggles", "head")) {
            Map<String, Object> values = asObject(readJson(data.resolve("curios/tags/item/" + tag + ".json")));
            assertEquals(List.of("create_rc:fpv_goggles"), values.get("values"), "curios:" + tag);
        }
        Map<String, Object> en = asObject(readJson(ASSETS.resolve("lang/en_us.json")));
        assertTrue(en.containsKey("curios.identifier.fpv_goggles"), "slot name for the Curios screen");
    }

    @Test
    @SuppressWarnings("unchecked")
    void transmitterPartsKeepOneToOneTexelsAndOnlySwapTexturesWhenLit() throws IOException {
        assertPngSize("textures/entity/transmitter_strap.png", 16, 16);
        List<String> ids = new java.util.ArrayList<>();
        for (TransmitterTier tier : TransmitterTier.values()) {
            String id = tier.modelId();
            ids.add("create_rc:" + id);
            assertPngSize("textures/item/" + id + ".png", 64, 64);
            assertPngSize("textures/item/" + id + "_bound.png", 64, 64);
            int cubes = 0;
            List<String> parts = new java.util.ArrayList<>(tier.shape().parts());
            // The body's controls are exported one model each (btn_*, trig_*) and left out of the body model.
            try (var files = java.nio.file.Files.list(ASSETS.resolve("models/item/" + id))) {
                files.map(file -> file.getFileName().toString().replace(".json", ""))
                        .filter(name -> (name.startsWith("btn_") || name.startsWith("trig_")) && !name.endsWith("_bound"))
                        .sorted().forEach(parts::add);
            }
            for (String part : parts) {
                String path = "models/item/" + id + "/" + part + ".json";
                assertUvOneToOne(path, 64);
                assertOnlySwapsTexture(path, "models/item/" + id + "/" + part + "_bound.json");
                cubes += ((List<Object>) asObject(readJson(ASSETS.resolve(path))).get("elements")).size();
            }
            int budget = switch (tier) {
                case BASIC -> 18;
                case INTERMEDIATE -> 30;
                case ADVANCED -> 54; // 42 for the body, 12 for the keypad
            };
            assertTrue(cubes <= budget, tier + " cube budget (DESIGN-CONTROLE): " + cubes);
            assertUvOneToOne("models/item/" + id + "/full.json", 64);
            Map<String, Object> full = asObject(readJson(ASSETS.resolve("models/item/" + id + "/full.json")));
            assertEquals(cubes, ((List<Object>) full.get("elements")).size(), id + ": the full model has every cube");
            // The inventory shows a flat sprite (A4.1); the hand, the body and the ground keep the full model.
            for (String suffix : List.of("", "_bound")) {
                assertPngSize("textures/item/" + id + "_icon" + suffix + ".png", 16, 16);
                Map<String, Object> item = asObject(readJson(ASSETS.resolve("models/item/" + id + suffix + ".json")));
                assertEquals("neoforge:separate_transforms", item.get("loader"), id + suffix);
                assertEquals("front", item.get("gui_light"), id + suffix + ": a flat sprite needs front light in the GUI");
                assertEquals("create_rc:item/" + id + "/full", asObject(item.get("base")).get("parent"), id + suffix);
                assertEquals("create_rc:item/" + id + "_icon" + suffix,
                        asObject(asObject(item.get("perspectives")).get("gui")).get("parent"), id + suffix);
            }
        }
        Path data = Path.of("src", "main", "resources", "data");
        assertEquals(ids, asObject(readJson(data.resolve("curios/tags/item/body.json"))).get("values"));
        assertEquals(List.of("body"),
                asObject(readJson(data.resolve("create_rc/curios/entities/transmitter.json"))).get("slots"));
    }

    /** Like {@link #assertModel1to1} for animated parts, whose cubes may sit on half texels or outside 0..16. */
    @SuppressWarnings("unchecked")
    private static void assertUvOneToOne(String modelRelPath, int atlas) throws IOException {
        Map<String, Object> model = asObject(readJson(ASSETS.resolve(modelRelPath)));
        double unitPerUv = atlas / 16.0;
        for (Object item : (List<Object>) model.get("elements")) {
            Map<String, Object> el = asObject(item);
            List<Object> from = (List<Object>) el.get("from");
            List<Object> to = (List<Object>) el.get("to");
            double dx = ((Number) to.get(0)).doubleValue() - ((Number) from.get(0)).doubleValue();
            double dy = ((Number) to.get(1)).doubleValue() - ((Number) from.get(1)).doubleValue();
            double dz = ((Number) to.get(2)).doubleValue() - ((Number) from.get(2)).doubleValue();
            for (int i = 0; i < 3; i++) {
                for (List<Object> corner : List.of(from, to)) {
                    double v = ((Number) corner.get(i)).doubleValue();
                    assertTrue(v >= -16 && v <= 32, modelRelPath + " " + el.get("name") + ": Minecraft refuses cubes outside -16..32");
                }
            }
            Map<String, Object> faces = asObject(el.get("faces"));
            assertEquals(6, faces.size(), "Every cube must define all 6 faces: " + el.get("name"));
            for (Map.Entry<String, Object> fe : faces.entrySet()) {
                List<Object> uv = (List<Object>) asObject(fe.getValue()).get("uv");
                double w = Math.abs(((Number) uv.get(2)).doubleValue() - ((Number) uv.get(0)).doubleValue()) * unitPerUv;
                double h = Math.abs(((Number) uv.get(3)).doubleValue() - ((Number) uv.get(1)).doubleValue()) * unitPerUv;
                double ew = switch (fe.getKey()) {
                    case "east", "west" -> dz;
                    default -> dx;
                };
                double eh = switch (fe.getKey()) {
                    case "up", "down" -> dz;
                    default -> dy;
                };
                assertEquals(ew, w, 1e-6, modelRelPath + " " + el.get("name") + "." + fe.getKey() + " width");
                assertEquals(eh, h, 1e-6, modelRelPath + " " + el.get("name") + "." + fe.getKey() + " height");
            }
        }
    }

    @Test
    void langFilesHaveExactKeyParity() throws IOException {
        Map<String, Object> en = asObject(readJson(ASSETS.resolve("lang/en_us.json")));
        Map<String, Object> pt = asObject(readJson(ASSETS.resolve("lang/pt_br.json")));
        assertEquals(en.keySet(), pt.keySet(), "en_us.json and pt_br.json keys must match");
    }

    @SuppressWarnings("unchecked")
    private static void assertModel1to1(String modelRelPath, int expectedAtlas) throws IOException {
        Map<String, Object> model = asObject(readJson(ASSETS.resolve(modelRelPath)));
        Map<String, Object> textures = asObject(model.get("textures"));
        String texRef = (String) textures.get("0");
        assertTrue(texRef.startsWith("create_rc:"));
        String texPath = "textures/" + texRef.substring("create_rc:".length()) + ".png";
        BufferedImage img = assertPngSize(texPath, expectedAtlas, expectedAtlas);
        assertEquals(expectedAtlas, img.getWidth());

        double unitPerUv = expectedAtlas / 16.0;
        List<Object> elements = (List<Object>) model.get("elements");
        for (Object item : elements) {
            Map<String, Object> el = asObject(item);
            List<Object> from = (List<Object>) el.get("from");
            List<Object> to = (List<Object>) el.get("to");
            int x1 = assertIntIn0to16(from.get(0)), y1 = assertIntIn0to16(from.get(1)), z1 = assertIntIn0to16(from.get(2));
            int x2 = assertIntIn0to16(to.get(0)), y2 = assertIntIn0to16(to.get(1)), z2 = assertIntIn0to16(to.get(2));
            Map<String, Object> faces = asObject(el.get("faces"));
            assertEquals(6, faces.size(), "Every cube must define all 6 faces: " + el.get("name"));
            for (Map.Entry<String, Object> fe : faces.entrySet()) {
                String dir = fe.getKey();
                List<Object> uv = (List<Object>) asObject(fe.getValue()).get("uv");
                double u1 = ((Number) uv.get(0)).doubleValue();
                double v1 = ((Number) uv.get(1)).doubleValue();
                double u2 = ((Number) uv.get(2)).doubleValue();
                double v2 = ((Number) uv.get(3)).doubleValue();
                double pxW = Math.abs(u2 - u1) * unitPerUv;
                double pxH = Math.abs(v2 - v1) * unitPerUv;
                int expectedW = switch (dir) {
                    case "north", "south", "up", "down" -> x2 - x1;
                    case "east", "west" -> z2 - z1;
                    default -> throw new AssertionError("Unknown face: " + dir);
                };
                int expectedH = switch (dir) {
                    case "north", "south", "east", "west" -> y2 - y1;
                    case "up", "down" -> z2 - z1;
                    default -> throw new AssertionError("Unknown face: " + dir);
                };
                assertEquals(expectedW, pxW, 1e-6, modelRelPath + " " + el.get("name") + "." + dir + " width");
                assertEquals(expectedH, pxH, 1e-6, modelRelPath + " " + el.get("name") + "." + dir + " height");
            }
        }
    }

    private static void assertOnlySwapsTexture(String basePath, String variantPath) throws IOException {
        Map<String, Object> base = asObject(readJson(ASSETS.resolve(basePath)));
        Map<String, Object> variant = asObject(readJson(ASSETS.resolve(variantPath)));
        assertEquals(base.get("elements"), variant.get("elements"),
                variantPath + " must keep identical geometry and UVs");
        assertNotEquals(base.get("textures"), variant.get("textures"),
                variantPath + " must swap texture");
    }

    private static BufferedImage assertPngSize(String relPath, int w, int h) throws IOException {
        Path p = ASSETS.resolve(relPath);
        assertTrue(Files.isRegularFile(p), "Missing PNG: " + p);
        BufferedImage img = ImageIO.read(p.toFile());
        assertEquals(w, img.getWidth(), relPath + " width");
        assertEquals(h, img.getHeight(), relPath + " height");
        return img;
    }

    private static int assertIntIn0to16(Object num) {
        double v = ((Number) num).doubleValue();
        int i = (int) Math.round(v);
        assertEquals(v, i, 1e-6, "Coordinate must be an integer: " + v);
        assertTrue(i >= 0 && i <= 16, "Coordinate out of [0..16]: " + i);
        return i;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> asObject(Object o) {
        return (Map<String, Object>) o;
    }

    private static Object readJson(Path path) throws IOException {
        return new JsonParser(Files.readString(path, StandardCharsets.UTF_8)).parse();
    }

    /** Minimal zero-dependency JSON parser for plain JUnit unit tests. */
    private static final class JsonParser {
        private final String src;
        private int pos;

        JsonParser(String src) {
            this.src = src;
        }

        Object parse() {
            skipWs();
            return readValue();
        }

        private Object readValue() {
            skipWs();
            char ch = src.charAt(pos);
            return switch (ch) {
                case '{' -> readObject();
                case '[' -> readArray();
                case '"' -> readString();
                case 't' -> { pos += 4; yield Boolean.TRUE; }
                case 'f' -> { pos += 5; yield Boolean.FALSE; }
                case 'n' -> { pos += 4; yield null; }
                default -> readNumber();
            };
        }

        private Map<String, Object> readObject() {
            pos++; // {
            Map<String, Object> map = new LinkedHashMap<>();
            skipWs();
            if (src.charAt(pos) == '}') {
                pos++;
                return map;
            }
            while (true) {
                skipWs();
                String key = readString();
                skipWs();
                pos++; // :
                map.put(key, readValue());
                skipWs();
                if (src.charAt(pos) == '}') {
                    pos++;
                    return map;
                }
                pos++; // ,
            }
        }

        private List<Object> readArray() {
            pos++; // [
            List<Object> list = new ArrayList<>();
            skipWs();
            if (src.charAt(pos) == ']') {
                pos++;
                return list;
            }
            while (true) {
                list.add(readValue());
                skipWs();
                if (src.charAt(pos) == ']') {
                    pos++;
                    return list;
                }
                pos++; // ,
            }
        }

        private String readString() {
            pos++; // "
            StringBuilder sb = new StringBuilder();
            while (pos < src.length()) {
                char c = src.charAt(pos++);
                if (c == '"') {
                    return sb.toString();
                }
                if (c == '\\') {
                    char esc = src.charAt(pos++);
                    switch (esc) {
                        case '"', '\\', '/' -> sb.append(esc);
                        case 'n' -> sb.append('\n');
                        case 'r' -> sb.append('\r');
                        case 't' -> sb.append('\t');
                        case 'u' -> {
                            sb.append((char) Integer.parseInt(src.substring(pos, pos + 4), 16));
                            pos += 4;
                        }
                        default -> sb.append(esc);
                    }
                } else {
                    sb.append(c);
                }
            }
            throw new IllegalStateException("Unterminated string");
        }

        private Number readNumber() {
            int start = pos;
            while (pos < src.length() && "-0123456789.eE+".indexOf(src.charAt(pos)) >= 0) {
                pos++;
            }
            String raw = src.substring(start, pos);
            return raw.indexOf('.') >= 0 ? Double.parseDouble(raw) : Long.parseLong(raw);
        }

        private void skipWs() {
            while (pos < src.length() && Character.isWhitespace(src.charAt(pos))) {
                pos++;
            }
        }
    }
}
