# Wallet drag and selection motion

## Home screen follow-up (2026-12-03)

The earlier fixture mounted the wallet without the activity's motion settings. In the app, shared transitions are disabled independently of the user's Reduce Animations preference. The wallet used the shared-transition flag to disable placement animations, so the earlier pass did not cover the reported drag.

With the activity's two settings supplied to the real wallet screen, the standard build before this fix reproduced the jump: the neighbour's top moved from 483 px to 168 px, with all 18 samples already at 168 px while the pointer was still down. Wallet row placement, lift and selection disclosure now follow the local motion preference. No order or persistence logic changed.

Both editions passed all nine wallet reorder and collapsed-selection screen tests on MuMu Android 15 (API 35, x86_64, Debug). With normal motion the neighbour occupied multiple intermediate positions during the drag; with reduced motion it reached the new row with no intermediate positions. This uses synthetic cards and the Compose frame clock, not a physical-device frame-rate measurement.

## Earlier standalone-screen check

Both editions were tested on MuMu (API 35, x86_64, debug) with synthetic cards on the actual wallet screen. The test holds a card, drags it past its neighbour, releases it, and samples the neighbour's position and a control on the held card. A separate test long-presses a stack, verifies it is still closed, then taps its arrow and samples a member's clipped height while opening and closing.

On the unmodified standard build the neighbour already had intermediate positions, but the control on the held card stayed 43 pixels wide during the drag. The first member reached its full 315-pixel height on the first opening frame and stayed there for all 20 samples. Both regression tests failed. After the change both editions passed with intermediate member heights in each direction, a visible drag lift, and a return to the original size after release.

Each edition passed 26 device tests and 76 wallet JVM tests. Coverage includes stack and single-card order after reopening, selection and cover retention, scrolling, and bounding the animated subset in a 1,000-card projection. Intermediate frames were sampled using the Compose test clock; this is not a physical-device FPS comparison.
