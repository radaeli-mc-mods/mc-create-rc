package com.radaeli.create_rc.poc.review;

import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.platform.InputConstants;
import com.radaeli.create_rc.client.ItemTooltips;
import dev.ryanhcode.sable.api.SubLevelAssemblyHelper;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.companion.math.BoundingBox3i;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.entity.Entity;

import com.radaeli.create_rc.client.fpv.GogglesPoses;
import net.minecraft.world.InteractionHand;
import com.radaeli.create_rc.client.labels.LabelScreen;
import com.radaeli.create_rc.client.transmitter.TransmitterPoses;
import com.radaeli.create_rc.client.fpv.HudEditorScreen;
import com.radaeli.create_rc.client.rcu.RcuScreen;
import com.radaeli.create_rc.client.transmitter.config.TransmitterConfigScreen;
import com.radaeli.create_rc.fpv.FpvService;
import com.radaeli.create_rc.fpv.camera.FpvCameraBlockEntity;
import com.radaeli.create_rc.fpv.goggles.GogglesMotion;
import com.radaeli.create_rc.labels.LabelPayloads;
import com.radaeli.create_rc.labels.LinkLabelBehaviour;
import com.radaeli.create_rc.pairing.RcuBinding;
import com.radaeli.create_rc.rcu.AccessMode;
import com.radaeli.create_rc.permissions.RcuAccessPayloads;
import com.radaeli.create_rc.permissions.RcuAccessService;
import com.radaeli.create_rc.rcu.RcuEntry;
import com.radaeli.create_rc.rcu.RcuRegistry;
import com.radaeli.create_rc.rcu.RcuScreenLayout;
import com.radaeli.create_rc.rcu.RemoteControlUnitBlock;
import com.radaeli.create_rc.rcu.RemoteControlUnitBlockEntity;
import com.radaeli.create_rc.registry.ModContent;
import com.radaeli.create_rc.transmitter.TransmitterMotion;
import com.radaeli.create_rc.transmitter.TransmitterTier;
import com.radaeli.create_rc.transmitter.TransmitterItem;
import com.radaeli.create_rc.transmitter.bindings.FrequencyPair;
import com.radaeli.create_rc.transmitter.bindings.TransmitterBindings;
import com.radaeli.create_rc.transmitter.config.TransmitterConfigService;
import com.radaeli.create_rc.transmitter.control.ControlLayout;
import com.radaeli.create_rc.transmitter.control.KeyRef;
import com.radaeli.create_rc.transmitter.net.ConfigPayloads;
import com.radaeli.create_rc.transmitter.net.TransmitterPayloads;

import com.radaeli.ruilib.ui.Bounds;
import com.radaeli.ruilib.ui.QuickFillTarget;
import com.radaeli.ruilib.ui.Tabs;
import com.radaeli.ruilib.ui.UiComponent;
import com.radaeli.ruilib.ui.UiLayoutAudit;
import com.radaeli.ruilib.ui.UiView;
import com.simibubi.create.content.redstone.link.LinkBehaviour;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;

