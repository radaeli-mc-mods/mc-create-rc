// The hero's group shot: the three pieces on one floor (y = 0), in model pixels, x to the right and z to the viewer.

// The camera looks at `target` from `distance` away, `pitch` degrees above the floor; `fov` is the vertical one.
export const CAMERA = { target: [14, 9, 0], pitch: 36, distance: 190, fov: 23 };
// Where the sun is, and how strong what it casts is: on the floor (colour of the theme's shadows) and on the pieces.
export const LIGHT = { direction: [-0.55, 1, 0.5], floor: 0.26, contact: 0.4, pieces: 0.3, colour: [66, 48, 40] };

// `position` is where the middle of the model's base stands, `turn` its heading: 0 looks at the viewer, positive to
// the right.
export const PIECES = [
  {
    // Flat on its back, the mast all but folded (0 is closed, -90 fully out; the staged model has it out).
    id: "t1", model: "basic_controller", position: [-18.5, 0, 13], turn: 30, scale: 1.5,
    poses: [{ parts: ["ant_mast", "ant_tip"], axis: "y", angle: 72, origin: [14, 3, 3] }],
  },
  { id: "rcu", model: "brass_antenna", position: [0, 0, -5], turn: 45, scale: 1.1 },
  // The case open and both antennas fully out, as staged.
  { id: "t3", model: "advanced_controller", position: [20.5, -2.5, 10], turn: -54, scale: 1.25 },
];
