// The title's scene, in pixels of docs/gallery/create_remote_control.png (8192x2011, y down).

// The camera the title was drawn with, fitted to the slanted edges of its letters: the lines that go up the faces of
// CREATE meet at y = -8305, the ones that go into it at y = 4733, both at x = 4210.
export const CAMERA = { x: 4210, y: 1005, f: 5890 };
export const CANVAS = { x: -900, y: -1900, width: 10000, height: 4200 };
export const OUTLINE = { dark: 26, colour: [20, 10, 12], white: 34 };
export const SHADOW = { drop: 60, blur: 40, strength: 0.6 };
export const PATCHES = [{ box: [2340, 520, 300, 170], colour: "#35021d" }];

// Around the outline of CREATE, on the side where a piece goes behind it.
export const CREATE = [[1935, -10], [1690, 935], [1880, 1230], [6900, 1300], [6900, -10]];

// Each piece of stage-resources.mjs: the point of the model (`anchor`, model pixels) that lands on `at`, the artwork
// pixels per model pixel (`scale`), the turn in degrees (`rotation`, y first, then x and z), the parts that move
// (`poses`) or keep their full light (`glow`), and where it stands among the letters (`layers`).
export const PIECES = [
  {
    id: "t2", model: "intermediate_controller",
    anchor: [8, 2, 8], at: [830, 510], near: 1, scale: 110, rotation: [54, 12, 19],
    poses: [{ parts: ["ant_tip"], move: [0, 0, 6] }],
    layers: [{ depth: "between", except: ["ant_section_4"] }],
  },
  {
    id: "camera", model: "fpv_camera",
    anchor: [8, 0, 8], at: [4210, -60], near: 1, scale: 77, rotation: [20, 180, 0], light: [-0.3, 0.55, 0.85],
    poses: [{ parts: ["body", "rim", "glass", "tally"], axis: "x", angle: 25, origin: [8, 8, 8] }],
    layers: [{ depth: "front" }], glow: ["glass"],
  },
  {
    id: "goggles", model: "fpv_goggles",
    anchor: [8, 9, 8], at: [7622, 772], near: 1, scale: 109, rotation: [30, 174, -32],
    layers: [
      { depth: "behind", clip: { normal: [0, 0, 1], constant: -8 } },
      { depth: "front", clip: { normal: [0, 0, -1], constant: 8 } },
    ],
    glow: ["lens"],
  },
];
