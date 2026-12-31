# Create: RC

An addon for **Create**, **Sable** and **Create Aeronautics**

> **Alpha:** Create: RC is in early testing. Expect bugs and changes between versions, and back up your world before installing it.

---

## WHAT IT IS?

You built a plane, a drone or a truck with **Create Aeronautics**, and its **Linked Controller** stops answering as soon as it flies too far. **Create: RC** turns it into a real remote-controlled vehicle: put a **Remote Control Unit** (**RCU**) on board, link your controller to it, and fly it through the camera on its nose, thousands of blocks away.

The mod adds **3 wearable transmitters**, **FPV cameras and goggles**, **4 antennas** and a **GPS Module**. Your vehicle keeps using the **Redstone Links** it already has, and **Create**'s own **Linked Controller** can pilot it too. While you fly, the vehicle and the terrain around it stay loaded, so it does not freeze when it leaves your view distance.

---

## WHAT CAN IT DO?

### Remote Control Unit

- **What it does:** The heart of the vehicle. Controllers and goggles link to it, and your signals reach every **Redstone Link** receiver on board. Click the title on its screen to give it a name.
- **Highlights:** Signals also reach parts joined to the vehicle by a **swivel bearing**, **spring**, **rope** or **docking connector**, such as tilting wings · other vehicles nearby do not hear them.
- **Controls:** **Right-Click** opens its screen, with the antenna and GPS slots, who can connect (**everyone**, **only the owner**, or **a list of players**) and an optional redstone output while someone is piloting.
- **Crafting:** On a **Crafting Table**, with no brass needed.

### Transmitters

- **What it does:** Radio controllers you wear on your chest and raise with **`U`**. They send on/off buttons and analog sticks to any frequency you choose.
- **Highlights:** **T1** has 8 buttons and 1 stick · **T2** has 16 buttons, 2 sticks and 2 triggers · **T3** is a briefcase with 22 buttons, 2 sticks, 2 triggers and a **40-key keypad** in its lid.
- **Controls:** Keyboard, mouse or gamepad · **`I`** opens the configuration, where **Find links** picks up the receivers of the vehicle, **Pick signal** lists the ones around you by name and **Copy from…** takes the setup of another controller · **Right-Click** a **Redstone Link** with a transmitter in hand to assign its frequency to a control.
- **Crafting:** **T1** on a **Crafting Table**. **T2** and **T3** are upgrades of the previous one and keep its setup and its link to the RCU; the **T3** also takes a **Linked Typewriter** for its keypad.

### Label Gun

- **What it does:** Gives names to your signals. Label a **Redstone Link** as "Landing gear" and you no longer have to remember its two items.
- **Highlights:** Works on vehicles and in the world · any **Goggles** show the label when you look at the link · **Pick signal** in a transmitter's configuration lists the signals of the vehicle and of the links near you by label, and then the ones without a label, by the block they are placed on.
- **Controls:** **Right-Click** a **Redstone Link** to see its signal and write, change or remove its label.
- **Crafting:** On a **Crafting Table**.

### FPV

- **What it does:** Wear the **FPV Goggles** and see through the **FPV Cameras** of your vehicle, even from very far away.
- **Highlights:** Several cameras per vehicle · field of view from `30` to `110`, set on the camera with a **Wrench** or changed while you watch · the angle of each camera, set with a **Wrench** on its side arms · the goggles also show what **Engineer's Goggles** show · a HUD with link, latency, speed, altitude and the controls you are holding, and every element can be moved, resized or turned off.
- **Controls:** **`Y`** turns the view on or off · **`←`** / **`→`** change camera · **`-`** / **`=`** / **`0`** change the field of view · **`H`** edits the HUD while you are watching · **Sneak** while placing a camera to flip its base, for example to stand it on the floor.
- **Crafting:** The camera and the goggles on a **Crafting Table**, with no brass needed. The goggles are made from **Engineer's Goggles**.

### Antennas & GPS

- **What it does:** An antenna in the RCU sets how far you can fly in FPV. The **GPS Module** adds a compass, the coordinates and the distance of the vehicle to your HUD.
- **Highlights:** **Copper Antenna** `512` blocks · **Brass Antenna** `2048` blocks · **Dish Antenna** `4096` blocks · **Ender Antenna** without limit, even from another dimension.
- **Controls:** Place them in the slots of the RCU's screen. Near the end of the range the picture fills with static; beyond it the link drops, and it returns when you are back in range.
- **Crafting:** **Copper Antenna** and **GPS Module** on a **Crafting Table**, **Brass Antenna** by **Sequenced Assembly**, **Dish** and **Ender Antenna** with **Mechanical Crafters**. Each antenna is made from the previous one.

