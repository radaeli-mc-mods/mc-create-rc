package com.radaeli.create_rc.assets;

import com.radaeli.create_rc.fpv.camera.CameraAngle;
import com.radaeli.create_rc.fpv.camera.CameraOutline;
import com.radaeli.create_rc.rcu.RcuMount;
import com.radaeli.create_rc.rcu.RcuOutline;
import com.radaeli.create_rc.transmitter.TransmitterShape;
import com.radaeli.create_rc.transmitter.TransmitterMotion;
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
import java.util.regex.Pattern;
import java.util.Set;
import java.util.HashSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
        for (String part : List.of("fpv_camera", "fpv_camera_head")) {
            assertModel1to1("models/block/" + part + ".json", 64);
            assertModel1to1("models/block/" + part + "_observing.json", 64);
        }
        for (String part : List.of("strap", "optic")) {
            assertModel1to1("models/item/fpv_goggles_worn_" + part + ".json", 64);
        }
        assertModel1to1("models/item/fpv_goggles_worn_strap_bound.json", 64);
    }

    @Test
    @SuppressWarnings("unchecked")
    void theLabelGunKeepsTheGuidesRules() throws IOException {
        assertModel1to1("models/item/label_gun_held.json", 64);
        List<Object> cubes = (List<Object>) asObject(readJson(ASSETS.resolve("models/item/label_gun_held.json"))).get("elements");
        assertTrue(cubes.size() <= 15, "cube budget (GUIA-VISUAL)");
        assertNoSharedPlanes(cubes);
    }

    @Test
    void poweredAndObservingVariantsOnlySwapTextures() throws IOException {
        assertOnlySwapsTexture("models/block/remote_control_unit.json", "models/block/remote_control_unit_powered.json");
        assertOnlySwapsTexture("models/block/fpv_camera.json", "models/block/fpv_camera_observing.json");
        assertOnlySwapsTexture("models/block/fpv_camera_head.json", "models/block/fpv_camera_head_observing.json");
        assertOnlySwapsTexture("models/item/fpv_goggles_worn_strap.json", "models/item/fpv_goggles_worn_strap_bound.json");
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
        assertPngSize("textures/item/fpv_goggles_icon.png", 16, 16);
        assertPngSize("textures/item/fpv_goggles_icon_bound.png", 16, 16);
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
                // Controls keep a colour index, which the exporter writes on every one of them.
                boolean control = part.startsWith("btn_") || part.startsWith("trig_");
                for (Object element : (List<Object>) asObject(readJson(ASSETS.resolve(path))).get("elements")) {
                    for (Object face : asObject(asObject(element).get("faces")).values()) {
                        assertEquals(control, asObject(face).containsKey("tintindex"), id + ": " + part);
                    }
                }
                cubes += ((List<Object>) asObject(readJson(ASSETS.resolve(path))).get("elements")).size();
            }
            int budget = switch (tier) {
                case BASIC -> 18;
                case INTERMEDIATE -> 30;
                case ADVANCED -> 102; // 62 for the case, its button and ring included, 40 for the keys, drawn only while the lid is open
            };
            assertTrue(cubes <= budget, tier + " cube budget (DESIGN-CONTROLE): " + cubes);
            assertUvOneToOne("models/item/" + id + "/full.json", 64);
            Map<String, Object> full = asObject(readJson(ASSETS.resolve("models/item/" + id + "/full.json")));
            List<Object> elements = (List<Object>) full.get("elements");
            if (tier.shape().hasKeypad()) {
                // The held case is closed: only what shows is in it, not the controls and the keys it hides.
                assertTrue(elements.size() <= 32, id + ": the closed case is light, " + elements.size());
                for (Object element : elements) {
                    String name = (String) asObject(element).get("name");
                    assertFalse(name.startsWith("btn_") || name.startsWith("trig_") || name.startsWith("stick_")
                            || name.startsWith("keypad_key_"), id + ": " + name + " is hidden by the lid");
                }
                List<Object> open = new java.util.ArrayList<>();
                for (String part : List.of("body", "keypad", "keypad_keys")) {
                    open.addAll((List<Object>) asObject(readJson(ASSETS.resolve("models/item/" + id + "/" + part + ".json"))).get("elements"));
                }
                // The button at rest, in use and struck: it never lies flush with the lid, which would flicker.
                List<Object> button = (List<Object>) asObject(readJson(ASSETS.resolve("models/item/" + id + "/"
                        + tier.shape().button().part() + ".json"))).get("elements");
                for (float depth : new float[]{0F, TransmitterMotion.BUTTON_IN_USE, TransmitterMotion.BUTTON_PRESSED}) {
                    List<Object> pressed = new java.util.ArrayList<>(open);
                    for (Object cube : button) {
                        Map<String, Object> sunk = new java.util.HashMap<>(asObject(cube));
                        for (String corner : List.of("from", "to")) {
                            sunk.put(corner, List.of(at(sunk, corner, 0), at(sunk, corner, 1) - depth, at(sunk, corner, 2)));
                        }
                        pressed.add(sunk);
                    }
                    assertNoSharedPlanes(pressed);
                }
            } else {
                assertEquals(cubes, elements.size(), id + ": the full model has every cube");
            }
            assertNoSharedPlanes(elements);
            // The inventory shows a flat sprite (A4.1); the hand, the body and the ground keep the full model.
            for (String suffix : List.of("", "_bound")) {
                assertSprite(id + "_icon" + suffix);
                Map<String, Object> item = asObject(readJson(ASSETS.resolve("models/item/" + id + suffix + ".json")));
                assertEquals("neoforge:separate_transforms", item.get("loader"), id + suffix);
                assertEquals("front", item.get("gui_light"), id + suffix + ": a flat sprite needs front light in the GUI");
                assertEquals("create_rc:item/" + id + "/full", asObject(item.get("base")).get("parent"), id + suffix);
                assertEquals("create_rc:item/" + id + "_icon" + suffix,
                        asObject(asObject(item.get("perspectives")).get("gui")).get("parent"), id + suffix);
            }
            assertStateReads(id + "_icon");
            assertEquals(List.of("create_rc:item/" + id + "_bound"), overrides(id));
        }
        Path data = Path.of("src", "main", "resources", "data");
        assertEquals(ids, asObject(readJson(data.resolve("curios/tags/item/body.json"))).get("values"));
        assertEquals(List.of("body"),
                asObject(readJson(data.resolve("create_rc/curios/entities/transmitter.json"))).get("slots"));
    }

    /** The RCU fits the renderer and the selection (docs/polimento/remote_control_unit.md). */
    @Test
    @SuppressWarnings("unchecked")
    void rcuKeepsTheRenderersContracts() throws IOException {
        String id = "models/block/remote_control_unit";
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
    }

    /** The antennas fit the socket, the parts AntennaMotion moves and the GPS ring's place. */
    @Test
    @SuppressWarnings("unchecked")
    void antennasAreOneToOneAndKeepClearOfEachOther() throws IOException {
        Map<Integer, List<String>> parts = Map.of(1, List.of(), 2, List.of(), 3, List.of("_yoke", "_dish"), 4, List.of("_hoop", "_crystal"));
        for (int tier = 1; tier <= 4; tier++) {
            String id = "models/block/rcu_antenna_t" + tier;
            assertPngSize("textures/block/rcu_antenna_t" + tier + ".png", 64, 64);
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
            for (Object item : (List<Object>) asObject(readJson(ASSETS.resolve("models/block/rcu_antenna_" + part + ".json"))).get("elements")) {
                for (Object face : asObject(asObject(item).get("faces")).values()) {
                    assertEquals(part.endsWith("_led") || part.endsWith("_crystal"), asObject(face).containsKey("tintindex"), part);
                }
            }
        }
        // Turning about the mast, the dish and the hoop stay inside the block, and the crystal inside the hoop.
        assertTrue(reach("t3_dish") <= 8.5);
        assertTrue(reach("t4_hoop") <= 8.0);
        assertTrue(reach("t4_crystal") < 3.0);
        List<Object> hoop = (List<Object>) asObject(readJson(ASSETS.resolve("models/block/rcu_antenna_t4_hoop.json"))).get("elements");
        List<Object> crystal = (List<Object>) asObject(readJson(ASSETS.resolve("models/block/rcu_antenna_t4_crystal.json"))).get("elements");
        assertEquals(5.0, bounds(hoop, "hoop_west").get(3), "3 px from the mast");
        assertTrue(bounds(crystal, "spindle").get(1) - bounds(hoop, "hoop_bottom").get(4) >= 1.0, "room to float");
        assertTrue(bounds(hoop, "hoop_top").get(1) - bounds(crystal, "spindle").get(4) >= 1.0, "room to float");
    }

    /** The heading ring goes around the socket, between the dipoles and under the antennas, and its marks stay on it. */
    @Test
    @SuppressWarnings("unchecked")
    void gpsIsARingAroundTheSocket() throws IOException {
        assertModel1to1("models/block/rcu_gps.json", 64);
        assertUvOneToOne("models/block/rcu_gps_needle.json", 64);
        List<Object> all = (List<Object>) asObject(readJson(ASSETS.resolve("models/block/rcu_gps_full.json"))).get("elements");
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
        java.util.Set<List<Double>> body = boxes("remote_control_unit");
        java.util.Set<List<Double>> dipoles = boxes("remote_control_unit_dipoles");
        for (int tier = 1; tier <= 4; tier++) {
            assertEquals(body, boxes(RcuOutline.collision(tier)));
            var antenna = boxes("rcu_antenna_t" + tier);
            assertEquals(union(body, antenna), boxes(RcuOutline.selection(tier, false)));
            assertEquals(union(body, antenna, boxes("rcu_gps")), boxes(RcuOutline.selection(tier, true)));
        }
        assertEquals(union(body, dipoles), boxes(RcuOutline.collision(0)));
        assertEquals(union(body, dipoles, boxes("rcu_gps")), boxes(RcuOutline.selection(0, true)));
    }

    /** The block state turns every part of the RCU's model as {@link RcuMount} turns the outline and the antenna. */
    @Test
    @SuppressWarnings("unchecked")
    void theRcusBlockStateTurnsLikeItsMount() throws IOException {
        Map<String, int[]> facings = Map.of("up", new int[]{0, 1, 0}, "down", new int[]{0, -1, 0}, "north", new int[]{0, 0, -1},
                "south", new int[]{0, 0, 1}, "west", new int[]{-1, 0, 0}, "east", new int[]{1, 0, 0});
        List<Object> parts = (List<Object>) asObject(readJson(ASSETS.resolve("blockstates/remote_control_unit.json"))).get("multipart");
        assertEquals(3 * facings.size(), parts.size(), "off, piloted and the GPS, each way");
        for (Object part : parts) {
            Map<String, Object> apply = asObject(asObject(part).get("apply"));
            int[] facing = facings.get((String) asObject(asObject(part).get("when")).get("facing"));
            // As Minecraft's BlockModelRotation builds it.
            var state = new org.joml.Quaterniond().rotateYXZ(-Math.toRadians(turn(apply, "y")), -Math.toRadians(turn(apply, "x")), 0);
            var mount = RcuMount.turn(facing[0], facing[1], facing[2]);
            for (var axis : List.of(new org.joml.Vector3d(1, 0, 0), new org.joml.Vector3d(0, 1, 0))) {
                assertEquals(0, state.transform(axis, new org.joml.Vector3d()).distance(mount.transform(axis, new org.joml.Vector3d())), 1e-9);
            }
        }
    }

    private static double turn(Map<String, Object> apply, String axis) {
        return apply.get(axis) instanceof Number degrees ? degrees.doubleValue() : 0;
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

    /** The camera keeps the lens clear, the FOV box's plate flat and the outline on the mesh, base and head. */
    @Test
    @SuppressWarnings("unchecked")
    void cameraKeepsTheContracts() throws IOException {
        List<Object> all = new java.util.ArrayList<>();
        for (String part : List.of("fpv_camera", "fpv_camera_head")) {
            all.addAll((List<Object>) asObject(readJson(ASSETS.resolve("models/block/" + part + ".json"))).get("elements"));
        }
        assertTrue(all.size() <= 15, "cube budget (GUIA-VISUAL)");
        assertNoSharedPlanes(all);
        assertEquals(List.of(0.0, 0.0, 14.0, 16.0, 16.0, 16.0), bounds(all, "bulkhead"));
        for (Object cube : all) {
            assertTrue(at(asObject(cube), "from", 2) >= 0, "nothing in front of the view");
        }
        assertEquals(boxes("fpv_camera"), cameraBoxes(CameraOutline.base()));
        assertEquals(boxes("fpv_camera_head"), cameraBoxes(CameraOutline.head()));
        List<Object> item = (List<Object>) asObject(readJson(ASSETS.resolve("models/block/fpv_camera_full.json"))).get("elements");
        assertEquals(all.size(), item.size(), "the item is the base and the head");
    }

    /** The head, which turns about the block's centre, never meets the base it is mounted on. */
    @Test
    void theCamerasHeadTurnsClearOfItsBase() {
        for (int angle = -90; angle <= 90; angle += 5) {
            double cos = Math.cos(Math.toRadians(angle));
            double sin = Math.sin(Math.toRadians(angle));
            for (int[] box : CameraOutline.head()) {
                for (int corner = 0; corner < 4; corner++) {
                    double y = box[1 + (corner & 1) * 3] - 8;
                    double z = box[2 + (corner >> 1) * 3] - 8;
                    assertTrue(y * sin + z * cos + 8 <= 14 + 1e-9, java.util.Arrays.toString(box) + " at " + angle);
                }
            }
        }
    }

    /** At no angle does a face of the head lie on a face of the base that looks the same way: the two would flicker. */
    @Test
    void theCamerasHeadSharesNoPlaneWithItsBase() {
        for (int angle = -CameraAngle.MAX; angle <= CameraAngle.MAX; angle += CameraAngle.STEP) {
            for (int[] head : CameraOutline.head()) {
                for (int[] base : CameraOutline.base()) {
                    String pair = java.util.Arrays.toString(head) + " on " + java.util.Arrays.toString(base) + " at " + angle;
                    // The head turns about x, so its sides stay square to the base's at every angle.
                    if (head[0] == base[0] || head[3] == base[3]) {
                        assertFalse(sidesOverlap(head, base, angle), pair);
                    }
                    // Its other faces are only square to the base's at a quarter turn.
                    if (angle % 90 == 0 && Math.min(head[3], base[3]) > Math.max(head[0], base[0])) {
                        double[] turned = turnedSide(head, angle);
                        double[] still = turnedSide(base, 0);
                        for (int axis = 0; axis < 2; axis++) {
                            int other = 1 - axis;
                            boolean overlap = Math.min(turned[other + 2], still[other + 2])
                                    - Math.max(turned[other], still[other]) > 1e-6;
                            boolean shared = Math.abs(turned[axis] - still[axis]) < 1e-6
                                    || Math.abs(turned[axis + 2] - still[axis + 2]) < 1e-6;
                            assertFalse(overlap && shared, pair);
                        }
                    }
                }
            }
        }
    }

    /** Whether the side of {@code head}, turned about x, and the side of {@code base} cover a common area. */
    private static boolean sidesOverlap(int[] head, int[] base, int angle) {
        // Two rectangles are apart when they are apart along an axis of one of them.
        double[] headInBase = turnedSide(head, angle);
        double[] baseInHead = turnedSide(base, -angle);
        double[] still = turnedSide(base, 0);
        double[] own = turnedSide(head, 0);
        for (int axis = 0; axis < 2; axis++) {
            if (Math.min(headInBase[axis + 2], still[axis + 2]) - Math.max(headInBase[axis], still[axis]) <= 1e-6
                    || Math.min(baseInHead[axis + 2], own[axis + 2]) - Math.max(baseInHead[axis], own[axis]) <= 1e-6) {
                return false;
            }
        }
        return true;
    }

    /** {y1, z1, y2, z2} around a box's side turned about the block's centre, from that centre. */
    private static double[] turnedSide(int[] box, int angle) {
        double cos = Math.cos(Math.toRadians(angle));
        double sin = Math.sin(Math.toRadians(angle));
        double[] side = {99, 99, -99, -99};
        for (int corner = 0; corner < 4; corner++) {
            double y = box[1 + (corner & 1) * 3] - 8;
            double z = box[2 + (corner >> 1) * 3] - 8;
            double[] at = {y * cos - z * sin, y * sin + z * cos};
            for (int axis = 0; axis < 2; axis++) {
                side[axis] = Math.min(side[axis], at[axis]);
                side[axis + 2] = Math.max(side[axis + 2], at[axis]);
            }
        }
        return side;
    }

    /**
     * A stick pushed straight ahead dips into the switches behind it. Both keep their sides square to x all the way, so a
     * switch within reach and level with the side of a cap would flicker.
     */
    @Test
    @SuppressWarnings("unchecked")
    void noSwitchIsLevelWithTheSideOfAStick() throws IOException {
        for (TransmitterTier tier : TransmitterTier.values()) {
            List<Object> all = (List<Object>) asObject(readJson(ASSETS.resolve("models/item/" + tier.modelId() + "/full.json"))).get("elements");
            for (Object stick : all) {
                for (Object other : all) {
                    // The switches are the controls that lean.
                    if (((String) asObject(stick).get("name")).startsWith("stick_") && asObject(other).containsKey("rotation")
                            && farthestAhead(asObject(stick), tier) < leaningBack(asObject(other))) {
                        for (String side : List.of("from", "to")) {
                            assertTrue(Math.abs(at(asObject(stick), side, 0) - at(asObject(other), side, 0)) > 0.04,
                                    tier + ": " + asObject(stick).get("name") + " and " + asObject(other).get("name"));
                        }
                    }
                }
            }
        }
    }

    /** The lowest z a stick's cube reaches, tilted straight ahead about the base of its stem. */
    private static double farthestAhead(Map<String, Object> cube, TransmitterTier tier) {
        float[] pivot = tier.shape().sticks().getFirst().pivot();
        double tilt = Math.toRadians(com.radaeli.create_rc.transmitter.TransmitterRig.STICK_TILT_DEGREES);
        return pivot[2] + (at(cube, "from", 2) - pivot[2]) * Math.cos(tilt) - (at(cube, "to", 1) - pivot[1]) * Math.sin(tilt);
    }

    /** The highest z of a switch at rest, leaning towards the player. */
    private static double leaningBack(Map<String, Object> cube) {
        double lean = Math.toRadians(((Number) asObject(cube.get("rotation")).get("angle")).doubleValue());
        double middle = (at(cube, "from", 2) + at(cube, "to", 2)) / 2;
        return middle + (at(cube, "to", 2) - middle) * Math.cos(lean) + (at(cube, "to", 1) - at(cube, "from", 1)) * Math.sin(lean);
    }

    /** Swung open as the goggles go on, the strap passes over the sides of the optic without sharing a plane with them. */
    @Test
    @SuppressWarnings("unchecked")
    void theOpenStrapIsNotLevelWithTheOptic() throws IOException {
        List<Object> strap = (List<Object>) asObject(readJson(ASSETS.resolve("models/item/fpv_goggles_worn_strap.json"))).get("elements");
        List<Object> optic = (List<Object>) asObject(readJson(ASSETS.resolve("models/item/fpv_goggles_worn_optic.json"))).get("elements");
        for (Object band : strap) {
            for (Object part : optic) {
                for (String side : List.of("from", "to")) {
                    double wide = 8 + (at(asObject(band), side, 0) - 8) * com.radaeli.create_rc.fpv.goggles.GogglesPutOn.WIDER;
                    assertTrue(Math.abs(wide - at(asObject(part), side, 0)) > 0.035,
                            asObject(band).get("name") + " and " + asObject(part).get("name"));
                }
            }
        }
    }

    /** The value boxes lie on a part of the camera, instead of floating in front of it. */
    @Test
    void theCamerasValueBoxesTouchTheModel() {
        assertOnSurface(CameraOutline.fovBack(), CameraOutline.base());
        CameraOutline.fovHead().forEach(spot -> assertOnSurface(spot, CameraOutline.head()));
        CameraOutline.angleSpots().forEach(spot -> assertOnSurface(spot, CameraOutline.base()));
        assertEquals(List.of("WEST", "EAST"), CameraOutline.angleSpots().stream().map(CameraOutline.Spot::side).toList());
    }

    private static void assertOnSurface(CameraOutline.Spot spot, List<int[]> boxes) {
        double[] at = {spot.x(), spot.y(), spot.z()};
        int axis = switch (spot.side()) {
            case "WEST", "EAST" -> 0;
            case "DOWN", "UP" -> 1;
            default -> 2;
        };
        boolean positive = List.of("EAST", "UP", "SOUTH").contains(spot.side());
        assertTrue(boxes.stream().anyMatch(box -> {
            boolean on = box[axis + (positive ? 3 : 0)] == at[axis];
            for (int other = 0; other < 3; other++) {
                // The number's plate is about four pixels wide.
                on &= other == axis || box[other] <= at[other] - 2 && box[other + 3] >= at[other] + 2;
            }
            return on;
        }), spot + " is not on a surface of the camera");
    }

    private static java.util.Set<List<Double>> cameraBoxes(List<int[]> boxes) {
        return boxes(boxes.stream().map(b -> java.util.Arrays.stream(b).asDoubleStream().toArray()).toList());
    }

    /** The goggles: the parts FpvGogglesLayer draws, the link light on the strap's radio alone, the lenses lit only by the live texture. */
    @Test
    @SuppressWarnings("unchecked")
    void gogglesAreOneToOneAndFlickerFree() throws IOException {
        String id = "models/item/fpv_goggles_worn_";
        List<Object> all = new ArrayList<>();
        for (String part : List.of("strap", "optic", "lens")) {
            assertModel1to1(id + part + ".json", 64);
            if (!part.equals("optic")) assertOnlySwapsTexture(id + part + ".json", id + part + (part.equals("lens") ? "_live" : "_bound") + ".json");
            all.addAll((List<Object>) asObject(readJson(ASSETS.resolve(id + part + ".json"))).get("elements"));
        }
        assertTrue(all.size() <= 15, "cube budget (GUIA-VISUAL)");
        assertNoSharedPlanes(all);
        assertEquals(all, asObject(readJson(ASSETS.resolve(id + "full.json"))).get("elements"), "the held model is the worn one");
        assertOnlySwapsTexture(id + "full.json", id + "full_bound.json");
        assertEquals(List.of(4.0, 7.0, 2.0, 7.0, 9.0, 3.0), bounds(all, "lens_west"));
        assertEquals(List.of(9.0, 7.0, 2.0, 12.0, 9.0, 3.0), bounds(all, "lens_east"));
    }

    /** How far from the mast's axis the part's farthest corner is. */
    @SuppressWarnings("unchecked")
    private static double reach(String part) throws IOException {
        return ((List<Object>) asObject(readJson(ASSETS.resolve("models/block/rcu_antenna_" + part + ".json"))).get("elements"))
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

    /** The light of a held key is drawn over the model: each key must be where the model has it. */
    @Test
    @SuppressWarnings("unchecked")
    void keypadKeysAreWhereTheirLightIsDrawn() throws IOException {
        String id = TransmitterTier.ADVANCED.modelId();
        TransmitterShape.Keypad keypad = TransmitterTier.ADVANCED.shape().keypad();
        List<Object> cubes = (List<Object>) asObject(readJson(ASSETS.resolve(
                "models/item/" + id + "/" + keypad.keys() + ".json"))).get("elements");
        assertEquals(TransmitterShape.Keypad.ROWS * TransmitterShape.Keypad.COLUMNS, cubes.size());
        for (int key = 1; key <= cubes.size(); key++) {
            String name = "keypad_key_" + key;
            Map<String, Object> cube = cubes.stream().map(AssetsTest::asObject)
                    .filter(c -> name.equals(c.get("name"))).findFirst().orElseThrow();
            float[] middle = keypad.key(key);
            float half = keypad.keySize() / 2F;
            assertEquals(middle[0] - half, at(cube, "from", 0), 1e-4, name);
            assertEquals(middle[0] + half, at(cube, "to", 0), 1e-4, name);
            assertEquals(middle[1], at(cube, "from", 1), 1e-4, name + " faces down in the closed lid");
            assertEquals(middle[2] - half, at(cube, "from", 2), 1e-4, name);
            assertEquals(middle[2] + half, at(cube, "to", 2), 1e-4, name);
        }
        // Held keys are painted with the keys' own dark side (TransmitterControls.HELD).
        java.awt.image.BufferedImage bound = javax.imageio.ImageIO.read(
                ASSETS.resolve("textures/item/" + id + "_bound.png").toFile());
        assertEquals(0xFFFD0000, bound.getRGB(8, 4), "the connection light");
        assertEquals(0xFFA8997B, bound.getRGB(41, 21), "the shade of the held keys");
    }

    @Test
    void iconsAreSpritesAndShowTheirState() throws IOException {
        for (String id : List.of("copper_antenna", "incomplete_brass_antenna", "brass_antenna", "dish_antenna", "ender_antenna",
                "gps_module", "fpv_goggles_icon", "fpv_goggles_icon_bound")) {
            assertSprite(id);
        }
        assertEquals(List.of("create_rc:item/fpv_goggles_bound"), overrides("fpv_goggles"));
        assertStateReads("fpv_goggles_icon");
        // As the transmitters, a sprite in the inventory and the model in the hand.
        for (String suffix : List.of("", "_bound")) {
            Map<String, Object> item = asObject(readJson(ASSETS.resolve("models/item/fpv_goggles" + suffix + ".json")));
            assertEquals("create_rc:item/fpv_goggles_worn_full" + suffix, asObject(item.get("base")).get("parent"));
            assertEquals("create_rc:item/fpv_goggles_icon" + suffix,
                    asObject(asObject(item.get("perspectives")).get("gui")).get("parent"));
        }
    }

    /** Everything a model, a blockstate or an item names is in the mod, and nothing is left of the previews. */
    @Test
    void everyModelAndTextureNamedExists() throws IOException {
        List<String> missing = new ArrayList<>();
        try (var files = Files.walk(ASSETS)) {
            for (Path file : files.filter(Files::isRegularFile).toList()) {
                String name = ASSETS.relativize(file).toString().replace('\\', '/');
                assertTrue(!file.getFileName().toString().startsWith("new_"), name + " is a preview's");
                if (!name.endsWith(".json") || !name.startsWith("models/") && !name.startsWith("blockstates/")) {
                    continue;
                }
                String json = Files.readString(file);
                assertTrue(!json.contains("custom_model_data"), name + " still chooses a preview");
                var names = java.util.regex.Pattern.compile("(\"[^\"]+\")\\s*:\\s*\"create_rc:((?:item|block)/[^\"]+)\"").matcher(json);
                while (names.find()) {
                    boolean model = List.of("\"parent\"", "\"model\"").contains(names.group(1));
                    String path = model ? "models/" + names.group(2) + ".json" : "textures/" + names.group(2) + ".png";
                    if (!Files.isRegularFile(ASSETS.resolve(path))) {
                        missing.add(name + " names " + path);
                    }
                }
            }
        }
        assertEquals(List.of(), missing);
    }

    @SuppressWarnings("unchecked")
    private static List<Object> overrides(String item) throws IOException {
        List<Object> overrides = (List<Object>) asObject(readJson(ASSETS.resolve("models/item/" + item + ".json"))).get("overrides");
        return overrides.stream().map(o -> asObject(o).get("model")).toList();
    }

    /** A flat 16 x 16 item model of the same name as its texture. */
    private static void assertSprite(String name) throws IOException {
        assertPngSize("textures/item/" + name + ".png", 16, 16);
        assertEquals("create_rc:item/" + name, asObject(asObject(readJson(ASSETS.resolve("models/item/" + name + ".json")))
                .get("textures")).get("layer0"));
    }

    /** Being bound changes at least 8 pixels of the icon (GUIA-VISUAL, section 5). */
    private static void assertStateReads(String icon) throws IOException {
        BufferedImage off = assertPngSize("textures/item/" + icon + ".png", 16, 16);
        BufferedImage on = assertPngSize("textures/item/" + icon + "_bound.png", 16, 16);
        int changed = 0;
        for (int i = 0; i < 256; i++) {
            changed += off.getRGB(i % 16, i / 16) != on.getRGB(i % 16, i / 16) ? 1 : 0;
        }
        assertTrue(changed >= 8, icon + " changes only " + changed + " pixels");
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
    /** Words of the code that mean nothing to a player; the diagnostic commands may use them. */
    private static final Pattern INTERNAL_TERMS = Pattern.compile("sublevel|\\bsess(ion|ão|ões)|\\bstatic\\b|est[aá]tic|\\bpaired\\b"
            + "|paread|\\bbound\\b|revok|revog|\\binstallation|instalaç|allowlist|\\bindex", Pattern.CASE_INSENSITIVE);

    @Test
    void textsSpeakThePlayersLanguage() throws IOException {
        for (String language : List.of("en_us", "pt_br")) {
            asObject(readJson(ASSETS.resolve("lang/" + language + ".json"))).forEach((key, text) -> {
                if (!key.startsWith("command.create_rc.") || key.startsWith("command.create_rc.access.")) {
                    assertFalse(INTERNAL_TERMS.matcher(text.toString()).find(), language + " " + key + ": " + text);
                }
            });
        }
    }

    /** An item that tells how it is used says first what it is, which is always on its tooltip: short, and on its own. */
    @Test
    void describedItemsHaveAShortSummary() throws IOException {
        for (String language : List.of("en_us", "pt_br")) {
            var texts = asObject(readJson(ASSETS.resolve("lang/" + language + ".json")));
            var described = texts.keySet().stream().filter(key -> key.endsWith(".tooltip.condition1")).toList();
            assertEquals(12, described.size());
            for (String key : described) {
                Object summary = texts.get(key.replace("condition1", "summary"));
                assertTrue(summary != null, language + " " + key);
                assertTrue(summary.toString().length() <= 180, language + " " + summary);
            }
        }
    }

    /** A text of a screen nobody asks for is a leftover of a screen that changed; one asked for and missing shows its key. */
    @Test
    void screenTextsAreAllUsedAndAllThere() throws IOException {
        StringBuilder code = new StringBuilder();
        try (var files = Files.walk(Path.of("src/main/java"))) {
            for (Path file : files.filter(file -> file.toString().endsWith(".java")).toList()) {
                code.append(Files.readString(file));
            }
        }
        Set<String> named = new HashSet<>();
        var literals = Pattern.compile("\"((?:screen|gui|message|tooltip|hud|upgrade)\\.create_rc\\.[^\"]*)\"").matcher(code);
        while (literals.find()) {
            named.add(literals.group(1));
        }
        Set<String> parts = new HashSet<>();
        var words = Pattern.compile("\"([a-z_0-9.]+)\"").matcher(code);
        while (words.find()) {
            parts.add(words.group(1));
        }
        Set<String> texts = asObject(readJson(ASSETS.resolve("lang/en_us.json"))).keySet();
        for (String key : named) {
            assertTrue(key.endsWith(".") || key.endsWith("_") || texts.contains(key), "no text for " + key);
        }
        String transmitter = "gui.create_rc.transmitter.";
        for (String key : texts) {
            if (key.startsWith("screen.create_rc.")) {
                assertTrue(named.contains(key) || named.stream().anyMatch(each -> each.endsWith(".") && key.startsWith(each)),
                        "no screen uses " + key);
            } else if (key.startsWith(transmitter)) {
                // The configuration builds its keys from their last part, or from the setting and an enum's name.
                String part = key.substring(transmitter.length());
                String last = part.substring(part.lastIndexOf('.') + 1);
                String family = part.contains(".") ? part.substring(0, part.indexOf('.') + 1) : part;
                boolean built = named.stream().anyMatch(each -> each.endsWith(".") && !each.equals(transmitter)
                        && key.startsWith(each));
                assertTrue(built || named.contains(key) || parts.contains(part) || parts.contains(last) || parts.contains(family),
                        "no screen uses " + key);
            }
        }
    }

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
            // A cube may leave out faces another one always covers (GUIA-VISUAL, section 4).
            assertTrue(!faces.isEmpty() && faces.size() <= 6, "A cube without faces: " + el.get("name"));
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
