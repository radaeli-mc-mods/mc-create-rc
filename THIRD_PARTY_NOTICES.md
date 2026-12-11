# Third-party notices

## Create Aeronautics: Aeroworks (mred231)

The stepping and spring-back behaviour of the keyboard and mouse axes of the transmitter
(`transmitter/control/AxisDriver`, `GamepadMath`) follows the control model of the Aeroworks addon: keys move an
axis in steps while held, a released axis returns to the centre after a delay, mouse motion moves it in steps and
the gamepad uses a dead zone of `max(0.1, setting / 20)`. The code here is written for this mod and contains no
Aeroworks source; the behaviour is credited because it is the reference the design follows.

Aeroworks is by mred231, whose code is licensed under the MIT license (assets are all rights reserved, and none of
its assets are used here).

TODO before release: the MIT license text with the copyright line of the original project is not available in this
repository (the distributed jar carries only the assets license). Obtain the original notice from the project's
repository and paste it here verbatim.
