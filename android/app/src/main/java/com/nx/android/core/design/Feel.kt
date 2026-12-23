package com.nx.android.core.design

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.SoundEffectConstants
import android.view.View

/*
 * What the thumb feels, one word for each thing that happens. The strengths are the phone's own; all of it follows the phone's
 * touch feedback setting, and the sounds its "touch sounds" one.
 */

/** The stick passed a detent: one game further. */
fun View.detentTick() {
    performHapticFeedback(if (Build.VERSION.SDK_INT >= 34) HapticFeedbackConstants.SEGMENT_FREQUENT_TICK else HapticFeedbackConstants.CLOCK_TICK)
}

/** The stick reached the next shelf: a little firmer than a game. */
fun View.shelfTick() {
    performHapticFeedback(if (Build.VERSION.SDK_INT >= 34) HapticFeedbackConstants.SEGMENT_TICK else HapticFeedbackConstants.KEYBOARD_TAP)
}

/** The shelf ends here. */
fun View.endStop() {
    performHapticFeedback(if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.REJECT else HapticFeedbackConstants.LONG_PRESS)
}

/** A key went down. */
fun View.keyClick() {
    performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
    playSoundEffect(SoundEffectConstants.CLICK)
}

/** The stick was pushed. */
fun View.pushThud() {
    performHapticFeedback(if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY)
    playSoundEffect(SoundEffectConstants.CLICK)
}
