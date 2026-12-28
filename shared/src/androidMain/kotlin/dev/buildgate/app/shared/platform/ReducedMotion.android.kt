package dev.buildgate.app.shared.platform

import android.animation.ValueAnimator
import android.os.Build

actual fun prefersReducedMotion(): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !ValueAnimator.areAnimatorsEnabled()
