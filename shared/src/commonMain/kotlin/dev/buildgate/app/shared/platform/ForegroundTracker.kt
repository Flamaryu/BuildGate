package dev.buildgate.app.shared.platform

/**
 * Works out which app is in front from Android's activity events.
 *
 * A swipe towards home that the user takes back opens the launcher and then pauses it, without any
 * event for the app underneath. So the app in front is the last one opened and not yet paused,
 * not simply the last one opened.
 */
class ForegroundTracker {
    private val open = LinkedHashSet<Pair<String, String>>()

    val foregroundPackage: String? get() = open.lastOrNull()?.first

    fun onResumed(packageName: String, activity: String) {
        open.remove(packageName to activity)
        open.add(packageName to activity)
    }

    fun onPaused(packageName: String, activity: String) {
        open.remove(packageName to activity)
    }
}