---

## HOW DO I USE IT?

1. **Prepare the vehicle:** Place an **RCU**, an **FPV Camera** and your **Redstone Link** receivers on it, and assemble it.
2. **Install an antenna:** **Right-Click** the RCU and put an antenna in its slot. Add a **GPS Module** if you have one.
3. **Link your gear:** **Shift + Right-Click** the RCU with a transmitter (or a **Linked Controller**), and again with the **FPV Goggles**.
4. **Put it on:** Wear the goggles on your head, and use the transmitter from your hand to wear it on your chest.
5. **Set the controls:** Press **`I`** and choose the frequency of each control, or use **Find links** to pick up the receivers of the vehicle.
6. **Fly:** Press **`Y`** to see through the camera and **`U`** to raise the transmitter.

> **Heads up:** the range of an antenna only applies while you are watching through the **FPV Goggles**. Without them, your controllers work within **Create**'s own **Redstone Link** range. The RCU can only be piloted on a vehicle: fixed in the world, it serves FPV cameras up to `32` blocks away.

---

## CAN I CONFIGURE IT?

Yes. Server options live in `create_rc-server.toml`, and your HUD layout is saved in `config/create_rc-fpv-hud.json`.

| Option | Side | Default | What it does |
| :--- | :--- | :--- | :--- |
| `tier1Blocks` / `tier2Blocks` / `tier3Blocks` | Server | `512` / `2048` / `4096` | Range of the Copper, Brass and Dish Antennas, in blocks |
| `tier4Unlimited` / `tier4Blocks` | Server | `true` / `16384` | Whether the Ender Antenna has no limit, and its range when it has one |
| `unlimitedCrossesDimensions` | Server | `true` | Whether an unlimited antenna reaches other dimensions |
| `remoteLoading` | Server | `true` | Whether vehicles in use stay loaded far from players |
| `maxSublevelsPerPlayer` / `maxSublevelsGlobal` | Server | `2` / `16` | How many vehicles can be kept loaded, per player and in total |
| `allowTerrainGeneration` | Server | `true` | Whether a remote vehicle can generate new terrain |
| `viewDistance` | Server | `8` | How far you see around a camera in another dimension or very far away, in chunks |
| `nearbyRange` | Server | `64` | How far from you **Pick signal** finds links outside your vehicle, in blocks. `0` lists only the vehicle's |
| `maxSessions` | Server | `16` | How many players can watch through cameras at the same time |

---

## REQUIREMENTS

- **Minecraft:** `1.21.1`
- **Mod Loader:** NeoForge `21.1.265+`
- **Required:** **Create** `6.0.10+` (`<6.1.0`), **Sable** `2.0.5+` (`<2.1.0`), **Create Aeronautics** `1.3.2+` (`<1.4.0`) and, on the client, **R-UI Lib** `0.15.0+`
- **Optional:** **Create: Tweaked Controllers** `1.2.7+` (pilot with its controller), **Curios API** `9.6.1+` (extra slots for the goggles and the transmitter), **FTB Chunks** `2101.1.22+` (claims protect the RCUs inside them), **Punchy!** `3.2+` and **Punchy! Moves** (their arms play the transmitter and goggles animations)
- **Environment:** Client and server

---

## FOUND A BUG?

Open an issue at the [issue tracker](https://github.com/radaeli-mc-mods/mc-create-rc/issues) and include:

- The versions of Minecraft, NeoForge, Create, Sable, Create Aeronautics and Create: RC, and the optional mods you have installed.
- What you were doing, which controller you were using, and how far you were from the vehicle.
- Your `latest.log`, and the crash report if the game crashed.

---

## CAN I USE THIS IN A MODPACK?

Yes, as long as the pack downloads **Create: RC** from CurseForge. The mod is **All Rights Reserved**: do not re-upload it or redistribute modified versions.

---

*Made by Radaeli. See the [changelog](https://github.com/radaeli-mc-mods/mc-create-rc/blob/main/CHANGELOG.md) and the [third-party notices](https://github.com/radaeli-mc-mods/mc-create-rc/blob/main/THIRD_PARTY_NOTICES.md).*
