# Changelog

All notable player-facing changes to Create: RC are listed here, following [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).

## [0.2.4] - 2027-01-01

### Changed

- Changed the view of an FPV camera to turn smoothly to a new angle instead of cutting to it. Switching to another camera is still immediate.
- Changed the required R-Ui Lib to 0.18.0 or newer.

### Fixed

- Fixed the head of the FPV camera jumping at the start of a turn, most of all at a low frame rate.
- Fixed the antennas, the dipoles and the GPS marks of the RCU jumping on a server that lags.

## [0.2.3] - 2026-12-31

### Added

- Added placing the RCU on walls and ceilings. Its antennas, its GPS ring and its outline follow the side it is on.
- Added picking up the RCU and the FPV camera with Create's wrench: sneak and right-click, as with Create's own blocks.

### Changed

- Changed the Dish Antenna to follow only the player whose controller is connected to the RCU. It returns to its resting position when they disconnect.
- Changed the textures of every block, antenna, transmitter and item to sit closer to Create: the grey parts recall Andesite Alloy, the wood Andesite Casing, the yellow parts are a warmer brass, and the copper has the bands of Create's pipes and tanks.
- Changed the item icons to the same tones.
- Changed the Label Gun to a simpler model, without the paper roll on top.

### Removed

- Removed the small antenna of the FPV camera, which stayed still when the camera turned.
- Removed the link light on the front of the FPV goggles, and the one on their battery. The one on the side stays.

### Fixed

- Fixed the image of an FPV camera on a floor or ceiling being upside down when the camera was turned back.

## [0.2.2] - 2026-12-31

### Added

- Added the Label Gun: right-click a Redstone Link to see its signal and give it a name, on a vehicle or in the world.
- Added the label of a Redstone Link to what goggles show when you look at it.
- Added Pick signal to the transmitter configuration screen: a list of the signals on your vehicle and near you, by label. The unlabelled ones come last, each with the block its Redstone Link is placed on.
- Added an angle to the FPV camera, set with a wrench on its side arms. A camera on the floor can now look forward.
- Added Create's goggle information to the FPV goggles: they show what Engineer's Goggles show.
- Added a 3D model for the FPV goggles in the hand, on the ground, and in item frames; you hold them by the side of the frame.
- Added crafting recipes for the RCU, the FPV camera, and the FPV goggles.

### Changed

- Changed placing an FPV camera while sneaking to flip it, so that its base sits on the block you click.
- Changed the boxes on the side arms of the FPV camera to set its angle; the field of view is on its other faces.
- Changed using a transmitter from the hand to swap it with the one you are wearing. A raised transmitter has to be lowered first.
- Changed the animation for putting the goggles on to start from the hand that holds them.
- Changed the recipe of the basic transmitter to take an Analog Lever instead of Andesite Alloy, and the advanced one to take a Linked Typewriter for its keypad.

### Fixed

- Fixed the goggles flashing on the head for an instant before the animation for putting them on started.
- Fixed the Ender Antenna being impossible to craft in survival: it asked for Pearlescent Levitite, which cannot be collected. It now takes Eyes of Ender and a Levitite Blend Bucket.
- Fixed flickering surfaces on the goggles' strap while you put them on, and on the Basic Controller's switches with the stick pushed forward.

## [0.2.1] - 2026-12-30

### Added

- Added an animation for putting the FPV goggles on from the hand.
- Added names for RCUs: click the title on the RCU's screen to rename it. The name also shows on linked gear and in the FPV HUD.
- Added descriptions to the RCU, camera, goggles, transmitters, antennas, and GPS module: what each one is on its tooltip, and how to use it while holding Shift.
- Added sounds for widening and narrowing the field of view, and for reaching its limits.
- Added the field of view box to the camera's other faces.

### Changed

- Changed the default controls so that the left stick of every transmitter uses `WASD`; the d-pad of the basic transmitter now uses `IJKL`.
- Changed copying from a Linked Controller to put its directions on the left stick.
- Changed the field of view set while watching to last only until you leave FPV; the camera's own setting always applies when you come back.
- Changed the FPV HUD to show a single link reading, the weaker of the antenna's and the picture's.
- Redrew the FPV HUD's compass with the eight directions as upright letters around a smooth ring.
- Moved the bottom elements of the default FPV HUD inside its corner brackets.
- Changed the transmitter drawing in the FPV HUD to move the stick itself in the direction you push it.
- Shortened the transition into FPV from 2 seconds to 1.
- Hid the crosshair while watching through a camera.

### Fixed

- Fixed goggles and transmitters being duplicated when put on from the hand in creative mode.
- Fixed the goggles and transmitter indicators blinking when the HUD slides out and back.

## [0.2.0] - 2026-12-30

### Added

- Added remote control of Redstone Links on parts joined to the RCU's vehicle by swivel bearings, springs, ropes, or docking connectors.
- Added receivers on those joined parts to the transmitters' receiver discovery.
- Added a live stick test and a tab for each stick to the transmitter configuration screen.
- Added dragging whole signals from one control to another on the transmitter configuration screen.

### Changed

- Remodelled the RCU, antennas, GPS module, FPV camera, FPV goggles, transmitters, and their item icons.
- Turned the advanced controller into a briefcase that is carried by its handle and opens with the button on its lid.
- Turned the GPS module on the RCU into a brass ring whose marks point north and south.
- Renamed the Aether Antenna to Ender Antenna.
- Combined the RCU's upgrades, access, and redstone output into a single screen with real upgrade slots.
- Rewrote the in-game texts in English and Portuguese to be clearer.
- Raised the required R-UI version to 0.15.0.

### Fixed

- Fixed the RCU's outline and collision ignoring its installed antenna.
