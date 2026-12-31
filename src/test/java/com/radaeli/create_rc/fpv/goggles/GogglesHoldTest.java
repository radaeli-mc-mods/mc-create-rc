package com.radaeli.create_rc.fpv.goggles;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.radaeli.create_rc.transmitter.TransmitterRig;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class GogglesHoldTest {
    private static final float EPSILON = 0.01F;
    private static final float[] ARM = {0F, 0F, TransmitterRig.HOLDING_ARM_X_ROT};
    private static final GogglesPutOn.Pose START = GogglesPutOn.sample(0F);

    private static float[] shoulder(boolean right) {
        return new float[]{right ? -5F : 5F, 2F, 0F};
    }

    /** The animation starts from the poses here, and the game draws the held item with the model's. */
    @Test
    void theModelsDisplayIsTheOneTheAnimationStartsFrom() throws IOException {
        for (String state : new String[]{"", "_bound"}) {
            JsonObject display = JsonParser.parseString(Files.readString(Path.of("src/main/resources/assets/create_rc/models/item",
                    "fpv_goggles_worn_full" + state + ".json"))).getAsJsonObject().getAsJsonObject("display");
            for (String hand : new String[]{"_righthand", "_lefthand"}) {
                assertSame(GogglesHold.THIRD_PERSON, display.getAsJsonObject("thirdperson" + hand));
                assertSame(GogglesHold.FIRST_PERSON, display.getAsJsonObject("firstperson" + hand));
            }
        }
    }

    private static void assertSame(GogglesHold.Display expected, JsonObject display) {
        assertArrayEquals(expected.rotation(), floats(display.getAsJsonArray("rotation")), 1.0E-4F);
        assertArrayEquals(expected.translation(), floats(display.getAsJsonArray("translation")), 1.0E-4F);
        assertEquals(expected.scale(), display.getAsJsonArray("scale").get(0).getAsFloat(), 1.0E-4F);
    }

    private static float[] floats(JsonArray array) {
        return new float[]{array.get(0).getAsFloat(), array.get(1).getAsFloat(), array.get(2).getAsFloat()};
    }

    @Test
    void theHandHoldsTheFrameInItsPalmAndTheyHangClearOfTheLeg() {
        for (boolean right : new boolean[]{true, false}) {
            Matrix4f held = GogglesHold.inHand(shoulder(right), ARM, right, 0F);
            float[] s = shoulder(right);
            Matrix4f toArm = new Matrix4f().translation(s[0], s[1], s[2]).rotateX(ARM[2]).invert();
            Vector3f grip = toArm.transformPosition(new Vector3f(GogglesHold.gripAt(held, START, right)));
            assertArrayEquals(new float[]{right ? -1F : 1F, 10F, 0F}, new float[]{grip.x, grip.y, grip.z}, EPSILON);
            for (float x = 3F; x <= 13F; x += 10F) {
                for (float y = 6F; y <= 10F; y += 4F) {
                    Vector3f lens = held.transformPosition(new Vector3f(x, y, 2F));
                    assertTrue(Math.abs(lens.x) > 4F, "through the leg: " + lens);
                    assertTrue(lens.y > 10F && lens.y < 24F, "by the hand and over the ground: " + lens);
                }
                Vector3f strap = held.transformPosition(new Vector3f(x, 8F, 13F));
                Vector3f frame = held.transformPosition(new Vector3f(x, 8F, 3F));
                assertTrue(strap.y > frame.y + 5F && strap.y < 24F, "the strap hangs under the frame: " + strap);
            }
        }
    }

    @Test
    void theyLeaveTheHandAndReachTheHeadWithoutAJump() {
        for (boolean right : new boolean[]{true, false}) {
            Matrix4f held = GogglesHold.inHand(shoulder(right), ARM, right, 0F);
            Matrix4f start = at(START, right);
            Matrix4f end = at(GogglesPutOn.sample(GogglesPutOn.LANDED_TICK), right);
            for (float[] point : new float[][]{{0F, 0F, 0F}, {13F, 10F, 2F}}) {
                assertEquals(0F, held.transformPosition(new Vector3f(point)).distance(start.transformPosition(new Vector3f(point))), EPSILON);
                Vector3f worn = end.transformPosition(new Vector3f(point));
                assertArrayEquals(new float[]{8F - point[0], 4F - point[1], point[2] - 8F}, new float[]{worn.x, worn.y, worn.z}, EPSILON);
            }
            float[] previous = null;
            for (float t = 0F; t <= GogglesPutOn.LANDED_TICK; t += 0.1F) {
                GogglesPutOn.Pose pose = GogglesPutOn.sample(t);
                Matrix4f placed = at(pose, right);
                float[] grip = GogglesHold.gripAt(placed, pose, right);
                if (previous != null) {
                    assertTrue(new Vector3f(grip).distance(new Vector3f(previous)) < 0.8F, "the hand jumps at " + t);
                }
                previous = grip;
            }
        }
    }

    /** The arm turns about its shoulder and does not stretch, so its hand stays on the frame only at its own reach. */
    @Test
    void theFrameStaysInTheHandAllTheWayUpInFrontOfTheBody() {
        for (boolean right : new boolean[]{true, false}) {
            for (float t = 0F; t <= GogglesPutOn.LANDED_TICK; t += 0.1F) {
                GogglesPutOn.Pose pose = GogglesPutOn.sample(t);
                Matrix4f placed = at(pose, right);
                float reach = new Vector3f(GogglesHold.gripAt(placed, pose, right)).distance(new Vector3f(shoulder(right)));
                assertTrue(reach > 9F && reach < 11F, "out of the hand at " + t + ": " + reach);
                Vector3f back = placed.transformPosition(new Vector3f(8F, 6F, 4F));
                assertTrue(back.z < -3.9F, "through the body at " + t + ": " + back);
            }
        }
    }

    @Test
    void inFirstPersonTheyLeaveTheHandAtTheirSizeAndPlace() {
        for (boolean right : new boolean[]{true, false}) {
            for (Matrix4f held : new Matrix4f[]{GogglesHold.viewInHand(right), GogglesHold.viewInPunchyHand(right)}) {
                Matrix4f start = GogglesHold.viewCarried(GogglesHold.viewOnHead(START), held, START, right);
                for (float[] point : new float[][]{{0F, 0F, 0F}, {13F, 10F, 2F}, {8F, 9F, 12.5F}}) {
                    assertEquals(0F, held.transformPosition(new Vector3f(point)).distance(start.transformPosition(new Vector3f(point))), 1.0E-4F);
                }
            }
        }
    }

    private static Matrix4f at(GogglesPutOn.Pose pose, boolean right) {
        return GogglesHold.carried(GogglesHold.onHead(new float[3], new float[3]),
                GogglesHold.inHand(shoulder(right), ARM, right, 0F), shoulder(right), pose, right);
    }
}
