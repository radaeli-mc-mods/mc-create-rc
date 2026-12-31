package com.radaeli.create_rc.integration.punchy;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.radaeli.create_rc.fpv.goggles.GogglesHold;
import com.radaeli.create_rc.transmitter.TransmitterRig;
import com.radaeli.create_rc.transmitter.TransmitterTier;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The poses Punchy! holds our items with, written by blockbench/punchy-held-poses.mjs. The transmitter's must be where
 * the first-person equip animation starts ({@link TransmitterRig#viewInPunchyHand}), or it would jump as it is put on.
 */
final class PunchyHeldPosesTest {
    /** Punchy!'s right arm at rest and the item on it, as measured (see the script). Column-major. */
    private static final Matrix4f ITEM = new Matrix4f(
            0.9826F, -0.1491F, -0.1111F, 0F, 0.0836F, -0.1793F, 0.9802F, 0F,
            -0.1660F, -0.9724F, -0.1637F, 0F, 0.6875F, -0.7188F, -0.4436F, 1F)
            .mul(new Matrix4f(1F, 0F, 0F, 0F, 0F, 0F, -1F, 0F, 0F, 1F, 0F, 0F, 0.0225F, -0.645F, -0.095F, 1F));

    @Test
    void theHeldTransmitterIsWhereEquippingBegins() throws IOException {
        JsonObject items = json("/assets/punchy/compat/create_rc.json").getAsJsonObject("itemSpecific");
        for (TransmitterTier tier : TransmitterTier.values()) {
            String id = tier.name().toLowerCase(Locale.ROOT) + "_controller";
            Matrix4f model = held(items.getAsJsonObject("create_rc:" + id), id + "/full");

            TransmitterRig.Placement start = TransmitterRig.viewInPunchyHand(tier.shape(), true);
            for (float[] point : new float[][]{{0F, 0F, 0F}, {16F, 6F, 12F}, {8F, 5F, 1F}}) {
                Vector3f held = model.transformPosition(new Vector3f(point).div(16F));
                float[] drawn = TransmitterRig.modelToSpace(start, point, TransmitterRig.VIEW_SCALE);
                assertEquals(0F, held.distance(new Vector3f(drawn)), 0.004F, id);
            }
        }
    }

    @Test
    void theHeldGogglesAreWherePuttingThemOnBegins() throws IOException {
        Matrix4f model = held(json("/assets/punchy/compat/create_rc.json").getAsJsonObject("itemSpecific")
                .getAsJsonObject("create_rc:fpv_goggles"), "fpv_goggles_worn_full");
        Matrix4f start = GogglesHold.viewInPunchyHand(true);
        for (float[] point : new float[][]{{0F, 0F, 0F}, {16F, 6F, 12F}, {8F, 9F, 12.5F}}) {
            Vector3f held = model.transformPosition(new Vector3f(point).div(16F));
            assertEquals(0F, held.distance(start.transformPosition(new Vector3f(point))), 0.004F);
        }
    }

    /** From an item model's cube to the camera, in Punchy!'s right hand. */
    private static Matrix4f held(JsonObject item, String modelFile) throws IOException {
        JsonObject pose = item.getAsJsonObject("transforms").getAsJsonObject("right");
        // The arm's own offY points down, and the item goes with the arm.
        float lift = item.has("armTransforms")
                ? -value(item.getAsJsonObject("armTransforms").getAsJsonObject("right"), "offY") : 0F;
        JsonObject display = json("/assets/create_rc/models/item/" + modelFile + ".json").getAsJsonObject("display")
                .getAsJsonObject("firstperson_righthand");
        Matrix4f model = new Matrix4f().translation(0F, lift, 0F).mul(ITEM).translate(0F, -0.11F, 0.13F);
        turn(model, value(pose, "rotX"), value(pose, "rotY"), value(pose, "rotZ"))
                .translate(0F, 0.11F, -0.13F)
                .translate(value(pose, "offX"), value(pose, "offY"), value(pose, "offZ"));
        JsonArray moved = display.getAsJsonArray("translation");
        JsonArray turned = display.getAsJsonArray("rotation");
        model.translate(at(moved, 0) / 16F, at(moved, 1) / 16F, at(moved, 2) / 16F);
        return turn(model, at(turned, 0), at(turned, 1), at(turned, 2)).scale(at(display.getAsJsonArray("scale"), 0))
                .translate(-0.5F, -0.5F, -0.5F);
    }

    @Test
    void theLeftHandMirrorsTheRight() throws IOException {
        JsonObject items = json("/assets/punchy/compat/create_rc.json").getAsJsonObject("itemSpecific");
        assertTrue(items.size() >= 5);
        for (String id : items.keySet()) {
            JsonObject sides = items.getAsJsonObject(id).getAsJsonObject("transforms");
            JsonObject right = sides.getAsJsonObject("right");
            JsonObject left = sides.getAsJsonObject("left");
            // Punchy! draws a pose without a scale at size 0.
            assertEquals(1F, value(right, "scale"), id);
            assertEquals(1F, value(left, "scale"), id);
            for (String key : List.of("offX", "rotY", "rotZ")) {
                assertEquals(-value(right, key), value(left, key), 1.0E-6F, id + " " + key);
            }
            for (String key : List.of("offY", "offZ", "rotX")) {
                assertEquals(value(right, key), value(left, key), 1.0E-6F, id + " " + key);
            }
        }
    }

    /** The poses are solved for the first-person display, so the same items must ask Punchy! for it. */
    @Test
    void thePosedItemsUseTheirFirstPersonDisplay() throws IOException {
        JsonObject rule = json("/assets/create_rc/punchy_rules/held.json").getAsJsonArray("display_context").get(0)
                .getAsJsonObject();
        assertEquals("firstperson", rule.get("as").getAsString());
        JsonObject posed = json("/assets/punchy/compat/create_rc.json").getAsJsonObject("itemSpecific");
        List<String> listed = rule.getAsJsonArray("items").asList().stream().map(item -> item.getAsString()).sorted().toList();
        assertEquals(posed.keySet().stream().sorted().toList(), listed);
    }

    private static Matrix4f turn(Matrix4f matrix, float x, float y, float z) {
        return matrix.rotateX((float) Math.toRadians(x)).rotateY((float) Math.toRadians(y))
                .rotateZ((float) Math.toRadians(z));
    }

    private static float value(JsonObject pose, String key) {
        return pose.get(key).getAsFloat();
    }

    private static float at(JsonArray array, int index) {
        return array.get(index).getAsFloat();
    }

    private static JsonObject json(String path) throws IOException {
        var stream = PunchyHeldPosesTest.class.getResourceAsStream(path);
        assertNotNull(stream, path);
        try (Reader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }
}
