package com.radaeli.create_rc.poc.review;

import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.platform.InputConstants;
import dev.ryanhcode.sable.api.SubLevelAssemblyHelper;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.companion.math.BoundingBox3i;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomModelData;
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

import com.radaeli.create_rc.client.fpv.GogglesPoses;
import com.radaeli.create_rc.fpv.goggles.GogglesMotion;
import com.radaeli.create_rc.pairing.RcuBinding;
import com.radaeli.create_rc.rcu.RcuUpgradeService;
import com.radaeli.create_rc.rcu.RemoteControlUnitBlock;
import com.radaeli.create_rc.rcu.RemoteControlUnitBlockEntity;
import com.radaeli.create_rc.registry.ModContent;

import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.Set;
import java.util.HashSet;
import java.util.function.Consumer;

/**
 * Takes the in-game captures of the visual reviews (docs/PLANO-REMODELAGEM-VISUAL.md): opens a disposable flat world,
 * walks a list of steps at fixed ticks with a fixed camera and light, writes PNGs and quits. Started by
 * blockbench/tools/compare_in_game.py, or by {@code gradlew runVisualReview -Ppiece=<id>}:
 * {@code <controller id>} and
 * {@code remote_control_unit}, {@code fpv_camera} and {@code fpv_goggles} compare the original with its preview, {@code blocks} takes the bench of blocks.
 */
@EventBusSubscriber(modid = "create_rc_poc", value = Dist.CLIENT)
public final class VisualReview {
    private static final String PIECE = System.getProperty("create_rc.review.piece", "");
    private static final int Y = 150;
    private static final int TIMEOUT_TICKS = 3000;

    private record Step(int tick, Runnable client, Consumer<ServerPlayer> server) {
    }

