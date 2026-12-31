package io.github.nemesis720.hush;

import android.view.HapticFeedbackConstants;
import android.view.View;

/** Vibrates through Android's own touch feedback, which needs no permission but follows the phone's vibration settings. */
final class Buzz {
    private Buzz() { }
    @SuppressWarnings("deprecation")
    static void go(View v, int strength) {
        if (v == null || strength == 0) return;
        // Up to Android 12 this also works when the phone's touch vibration is off. Later versions leave that to the phone.
        int how = HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING | HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING;
        if (!v.performHapticFeedback(strength == 1 ? HapticFeedbackConstants.KEYBOARD_TAP : HapticFeedbackConstants.LONG_PRESS, how))
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY, how);
    }
}
