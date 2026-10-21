package com.onepunchcrafts.client.input;

/** Resolves the hold state while the radial selector owns the current screen. */
public final class TechniqueSelectorKeyState {
    private TechniqueSelectorKeyState() {}

    public static boolean resolve(boolean mappingDown, boolean wheelOwnsInput, boolean physicalDown) {
        return wheelOwnsInput ? physicalDown : mappingDown;
    }

    /**
     * A quick tap swaps to the previous technique. A press that began with the wheel already open is the
     * wheel's (it confirms or closes it), so releasing it must not swap: that would undo the choice just made.
     */
    public static boolean swapsOnRelease(boolean wheelOpened, boolean pressBeganInWheel) {
        return !wheelOpened && !pressBeganInWheel;
    }
}
