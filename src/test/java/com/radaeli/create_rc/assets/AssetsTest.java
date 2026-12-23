package com.radaeli.create_rc.assets;

import com.radaeli.create_rc.fpv.camera.CameraOutline;
import com.radaeli.create_rc.rcu.RcuOutline;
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

    /** The RCU's remodel under review fits the renderer, the selection and the original's states. */
    @Test
    @SuppressWarnings("unchecked")
    void rcuPreviewIsOneToOneAndKeepsTheContracts() throws IOException {
        String id = "models/block/new_remote_control_unit";
        for (String file : List.of("", "_powered", "_dipoles", "_full")) {
            assertModel1to1(id + file + ".json", 64);
        }
        assertOnlySwapsTexture(id + ".json", id + "_powered.json");
        List<Object> full = (List<Object>) asObject(readJson(ASSETS.resolve(id + "_full.json"))).get("elements");
        assertTrue(full.size() <= 15, "cube budget (GUIA-VISUAL)");
        assertNoSharedPlanes(full);
        // The antennas' socket, the dipoles DipoleMotion sinks and the GPS all stand on a top at y 12.
        assertEquals(List.of(6.0, 12.0, 6.0, 10.0, 14.0, 10.0), bounds(full, "dome"));
        assertEquals(List.of(2.0, 12.0, 7.0, 4.0, 16.0, 9.0), bounds(full, "dipole_west"));
        assertEquals(List.of(12.0, 12.0, 7.0, 14.0, 16.0, 9.0), bounds(full, "dipole_east"));
        assertEquals(12.0, bounds(full, "lid").get(4));
        assertEquals(readJson(ASSETS.resolve("blockstates/new_remote_control_unit.json")).toString(),
                readJson(ASSETS.resolve("blockstates/remote_control_unit.json")).toString()
                        .replace("block/remote_control_unit", "block/new_remote_control_unit")
                        .replace("block/rcu_gps", "block/new_rcu_gps"));
    }

    /** The antennas under review fit the socket, the parts AntennaMotion moves and the GPS ring's place. */
    @Test
    @SuppressWarnings("unchecked")
    void antennaPreviewsAreOneToOneAndKeepClearOfEachOther() throws IOException {
        Map<Integer, List<String>> parts = Map.of(1, List.of(), 2, List.of(), 3, List.of("_yoke", "_dish"), 4, List.of("_hoop", "_crystal"));
        for (int tier = 1; tier <= 4; tier++) {
            String id = "models/block/new_rcu_antenna_t" + tier;
            assertPngSize("textures/block/new_rcu_antenna_t" + tier + ".png", 64, 64);
            for (String part : parts.get(tier)) {
                assertUvOneToOne(id + part + ".json", 64);
            }
            for (String part : List.of("", "_led", "_full")) {
                assertUvOneToOne(id + part + ".json", 64);
            }
            List<Object> full = (List<Object>) asObject(readJson(ASSETS.resolve(id + "_full.json"))).get("elements");
            assertTrue(full.size() <= (tier == 3 ? 14 : 12), "cube budget (GUIA-VISUAL; the dish moves in three stages)");
            assertNoSharedPlanes(full);
            assertEquals(List.of(6.0, 14.0, 6.0, 10.0, 15.0, 10.0), bounds(full, "collar"));
            for (Object item : full) {
                // Nothing below the socket, where the GPS ring goes, and nothing thinner than a pixel.
                assertTrue(at(asObject(item), "from", 1) >= 14.0);
                for (int axis = 0; axis < 3; axis++) {
                    assertTrue(at(asObject(item), "to", axis) - at(asObject(item), "from", axis) >= 1.0);
                }
            }
        }
        // The renderer dims the LED and lets the crystal glow, and the game tints only faces that carry an index.
        for (String part : List.of("t1", "t1_led", "t2_led", "t3_led", "t3_dish", "t4_led", "t4_hoop", "t4_crystal")) {
            for (Object item : (List<Object>) asObject(readJson(ASSETS.resolve("models/block/new_rcu_antenna_" + part + ".json"))).get("elements")) {
                for (Object face : asObject(asObject(item).get("faces")).values()) {
                    assertEquals(part.endsWith("_led") || part.endsWith("_crystal"), asObject(face).containsKey("tintindex"), part);
                }
            }
        }
        // Turning about the mast, the dish and the hoop stay inside the block, and the crystal inside the hoop.
        assertTrue(reach("t3_dish") <= 8.5);
        assertTrue(reach("t4_hoop") <= 8.0);
        assertTrue(reach("t4_crystal") < 3.0);
        List<Object> hoop = (List<Object>) asObject(readJson(ASSETS.resolve("models/block/new_rcu_antenna_t4_hoop.json"))).get("elements");
        List<Object> crystal = (List<Object>) asObject(readJson(ASSETS.resolve("models/block/new_rcu_antenna_t4_crystal.json"))).get("elements");
        assertEquals(5.0, bounds(hoop, "hoop_west").get(3), "3 px from the mast");
        assertTrue(bounds(crystal, "spindle").get(1) - bounds(hoop, "hoop_bottom").get(4) >= 1.0, "room to float");
        assertTrue(bounds(hoop, "hoop_top").get(1) - bounds(crystal, "spindle").get(4) >= 1.0, "room to float");
    }

    /** The heading ring goes around the socket, between the dipoles and under the antennas, and its marks stay on it. */
    @Test
    @SuppressWarnings("unchecked")
    void gpsPreviewIsARingAroundTheSocket() throws IOException {
        assertModel1to1("models/block/new_rcu_gps.json", 64);
        assertUvOneToOne("models/block/new_rcu_gps_needle.json", 64);
        List<Object> all = (List<Object>) asObject(readJson(ASSETS.resolve("models/block/new_rcu_gps_full.json"))).get("elements");
        assertNoSharedPlanes(all);
        for (Object item : all) {
            Map<String, Object> cube = asObject(item);
            for (int axis : new int[]{0, 2}) {
                assertTrue(at(cube, "from", axis) >= 4 && at(cube, "to", axis) <= 12, "between the dipoles");
            }
            assertTrue(at(cube, "from", 1) >= 12 && at(cube, "to", 1) < 14, "on the lid, below the collar");
        }
        List<Double> north = bounds(all, "north");
        List<Double> south = bounds(all, "south");
        // Opposite each other about the block's middle, clear of the dome's corners, and on the ring at any angle.
        assertEquals(16.0, north.get(2) + south.get(5), 1e-9);
        assertEquals(north.get(0), south.get(0));
        assertTrue(8 - north.get(5) > Math.hypot(2, 2));
        assertTrue(Math.hypot(1, 8 - north.get(2)) < Math.hypot(3, 3), "inside the cut corners");
    }

    /** The outline is made of the models' own cubes: the body, the dipoles only without an antenna, and what stands still. */
    @Test
    void theOutlineFollowsTheModelsAndTheUpgrades() throws IOException {
        java.util.Set<List<Double>> body = boxes("new_remote_control_unit");
        java.util.Set<List<Double>> dipoles = boxes("new_remote_control_unit_dipoles");
        assertEquals(union(boxes("remote_control_unit"), boxes("rcu_dipoles")), boxes(RcuOutline.ORIGINAL.selection(0, true)));
        for (int tier = 1; tier <= 4; tier++) {
            assertEquals(boxes("remote_control_unit"), boxes(RcuOutline.ORIGINAL.selection(tier, true)));
            assertEquals(body, boxes(RcuOutline.PREVIEW.collision(tier)));
            var antenna = boxes("new_rcu_antenna_t" + tier);
            assertEquals(union(body, antenna), boxes(RcuOutline.PREVIEW.selection(tier, false)));
            assertEquals(union(body, antenna, boxes("new_rcu_gps")), boxes(RcuOutline.PREVIEW.selection(tier, true)));
        }
        assertEquals(union(body, dipoles), boxes(RcuOutline.PREVIEW.collision(0)));
        assertEquals(union(body, dipoles, boxes("new_rcu_gps")), boxes(RcuOutline.PREVIEW.selection(0, true)));
    }

    @SafeVarargs
    private static java.util.Set<List<Double>> union(java.util.Set<List<Double>>... parts) {
        return java.util.stream.Stream.of(parts).flatMap(java.util.Set::stream).collect(java.util.stream.Collectors.toSet());
    }

    private static java.util.Set<List<Double>> boxes(List<double[]> boxes) {
        return boxes.stream().map(b -> java.util.Arrays.stream(b).boxed().toList()).collect(java.util.stream.Collectors.toSet());
    }

    @SuppressWarnings("unchecked")
    private static java.util.Set<List<Double>> boxes(String model) throws IOException {
        List<Object> elements = (List<Object>) asObject(readJson(ASSETS.resolve("models/block/" + model + ".json"))).get("elements");
        return elements.stream().map(e -> bounds(List.of(e), (String) asObject(e).get("name"))).collect(java.util.stream.Collectors.toSet());
    }

    /** The camera under review keeps the lens clear, the FOV box's plate flat and the outline on the mesh. */
    @Test
    @SuppressWarnings("unchecked")
    void cameraPreviewKeepsTheContracts() throws IOException {
        String id = "models/block/new_fpv_camera";
        assertModel1to1(id + ".json", 64);
        assertOnlySwapsTexture(id + ".json", id + "_observing.json");
        List<Object> all = (List<Object>) asObject(readJson(ASSETS.resolve(id + ".json"))).get("elements");
        assertTrue(all.size() <= 15, "cube budget (GUIA-VISUAL)");
        assertNoSharedPlanes(all);
        assertEquals(List.of(0.0, 0.0, 14.0, 16.0, 16.0, 16.0), bounds(all, "bulkhead"));
        for (Object cube : all) {
            assertTrue(at(asObject(cube), "from", 2) >= 0, "nothing in front of the view");
        }
        assertEquals(boxes("fpv_camera"), cameraBoxes(CameraOutline.ORIGINAL.selection()));
        assertEquals(cameraBoxes(CameraOutline.ORIGINAL.selection()), cameraBoxes(CameraOutline.ORIGINAL.collision()));
        assertEquals(boxes("new_fpv_camera"), cameraBoxes(CameraOutline.PREVIEW.selection()));
        assertEquals(readJson(ASSETS.resolve("blockstates/new_fpv_camera.json")).toString(),
                readJson(ASSETS.resolve("blockstates/fpv_camera.json")).toString().replace("block/fpv_camera", "block/new_fpv_camera"));
    }

    private static java.util.Set<List<Double>> cameraBoxes(List<int[]> boxes) {
        return boxes(boxes.stream().map(b -> java.util.Arrays.stream(b).asDoubleStream().toArray()).toList());
    }

    /** The goggles under review: the parts FpvGogglesLayer draws, the lenses lit only by the live texture. */
    @Test
    @SuppressWarnings("unchecked")
    void gogglesPreviewIsOneToOneAndFlickerFree() throws IOException {
        String id = "models/item/new_fpv_goggles_worn_";
        List<Object> all = new ArrayList<>();
        for (String part : List.of("strap", "optic", "lens")) {
            assertModel1to1(id + part + ".json", 64);
            assertOnlySwapsTexture(id + part + ".json", id + part + (part.equals("lens") ? "_live" : "_bound") + ".json");
            all.addAll((List<Object>) asObject(readJson(ASSETS.resolve(id + part + ".json"))).get("elements"));
        }
        assertTrue(all.size() <= 15, "cube budget (GUIA-VISUAL)");
        assertNoSharedPlanes(all);
        assertEquals(List.of(4.0, 7.0, 2.0, 7.0, 9.0, 3.0), bounds(all, "lens_west"));
        assertEquals(List.of(9.0, 7.0, 2.0, 12.0, 9.0, 3.0), bounds(all, "lens_east"));
    }

    /** How far from the mast's axis the part's farthest corner is. */
    @SuppressWarnings("unchecked")
    private static double reach(String part) throws IOException {
        return ((List<Object>) asObject(readJson(ASSETS.resolve("models/block/new_rcu_antenna_" + part + ".json"))).get("elements"))
                .stream().map(AssetsTest::asObject).mapToDouble(e -> Math.hypot(
                        Math.max(Math.abs(at(e, "from", 0) - 8), Math.abs(at(e, "to", 0) - 8)),
                        Math.max(Math.abs(at(e, "from", 2) - 8), Math.abs(at(e, "to", 2) - 8)))).max().orElseThrow();
    }

    private static List<Double> bounds(List<Object> elements, String name) {
        Map<String, Object> cube = elements.stream().map(AssetsTest::asObject).filter(e -> name.equals(e.get("name")))
                .findFirst().orElseThrow();
        return java.util.stream.Stream.of("from", "to")
                .flatMap(corner -> java.util.stream.IntStream.range(0, 3).mapToObj(axis -> at(cube, corner, axis))).toList();
    }

    /** The remodels under review (docs/PLANO-REMODELAGEM-VISUAL.md) fit the renderer and the original item. */
    @Test
    @SuppressWarnings("unchecked")
    void transmitterPreviewsKeepThePartsAndShareNoPlane() throws IOException {
        assertPngSize("textures/entity/new_transmitter_strap.png", 16, 16);
        String id = TransmitterTier.BASIC.modelId();
        String preview = "new_" + id;
        assertPngSize("textures/item/" + preview + ".png", 64, 64);
        assertPngSize("textures/item/" + preview + "_bound.png", 64, 64);
        assertEquals(modelNames(id), modelNames(preview), "the renderer looks the same parts up in both");
        for (String file : modelNames(preview)) {
            assertUvOneToOne("models/item/" + preview + "/" + file, 64);
            if (!file.endsWith("_bound.json") && !file.equals("full.json")) {
                assertOnlySwapsTexture("models/item/" + preview + "/" + file,
                        "models/item/" + preview + "/" + file.replace(".json", "_bound.json"));
            }
        }
        List<Object> elements = (List<Object>) asObject(readJson(ASSETS.resolve("models/item/" + preview + "/full.json")))
                .get("elements");
        assertTrue(elements.size() <= 18, "cube budget (GUIA-VISUAL)");
        assertNoSharedPlanes(elements);

        List<Object> overrides = (List<Object>) asObject(readJson(ASSETS.resolve("models/item/" + id + ".json"))).get("overrides");
        assertEquals(List.of("create_rc:item/" + id + "_bound", "create_rc:item/" + preview, "create_rc:item/" + preview + "_bound"),
                overrides.stream().map(o -> asObject(o).get("model")).toList(), "the last match wins");
        for (String suffix : List.of("", "_bound")) {
            assertEquals("create_rc:item/" + preview + "/full", asObject(asObject(readJson(
                    ASSETS.resolve("models/item/" + preview + suffix + ".json"))).get("base")).get("parent"));
        }
    }

    private static java.util.Set<String> modelNames(String folder) throws IOException {
        try (var files = java.nio.file.Files.list(ASSETS.resolve("models/item/" + folder))) {
            return files.map(file -> file.getFileName().toString())
                    .collect(java.util.stream.Collectors.toCollection(java.util.TreeSet::new));
        }
    }

    /** No two cubes have faces looking the same way on the same plane over the same area: they would flicker. */
    @SuppressWarnings("unchecked")
    private static void assertNoSharedPlanes(List<Object> elements) {
        for (int i = 0; i < elements.size(); i++) {
            for (int j = i + 1; j < elements.size(); j++) {
                Map<String, Object> a = asObject(elements.get(i));
                Map<String, Object> b = asObject(elements.get(j));
                if (a.containsKey("rotation") || b.containsKey("rotation")) {
                    continue;
                }
                for (String side : List.of("from", "to")) {
                    for (int axis = 0; axis < 3; axis++) {
                        if (at(a, side, axis) != at(b, side, axis)) {
                            continue;
                        }
                        boolean overlap = true;
                        for (int k = 0; k < 3; k++) {
                            overlap &= k == axis || Math.min(at(a, "to", k), at(b, "to", k))
                                    - Math.max(at(a, "from", k), at(b, "from", k)) > 1e-6;
                        }
                        assertTrue(!overlap, a.get("name") + " and " + b.get("name") + " share a plane on axis " + axis);
                    }
                }
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static double at(Map<String, Object> element, String corner, int axis) {
        return ((Number) ((List<Object>) element.get(corner)).get(axis)).doubleValue();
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
            // The remodels under review leave out faces another cube always covers (GUIA-VISUAL, section 4).
            assertTrue(faces.size() == 6 || modelRelPath.contains("/new_") && !faces.isEmpty(),
                    "Every cube must define all 6 faces: " + el.get("name"));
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