    private static final List<Step> STEPS = new ArrayList<>();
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
        } else if (PIECE.equals("remote_control_unit")) {
            rcu();
        } else if (PIECE.equals("rcu_antennas")) {
            antennas();
        } else if (PIECE.equals("rcu_selection")) {
            selection();
        } else if (PIECE.equals("fpv_camera")) {
            fpvCamera();
        } else if (PIECE.equals("fpv_goggles_helmets")) {
            helmets();
        } else if (PIECE.equals("fpv_goggles")) {
            goggles();
        } else if (PIECE.equals("rcu_gps")) {
            gps();
        } else {
            controller(PIECE);
        }
        pause(10);
        client(() -> Minecraft.getInstance().stop());
    }

    private static void controller(String id) {
        client(() -> Minecraft.getInstance().options.hideGui = true);
        server(p -> {
            // Side by side on a wall: the original, the preview and Create's Linked Controller.
            ItemStack[] stacks = {item("create_rc:" + id), preview(id), item("create:linked_controller")};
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
        for (boolean preview : new boolean[]{false, true}) {
            String suffix = preview ? "-previa" : "-original";
            ItemStack stack = preview ? preview(id) : item("create_rc:" + id);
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
            shot("mao" + suffix);
            server(p -> {
                p.getInventory().setItem(p.getInventory().selected, ItemStack.EMPTY);
                p.setItemSlot(EquipmentSlot.CHEST, stack.copy());
            });
            camera(CameraType.THIRD_PERSON_FRONT);
            pause(30);
            shot("vestido" + suffix);
            press(InputConstants.KEY_U);
            pause(12);
            shot("abrindo" + suffix);
            pause(30);
            shot("em-uso" + suffix);
            camera(CameraType.FIRST_PERSON);
            pause(12);
            shot("primeira-pessoa" + suffix);
            press(InputConstants.KEY_U);
            pause(35);
        }
    }

    /** The RCU and its preview: bare, with each antenna, piloted, its dipoles sinking, and its outline. */
    private static void rcu() {
        client(() -> Minecraft.getInstance().options.hideGui = true);
        String[] ids = {"create_rc:remote_control_unit", "create_rc:new_remote_control_unit"};
        int[] starts = {0, 13};
        server(p -> {
            spectate(p);
            ServerLevel l = p.serverLevel();
            for (int k = 0; k < 2; k++) {
                for (int i = 0; i < 6; i++) {
                    put(l, starts[k] + 2 * i, 0, state(ids[k]));
                }
                put(l, 2 + 2 * k, 8, state(ids[k]));
            }
            put(l, 0, 8, state("create:redstone_link", "facing=up"));
            put(l, 6, 8, state("create:content_observer"));
            look(p, 3.5, Y + 2.2, 4.4, 3.5, Y + .5, 8.5);
        });
        pause(10);
        server(p -> {
            String[] antennas = {"copper_antenna", "brass_antenna", "dish_antenna", "aether_antenna"};
            for (int x : starts) {
                for (int a = 0; a < antennas.length; a++) {
                    install(p.serverLevel(), x + 2 + 2 * a, antennas[a]);
                }
                install(p.serverLevel(), x + 4, "gps_module");
            }
        });
        pause(45);
        shot("contexto");
        for (int k = 0; k < 2; k++) {
            int x = starts[k];
            String suffix = k == 0 ? "-original" : "-previa";
            view("perto" + suffix, x - .8, Y + 2.0, -1.9, x + .5, Y + .6, .5);
            view("quatro-blocos" + suffix, x + .5, Y + 1.62, -3.5, x + .5, Y + .6, .5);
            view("antenas" + suffix, x + 5.5, Y + 2.0, -4.2, x + 5.5, Y + 1.0, .5);
            view("costas" + suffix, x + 4.5 + 1.6, Y + 2.2, 2.7, x + 4.5, Y + .8, .5);
            // Piloted, on this client only: the server would put an RCU without a pilot out again.
            BlockPos last = new BlockPos(x + 10, Y, 0);
            BlockState piloted = state(ids[k], "powered=true");
            client(() -> Minecraft.getInstance().level.setBlock(last, piloted, 3));
            view("com-piloto" + suffix, x + 10.5, Y + 1.62, -3.5, x + 10.5, Y + .6, .5);
            server(p -> {
                p.setGameMode(GameType.CREATIVE);
                p.getAbilities().flying = true;
                p.onUpdateAbilities();
            });
            client(() -> Minecraft.getInstance().options.hideGui = false);
            view("selecao" + suffix, x - .8, Y + 2.0, -1.9, x + .5, Y + .5, .5);
            client(() -> Minecraft.getInstance().options.hideGui = true);
            server(VisualReview::spectate);
            server(p -> {
                look(p, x + .2, Y + 1.7, -1.4, x + .5, Y + .8, .5);
                install(p.serverLevel(), x, "copper_antenna");
            });
            pause(6);
            shot("recolhendo" + suffix);
        }
    }

    /**
     * The four antennas and their preview; then the dish following the player, once from a vehicle at an odd angle, and
     * the aether antenna fitting, at rest and piloted. The player flies in creative: the dish ignores spectators.
     */
    private static void antennas() {
        client(() -> Minecraft.getInstance().options.hideGui = true);
        String[] ids = {"create_rc:remote_control_unit", "create_rc:new_remote_control_unit"};
        String[] antennas = {"copper_antenna", "brass_antenna", "dish_antenna", "aether_antenna"};
        int[] starts = {0, 11};
        server(p -> {
            fly(p);
            look(p, 3.5, Y + 2, -4, 3.5, Y + 1, .5);
            ServerLevel l = p.serverLevel();
            for (int k = 0; k < 2; k++) {
                for (int i = 0; i < 4; i++) {
                    put(l, starts[k] + 2 * i, 0, state(ids[k]));
                }
            }
            raft(l, new BlockPos(15, Y + 3, -7), ids[1], "dish_antenna");
        });
        pause(10);
        server(p -> {
            for (int x : starts) {
                for (int a = 0; a < 3; a++) {
                    install(p.serverLevel(), x + 2 * a, antennas[a]);
                }
            }
            install(p.serverLevel(), 6, antennas[3]);
        });
        pause(30);
        int dish = starts[1] + 4;
        int crystal = starts[1] + 6;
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
        for (int k = 0; k < 2; k++) {
            int x = starts[k];
            String suffix = k == 0 ? "-original" : "-previa";
            server(p -> look(p, x + 3.5, Y + 2.0, -3.4, x + 3.5, Y + 1.1, .5));
            pause(62);
            shot("conjunto" + suffix);
            view("quatro-blocos" + suffix, x + 3.5, Y + 1.62, -4.5, x + 3.5, Y + 1.1, .5);
        }
        // Always from where the player is: a dish that aims shows its face in every one of these.
        server(p -> look(p, dish - 1.6, Y + 1.9, -1.2, dish + .5, Y + 1.6, .5));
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
        for (int x : new int[]{dish, crystal}) {
            server(p -> {
                look(p, x + .5, Y + 1.6, -1.6, x + .5, Y + 1, .5);
                System.out.println("REVIEW MENU " + RcuUpgradeService.open(p,
                        ((RemoteControlUnitBlockEntity) p.serverLevel().getBlockEntity(new BlockPos(x, Y, 0))).rcuId()));
            });
            pause(40);
            shot("menu-" + (x == dish ? "t3" : "t4"));
            server(ServerPlayer::closeContainer);
            pause(5);
        }
    }

    /**
     * The preview's heading ring alone and under each antenna, beside the original's compass, from around and above;
     * being fitted, piloted, and on a vehicle at an odd angle. The red mark is north, towards negative z.
     */
    private static void gps() {
        client(() -> Minecraft.getInstance().options.hideGui = true);
        String[] ids = {"create_rc:new_remote_control_unit", "create_rc:remote_control_unit"};
        String[] antennas = {"copper_antenna", "brass_antenna", "dish_antenna", "aether_antenna"};
        server(p -> {
            fly(p);
            look(p, 4.5, Y + 2, -4, 4.5, Y + 1, .5);
            ServerLevel l = p.serverLevel();
            for (int i = 0; i < 5; i++) {
                put(l, 2 * i, 0, state(ids[0]));
            }
            put(l, 12, 0, state(ids[1]));
            put(l, 14, 0, state(ids[1]));
            raft(l, new BlockPos(15, Y + 3, -7), ids[0], "brass_antenna", "gps_module");
        });
        pause(10);
        server(p -> {
            ServerLevel l = p.serverLevel();
            for (int a = 0; a < 4; a++) {
                install(l, 2 + 2 * a, antennas[a]);
                install(l, 2 + 2 * a, "gps_module");
            }
            install(l, 12, "gps_module");
            install(l, 14, "brass_antenna");
            install(l, 14, "gps_module");
        });
        server(p -> look(p, -.3, Y + 1.9, -1.0, .5, Y + .8, .5));
        pause(30);
        server(p -> install(p.serverLevel(), 0, "gps_module"));
        pause(3);
        for (int i = 0; i < 8; i++) {
            shot("instalando-" + i);
        }
        pause(20);
        view("sozinho-previa", 1.2, Y + 2.1, -.9, .5, Y + .8, .5);
        view("sozinho-original", 13.2, Y + 2.1, -.9, 12.5, Y + .8, .5);
        view("com-antena-previa", 5.2, Y + 2.1, -.9, 4.5, Y + .9, .5);
        view("com-antena-original", 15.2, Y + 2.1, -.9, 14.5, Y + .9, .5);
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
            System.out.println("REVIEW MENU " + RcuUpgradeService.open(p,
                    ((RemoteControlUnitBlockEntity) p.serverLevel().getBlockEntity(piloted)).rcuId()));
        });
        pause(40);
        shot("menu");
    }

    /** The outline: the preview with no antenna, with the GPS and with each antenna, then the original without and with one. */
    private static void selection() {
        String[] ids = {"create_rc:new_remote_control_unit", "create_rc:remote_control_unit"};
        String[][] fitted = {{}, {"gps_module"}, {"copper_antenna"}, {"brass_antenna", "gps_module"}, {"dish_antenna"},
                {"aether_antenna", "gps_module"}, {}, {"brass_antenna"}};
        server(p -> {
            fly(p);
            for (int i = 0; i < fitted.length; i++) {
                put(p.serverLevel(), 2 * i, 0, state(ids[i < 6 ? 0 : 1]));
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
    private static void raft(ServerLevel l, BlockPos raft, String rcu, String... upgrades) {
        l.setBlock(new BlockPos(raft.getX() + 1, Y, raft.getZ()), Blocks.STONE_SLAB.defaultBlockState(), 2);
        Set<BlockPos> blocks = new HashSet<>();
        BlockPos.betweenClosed(raft.offset(-1, 0, -1), raft.offset(1, 0, 1)).forEach(pos -> {
            l.setBlock(pos, Blocks.OAK_PLANKS.defaultBlockState(), 2);
            blocks.add(pos.immutable());
        });
        l.setBlock(raft.above(), state(rcu), Block.UPDATE_ALL);
        blocks.add(raft.above());
        for (String upgrade : upgrades) {
            install(l, raft.above(), upgrade);
        }
        ServerSubLevel subLevel = SubLevelAssemblyHelper.assembleBlocks(l, raft, blocks, new BoundingBox3i(
                raft.getX() - 1, raft.getY(), raft.getZ() - 1, raft.getX() + 1, raft.getY() + 1, raft.getZ() + 1));
        RigidBodyHandle.of(subLevel).addLinearAndAngularVelocity(new Vector3d(), new Vector3d(0, 1.6, 0));
    }

    /** The camera and its preview: both states from every side, the six directions, the outline and the FOV box. */
    private static void fpvCamera() {
        client(() -> Minecraft.getInstance().options.hideGui = true);
        String[] ids = {"create_rc:fpv_camera", "create_rc:new_fpv_camera"};
        String[] suffixes = {"-original", "-previa"};
        String[] ways = {"north", "south", "east", "west", "up", "down"};
        server(p -> {
            spectate(p);
            ServerLevel l = p.serverLevel();
            put(l, 0, 0, state("simulated:laser_sensor", "facing=north"));
            for (int k = 0; k < 2; k++) {
                put(l, 2 + 2 * k, 0, state(ids[k], "facing=north"));
                put(l, 12 + 4 * k, 0, state(ids[k], "facing=north"));
                put(l, 14 + 4 * k, 0, state(ids[k], "facing=north", "observing=true"));
            }
            put(l, 6, 0, state("create:mechanical_pump", "facing=north"));
            for (int i = 0; i < ways.length; i++) {
                put(l, 2 * i, 8, state(ids[1], "facing=" + ways[i], "observing=true"));
            }
        });
        pause(20);
        view("contexto", 3.5, Y + 2, -3.4, 3.5, Y + .5, .5);
        view("seis-direcoes", 5.5, Y + 3.4, 3.2, 5.5, Y + .4, 8.5);
        view("seis-direcoes-costas", 5.5, Y + 3.4, 13.8, 5.5, Y + .4, 8.5);
        for (int k = 0; k < 2; k++) {
            int x = 12 + 4 * k;
            view("perto" + suffixes[k], x - .5, Y + 1.7, -1.3, x + .5, Y + .5, .5);
            view("transmitindo" + suffixes[k], x + 1.5, Y + 1.7, -1.3, x + 2.5, Y + .5, .5);
            view("quatro-blocos" + suffixes[k], x + 1.5, Y + 1.62, -3.5, x + 1.5, Y + .5, .5);
            view("quatro-blocos-costas" + suffixes[k], x + 1.5, Y + 1.62, 4.5, x + 1.5, Y + .5, .5);
            view("lado" + suffixes[k], x + 4.0, Y + 1.8, -1.0, x + 2.5, Y + .5, .5);
        }
        client(() -> Minecraft.getInstance().options.hideGui = false);
        server(p -> {
            fly(p);
            p.getInventory().setItem(p.getInventory().selected, item("create:wrench"));
        });
        for (int k = 0; k < 2; k++) {
            int x = 12 + 4 * k;
            view("contorno" + suffixes[k], x - .6, Y + 1.8, -1.2, x + .5, Y + .5, .4);
            view("caixa-fov" + suffixes[k], x + .9, Y + 1.63, 2.6, x + .5, Y + .5, 1);
        }
    }

    /**
     * The goggles on the player's head, original and preview, seen from an invisible armour stand. The poses are played
     * on this client alone, without a session.
     */
    private static void goggles() {
        watchPlayer();
        for (boolean preview : new boolean[]{false, true}) {
            String suffix = preview ? "-previa" : "-original";
            server(p -> {
                ItemStack stack = preview ? preview("fpv_goggles") : item("create_rc:fpv_goggles");
                stack.set(ModContent.RCU_BINDING.get(), new RcuBinding(new UUID(1, 2)));
                p.setItemSlot(EquipmentSlot.HEAD, stack);
            });
            pause(10);
            from("repouso" + suffix, 7.5, 1.7, -1.3);
            from("repouso-34" + suffix, 8.7, 1.9, -.9);
            from("repouso-lado" + suffix, 9.3, 1.7, .5);
            from("repouso-costas" + suffix, 8.6, 2.1, 2.0);
            from("repouso-quatro-blocos" + suffix, 8.5, 1.62, -3.4);
            eye(8.7, 1.9, -.9);
            pause(8);
            play(GogglesMotion.LOWER);
            pause(30);
            shot("sessao-34" + suffix);
            from("sessao" + suffix, 7.5, 1.7, -1.3);
            from("sessao-quatro-blocos" + suffix, 8.5, 1.62, -3.4);
            server(p -> p.serverLevel().setDayTime(18000));
            from("sessao-noite" + suffix, 7.5, 1.7, -1.3);
            server(p -> p.serverLevel().setDayTime(5000));
            play(GogglesMotion.RAISE);
            pause(25);
        }
        server(p -> p.setItemSlot(EquipmentSlot.HEAD, preview("fpv_goggles")));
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
            other.setItemSlot(EquipmentSlot.HEAD, preview("fpv_goggles"));
            Minecraft.getInstance().level.addEntity(other);
        });
        pause(15);
        client(() -> GogglesPoses.apply(new UUID(3, 4), GogglesMotion.LOWER));
        pause(7);
        for (int i = 0; i < 8; i++) {
            shot("descendo-" + i, 1);
        }
        client(() -> Minecraft.getInstance().setCameraEntity(Minecraft.getInstance().player));
    }

    /** The goggles in the slot this mod adds to Curios, over each of Minecraft's helmets, at rest and over the eyes. */
    private static void helmets() {
        watchPlayer();
        String[] all = {"leather", "chainmail", "iron", "golden", "diamond", "netherite", "turtle"};
        for (boolean preview : new boolean[]{false, true}) {
            String suffix = preview ? "-previa" : "-original";
            server(p -> p.getServer().getCommands().performPrefixedCommand(p.createCommandSourceStack().withPermission(4),
                    "curios replace fpv_goggles 0 @s with create_rc:fpv_goggles[create_rc:rcu_binding=[I;0,1,0,2]"
                            + (preview ? ",custom_model_data=1]" : "]")));
            for (String helmet : all) {
                server(p -> p.setItemSlot(EquipmentSlot.HEAD, item("minecraft:" + helmet + "_helmet")));
                play(GogglesMotion.SET_UP);
                from(helmet + "-repouso" + suffix, 8.7, 1.9, -.9);
                if (helmet.equals("iron") || helmet.equals("netherite")) {
                    from(helmet + "-frente" + suffix, 7.5, 1.7, -1.3);
                    from(helmet + "-lado" + suffix, 9.3, 1.7, .5);
                }
                play(GogglesMotion.SET_DOWN);
                from(helmet + "-sessao" + suffix, 8.7, 1.9, -.9);
                if (helmet.equals("iron") || helmet.equals("netherite")) {
                    from(helmet + "-sessao-frente" + suffix, 7.5, 1.7, -1.3);
                    from(helmet + "-sessao-costas" + suffix, 8.6, 2.1, 2.0);
                }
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
            String[] antennas = {"copper_antenna", "brass_antenna", "dish_antenna", "aether_antenna"};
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
                    "create_rc:aether_antenna", "create:redstone_link", "create:content_observer"};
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

    /** What {@code /give @s create_rc:<id>[custom_model_data=1]} gives (TransmitterLook). */
    private static ItemStack preview(String id) {
        ItemStack stack = item("create_rc:" + id);
        stack.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(1));
        return stack;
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
        mc.createWorldOpenFlows().createFreshLevel("review", settings, new WorldOptions(1L, false, false),
                r -> r.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value()
                        .createWorldDimensions(), mc.screen);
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
        var server = mc.getSingleplayerServer();
        if (server == null || mc.player == null || mc.getOverlay() != null || t < 9 && mc.screen != null) {
            return;
        }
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