import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.Set;
import java.util.HashSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * Takes the in-game captures of the visual reviews (docs/PLANO-REMODELAGEM-VISUAL.md): opens a disposable flat world,
 * walks a list of steps at fixed ticks with a fixed camera and light, writes PNGs and quits. Started by
 * blockbench/tools/compare_in_game.py, or by {@code gradlew runVisualReview -Ppiece=<id>}:
 * a controller's id, {@code remote_control_unit}, {@code fpv_camera}, {@code fpv_goggles} and the others in
 * {@link #script}; {@code blocks} takes the bench of blocks.
 */
@EventBusSubscriber(modid = "create_rc_poc", value = Dist.CLIENT)
public final class VisualReview {
    private static final String PIECE = System.getProperty("create_rc.review.piece", "");
    private static final String RCU = "create_rc:remote_control_unit";
    private static final int Y = 150;
    private static final String MEDIA_KIT = "media_kit";
    private static final int TIMEOUT_TICKS = 3000;

    private record Step(int tick, Runnable client, Consumer<ServerPlayer> server) {
    }

    /** The walk waits before the step at this tick until the condition holds, for so many ticks at most. */
    private record Gate(int timeout, BooleanSupplier ready) {
    }

    private static final List<Step> STEPS = new ArrayList<>();
    private static final Map<Integer, Gate> GATES = new HashMap<>();
    private static int waited;
    private static int cursor;
    private static int wall;
    private static int t;
    private static boolean opened;

    private VisualReview() {
    }

    /* The script: each call happens at the cursor, and pause() moves it. */

    private static void pause(int ticks) {
        cursor += ticks;
    }

    private static void until(int timeout, BooleanSupplier ready) {
        pause(1);
        GATES.put(cursor, new Gate(timeout, ready));
    }

    private static void client(Runnable action) {
        STEPS.add(new Step(cursor, action, null));
    }

    private static void server(Consumer<ServerPlayer> action) {
        STEPS.add(new Step(cursor, null, action));
    }

    private static void shot(String name) {
        shot(name, 3);
    }

    private static void shot(String name, int ticks) {
        client(() -> {
            Minecraft mc = Minecraft.getInstance();
            Screenshot.grab(mc.gameDirectory, name + ".png", mc.getMainRenderTarget(), x -> { });
            System.out.println("REVIEW SHOT " + name);
        });
        pause(ticks);
    }

    private static void script() {
        pause(10);
        if (PIECE.equals(MEDIA_KIT)) {
            mediaKit();
            finish();
            return;
        }
        server(p -> {
            ServerLevel l = p.serverLevel();
            l.setDayTime(5000);
            l.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, l.getServer());
            l.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, l.getServer());
            for (int x = -4; x <= 24; x++) {
                for (int z = -10; z <= 14; z++) {
                    l.setBlock(new BlockPos(x, Y - 1, z), (z > 4 ? Blocks.SPRUCE_PLANKS : Blocks.SMOOTH_STONE).defaultBlockState(), 2);
                }
            }
        });
        if (PIECE.equals("blocks")) {
            blocks();
        } else if (PIECE.equals("transmitter_beacon")) {
            beacon();
        } else if (PIECE.equals("remote_control_unit")) {
            rcu();
        } else if (PIECE.equals("rcu_antennas")) {
            antennas();
        } else if (PIECE.equals("rcu_mounts")) {
            mounts();
        } else if (PIECE.equals("fpv_angles")) {
            fpvAngles();
        } else if (PIECE.equals("rcu_selection")) {
            selection();
        } else if (PIECE.equals("fpv_camera")) {
            fpvCamera();
        } else if (PIECE.equals("fpv_goggles_helmets")) {
            helmets();
        } else if (PIECE.equals("fpv_goggles")) {
            goggles();
        } else if (PIECE.equals("fpv_hud")) {
            fpvHud();
        } else if (PIECE.equals("tooltips")) {
            tooltips();
        } else if (PIECE.equals("label_gun")) {
            labelGun();
        } else if (PIECE.equals("icons")) {
            icons();
        } else if (PIECE.equals("screens")) {
            screens();
        } else if (PIECE.equals("transmitter_controls")) {
            controls();
        } else if (PIECE.equals("fpv_goggles_hand")) {
            gogglesHeld();
        } else if (PIECE.equals("transmitter_hand")) {
            handHeld();
        } else if (PIECE.equals("transmitter_keypad")) {
            keypad();
        } else if (PIECE.equals("rcu_gps")) {
            gps();
        } else {
            controller(PIECE);
            if (PIECE.equals("advanced_controller")) {
                keypad(); // its lid too, in the same game
            } else {
                antennaOnAnother(PIECE);
            }
        }
        finish();
    }

    private static void finish() {
        pause(10);
        client(() -> {
            System.out.println("REVIEW DONE");
            Minecraft.getInstance().stop();
        });
    }

    /**
     * The captures of the project page (docs/MEDIA_KIT.md), over real terrain: the RCU's screen, the T2's configuration
     * and the view from a vehicle's camera with the T2 in use.
     */
    private static void mediaKit() {
        BlockPos[] at = new BlockPos[1]; // the raft, found with the terrain
        server(p -> {
            fly(p);
            BlockPos meadow = p.serverLevel().findClosestBiome3d(biome -> biome.is(net.minecraft.world.level.biome.Biomes.CHERRY_GROVE),
                    new BlockPos(0, Y, 0), 6400, 32, 64).getFirst().east(75); // the grove, a river and a cave on its south
            at[0] = meadow.atY(p.serverLevel().getChunk(meadow).getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE,
                    meadow.getX(), meadow.getZ()) + 32);
            System.out.println("REVIEW AT " + at[0]);
            p.serverLevel().setDayTime(2500);
            p.serverLevel().getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, p.server);
            p.serverLevel().getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, p.server);
            BlockPos raft = at[0];
            // The raft rests on the south edge of a deck, so that its camera sees nothing but the land.
            BlockPos.betweenClosed(raft.offset(-3, -1, -7), raft.offset(3, -1, 1))
                    .forEach(pos -> p.serverLevel().setBlock(pos, Blocks.SPRUCE_PLANKS.defaultBlockState(), 2));
            look(p, raft.getX() + .5, raft.getY() + 1.62, raft.getZ() - 3, raft.getX() + .5, raft.getY() + 1.4, raft.getZ() + 1);
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
        });
        pause(200);
        server(p -> {
            still(p.serverLevel(), at[0], true, RCU, "brass_antenna", "gps_module");
        });
        pause(80);
        ControlLayout layout = ControlLayout.of(TransmitterTier.INTERMEDIATE);
        List<net.minecraft.world.item.Item> marks = List.of(Items.REDSTONE, Items.LEVER, Items.FEATHER, Items.TNT, Items.LANTERN,
                Items.OAK_BOAT, Items.IRON_DOOR, Items.BELL, Items.SPYGLASS, Items.COMPASS, Items.PISTON, Items.GOLD_INGOT);
        server(p -> {
            RcuEntry entry = RcuRegistry.indexOf(p.server).entries().stream().filter(each -> each.sublevelId() != null).findFirst().orElseThrow();
            RemoteControlUnitBlockEntity unit = RcuRegistry.unitAt(p.serverLevel(), new BlockPos(entry.location().x(),
                    entry.location().y(), entry.location().z()));
            unit.setOwner(p.getUUID());
            RcuRegistry.rename(p.server, unit, "Skyhook");
            // Turned down a little: more land than sky.
            ((FpvCameraBlockEntity) p.serverLevel().getBlockEntity(unit.getBlockPos().south())).setAngle(-10);
            TransmitterBindings bindings = TransmitterBindings.EMPTY;
            for (int i = 0; i < layout.slots().size(); i++) {
                bindings = bindings.withPair(layout, layout.slots().get(i), FrequencyPair.of(new ItemStack(marks.get(i % marks.size())),
                        new ItemStack(i < marks.size() ? Items.COPPER_INGOT : Items.IRON_INGOT)));
            }
            ItemStack goggles = item("create_rc:fpv_goggles");
            ItemStack transmitter = item("create_rc:intermediate_controller");
            for (ItemStack stack : List.of(goggles, transmitter)) {
                stack.set(ModContent.RCU_BINDING.get(), new RcuBinding(entry.id()));
            }
            TransmitterBindings.store(transmitter, bindings);
            p.setItemSlot(EquipmentSlot.HEAD, goggles);
            p.setItemSlot(EquipmentSlot.CHEST, transmitter);
            RcuAccessService.openScreen(p, p.serverLevel(), unit.getBlockPos());
        });
        prepare("en_us", new int[]{1920, 1080});
        pause(30);
        client(() -> pointAt(-20, -20));
        pause(4);
        shot("rcu_screen");
        server(ServerPlayer::closeContainer);
        pause(5);
        server(TransmitterConfigService::openWorn);
        pause(20);
        config(screen -> screen.openTab(1));
        pause(20);
        shot("transmitter_screen");
        client(() -> Minecraft.getInstance().setScreen(null));
        int[] before = new int[1];
        client(() -> {
            before[0] = Minecraft.getInstance().options.renderDistance().get();
            renderDistance(MEDIA_KIT_DISTANCE);
        });
        pause(20);
        until(12000, VisualReview::landSettled);
        press(InputConstants.KEY_Y);
        pause(80);
        press(InputConstants.KEY_U);
        pause(140);
        until(1200, VisualReview::landSettled);
        client(() -> hold(true, InputConstants.KEY_W, InputConstants.KEY_D));
        pause(10);
        shot("fpv_hud");
        client(() -> {
            hold(false, InputConstants.KEY_W, InputConstants.KEY_D);
            renderDistance(before[0]);
        });
    }

    /** How far the view of the project page reaches, in chunks: with less the land ends in the middle of the picture. */
    private static final int MEDIA_KIT_DISTANCE = 32;
    private static int settled;

    /** Sets the render distance, which the integrated server follows, without saving the options of the other reviews. */
    private static void renderDistance(int chunks) {
        Minecraft mc = Minecraft.getInstance();
        mc.options.renderDistance().set(chunks);
        mc.options.broadcastOptions();
    }

    /** Whether every chunk in view has arrived and every section in it is drawn, and has been for two seconds. */
    private static boolean landSettled() {
        Minecraft mc = Minecraft.getInstance();
        int radius = mc.options.getEffectiveRenderDistance();
        net.minecraft.world.level.ChunkPos centre = mc.player.chunkPosition();
        int missing = 0;
        for (int x = centre.x - radius; x <= centre.x + radius; x++) {
            for (int z = centre.z - radius; z <= centre.z + radius; z++) {
                if (net.minecraft.server.level.ChunkTrackingView.isInViewDistance(centre.x, centre.z, radius, x, z)
                        && !mc.level.getChunkSource().hasChunk(x, z)) {
                    missing++;
                }
            }
        }
        boolean drawn = mc.levelRenderer.hasRenderedAllSections();
        settled = missing == 0 && drawn ? settled + 1 : 0;
        if (waited % 200 == 0) {
            System.out.println("REVIEW LAND " + missing + " chunks to come, sections " + (drawn ? "drawn" : "to draw"));
        }
        return settled >= 40;
    }

    /** The inventory: every item, then the ones that bind bound to an RCU beside Create's items; the same on the hotbar. */
    private static void icons() {
        List<String> ids = List.of("basic_controller", "intermediate_controller", "advanced_controller", "fpv_goggles",
                "copper_antenna", "incomplete_brass_antenna", "brass_antenna", "dish_antenna", "ender_antenna");
        List<String> others = List.of("create_rc:gps_module", "create:linked_controller", "create:goggles",
                "create_rc:label_gun", "create:potato_cannon");
        server(p -> {
            p.setGameMode(GameType.SURVIVAL);
            look(p, 7.5, Y + 1.62, -5.5, 7.5, Y + 1.62, -15);
            for (int i = 0; i < ids.size(); i++) {
                p.getInventory().setItem(9 + i, item("create_rc:" + ids.get(i)));
                ItemStack bound = i < 4 ? item("create_rc:" + ids.get(i)) : item(others.get(i - 4));
                if (i < 4) {
                    bound.set(ModContent.RCU_BINDING.get(), new RcuBinding(new UUID(1, 2)));
                }
                p.getInventory().setItem(18 + i, bound);
                p.getInventory().setItem(i, i < 4 ? bound.copy() : item("create_rc:" + ids.get(i)));
            }
        });
        camera(CameraType.FIRST_PERSON);
        pause(40);
        shot("barra");
        client(() -> Minecraft.getInstance().setScreen(new InventoryScreen(Minecraft.getInstance().player)));
        pause(15);
        shot("inventario");
        client(() -> Minecraft.getInstance().setScreen(null));
    }

    private static void controller(String id) {
        client(() -> Minecraft.getInstance().options.hideGui = true);
        server(p -> {
            // Side by side on a wall: the controller and Create's Linked Controller.
            ItemStack[] stacks = {item("create_rc:" + id), item("create:linked_controller")};
            for (int i = 0; i < stacks.length; i++) {
                BlockPos wall = new BlockPos(8 - i, Y + 1, 0);
                p.serverLevel().setBlock(wall, Blocks.SMOOTH_STONE.defaultBlockState(), 2);
                ItemFrame frame = new ItemFrame(p.serverLevel(), wall.north(), Direction.NORTH);
                frame.setItem(stacks[i], false);
                frame.setInvisible(true);
                p.serverLevel().addFreshEntity(frame);
            }
            spectate(p);
            look(p, 7.5, Y + 1.9, -1.9, 7.5, Y + 1.45, 0);
        });
        pause(45);
        shot("lado-a-lado");
        client(() -> Minecraft.getInstance().options.hideGui = false);
        ItemStack stack = item("create_rc:" + id);
        server(p -> {
            p.setGameMode(GameType.CREATIVE);
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
            p.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
            p.getInventory().setItem(p.getInventory().selected, stack.copy());
            look(p, 7.5, Y + 1.62, -5.5, 7.5, Y + 1.62, -15);
        });
        camera(CameraType.FIRST_PERSON);
        pause(20);
        shot("mao");
        camera(CameraType.THIRD_PERSON_FRONT);
        pause(10);
        shot("mao-frente");
        camera(CameraType.THIRD_PERSON_BACK);
        pause(5);
        shot("mao-costas");
        server(p -> {
            p.getInventory().setItem(p.getInventory().selected, ItemStack.EMPTY);
            p.setItemSlot(EquipmentSlot.CHEST, stack.copy());
        });
        camera(CameraType.THIRD_PERSON_FRONT);
        pause(30);
        shot("vestido");
        press(InputConstants.KEY_U);
        pause(12);
        shot("abrindo");
        pause(30);
        shot("em-uso");
        camera(CameraType.FIRST_PERSON);
        pause(12);
        shot("primeira-pessoa");
        // Lowered and raised again as its player sees it, every other tick.
        press(InputConstants.KEY_U);
        frames("1p-fechando", TransmitterMotion.DEACTIVATE);
        pause(20);
        press(InputConstants.KEY_U);
        frames("1p-abrindo", TransmitterMotion.ACTIVATE);
        pause(20);
        // The light tells the connection: off so far, on once the transmitter is bound to an RCU.
        server(p -> {
            ItemStack bound = stack.copy();
            bound.set(ModContent.RCU_BINDING.get(), new RcuBinding(new UUID(1, 2)));
            p.setItemSlot(EquipmentSlot.CHEST, bound);
        });
        pause(12);
        shot("vinculado");
        press(InputConstants.KEY_U);
        pause(35);
    }

    /** The window sizes a screen must work in, at GUI scale 3: 320x240, the smallest there is, 427x240 and 480x270. */
    /** REVIEW_QUICK=1 keeps to one language and one size, to look at a change before the whole round. */
    private static final boolean QUICK = System.getenv("REVIEW_QUICK") != null;
    private static final int[][] WINDOWS = QUICK ? new int[][]{{960, 720}}
            : new int[][]{{960, 720}, {1281, 720}, {1440, 810}};
    private static final Map<String, Boolean> SWAPPED = new ConcurrentHashMap<>();
    private static final List<String> LANGUAGES = QUICK ? List.of("pt_br") : List.of("en_us", "pt_br");
    private static final String LONG_NAME = "SixteenLetterMan";

    /** Every screen of the mod, in each size and language, checked for hidden controls and cut texts. */
    private static void screens() {
        BlockPos unit = new BlockPos(0, Y, 0);
        BlockPos raft = new BlockPos(15, Y + 3, -7);
        server(p -> {
            fly(p);
            look(p, .5, Y + 1.6, -1.6, .5, Y + 1, .5);
            put(p.serverLevel(), 0, 0, state(RCU));
            raft(p.serverLevel(), raft, true, RCU, "brass_antenna", "gps_module");
            p.getInventory().clearContent();
            ItemStack[] kit = {item("create:linked_controller"), item("create_rc:basic_controller"),
                    item("create_rc:copper_antenna"), new ItemStack(Items.REDSTONE, 12), new ItemStack(Items.ENDER_PEARL, 3)};
            for (int i = 0; i < kit.length; i++) {
                p.getInventory().setItem(9 + i, kit[i]);
            }
        });
        pause(10);
        server(p -> {
            install(p.serverLevel(), 0, "ender_antenna");
            links(p.serverLevel());
            ((RemoteControlUnitBlockEntity) p.serverLevel().getBlockEntity(unit)).setOwner(p.getUUID());
        });
        pause(80);
        server(p -> tuneLinks(p.serverLevel()));
        pause(10);
        for (String language : LANGUAGES) {
            for (int[] window : WINDOWS) {
                String name = prepare(language, window);
                rcuScreen(name, unit);
                for (String label : List.of("", "WWWWWWWWWWWWWWWWWWWWWWWW")) {
                    client(() -> LabelScreen.open(new LabelPayloads.Offer(unit, FrequencyPair.of(new ItemStack(Items.REDSTONE),
                            label.isEmpty() ? ItemStack.EMPTY : new ItemStack(Items.LIGHT_BLUE_STAINED_GLASS_PANE)), label)));
                    pause(3);
                    audited(name + (label.isEmpty() ? "-etiqueta" : "-etiqueta-longa"));
                }
                client(() -> Minecraft.getInstance().setScreen(null));
                for (TransmitterTier tier : TransmitterTier.values()) {
                    transmitterScreens(name + "-t" + (tier.ordinal() + 1), tier);
                }
            }
        }
        // The HUD editor needs a view: the camera of a vehicle, which other screens would close.
        server(p -> {
            RcuEntry entry = RcuRegistry.indexOf(p.server).entries().stream().filter(each -> each.sublevelId() != null).findFirst().orElseThrow();
            System.out.println("REVIEW FPV " + FpvService.start(p.server, p, entry.id(), 0, true));
        });
        pause(100);
        for (String language : LANGUAGES) {
            for (int[] window : WINDOWS) {
                String name = prepare(language, window);
                client(() -> Minecraft.getInstance().setScreen(new HudEditorScreen()));
                pause(5);
                audited(name + "-hud");
                client(() -> Minecraft.getInstance().setScreen(null));
            }
        }
        client(() -> Minecraft.getInstance().getLanguageManager().setSelected("en_us"));
    }

    private static String prepare(String language, int[] window) {
        client(() -> {
            Minecraft mc = Minecraft.getInstance();
            mc.getWindow().setWindowed(window[0], window[1]);
            if (!mc.getLanguageManager().getSelected().equals(language)) {
                mc.getLanguageManager().setSelected(language);
                mc.getLanguageManager().onResourceManagerReload(mc.getResourceManager());
            }
        });
        pause(8);
        return language + "-" + window[0] / 3 + "x" + window[1] / 3;
    }

    /** A capture, after the layout of what it shows is checked; compare_in_game.py fails on what this reports. */
    private static void audited(String name) {
        client(() -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.screen instanceof UiView view) {
                UiLayoutAudit.audit(view, mc.font, mc.screen.width, mc.screen.height)
                        .forEach(problem -> System.out.println("REVIEW AUDIT " + name + ": " + problem));
            } else {
                System.out.println("REVIEW AUDIT " + name + ": the screen is not open, but " + mc.screen);
            }
        });
        shot(name);
    }

    /** The RCU's screen as its owner sees it, shared with players, and as a visitor sees it. */
    private static void rcuScreen(String name, BlockPos unit) {
        server(p -> RcuAccessService.openScreen(p, p.serverLevel(), unit));
        pause(8);
        audited(name + "-rcu");
        client(() -> pointAt(RcuScreenLayout.UPGRADE_X + 8, RcuScreenLayout.upgradeY(0) + 8));
        pause(2);
        shot(name + "-rcu-antena");
        client(() -> pointAt(-20, -20));
        // Renamed on its title twice in a row, by Enter and by a click elsewhere, then left without a name.
        named(name, unit, "Falcon", true, true);
        named(name, unit, "Skyhook", false, false);
        named(name, unit, "", true, false);
        client(() -> shown(AccessMode.SHARED, true));
        pause(2);
        audited(name + "-rcu-jogadores");
        client(() -> shown(AccessMode.SHARED, false));
        pause(2);
        audited(name + "-rcu-visitante");
        server(ServerPlayer::closeContainer);
        pause(3);
    }

    private static void named(String shot, BlockPos unit, String typed, boolean enter, boolean captured) {
        client(() -> clickAt(RcuScreenLayout.WIDTH / 4, 8));
        pause(2);
        client(() -> {
            var screen = Minecraft.getInstance().screen;
            screen.keyPressed(InputConstants.KEY_DELETE, 0, 0);
            typed.chars().forEach(letter -> screen.charTyped((char) letter, 0));
        });
        pause(2);
        if (captured) {
            shot(shot + "-rcu-nome");
        }
        client(() -> {
            if (enter) {
                Minecraft.getInstance().screen.keyPressed(InputConstants.KEY_RETURN, 0, 0);
            } else {
                clickAt(RcuScreenLayout.WIDTH / 2, RcuScreenLayout.HEIGHT - 2);
            }
        });
        pause(6);
        if (captured) {
            shot(shot + "-rcu-com-nome");
        }
        server(p -> {
            String now = RcuRegistry.unitAt(p.serverLevel(), unit).unitName();
            System.out.println("REVIEW " + (now.equals(typed) ? "NAME OK" : "AUDIT the name is '" + now + "', not") + " '" + typed + "'");
        });
        pause(2);
    }

    private static void clickAt(int x, int y) {
        if (Minecraft.getInstance().screen instanceof AbstractContainerScreen<?> screen) {
            screen.mouseClicked(screen.getGuiLeft() + x, screen.getGuiTop() + y, 0);
            screen.mouseReleased(screen.getGuiLeft() + x, screen.getGuiTop() + y, 0);
        }
    }

    private static void shown(AccessMode mode, boolean canEdit) {
        if (Minecraft.getInstance().screen instanceof RcuScreen screen) {
            RcuAccessPayloads.Snapshot now = screen.getMenu().snapshot();
            List<RcuAccessPayloads.AllowedPlayer> players = new ArrayList<>();
            for (int i = 0; i < 14; i++) {
                players.add(new RcuAccessPayloads.AllowedPlayer(new UUID(9, i), i == 0 ? LONG_NAME : "Player" + i, i == 1));
            }
            screen.update(new RcuAccessPayloads.Snapshot(now.rcuId(), "Skyhook Falcon Mk. IV-B", LONG_NAME, true, 1, 2, mode.ordinal(), canEdit,
                    players, now.upgrades(), true, "", "", false));
        }
    }

    /** The configuration tab by tab, its dialogs, and the choice of a control for a link. */
    private static void transmitterScreens(String name, TransmitterTier tier) {
        ControlLayout layout = ControlLayout.of(tier);
        TransmitterBindings bindings = TransmitterBindings.EMPTY;
        FrequencyPair pair = FrequencyPair.of(new ItemStack(Items.REDSTONE), new ItemStack(Items.ENDER_PEARL));
        for (int i = 0; i < layout.slots().size(); i += 2) {
            bindings = bindings.withPair(layout, layout.slots().get(i), pair);
        }
        TransmitterBindings set = bindings;
        server(p -> {
            ItemStack worn = item("create_rc:" + tier.modelId());
            worn.set(ModContent.RCU_BINDING.get(), new RcuBinding(new UUID(1, 2)));
            TransmitterBindings.store(worn, set);
            p.setItemSlot(EquipmentSlot.CHEST, worn);
            TransmitterConfigService.openWorn(p);
        });
        pause(8);
        int tabs = tier.ordinal() + 2 + (tier == TransmitterTier.BASIC ? 0 : 1);
        for (int i = 0; i < tabs; i++) {
            int tab = i;
            config(screen -> screen.openTab(tab));
            pause(2);
            audited(name + "-aba" + i);
        }
        swaps(name, layout, set);
        if (name.startsWith(LANGUAGES.get(0))) {
            swapsOverATab(name, layout, set, tier == TransmitterTier.ADVANCED ? 2 : 1);
            quickFills(name, layout);
        }
        picks(name, layout);
        config(TransmitterConfigScreen::openCopy);
        pause(6);
        audited(name + "-copiar");
        config(screen -> screen.importReport(new ConfigPayloads.ImportReport(0, 0, 6, List.of(
                new ConfigPayloads.LeftOut("typewriter", KeyRef.key(InputConstants.KEY_SPACE), pair),
                new ConfigPayloads.LeftOut("tweaked.axis.2", KeyRef.NONE, pair),
                new ConfigPayloads.LeftOut("linked.4", KeyRef.NONE, pair)))));
        pause(6);
        audited(name + "-sobrou");
        server(p -> PacketDistributor.sendToPlayer(p, new ConfigPayloads.LearnOffer(p.blockPosition(), true, tier.ordinal(),
                pair, set)));
        client(() -> Minecraft.getInstance().setScreen(null));
        pause(6);
        audited(name + "-vincular");
        client(() -> Minecraft.getInstance().setScreen(null));
        pause(2);
    }

    private static final String[] LABELS = {"Landing gear", "Afterburner", "", "WWWWWWWWWWWWWWWWWWWWWWWW", "", "Cargo doors", "", "Brakes"};

    /** Links around the player, some of them with a label, for the list of signals to pick from; tuned a moment later. */
    private static void links(ServerLevel l) {
        for (int i = 0; i < LABELS.length; i++) {
            l.setBlock(new BlockPos(-3 + i, Y - 1, 3), (i % 4 == 2 ? Blocks.OAK_PLANKS : Blocks.POLISHED_DEEPSLATE).defaultBlockState(), Block.UPDATE_ALL);
            l.setBlock(new BlockPos(-3 + i, Y, 3), state("create:redstone_link", "facing=up"), Block.UPDATE_ALL);
        }
    }

    private static void tuneLinks(ServerLevel l) {
        for (int i = 0; i < LABELS.length; i++) {
            BlockPos pos = new BlockPos(-3 + i, Y, 3);
            LinkBehaviour link = BlockEntityBehaviour.get(l, pos, LinkBehaviour.TYPE);
            link.setFrequency(true, new ItemStack(i % 2 == 0 ? Items.REDSTONE : Items.LIGHT_BLUE_STAINED_GLASS_PANE));
            link.setFrequency(false, new ItemStack(BuiltInRegistries.ITEM.byId(30 + 7 * i)));
            BlockEntityBehaviour.get(l, pos, LinkLabelBehaviour.TYPE).setLabel(LABELS[i]);
        }
    }

    /** "Pick signal" asked of the server for the first control. */
    private static void picks(String name, ControlLayout layout) {
        ControlLayout.Slot slot = layout.slots().get(0);
        config(screen -> {
            Object editor = field(TransmitterConfigScreen.class, "editor", screen);
            reflect(editor.getClass(), "pickSignal", editor, slot);
        });
        pause(8);
        audited(name + "-escolher");
        client(() -> ((UiView) Minecraft.getInstance().screen).closeModal());
        pause(3);
    }

    /** The Label Gun in the hand, its dialog opened by a real use, and what goggles show about a labelled link. */
    private static void labelGun() {
        BlockPos link = new BlockPos(7, Y + 1, -8);
        server(p -> {
            p.setGameMode(GameType.CREATIVE);
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
            p.getInventory().setItem(p.getInventory().selected, item("create_rc:label_gun"));
            ServerLevel l = p.serverLevel();
            l.setBlock(link.below(), Blocks.SPRUCE_PLANKS.defaultBlockState(), 3);
            l.setBlock(link, state("create:redstone_link", "facing=up"), 3);
            look(p, 7.5, Y + 1.62, -5.5, 7.5, Y + 1.62, -15);
        });
        camera(CameraType.FIRST_PERSON);
        pause(40);
        server(p -> {
            // Once the link has read its own data, which would clear a signal set before.
            LinkBehaviour behaviour = BlockEntityBehaviour.get(p.serverLevel(), link, LinkBehaviour.TYPE);
            behaviour.setFrequency(true, new ItemStack(Items.REDSTONE));
            behaviour.setFrequency(false, new ItemStack(Items.ENDER_PEARL));
        });
        shot("mao");
        camera(CameraType.THIRD_PERSON_FRONT);
        pause(10);
        shot("mao-frente");
        camera(CameraType.THIRD_PERSON_BACK);
        pause(5);
        shot("mao-costas");
        server(p -> {
            p.getInventory().offhand.set(0, item("create_rc:label_gun"));
            look(p, 7.5, Y + 1.62, -5.5, 7.5, Y + 1.1, -7.5);
        });
        camera(CameraType.FIRST_PERSON);
        pause(10);
        shot("duas-maos");
        server(p -> p.getInventory().offhand.set(0, ItemStack.EMPTY));
        pause(5);
        client(() -> KeyMapping.click(InputConstants.Type.MOUSE.getOrCreate(1)));
        pause(10);
        audited("dialogo-vazio");
        client(() -> "Hangar doors".chars().forEach(c -> Minecraft.getInstance().screen.charTyped((char) c, 0)));
        pause(3);
        audited("dialogo-escrito");
        client(() -> Minecraft.getInstance().screen.keyPressed(InputConstants.KEY_RETURN, 0, 0));
        pause(10);
        client(() -> {
            if (Minecraft.getInstance().screen != null) {
                System.out.println("REVIEW AUDIT Enter did not close the label's dialog");
            }
        });
        server(p -> {
            String label = LinkLabelBehaviour.labelOf(p.serverLevel().getBlockEntity(link));
            if (!label.equals("Hangar doors")) {
                System.out.println("REVIEW AUDIT the label written is: " + label);
            }
            p.setItemSlot(EquipmentSlot.HEAD, item("create_rc:fpv_goggles"));
        });
        pause(30);
        shot("oculos-fpv");
        server(p -> p.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY));
        pause(20);
        shot("sem-oculos");
        server(p -> p.getInventory().setItem(p.getInventory().selected, item("create_rc:basic_controller")));
        pause(30);
        client(() -> KeyMapping.click(InputConstants.Type.MOUSE.getOrCreate(1)));
        pause(10);
        audited("vincular");
        client(() -> Minecraft.getInstance().setScreen(null));
        gunFromAllSides();
    }

    /** The Label Gun by itself: turned around at four times its size, in an item frame, on the ground and in a hand seen from the side. */
    private static void gunFromAllSides() {
        server(p -> {
            ServerLevel l = p.serverLevel();
            p.getInventory().setItem(p.getInventory().selected, ItemStack.EMPTY);
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
            String[] turns = {"0f,0f,0f,1f", "0f,0.3827f,0f,0.9239f", "0f,0.7071f,0f,0.7071f", "0f,1f,0f,0f", "0f,-0.7071f,0f,0.7071f", "0.7071f,0f,0f,0.7071f"};
            for (int i = 0; i < turns.length; i++) {
                l.getServer().getCommands().performPrefixedCommand(l.getServer().createCommandSourceStack().withLevel(l).withSuppressedOutput(),
                        "summon minecraft:item_display " + (20 + 3.2 * (i % 3)) + " " + (Y + 4.9 - 2.9 * (i / 3)) + " -20.0 {item:{id:\"create_rc:label_gun\",count:1},"
                                + "brightness:{sky:15,block:15},transformation:{left_rotation:[" + turns[i] + "],right_rotation:[0f,0f,0f,1f],translation:[0f,0f,0f],scale:[3f,3f,3f]}}");
            }
            BlockPos wall = new BlockPos(1, Y + 1, -7);
            l.setBlock(wall, Blocks.SPRUCE_PLANKS.defaultBlockState(), 3);
            ItemFrame frame = new ItemFrame(l, wall.north(), Direction.NORTH);
            frame.setItem(item("create_rc:label_gun"), false);
            l.addFreshEntity(frame);
            var dropped = new net.minecraft.world.entity.item.ItemEntity(l, 0.3, Y + 0.1, -7.6, item("create_rc:label_gun"), 0, 0, 0);
            dropped.setNeverPickUp();
            l.addFreshEntity(dropped);
            var stand = new net.minecraft.world.entity.decoration.ArmorStand(l, -1.2, Y, -7.4);
            stand.setYRot(90);
            stand.setShowArms(true);
            stand.setRightArmPose(new net.minecraft.core.Rotations(-18, 0, 0));
            stand.setItemSlot(EquipmentSlot.MAINHAND, item("create_rc:label_gun"));
            l.addFreshEntity(stand);
            look(p, 23.2, Y + 3.4, -13.5, 23.2, Y + 3.4, -20);
        });
        pause(20);
        shot("todos-os-lados");
        server(p -> look(p, 0.1, Y + 1.7, -9.9, 0.1, Y + 0.9, -7));
        pause(20);
        shot("moldura-chao-e-perfil");
    }

    /** Drags the first button's signal, by its name, onto the second one, and back; the worn transmitter must follow. */
    private static void swaps(String name, ControlLayout layout, TransmitterBindings before) {
        config(screen -> screen.openTab(0));
        pause(2);
        for (int turn = 0; turn < 2; turn++) {
            int from = turn;
            config(screen -> {
                List<Bounds> rows = new ArrayList<>();
                screen.root().visitComponents(found -> {
                    if (found.getClass().getSimpleName().equals("SignalRow") && found.bounds().width() > 0) {
                        rows.add(found.bounds());
                    }
                });
                Bounds taken = rows.get(from);
                Bounds given = rows.get(1 - from);
                double x = taken.x() + 14;
                double y = taken.centerY();
                double dy = given.centerY() - y;
                screen.mouseClicked(x, y, 0);
                screen.mouseDragged(x, y + dy / 2, 0, 0, dy / 2);
                screen.mouseDragged(x, y + dy, 0, 0, dy / 2);
                screen.mouseReleased(x, y + dy, 0);
            });
            pause(6);
            server(p -> {
                TransmitterBindings now = TransmitterBindings.of(p.getItemBySlot(EquipmentSlot.CHEST));
                ControlLayout.Slot first = layout.slots().get(0);
                ControlLayout.Slot second = layout.slots().get(1);
                FrequencyPair signal = before.pair(layout, first);
                boolean right = now.pair(layout, from == 0 ? first : second).isEmpty()
                        && now.pair(layout, from == 0 ? second : first).equals(signal);
                SWAPPED.put(name + from, right);
                right &= from == 0 || SWAPPED.get(name + 0);
                System.out.println((right ? "REVIEW SWAP OK " : "REVIEW AUDIT the drag did not swap: ") + name + " " + from);
            });
        }
    }

    /** The cells of the open tab, {@code SignalRow}s or {@code DirectionCell}s. */
    private static List<UiComponent> cells(TransmitterConfigScreen screen, String type) {
        List<UiComponent> cells = new ArrayList<>();
        screen.root().visitComponents(found -> {
            if (found.getClass().getSimpleName().equals(type) && found.bounds().width() > 0) {
                cells.add(found);
            }
        });
        return cells;
    }

    /** Drags the first button's signal over the tab of a stick, which opens, and drops it on one of its directions. */
    private static void swapsOverATab(String name, ControlLayout layout, TransmitterBindings before, int tab) {
        ControlLayout.Slot[] given = new ControlLayout.Slot[1];
        config(screen -> screen.openTab(0));
        pause(2);
        config(screen -> {
            Bounds row = cells(screen, "SignalRow").get(0).bounds();
            screen.root().visitComponents(found -> {
                if (found instanceof Tabs tabs) {
                    int y = tabs.bounds().y() + 5;
                    int x = tabs.bounds().x();
                    while (x < tabs.bounds().right() && !Integer.valueOf(tab).equals(reflect(Tabs.class, "tabAt", tabs, (double) x, (double) y))) {
                        x++;
                    }
                    screen.mouseClicked(row.x() + 14, row.centerY(), 0);
                    screen.mouseDragged(x + 6, y, 0, 0, 0);
                    pointer(x + 6, y);
                }
            });
        });
        pause(14);
        config(screen -> {
            List<UiComponent> directions = cells(screen, "DirectionCell");
            if (directions.size() < 2) {
                System.out.println("REVIEW AUDIT the tab did not open under the drag: " + name);
                return;
            }
            UiComponent target = directions.get(1);
            given[0] = (ControlLayout.Slot) field(target.getClass().getSuperclass(), "slot", target);
            Bounds b = target.bounds();
            pointer(b.centerX(), b.centerY());
            screen.mouseDragged(b.centerX(), b.centerY(), 0, 0, 0);
            screen.mouseReleased(b.centerX(), b.centerY(), 0);
        });
        pause(6);
        server(p -> {
            TransmitterBindings now = TransmitterBindings.of(p.getItemBySlot(EquipmentSlot.CHEST));
            ControlLayout.Slot first = layout.slots().get(0);
            boolean right = given[0] != null && !before.pair(layout, first).isEmpty()
                    && now.pair(layout, given[0]).equals(before.pair(layout, first))
                    && now.pair(layout, first).equals(before.pair(layout, given[0]));
            System.out.println((right ? "REVIEW TAB SWAP OK " : "REVIEW AUDIT the drag over a tab did not swap: ") + name);
        });
        client(() -> pointer(-20, -20));
    }

    /** What a shift-click on the inventory does, past the held key: two items fill the pair of the picked button. */
    private static void quickFills(String name, ControlLayout layout) {
        config(screen -> screen.openTab(0));
        pause(2);
        config(screen -> {
            Bounds row = cells(screen, "SignalRow").get(1).bounds();
            screen.mouseClicked(row.x() + 14, row.centerY(), 0);
            screen.mouseReleased(row.x() + 14, row.centerY(), 0);
            for (var item : List.of(Items.REDSTONE, Items.ENDER_PEARL)) {
                if (reflect(TransmitterConfigScreen.class, "quickFillTarget", screen) instanceof QuickFillTarget target) {
                    target.quickFill(new ItemStack(item, 3));
                }
            }
        });
        pause(6);
        server(p -> {
            FrequencyPair filled = TransmitterBindings.of(p.getItemBySlot(EquipmentSlot.CHEST)).pair(layout, layout.slots().get(1));
            boolean right = filled.equals(FrequencyPair.of(new ItemStack(Items.REDSTONE), new ItemStack(Items.ENDER_PEARL)));
            System.out.println((right ? "REVIEW FILL OK " : "REVIEW AUDIT the shift-click did not fill the picked button: ") + name);
        });
    }

    private static Object reflect(Class<?> type, String method, Object on, Object... args) {
        try {
            Class<?>[] types = java.util.Arrays.stream(args)
                    .map(arg -> arg instanceof Double ? double.class : arg.getClass()).toArray(Class<?>[]::new);
            var found = type.getDeclaredMethod(method, types);
            found.setAccessible(true);
            return found.invoke(on, args);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Object field(Class<?> type, String name, Object on) {
        try {
            var found = type.getDeclaredField(name);
            found.setAccessible(true);
            return found.get(on);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void config(Consumer<TransmitterConfigScreen> action) {
        client(() -> {
            if (Minecraft.getInstance().screen instanceof TransmitterConfigScreen screen) {
                action.accept(screen);
            }
        });
    }

    /** The T1's or the T2's antenna opened and stowed by another player, then what that player holds, from the side. */
    private static void antennaOnAnother(String controller) {
        client(() -> Minecraft.getInstance().options.hideGui = true);
        server(p -> {
            p.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
            spectate(p);
        });
        UUID id = new UUID(3, 8);
        client(() -> {
            RemotePlayer other = new RemotePlayer(Minecraft.getInstance().level, new GameProfile(id, "review"));
            other.setId(-81);
            other.moveTo(7.5, Y, -8, 180, 0);
            other.setYHeadRot(180);
            other.setYBodyRot(180);
            other.setOldPosAndRot();
            other.setItemSlot(EquipmentSlot.CHEST, item("create_rc:" + controller));
            Minecraft.getInstance().level.addEntity(other);
        });
        server(p -> look(p, 9.0, Y + 2.0, -10.0, 7.5, Y + 1.1, -8.5));
        pause(15);
        send(new TransmitterPayloads.Pose(id, TransmitterMotion.ACTIVATE, true));
        frames("3p-abrindo", TransmitterMotion.ACTIVATE);
        pause(20);
        send(new TransmitterPayloads.Pose(id, TransmitterMotion.DEACTIVATE, true));
        frames("3p-fechando", TransmitterMotion.DEACTIVATE);
        send(new TransmitterPayloads.Pose(id, TransmitterMotion.SET_ACTIVE, true));
        view("3p-lado", 9.8, Y + 1.4, -8.6, 7.5, Y + 1.1, -8.6);
        view("3p-cima", 7.5, Y + 2.9, -9.2, 7.5, Y + 1.1, -8.7);
        send(new TransmitterPayloads.Pose(id, TransmitterMotion.SET_HANG, true));
        client(() -> Minecraft.getInstance().level.removeEntity(-81, Entity.RemovalReason.DISCARDED));
        pause(5);
    }

    /** The T3's keypad on another player, whose keys can be held from here: closed, opening, open and lit. */
    private static void keypad() {
        client(() -> Minecraft.getInstance().options.hideGui = true);
        server(p -> {
            p.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
            spectate(p);
        });
        UUID id = new UUID(3, 5);
        client(() -> {
            RemotePlayer other = new RemotePlayer(Minecraft.getInstance().level, new GameProfile(id, "review"));
            other.setId(-78);
            other.moveTo(7.5, Y, -8, 180, 0);
            other.setYHeadRot(180);
            other.setYBodyRot(180);
            other.setOldPosAndRot();
            other.setItemSlot(EquipmentSlot.CHEST, item("create_rc:advanced_controller"));
            Minecraft.getInstance().level.addEntity(other);
        });
        server(p -> look(p, 8.6, Y + 1.25, -10, 7.5, Y + .95, -8.3));
        pause(15);
        shot("teclado-fechado");
        server(p -> look(p, 9.6, Y + 1.5, -9.6, 7.5, Y + 1.05, -8.5));
        pause(10);
        send(new TransmitterPayloads.Pose(id, TransmitterMotion.ACTIVATE, true));
        frames("3p-abrindo", TransmitterMotion.ACTIVATE);
        pause(20);
        send(new TransmitterPayloads.Pose(id, TransmitterMotion.DEACTIVATE, true));
        frames("3p-fechando", TransmitterMotion.DEACTIVATE);
        send(new TransmitterPayloads.Pose(id, TransmitterMotion.SET_ACTIVE, true));
        server(p -> look(p, 8.25, Y + 1.85, -7.75, 7.45, Y + 1.1, -8.8));
        pause(10);
        shot("teclado-aberto");
        ControlLayout layout = ControlLayout.of(TransmitterTier.ADVANCED);
        long held = 0;
        for (int key : new int[]{1, 12, 19, 26, 5, 14, 23, 32, 38}) {
            held |= 1L << layout.buttonIndex(ControlLayout.keypadId(key));
        }
        send(new TransmitterPayloads.Input(id, held, new byte[layout.axisCount()]));
        pause(4);
        shot("teclado-teclas");
        server(p -> look(p, 9.3, Y + 1.0, -8.4, 7.5, Y + 1.0, -8.3));
        pause(10);
        shot("teclado-lado");
        server(p -> look(p, 8.3, Y + 1.7, -10.3, 7.5, Y + 1.1, -8.5));
        pause(10);
        shot("teclado-frente", 1);
        send(new TransmitterPayloads.Pose(id, TransmitterMotion.SET_HANG, true));
        client(() -> Minecraft.getInstance().level.removeEntity(-78, Entity.RemovalReason.DISCARDED));
        pause(5);
    }

    /** The body's controls of each tier on another player: at rest, every other one held, and all of them held. */
    private static void controls() {
        client(() -> Minecraft.getInstance().options.hideGui = true);
        server(VisualReview::spectate);
        UUID id = new UUID(3, 7);
        client(() -> {
            RemotePlayer other = new RemotePlayer(Minecraft.getInstance().level, new GameProfile(id, "review"));
            other.setId(-80);
            other.moveTo(7.5, Y, -8, 180, 0);
            other.setYHeadRot(180);
            other.setYBodyRot(180);
            other.setOldPosAndRot();
            Minecraft.getInstance().level.addEntity(other);
        });
        server(p -> look(p, 7.9, Y + 2.0, -9.3, 7.5, Y + 1.1, -8.55));
        for (TransmitterTier tier : TransmitterTier.values()) {
            String name = "t" + (tier.ordinal() + 1);
            ControlLayout layout = ControlLayout.of(tier);
            client(() -> ((RemotePlayer) Minecraft.getInstance().level.getEntity(-80)).setItemSlot(EquipmentSlot.CHEST,
                    item("create_rc:" + tier.modelId())));
            send(new TransmitterPayloads.Pose(id, TransmitterMotion.SET_ACTIVE, true));
            if (tier.shape().hasKeypad()) { // from the front its lid hides them
                server(p -> look(p, 8.25, Y + 1.85, -7.75, 7.45, Y + 1.1, -8.8));
            }
            pause(15);
            shot(name + "-repouso");
            for (int step = 2; step >= 1; step--) {
                long held = 0;
                for (int i = 0; i < layout.bodyButtonCount(); i += step) {
                    held |= 1L << i;
                }
                byte[] axes = new byte[layout.axisCount()];
                layout.axes().stream().filter(ControlLayout.Axis::positiveOnly).forEach(axis -> axes[axis.index()] = 127);
                send(new TransmitterPayloads.Input(id, held, axes));
                pause(8);
                shot(name + (step == 2 ? "-metade" : "-todos"));
            }
            send(new TransmitterPayloads.Input(id, 0, new byte[layout.axisCount()]));
            send(new TransmitterPayloads.Pose(id, TransmitterMotion.SET_HANG, true));
            pause(5);
        }
        client(() -> Minecraft.getInstance().level.removeEntity(-80, Entity.RemovalReason.DISCARDED));
    }

    /** Each transmitter in another player's right and left hand: where the hand is on it, from every side. */
    private static void handHeld() {
        client(() -> Minecraft.getInstance().options.hideGui = true);
        server(VisualReview::spectate);
        client(() -> {
            RemotePlayer other = new RemotePlayer(Minecraft.getInstance().level, new GameProfile(new UUID(3, 9), "review"));
            other.setId(-82);
            other.moveTo(7.5, Y, -8, 180, 0);
            other.setYHeadRot(180);
            other.setYBodyRot(180);
            other.setOldPosAndRot();
            Minecraft.getInstance().level.addEntity(other);
        });
        for (TransmitterTier tier : QUICK ? new TransmitterTier[]{TransmitterTier.ADVANCED} : TransmitterTier.values()) {
            for (boolean right : new boolean[]{true, false}) {
                double side = right ? 1 : -1;
                String name = "t" + (tier.ordinal() + 1) + (right ? "-direita" : "-esquerda");
                client(() -> {
                    RemotePlayer other = (RemotePlayer) Minecraft.getInstance().level.getEntity(-82);
                    other.setItemSlot(EquipmentSlot.MAINHAND, right ? item("create_rc:" + tier.modelId()) : ItemStack.EMPTY);
                    other.setItemSlot(EquipmentSlot.OFFHAND, right ? ItemStack.EMPTY : item("create_rc:" + tier.modelId()));
                });
                double hand = 7.5 + side * .37;
                server(p -> look(p, hand + side * 1.5, Y + .75, -8.1, hand, Y + .65, -8.1));
                pause(12);
                shot(name + "-lado");
                server(p -> look(p, hand, Y + .8, -9.7, hand, Y + .65, -8.1));
                pause(6);
                shot(name + "-frente");
                server(p -> look(p, hand + side * 1, Y + 1.5, -9.1, hand, Y + .65, -8.1));
                pause(6);
                shot(name + "-cima");
                // Where putting it on begins, which must be where it was held.
                server(p -> look(p, hand + side * 1.5, Y + .75, -8.1, hand, Y + .65, -8.1));
                pause(6);
                client(() -> {
                    RemotePlayer other = (RemotePlayer) Minecraft.getInstance().level.getEntity(-82);
                    other.setItemSlot(EquipmentSlot.CHEST, item("create_rc:" + tier.modelId()));
                });
                send(new TransmitterPayloads.Pose(new UUID(3, 9), TransmitterMotion.EQUIP, right));
                for (int tick = 0; tick < 5; tick++) {
                    shot(name + "-vestindo-" + tick, 1);
                }
                pause((int) TransmitterMotion.EQUIP.length(tier));
                client(() -> ((RemotePlayer) Minecraft.getInstance().level.getEntity(-82))
                        .setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY));
            }
        }
        client(() -> Minecraft.getInstance().level.removeEntity(-82, Entity.RemovalReason.DISCARDED));
    }

    /**
     * The goggles in another player's hands and on their way from there to the head, the same in first person, and put on
     * and swapped by a real use, which must start the animation in the same tick.
     */
    private static void gogglesHeld() {
        UUID id = new UUID(3, 10);
        client(() -> Minecraft.getInstance().options.hideGui = true);
        server(VisualReview::spectate);
        client(() -> {
            RemotePlayer other = new RemotePlayer(Minecraft.getInstance().level, new GameProfile(id, "review"));
            other.setId(-83);
            other.moveTo(7.5, Y, -8, 180, 0);
            other.setYHeadRot(180);
            other.setYBodyRot(180);
            other.setOldPosAndRot();
            Minecraft.getInstance().level.addEntity(other);
        });
        for (boolean right : new boolean[]{true, false}) {
            double side = right ? 1 : -1;
            double hand = 7.5 + side * .37;
            String name = right ? "direita" : "esquerda";
            client(() -> {
                RemotePlayer other = (RemotePlayer) Minecraft.getInstance().level.getEntity(-83);
                other.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
                other.setItemSlot(right ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND, item("create_rc:fpv_goggles"));
            });
            server(p -> look(p, hand + side * 1.5, Y + .75, -8.1, hand, Y + .6, -8.1));
            pause(12);
            shot(name + "-lado");
            server(p -> look(p, hand, Y + .8, -9.7, hand, Y + .6, -8.1));
            pause(6);
            shot(name + "-frente");
            server(p -> look(p, hand + side * 1.2, Y + 1.3, -9.8, 7.5, Y + 1, -8.1));
            pause(6);
            shot(name + "-34");
            client(() -> {
                RemotePlayer other = (RemotePlayer) Minecraft.getInstance().level.getEntity(-83);
                other.setItemSlot(EquipmentSlot.HEAD, item("create_rc:fpv_goggles"));
                other.setItemSlot(right ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND, ItemStack.EMPTY);
            });
            server(p -> look(p, 7.5 + side * 1.6, Y + 1.4, -9.8, 7.5, Y + 1.15, -8.1));
            pause(6);
            for (int tick : new int[]{0, 2, 4, 5, 6, 8, 10, 12, 16, 22, 28}) {
                client(() -> GogglesPoses.applyAt(id, right ? GogglesMotion.PUT_ON_RIGHT : GogglesMotion.PUT_ON_LEFT, tick));
                pause(1);
                shot(name + "-vestindo-" + (char) ('a' + tick / 2) + tick, 1);
            }
            pause(40);
        }
        client(() -> Minecraft.getInstance().level.removeEntity(-83, Entity.RemovalReason.DISCARDED));

        client(() -> Minecraft.getInstance().options.hideGui = false);
        server(p -> {
            p.setGameMode(GameType.SURVIVAL);
            look(p, 7.5, Y + 1.62, .5, 7.5, Y + 1.62, -9);
            p.getInventory().setItem(p.getInventory().selected, item("create_rc:fpv_goggles"));
        });
        camera(CameraType.FIRST_PERSON);
        pause(25);
        shot("primeira-direita");
        server(p -> {
            p.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
            p.setItemSlot(EquipmentSlot.OFFHAND, item("create_rc:fpv_goggles"));
        });
        pause(25);
        shot("primeira-esquerda");
        server(p -> {
            p.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
            p.setItemSlot(EquipmentSlot.HEAD, item("create_rc:fpv_goggles"));
        });
        pause(20);
        for (int tick : new int[]{0, 2, 4, 6, 8, 10, 12, 18}) {
            client(() -> GogglesPoses.applyAt(Minecraft.getInstance().player.getUUID(), GogglesMotion.PUT_ON_RIGHT, tick));
            pause(1);
            shot("primeira-vestindo-" + (char) ('a' + tick / 2) + tick, 1);
        }
        pause(45);
        for (String piece : List.of("fpv_goggles", "basic_controller", "intermediate_controller")) {
            server(p -> {
                if (piece.equals("fpv_goggles")) {
                    p.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
                }
                p.getInventory().setItem(p.getInventory().selected, item("create_rc:" + piece));
            });
            camera(CameraType.THIRD_PERSON_FRONT);
            pause(20);
            client(() -> {
                Minecraft mc = Minecraft.getInstance();
                mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
                boolean moving = piece.equals("fpv_goggles") ? GogglesPoses.putOn(mc.player.getUUID()) != null
                        : TransmitterPoses.handsBusy(mc.player.getUUID());
                System.out.println((moving ? "REVIEW USE animates at once: " : "REVIEW AUDIT worn before its animation: ") + piece);
            });
            pause(1);
            for (int i = 0; i < 4; i++) {
                shot("uso-" + piece + "-" + i, 1);
            }
            pause(60);
            shot("uso-" + piece + "-fim");
        }
    }

    /** Tells the game the pointer is at (x, y) of the open menu, without moving the computer's own. */
    private static void pointAt(int x, int y) {
        Minecraft mc = Minecraft.getInstance();
        if (!(mc.screen instanceof AbstractContainerScreen<?> screen)) {
            return;
        }
        pointer(screen.getGuiLeft() + x, screen.getGuiTop() + y);
    }

    /** Puts the pointer at a place of the window, in GUI pixels. */
    private static void pointer(int x, int y) {
        Minecraft mc = Minecraft.getInstance();
        double scale = mc.getWindow().getGuiScale();
        try {
            for (var axis : java.util.Map.of("xpos", x, "ypos", y).entrySet()) {
                var field = net.minecraft.client.MouseHandler.class.getDeclaredField(axis.getKey());
                field.setAccessible(true);
                field.setDouble(mc.mouseHandler, axis.getValue() * scale);
            }
        } catch (ReflectiveOperationException e) {
            System.out.println("REVIEW no pointer: " + e);
        }
    }

    /** The blinking tips of a connected T3's antennas at night, on another player and in first person, tick by tick. */
    private static void beacon() {
        client(() -> Minecraft.getInstance().options.hideGui = true);
        ItemStack bound = item("create_rc:advanced_controller");
        bound.set(ModContent.RCU_BINDING.get(), new RcuBinding(new UUID(1, 2)));
        server(p -> {
            p.serverLevel().setDayTime(18000);
            p.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
            spectate(p);
        });
        UUID id = new UUID(3, 6);
        client(() -> {
            RemotePlayer other = new RemotePlayer(Minecraft.getInstance().level, new GameProfile(id, "review"));
            other.setId(-79);
            other.moveTo(7.5, Y, -8, 180, 0);
            other.setYHeadRot(180);
            other.setYBodyRot(180);
            other.setOldPosAndRot();
            other.setItemSlot(EquipmentSlot.CHEST, bound.copy());
            Minecraft.getInstance().level.addEntity(other);
        });
        server(p -> look(p, 8.5, Y + 1.7, -9.7, 7.5, Y + 1.15, -8.8));
        pause(60);
        send(new TransmitterPayloads.Pose(id, TransmitterMotion.SET_ACTIVE, true));
        pause(36);
        for (int k = 0; k < 14; k++) {
            shot(String.format(java.util.Locale.ROOT, "3p-pisca-%02d", k), 1);
        }
        send(new TransmitterPayloads.Pose(id, TransmitterMotion.SET_HANG, true));
        client(() -> {
            Minecraft.getInstance().level.removeEntity(-79, Entity.RemovalReason.DISCARDED);
            Minecraft.getInstance().options.hideGui = false; // it hides the hands too
        });
        server(p -> {
            p.setGameMode(GameType.CREATIVE);
            p.teleportTo(p.serverLevel(), 7.5, Y, 0.5, 180, 0);
            p.setItemSlot(EquipmentSlot.CHEST, item("create_rc:advanced_controller"));
        });
        pause(20);
        press(InputConstants.KEY_U);
        pause((int) TransmitterMotion.T3_POWERED_TICK + 20);
        server(p -> p.setItemSlot(EquipmentSlot.CHEST, bound.copy()));
        pause(16);
        for (int k = 0; k < 14; k++) {
            shot(String.format(java.util.Locale.ROOT, "1p-pisca-%02d", k), 1);
        }
    }

    /** The motion that has just been asked for, a shot every other tick; the T3's is the longest. */
    private static void frames(String name, TransmitterMotion motion) {
        for (int t = 0; t < motion.length(TransmitterTier.ADVANCED); t += 2) {
            shot(String.format(java.util.Locale.ROOT, "%s-%02d", name, t), 2);
        }
    }

    private static void send(CustomPacketPayload payload) {
        server(p -> PacketDistributor.sendToPlayer(p, payload));
    }

    /** The RCU: bare, with each antenna, piloted, its dipoles sinking, and its outline. */
    private static void rcu() {
        client(() -> Minecraft.getInstance().options.hideGui = true);
        int x = 0;
        server(p -> {
            spectate(p);
            ServerLevel l = p.serverLevel();
            for (int i = 0; i < 6; i++) {
                put(l, 2 * i, 0, state(RCU));
            }
            put(l, 3, 8, state(RCU));
            put(l, 0, 8, state("create:redstone_link", "facing=up"));
            put(l, 6, 8, state("create:content_observer"));
            look(p, 3.5, Y + 2.2, 4.4, 3.5, Y + .5, 8.5);
        });
        pause(10);
        server(p -> {
            String[] antennas = {"copper_antenna", "brass_antenna", "dish_antenna", "ender_antenna"};
            for (int a = 0; a < antennas.length; a++) {
                install(p.serverLevel(), 2 + 2 * a, antennas[a]);
            }
            install(p.serverLevel(), 4, "gps_module");
        });
        pause(45);
        shot("contexto");
        view("perto", x - .8, Y + 2.0, -1.9, x + .5, Y + .6, .5);
        view("quatro-blocos", x + .5, Y + 1.62, -3.5, x + .5, Y + .6, .5);
        view("antenas", x + 5.5, Y + 2.0, -4.2, x + 5.5, Y + 1.0, .5);
        view("costas", x + 4.5 + 1.6, Y + 2.2, 2.7, x + 4.5, Y + .8, .5);
        // Piloted, on this client only: the server would put an RCU without a pilot out again.
        BlockPos last = new BlockPos(x + 10, Y, 0);
        BlockState piloted = state(RCU, "powered=true");
        client(() -> Minecraft.getInstance().level.setBlock(last, piloted, 3));
        view("com-piloto", x + 10.5, Y + 1.62, -3.5, x + 10.5, Y + .6, .5);
        server(p -> {
            p.setGameMode(GameType.CREATIVE);
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
        });
        client(() -> Minecraft.getInstance().options.hideGui = false);
        view("selecao", x - .8, Y + 2.0, -1.9, x + .5, Y + .5, .5);
        client(() -> Minecraft.getInstance().options.hideGui = true);
        server(VisualReview::spectate);
        server(p -> {
            look(p, x + .2, Y + 1.7, -1.4, x + .5, Y + .8, .5);
            install(p.serverLevel(), x, "copper_antenna");
        });
        pause(6);
        shot("recolhendo");
    }

    /**
     * The four antennas; then the dish at rest and following the player once they pilot, also from a vehicle at an odd
     * angle, and the ender antenna fitting, at rest and piloted.
     */
    private static void antennas() {
        client(() -> Minecraft.getInstance().options.hideGui = true);
        String[] antennas = {"copper_antenna", "brass_antenna", "dish_antenna", "ender_antenna"};
        int x = 11;
        server(p -> {
            fly(p);
            look(p, 3.5, Y + 2, -4, 3.5, Y + 1, .5);
            ServerLevel l = p.serverLevel();
            for (int i = 0; i < 4; i++) {
                put(l, 11 + 2 * i, 0, state(RCU));
            }
            raft(l, new BlockPos(15, Y + 3, -7), false, RCU, "dish_antenna");
        });
        pause(10);
        server(p -> {
            for (int a = 0; a < 3; a++) {
                install(p.serverLevel(), x + 2 * a, antennas[a]);
            }
        });
        pause(30);
        int dish = x + 4;
        int crystal = x + 6;
        server(p -> look(p, crystal - .9, Y + 2.1, -1.7, crystal + .5, Y + 1.3, .5));
        pause(20);
        server(p -> install(p.serverLevel(), crystal, antennas[3]));
        pause(4);
        for (int i = 0; i < 6; i++) {
            shot("instalando-t4-" + i);
            pause(2);
        }
        pause(20);
        for (int i = 0; i < 6; i++) {
            shot("girando-t4-" + i);
            pause(5);
        }
        server(p -> look(p, x + 3.5, Y + 2.0, -3.4, x + 3.5, Y + 1.1, .5));
        pause(62);
        shot("conjunto");
        view("quatro-blocos", x + 3.5, Y + 1.62, -4.5, x + 3.5, Y + 1.1, .5);
        // Nobody pilots yet: the dish keeps to its rest however near the player is.
        server(p -> look(p, dish - 1.6, Y + 1.9, -1.2, dish + .5, Y + 1.6, .5));
        pause(62);
        shot("prato-em-repouso");
        // From here on, always from where the pilot is: a dish that aims shows its face in every one of these.
        server(p -> RcuRegistry.indexOf(p.server).entries().forEach(entry ->
                pilot(new BlockPos(entry.location().x(), entry.location().y(), entry.location().z()), true)));
        pause(62);
        shot("mira-noroeste");
        server(p -> look(p, dish + 2.4, Y + 1.9, 2.2, dish + .5, Y + 1.6, .5));
        for (int i = 0; i < 9; i++) {
            pause(3);
            shot("varrendo-t3-" + i);
        }
        pause(40);
        shot("mira-sudeste");
        server(p -> look(p, dish + .5, Y + 4.2, -1.4, dish + .5, Y + 1.5, .5));
        pause(62);
        shot("mira-de-cima");
        server(p -> look(p, 13.0, Y + 3.2, -9.4, 15.5, Y + 1.9, -6.5));
        pause(62);
        shot("mira-no-veiculo-1");
        server(p -> look(p, 18.4, Y + 3.2, -4.6, 15.5, Y + 1.9, -6.5));
        pause(62);
        shot("mira-no-veiculo-2");
        BlockPos last = new BlockPos(crystal, Y, 0);
        client(() -> {
            var level = Minecraft.getInstance().level;
            level.setBlock(last, level.getBlockState(last).setValue(RemoteControlUnitBlock.POWERED, true), 3);
        });
        server(p -> look(p, crystal - .9, Y + 2.1, -1.7, crystal + .5, Y + 1.3, .5));
        pause(20);
        for (int i = 0; i < 4; i++) {
            shot("com-piloto-t4-" + i);
        }
        client(() -> Minecraft.getInstance().options.hideGui = false);
        for (int unit : new int[]{dish, crystal}) {
            server(p -> {
                look(p, unit + .5, Y + 1.6, -1.6, unit + .5, Y + 1, .5);
                System.out.println("REVIEW MENU " + RcuAccessService.openScreen(p, p.serverLevel(), new BlockPos(unit, Y, 0)));
            });
            pause(40);
            shot("menu-" + (unit == dish ? "t3" : "t4"));
            server(ServerPlayer::closeContainer);
            pause(5);
        }
    }

    /** Tells this client alone that the player pilots through the RCU at {@code pos}, or that nobody does. */
    private static void pilot(BlockPos pos, boolean on) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            if (mc.level.getBlockEntity(pos) instanceof RemoteControlUnitBlockEntity unit) {
                unit.setPilot(on ? mc.player.getUUID() : null);
            } else {
                System.out.println("REVIEW NO RCU " + pos);
            }
        });
    }

    /**
     * The RCU on the six faces of a block, bare and with each antenna and the GPS; its outline; the dish aiming from
     * every face; and, on a vehicle, the dish at rest, aiming once a real session of a T1 is open, and back at rest.
     */
    private static void mounts() {
        String[][] fitted = {{}, {"copper_antenna", "gps_module"}, {"brass_antenna"}, {"dish_antenna", "gps_module"}, {"ender_antenna"}};
        int apart = 5;
        int high = Y + 4;
        BlockPos raft = new BlockPos(10, Y + 3, 9);
        client(() -> Minecraft.getInstance().options.hideGui = true);
        server(p -> {
            fly(p);
            look(p, 10, high + 1, -8, 10, high, 0);
            ServerLevel l = p.serverLevel();
            for (int i = 0; i < fitted.length; i++) {
                BlockPos middle = new BlockPos(apart * i, high, 0);
                l.setBlock(middle, Blocks.SMOOTH_STONE.defaultBlockState(), 2);
                for (Direction face : Direction.values()) {
                    l.setBlock(middle.relative(face), state(RCU, "facing=" + face.getName()), Block.UPDATE_ALL);
                }
            }
            raft(l, raft, false, RCU, "dish_antenna");
        });
        pause(10);
        server(p -> {
            for (int i = 0; i < fitted.length; i++) {
                for (Direction face : Direction.values()) {
                    for (String upgrade : fitted[i]) {
                        install(p.serverLevel(), new BlockPos(apart * i, high, 0).relative(face), upgrade);
                    }
                }
            }
        });
        pause(60);
        for (int i = 0; i < fitted.length; i++) {
            double x = apart * i + .5;
            view("faces-" + i + "-de-cima", x - 2.0, high + 2.8, -2.6, x, high + .5, .5);
            view("faces-" + i + "-de-baixo", x + 2.0, high - 1.6, 3.4, x, high + .5, .5);
        }
        double dish = apart * 3 + .5;
        server(p -> {
            for (Direction face : Direction.values()) {
                pilot(new BlockPos(apart * 3, high, 0).relative(face), true);
            }
        });
        view("mira-de-cima", dish - 2.0, high + 2.8, -2.6, dish, high + .5, .5);
        pause(60);
        shot("mira-de-cima-virada");
        view("mira-de-baixo", dish + 2.0, high - 1.6, 3.4, dish, high + .5, .5);
        pause(60);
        shot("mira-de-baixo-virada");
        server(p -> {
            RcuEntry entry = RcuRegistry.indexOf(p.server).entries().stream().filter(each -> each.sublevelId() != null).findFirst().orElseThrow();
            ItemStack transmitter = item("create_rc:basic_controller");
            transmitter.set(ModContent.RCU_BINDING.get(), new RcuBinding(entry.id()));
            p.setItemSlot(EquipmentSlot.CHEST, transmitter);
        });
        view("veiculo-1-em-repouso", 12.6, Y + 4.0, 7.0, 10.5, Y + 2.6, 9.5);
        press(InputConstants.KEY_U);
        pause(90);
        shot("veiculo-2-pilotando");
        view("veiculo-3-pilotando-do-outro-lado", 8.2, Y + 4.0, 11.8, 10.5, Y + 2.6, 9.5);
        pause(60);
        shot("veiculo-4-ja-virado");
        press(InputConstants.KEY_U);
        pause(90);
        shot("veiculo-5-desligado");
        client(() -> Minecraft.getInstance().options.hideGui = false);
        server(p -> p.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY));
        view("contorno-na-parede", dish + 1.8, high + 1.6, -3.0, dish, high + .5, -1.0);
        view("contorno-no-teto", dish + 1.4, high - 2.0, -1.6, dish, high - .9, .5);
    }

    /** What a camera on the floor and one on the ceiling show in FPV on both sides of upright: the sky is always up. */
    private static void fpvAngles() {
        client(() -> Minecraft.getInstance().options.hideGui = true);
        String[] mounts = {"facing=up,heading=north", "facing=down,heading=north", "facing=north"};
        String[] names = {"chao", "teto", "parede"};
        int[] angles = {60, 5, -5, -60};
        BlockPos unit = new BlockPos(0, Y, 6);
        BlockPos[] cameras = {new BlockPos(4, Y, 2), new BlockPos(8, Y + 4, 2), new BlockPos(12, Y + 1, 2)};
        UUID[] rcu = new UUID[1];
        server(p -> {
            fly(p);
            look(p, 2, Y + 5, 10, 4, Y + 1, 2);
            ServerLevel l = p.serverLevel();
            l.setBlock(unit, state(RCU), Block.UPDATE_ALL);
            for (int i = 0; i < cameras.length; i++) {
                l.setBlock(cameras[i], state("create_rc:fpv_camera", mounts[i].split(",")), Block.UPDATE_ALL);
                // A tree on each side, so that upside down can be told at a glance.
                for (int z : new int[]{-8, 12}) {
                    for (int y = 0; y < 6; y++) {
                        l.setBlock(new BlockPos(cameras[i].getX(), Y + y, z), (y < 3 ? Blocks.OAK_LOG : Blocks.OAK_LEAVES)
                                .defaultBlockState(), 2);
                    }
                }
            }
        });
        pause(10);
        server(p -> rcu[0] = RcuRegistry.unitAt(p.serverLevel(), unit).rcuId());
        for (int i = 0; i < cameras.length; i++) {
            BlockPos camera = cameras[i];
            server(p -> {
                for (BlockPos each : cameras) {
                    ((FpvCameraBlockEntity) p.serverLevel().getBlockEntity(each)).setLinkedRcu(each.equals(camera) ? rcu[0] : null);
                }
            });
            pause(5);
            server(p -> System.out.println("REVIEW FPV " + FpvService.start(p.server, p, rcu[0], 0, true)));
            pause(50);
            for (int angle : angles) {
                server(p -> ((FpvCameraBlockEntity) p.serverLevel().getBlockEntity(camera)).setAngle(angle));
                pause(20);
                shot(names[i] + "-" + (angle < 0 ? "tras-" : "frente-") + Math.abs(angle));
            }
            server(p -> FpvService.stop(p));
            pause(20);
        }
    }

    /**
     * The GPS's heading ring alone and under each antenna, from around and above;
     * being fitted, piloted, and on a vehicle at an odd angle. The red mark is north, towards negative z.
     */
    private static void gps() {
        client(() -> Minecraft.getInstance().options.hideGui = true);
        String[] antennas = {"copper_antenna", "brass_antenna", "dish_antenna", "ender_antenna"};
        server(p -> {
            fly(p);
            look(p, 4.5, Y + 2, -4, 4.5, Y + 1, .5);
            ServerLevel l = p.serverLevel();
            for (int i = 0; i < 5; i++) {
                put(l, 2 * i, 0, state(RCU));
            }
            raft(l, new BlockPos(15, Y + 3, -7), false, RCU, "brass_antenna", "gps_module");
        });
        pause(10);
        server(p -> {
            ServerLevel l = p.serverLevel();
            for (int a = 0; a < 4; a++) {
                install(l, 2 + 2 * a, antennas[a]);
                install(l, 2 + 2 * a, "gps_module");
            }
        });
        server(p -> look(p, -.3, Y + 1.9, -1.0, .5, Y + .8, .5));
        pause(30);
        server(p -> install(p.serverLevel(), 0, "gps_module"));
        pause(3);
        for (int i = 0; i < 8; i++) {
            shot("instalando-" + i);
        }
        pause(20);
        view("sozinho", 1.2, Y + 2.1, -.9, .5, Y + .8, .5);
        view("com-antena", 5.2, Y + 2.1, -.9, 4.5, Y + .9, .5);
        view("do-sul", 4.0, Y + 2.1, 2.1, 4.5, Y + .9, .5);
        view("do-leste", 6.1, Y + 2.1, .9, 4.5, Y + .9, .5);
        view("de-cima", .5, Y + 3.2, .45, .5, Y + 1, .5);
        view("fila", 4.5, Y + 2.6, -3.0, 4.5, Y + .9, .5);
        view("quatro-blocos", 4.5, Y + 1.62, -3.5, 4.5, Y + .9, .5);
        server(p -> look(p, 7.6, Y + 2.1, -1.4, 8.5, Y + 1.4, .5));
        pause(15);
        for (int i = 0; i < 5; i++) {
            shot("cristal-" + i);
            pause(15);
        }
        BlockPos piloted = new BlockPos(4, Y, 0);
        client(() -> {
            var level = Minecraft.getInstance().level;
            level.setBlock(piloted, level.getBlockState(piloted).setValue(RemoteControlUnitBlock.POWERED, true), 3);
        });
        view("com-piloto", 5.2, Y + 2.1, -.9, 4.5, Y + .9, .5);
        // Looking south, then straight down with north at the top: the red mark must be nearest, then on top.
        view("veiculo", 15.5, Y + 3.6, -9.0, 15.5, Y + 2, -6.5);
        view("veiculo-de-cima", 15.9, Y + 5.2, -6.4, 15.9, Y + 2, -6.45);
        client(() -> Minecraft.getInstance().options.hideGui = false);
        server(p -> {
            look(p, 4.5, Y + 1.6, -1.6, 4.5, Y + 1, .5);
            System.out.println("REVIEW MENU " + RcuAccessService.openScreen(p, p.serverLevel(), piloted));
        });
        pause(40);
        shot("menu");
    }

    /** The outline: with no upgrade, with the GPS and with each antenna. */
    private static void selection() {
        String[][] fitted = {{}, {"gps_module"}, {"copper_antenna"}, {"brass_antenna", "gps_module"}, {"dish_antenna"},
                {"ender_antenna", "gps_module"}};
        server(p -> {
            fly(p);
            for (int i = 0; i < fitted.length; i++) {
                put(p.serverLevel(), 2 * i, 0, state(RCU));
            }
        });
        pause(10);
        server(p -> {
            for (int i = 0; i < fitted.length; i++) {
                for (String upgrade : fitted[i]) {
                    install(p.serverLevel(), 2 * i, upgrade);
                }
            }
        });
        pause(30);
        for (int i = 0; i < fitted.length; i++) {
            view("contorno-" + i, 2 * i - .5, Y + 2.2, -1.5, 2 * i + .5, Y + .74, .4);
        }
    }

    /**
     * An RCU with {@code upgrades} on a raft, dropped turning onto a slab so that it comes to rest turned and leaning.
     */
    private static void raft(ServerLevel l, BlockPos raft, boolean camera, String rcu, String... upgrades) {
        RigidBodyHandle.of(still(l, raft, camera, rcu, upgrades)).addLinearAndAngularVelocity(new Vector3d(), new Vector3d(0, 1.6, 0));
    }

    /** The raft, resting on a slab instead of turning on it. */
    private static ServerSubLevel still(ServerLevel l, BlockPos raft, boolean camera, String rcu, String... upgrades) {
        l.setBlock(new BlockPos(raft.getX() + 1, Y, raft.getZ()), Blocks.STONE_SLAB.defaultBlockState(), 2);
        Set<BlockPos> blocks = new HashSet<>();
        BlockPos.betweenClosed(raft.offset(-1, 0, -1), raft.offset(1, 0, 1)).forEach(pos -> {
            l.setBlock(pos, Blocks.OAK_PLANKS.defaultBlockState(), 2);
            blocks.add(pos.immutable());
        });
        l.setBlock(raft.above(), state(rcu), Block.UPDATE_ALL);
        blocks.add(raft.above());
        if (camera) {
            l.setBlock(raft.above().south(), state("create_rc:fpv_camera", "facing=south"), Block.UPDATE_ALL);
            blocks.add(raft.above().south());
        }
        for (String upgrade : upgrades) {
            install(l, raft.above(), upgrade);
        }
        return SubLevelAssemblyHelper.assembleBlocks(l, raft, blocks, new BoundingBox3i(
                raft.getX() - 1, raft.getY(), raft.getZ() - 1, raft.getX() + 1, raft.getY() + 1, raft.getZ() + 1));
    }

    /** The camera: both states from every side, the six directions, the outline and the FOV box. */
    private static void fpvCamera() {
        client(() -> Minecraft.getInstance().options.hideGui = true);
        String camera = "create_rc:fpv_camera";
        int x = 12;
        String[] ways = {"north", "south", "east", "west", "up", "down"};
        server(p -> {
            spectate(p);
            ServerLevel l = p.serverLevel();
            put(l, 0, 0, state("simulated:laser_sensor", "facing=north"));
            put(l, 2, 0, state(camera, "facing=north"));
            put(l, x, 0, state(camera, "facing=north"));
            put(l, x + 2, 0, state(camera, "facing=north", "observing=true"));
            put(l, 4, 0, state("create:mechanical_pump", "facing=north"));
            for (int i = 0; i < ways.length; i++) {
                put(l, 2 * i, 8, state(camera, "facing=" + ways[i], "observing=true"));
            }
        });
        pause(20);
        view("contexto", 3.5, Y + 2, -3.4, 3.5, Y + .5, .5);
        view("seis-direcoes", 5.5, Y + 3.4, 3.2, 5.5, Y + .4, 8.5);
        view("seis-direcoes-costas", 5.5, Y + 3.4, 13.8, 5.5, Y + .4, 8.5);
        view("perto", x - .5, Y + 1.7, -1.3, x + .5, Y + .5, .5);
        view("transmitindo", x + 1.5, Y + 1.7, -1.3, x + 2.5, Y + .5, .5);
        view("quatro-blocos", x + 1.5, Y + 1.62, -3.5, x + 1.5, Y + .5, .5);
        view("quatro-blocos-costas", x + 1.5, Y + 1.62, 4.5, x + 1.5, Y + .5, .5);
        view("lado", x + 4.0, Y + 1.8, -1.0, x + 2.5, Y + .5, .5);
        client(() -> Minecraft.getInstance().options.hideGui = false);
        server(p -> {
            fly(p);
            p.getInventory().setItem(p.getInventory().selected, item("create:wrench"));
        });
        view("contorno", x - .6, Y + 1.8, -1.2, x + .5, Y + .5, .4);
        view("caixa-fov", x + .9, Y + 1.63, 2.6, x + .5, Y + .5, 1);
        // The angle: standing on the floor and hung from the ceiling, turned forward, and on a wall, turned up.
        server(p -> {
            String[] mounts = {"facing=up,heading=north", "facing=up,heading=north", "facing=up,heading=north",
                    "facing=down,heading=north", "facing=north", "facing=north"};
            int[] angles = {0, 45, 90, 90, 45, -90};
            for (int i = 0; i < mounts.length; i++) {
                put(p.serverLevel(), 2 * i - 2, -4, state(camera, mounts[i].split(",")));
                ((FpvCameraBlockEntity) p.serverLevel().getBlockEntity(new BlockPos(2 * i - 2, Y, -4))).setAngle(angles[i]);
            }
        });
        view("angulos", 3.5, Y + 2.6, -9.5, 3.5, Y + .4, -3.5);
        view("angulos-costas", 3.5, Y + 2.6, 1.6, 3.5, Y + .4, -3.5);
        view("caixa-angulo", 3.7, Y + .9, -3.2, 2.5, Y + .5, -3.5);
        view("caixa-angulo-parede", 8.1, Y + .9, -3.4, 6.9, Y + .5, -3.5);
        view("caixa-fov-inclinada", 2.5, Y + 1.5, -5.5, 2.5, Y + .6, -3.7);
        // The box on each other face, on cameras standing alone.
        server(p -> {
            for (int i = 0; i < 3; i++) {
                put(p.serverLevel(), 16 + 3 * i, -6, state(camera, "facing=" + (i == 0 ? "north" : i == 1 ? "up" : "down")));
            }
        });
        for (int i = 0; i < 3; i++) {
            double cx = 16.5 + 3 * i;
            view("caixa-fov-" + i + "-leste", cx + 1.6, Y + .8, -5.4, cx, Y + .5, -5.5);
            view("caixa-fov-" + i + "-oeste", cx - 1.6, Y + .8, -5.6, cx, Y + .5, -5.5);
            view("caixa-fov-" + i + "-cima", cx + .1, Y + 2.2, -5.0, cx, Y + .5, -5.5);
            view("caixa-fov-" + i + "-norte", cx + .3, Y + .8, -7.2, cx, Y + .5, -5.5);
            view("caixa-fov-" + i + "-sul", cx + .3, Y + .8, -3.8, cx, Y + .5, -5.5);
        }
    }

    /** The FPV HUD of a named vehicle with every element, a stick held in two directions, and the way in and out. */
    private static void fpvHud() {
        server(p -> {
            fly(p);
            look(p, .5, Y + 1.6, -6, 15.5, Y + 2, -6.5);
            raft(p.serverLevel(), new BlockPos(15, Y + 3, -7), true, RCU, "brass_antenna", "gps_module");
        });
        pause(80);
        server(p -> {
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
            RcuEntry entry = RcuRegistry.indexOf(p.server).entries().stream().filter(each -> each.sublevelId() != null).findFirst().orElseThrow();
            ItemStack goggles = item("create_rc:fpv_goggles");
            ItemStack transmitter = item("create_rc:basic_controller");
            for (ItemStack stack : List.of(goggles, transmitter)) {
                stack.set(ModContent.RCU_BINDING.get(), new RcuBinding(entry.id()));
            }
            p.setItemSlot(EquipmentSlot.HEAD, goggles);
            p.setItemSlot(EquipmentSlot.CHEST, transmitter);
            RemoteControlUnitBlockEntity unit = RcuRegistry.unitAt(p.serverLevel(), new BlockPos(entry.location().x(),
                    entry.location().y(), entry.location().z()));
            RcuRegistry.rename(p.server, unit, "Skyhook Falcon");
        });
        camera(CameraType.FIRST_PERSON);
        pause(30);
        shot("antes");
        press(InputConstants.KEY_Y);
        for (int i = 0; i < 12; i++) {
            shot("entrando-" + (char) ('a' + i), 3);
        }
        pause(60);
        shot("hud");
        press(InputConstants.KEY_U);
        pause(40);
        shot("hud-controle");
        client(() -> hold(true, InputConstants.KEY_W, InputConstants.KEY_D, InputConstants.KEY_I));
        pause(10);
        shot("hud-direcional");
        client(() -> hold(false, InputConstants.KEY_W, InputConstants.KEY_D, InputConstants.KEY_I));
        client(() -> hold(true, InputConstants.KEY_S));
        pause(10);
        shot("hud-direcional-baixo");
        client(() -> hold(false, InputConstants.KEY_S));
        press(InputConstants.KEY_U);
        pause(30);
        press(InputConstants.KEY_EQUALS);
        pause(4);
        shot("hud-fov");
        press(InputConstants.KEY_Y);
        for (int i = 0; i < 14; i++) {
            shot("saindo-" + (char) ('a' + i), 2);
        }
        pause(20);
        shot("depois");
    }

    private static void hold(boolean down, int... keys) {
        Minecraft mc = Minecraft.getInstance();
        for (int key : keys) {
            mc.keyboardHandler.keyPress(mc.getWindow().getWindow(), key, 0, down ? 1 : 0, 0);
        }
    }

    /** Each item's tooltip, as it is and with Shift held, in both languages. */
    private static void tooltips() {
        List<String> ids = List.of("remote_control_unit", "fpv_camera", "fpv_goggles", "basic_controller",
                "intermediate_controller", "advanced_controller", "copper_antenna", "brass_antenna", "dish_antenna",
                "ender_antenna", "gps_module", "label_gun");
        pause(20);
        for (String language : List.of("en_us", "pt_br")) {
            prepare(language, new int[]{1440, 810});
            pause(10);
            for (String id : ids) {
                client(() -> {
                    ItemStack stack = item("create_rc:" + id);
                    // Each as the game shows it, and beside it with Shift held, which cannot be from here.
                    List<Component> hover = Screen.getTooltipFromItem(Minecraft.getInstance(), stack);
                    List<Component> lines = new ArrayList<>(hover);
                    List<Component> plain = ItemTooltips.lines(stack.getItem(), false);
                    if (hover.size() <= plain.size() || !hover.subList(1, 1 + plain.size()).equals(plain)) {
                        System.out.println("REVIEW AUDIT the summary is not under the name: " + id);
                    } else {
                        lines.subList(1, 1 + plain.size()).clear();
                        lines.addAll(1, ItemTooltips.lines(stack.getItem(), true));
                    }
                    Minecraft.getInstance().setScreen(new Screen(Component.empty()) {
                        @Override
                        public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
                            graphics.renderTooltip(font, hover, java.util.Optional.empty(), 0, 30);
                            graphics.renderTooltip(font, lines, java.util.Optional.empty(), 220, 30);
                        }
                    });
                });
                pause(3);
                shot(language + "-" + id);
            }
        }
        client(() -> Minecraft.getInstance().setScreen(null));
        client(() -> Minecraft.getInstance().getLanguageManager().setSelected("en_us"));
    }

    /**
     * The goggles on the player's head, seen from an invisible armour stand. The poses are played
     * on this client alone, without a session.
     */
    private static void goggles() {
        watchPlayer();
        server(p -> {
            ItemStack stack = item("create_rc:fpv_goggles");
            stack.set(ModContent.RCU_BINDING.get(), new RcuBinding(new UUID(1, 2)));
            p.setItemSlot(EquipmentSlot.HEAD, stack);
        });
        pause(10);
        from("repouso", 7.5, 1.7, -1.3);
        from("repouso-34", 8.7, 1.9, -.9);
        from("repouso-lado", 9.3, 1.7, .5);
        from("repouso-costas", 8.6, 2.1, 2.0);
        from("repouso-quatro-blocos", 8.5, 1.62, -3.4);
        eye(8.7, 1.9, -.9);
        pause(8);
        play(GogglesMotion.LOWER);
        pause(30);
        shot("sessao-34");
        from("sessao", 7.5, 1.7, -1.3);
        from("sessao-quatro-blocos", 8.5, 1.62, -3.4);
        server(p -> p.serverLevel().setDayTime(18000));
        from("sessao-noite", 7.5, 1.7, -1.3);
        server(p -> p.serverLevel().setDayTime(5000));
        play(GogglesMotion.RAISE);
        pause(25);
        server(p -> p.setItemSlot(EquipmentSlot.HEAD, item("create_rc:fpv_goggles")));
        pause(10);
        from("sem-vinculo", 8.7, 1.9, -.9);
        // The local player's own screen comes down with the goggles, so the motion is seen on another player.
        server(p -> look(p, 7.5, Y + 1.62, 6.5, 7.5, Y + 1.62, 9));
        client(() -> {
            RemotePlayer other = new RemotePlayer(Minecraft.getInstance().level, new GameProfile(new UUID(3, 4), "review"));
            other.setId(-77);
            other.moveTo(7.5, Y, .5, 180, 0);
            other.setYHeadRot(180);
            other.setYBodyRot(180);
            other.setOldPosAndRot();
            other.setItemSlot(EquipmentSlot.HEAD, item("create_rc:fpv_goggles"));
            Minecraft.getInstance().level.addEntity(other);
        });
        pause(15);
        client(() -> GogglesPoses.apply(new UUID(3, 4), GogglesMotion.LOWER));
        pause(7);
        for (int i = 0; i < 8; i++) {
            shot("descendo-" + i, 1);
        }
        client(() -> GogglesPoses.apply(new UUID(3, 4), GogglesMotion.SET_UP));
        client(() -> GogglesPoses.apply(new UUID(3, 4), GogglesMotion.RAISE));
        pause(25);
        for (int tick : new int[]{1, 5, 9, 14, 18, 21, 24, 28, 33}) {
            client(() -> GogglesPoses.applyAt(new UUID(3, 4), GogglesMotion.PUT_ON_RIGHT, tick));
            shot("vestindo-" + tick, 1);
        }
        client(() -> Minecraft.getInstance().setCameraEntity(Minecraft.getInstance().player));
        client(() -> Minecraft.getInstance().options.hideGui = false); // it would hide the hands too
        pause(5);
        for (int tick : new int[]{3, 6, 8, 10, 14, 18, 23, 30}) {
            client(() -> GogglesPoses.applyAt(Minecraft.getInstance().player.getUUID(), GogglesMotion.PUT_ON_RIGHT, tick));
            shot("vestindo-primeira-pessoa-" + tick, 1);
        }
        client(() -> Minecraft.getInstance().setCameraEntity(Minecraft.getInstance().player));
    }

    /** The goggles in the slot this mod adds to Curios, over each of Minecraft's helmets, at rest and over the eyes. */
    private static void helmets() {
        watchPlayer();
        String[] all = {"leather", "chainmail", "iron", "golden", "diamond", "netherite", "turtle"};
        server(p -> p.getServer().getCommands().performPrefixedCommand(p.createCommandSourceStack().withPermission(4),
                "curios replace fpv_goggles 0 @s with create_rc:fpv_goggles[create_rc:rcu_binding=[I;0,1,0,2]"
                        + "]"));
        for (String helmet : all) {
            server(p -> p.setItemSlot(EquipmentSlot.HEAD, item("minecraft:" + helmet + "_helmet")));
            play(GogglesMotion.SET_UP);
            from(helmet + "-repouso", 8.7, 1.9, -.9);
            if (helmet.equals("iron") || helmet.equals("netherite")) {
                from(helmet + "-frente", 7.5, 1.7, -1.3);
                from(helmet + "-lado", 9.3, 1.7, .5);
            }
            play(GogglesMotion.SET_DOWN);
            from(helmet + "-sessao", 8.7, 1.9, -.9);
            if (helmet.equals("iron") || helmet.equals("netherite")) {
                from(helmet + "-sessao-frente", 7.5, 1.7, -1.3);
                from(helmet + "-sessao-costas", 8.6, 2.1, 2.0);
            }
        }
        client(() -> Minecraft.getInstance().setCameraEntity(Minecraft.getInstance().player));
    }

    /** Stands the player still and moves the view to an invisible armour stand. */
    private static void watchPlayer() {
        client(() -> {
            Minecraft.getInstance().options.hideGui = true;
            Minecraft.getInstance().options.setCameraType(CameraType.FIRST_PERSON);
        });
        server(p -> {
            ServerLevel l = p.serverLevel();
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
            look(p, 7.5, Y + 1.62, .5, 7.5, Y + 1.62, -9);
            EYE = new ArmorStand(l, 7.5, Y, -2);
            EYE.setInvisible(true);
            EYE.setNoGravity(true);
            l.addFreshEntity(EYE);
        });
        pause(20);
        client(() -> Minecraft.getInstance().setCameraEntity(Minecraft.getInstance().level.getEntity(EYE.getId())));
    }

    private static ArmorStand EYE;

    private static void play(GogglesMotion motion) {
        client(() -> GogglesPoses.apply(Minecraft.getInstance().player.getUUID(), motion));
    }

    /** Moves the armour stand's eye to {@code height} above the floor, looking at the player's face. */
    private static void eye(double x, double height, double z) {
        server(p -> {
            double dx = 7.5 - x;
            double dy = 1.65 - height;
            double dz = .3 - z;
            float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
            EYE.moveTo(x, Y + height - EYE.getEyeHeight(), z, yaw, (float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz))));
            EYE.setYHeadRot(yaw);
        });
    }

    private static void from(String name, double x, double height, double z) {
        eye(x, height, z);
        pause(12);
        shot(name);
    }

    private static void blocks() {
        client(() -> Minecraft.getInstance().options.hideGui = true);
        String rcu = "create_rc:remote_control_unit";
        server(p -> {
            spectate(p);
            ServerLevel l = p.serverLevel();
            put(l, 0, 0, state("create:redstone_link", "facing=up"));
            for (int x : new int[]{2, 6, 8, 10, 12, 14}) {
                put(l, x, 0, state(rcu));
            }
            put(l, 16, 0, state("create:content_observer"));
            put(l, 0, 8, state("simulated:laser_sensor", "facing=north"));
            put(l, 2, 8, state("create_rc:fpv_camera", "facing=north"));
            put(l, 4, 8, state("create_rc:fpv_camera", "facing=north", "observing=true"));
            put(l, 6, 8, state("create:mechanical_pump", "facing=north"));
            put(l, 8, 8, state("create_rc:fpv_camera", "facing=up"));
            put(l, 10, 8, state("create_rc:fpv_camera", "facing=east"));
            look(p, 7.5, Y + 3, -7, 7.5, Y + .8, 0);
        });
        pause(10);
        server(p -> {
            String[] antennas = {"copper_antenna", "brass_antenna", "dish_antenna", "ender_antenna"};
            for (int a = 0; a < antennas.length; a++) {
                install(p.serverLevel(), 6 + 2 * a, antennas[a]);
            }
            install(p.serverLevel(), 14, "brass_antenna");
            install(p.serverLevel(), 14, "gps_module");
        });
        pause(45);
        shot("bancada");
        view("rcu", 1.2, Y + 2.2, -2.2, 2.6, Y + .6, .5);
        view("antenas", 9.5, Y + 2.0, -3.6, 9.5, Y + 1.0, .5);
        view("gps", 13.4, Y + 2.3, -1.0, 14.5, Y + .8, .5);
        view("quatro-blocos", 2.5, Y + 2.0, -3.5, 2.5, Y + .5, .5);
        view("camera", 2.4, Y + 1.5, 6.0, 3.4, Y + .5, 8.4);
        view("camera-costas", 4.4, Y + 1.8, 11.4, 3, Y + .5, 8.5);
        server(p -> {
            String[] ids = {"create_rc:basic_controller", "create_rc:intermediate_controller", "create_rc:advanced_controller",
                    "create_rc:fpv_goggles", rcu, "create_rc:fpv_camera", "create_rc:gps_module", "create:linked_controller",
                    "create:goggles", "create_rc:copper_antenna", "create_rc:brass_antenna", "create_rc:dish_antenna",
                    "create_rc:ender_antenna", "create:redstone_link", "create:content_observer"};
            p.setGameMode(GameType.SURVIVAL);
            for (int i = 0; i < ids.length; i++) {
                p.getInventory().setItem(i, item(ids[i]));
            }
        });
        client(() -> Minecraft.getInstance().options.hideGui = false);
        pause(15);
        client(() -> Minecraft.getInstance().setScreen(new InventoryScreen(Minecraft.getInstance().player)));
        pause(10);
        shot("inventario");
    }

    private static void view(String name, double x, double y, double z, double tx, double ty, double tz) {
        server(p -> look(p, x, y, z, tx, ty, tz));
        pause(15);
        shot(name);
    }

    private static void camera(CameraType type) {
        client(() -> Minecraft.getInstance().options.setCameraType(type));
    }

    private static void press(int key) {
        client(() -> KeyMapping.click(InputConstants.Type.KEYSYM.getOrCreate(key)));
    }

    /* The world. */

    private static BlockState state(String id, String... props) {
        BlockState s = BuiltInRegistries.BLOCK.get(ResourceLocation.parse(id)).defaultBlockState();
        for (String p : props) {
            String[] kv = p.split("=");
            Property<?> property = s.getBlock().getStateDefinition().getProperty(kv[0]);
            if (property != null) {
                s = with(s, property, kv[1]);
            }
        }
        return s;
    }

    private static <T extends Comparable<T>> BlockState with(BlockState s, Property<T> p, String v) {
        return p.getValue(v).map(x -> s.setValue(p, x)).orElse(s);
    }

    private static ItemStack item(String id) {
        return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(id)));
    }

    private static void put(ServerLevel l, int x, int z, BlockState s) {
        l.setBlock(new BlockPos(x, Y, z), s, Block.UPDATE_ALL);
    }

    private static void install(ServerLevel l, int x, String id) {
        install(l, new BlockPos(x, Y, 0), id);
    }

    private static void install(ServerLevel l, BlockPos pos, String id) {
        var be = (RemoteControlUnitBlockEntity) l.getBlockEntity(pos);
        ItemStack stack = item("create_rc:" + id);
        for (int i = 0; i < be.upgrades().getContainerSize(); i++) {
            if (be.upgrades().getItem(i).isEmpty() && be.upgrades().canPlaceItem(i, stack)) {
                be.upgrades().setItem(i, stack);
                return;
            }
        }
        System.out.println("REVIEW NO SLOT " + id);
    }

    private static void fly(ServerPlayer p) {
        p.setGameMode(GameType.CREATIVE);
        p.getAbilities().flying = true;
        p.onUpdateAbilities();
    }

    private static void spectate(ServerPlayer p) {
        p.setGameMode(GameType.SPECTATOR);
        p.getAbilities().flying = true;
        p.onUpdateAbilities();
    }

    private static void look(ServerPlayer p, double x, double y, double z, double tx, double ty, double tz) {
        double dx = tx - x;
        double dy = ty - y;
        double dz = tz - z;
        p.setDeltaMovement(Vec3.ZERO);
        p.teleportTo(p.serverLevel(), x, y - p.getEyeHeight(), z, (float) Math.toDegrees(Math.atan2(-dx, dz)),
                (float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz))));
    }

    private static void open(Minecraft mc) {
        opened = true;
        LevelSettings settings = new LevelSettings("review", GameType.CREATIVE, false, Difficulty.PEACEFUL, true,
                new GameRules(), WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel("review", settings, new WorldOptions(1L, PIECE.equals(MEDIA_KIT), false),
                r -> r.registryOrThrow(Registries.WORLD_PRESET)
                        .getHolderOrThrow(PIECE.equals(MEDIA_KIT) ? WorldPresets.NORMAL : WorldPresets.FLAT).value()
                        .createWorldDimensions(), mc.screen);
    }

    /** Punchy! Moves opens its guide on the first look in third person, which pauses the game and covers the shots. */
    @SubscribeEvent
    static void noGuides(net.neoforged.neoforge.client.event.ScreenEvent.Opening event) {
        if (event.getNewScreen() != null && event.getNewScreen().getClass().getName().startsWith("punchy")) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (PIECE.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (++wall > TIMEOUT_TICKS) {
            System.out.println("REVIEW TIMEOUT");
            mc.stop();
            return;
        }
        if (!opened) {
            if (mc.screen instanceof TitleScreen && mc.getOverlay() == null) {
                script();
                open(mc);
            }
            return;
        }
        if (t > 9 && mc.level == null) {
            System.out.println("REVIEW STOPPED: the game left the world");
            mc.stop();
            return;
        }
        var server = mc.getSingleplayerServer();
        if (server == null || mc.player == null || mc.getOverlay() != null || t < 9 && mc.screen != null) {
            return;
        }
        Gate gate = GATES.get(t + 1);
        if (gate != null && !gate.ready().getAsBoolean()) {
            wall--; // the gate has its own limit
            if (++waited < gate.timeout()) {
                return;
            }
            System.out.println("REVIEW WAITED TOO LONG at tick " + (t + 1));
        }
        waited = 0;
        int now = ++t;
        for (Step step : STEPS) {
            if (step.tick() != now) {
                continue;
            }
            if (step.client() != null) {
                step.client().run();
            } else {
                server.execute(() -> step.server().accept(server.getPlayerList().getPlayers().getFirst()));
            }
        }
    }
}
