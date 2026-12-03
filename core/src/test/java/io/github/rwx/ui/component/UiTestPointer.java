package io.github.rwx.ui.component;

import de.fabmax.kool.input.BufferedPointerInput;
import de.fabmax.kool.input.Pointer;

final class UiTestPointer {
    private UiTestPointer() {}

    static Pointer press(float x, float y) {
        BufferedPointerInput pointer = new BufferedPointerInput();
        pointer.startPointer(0, x, y);
        pointer.enqueueButtonEvent(0, true);
        pointer.processPointerEvents();
        return pointer;
    }

    static void dragTo(Pointer pointer, float x, float y) {
        BufferedPointerInput bufferedPointer = (BufferedPointerInput) pointer;
        bufferedPointer.processPointerEvents();
        bufferedPointer.movePointer(x, y, true);
    }
}
