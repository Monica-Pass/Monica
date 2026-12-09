# Settings search: keeping the dock with the keyboard

The floating search dock used to wait for part of its morph before focusing the input, then run a separate spring toward the keyboard's final height. The keyboard could cover the dock as it opened and leave a changing gap during dismissal.

The input now takes focus from its own composition as soon as it is mounted. The pill morph is shorter, and the dock and result list use the live IME inset in layout. The dock follows the closing keyboard to zero even if the pill has already returned to a floating button. The host still accounts for any space already consumed by navigation. Search indexing, navigation and the backdrop treatment are unchanged.

The old Debug app reproduced the lag on the real settings page in MuMu API 35/x86_64. It still returned a result for `WebDAV`. A focused app then replayed the old and new production dock and host motion code with the same Android test IME. Seven captured opening frames of the old dock no longer showed the close glyph while the keyboard was visible. On the ordinary edition's final recording the glyph stayed visible and the minimum measured separation was 21 px at 280 dpi. The comparison uses pixels from the same recorded screen frame: a pre-draw inset reading on this emulator can be one display frame ahead of the rendered dock.

The focused runs exercised exact production dock code, the corresponding settings host motion, focus on the first animation frame, reopening, and intermediate inset heights through closing. The ordinary edition was also exercised with a standalone host and with the in-app morph disabled. The recordings use a synthetic IME. The updated full app and physical devices were not tested.
