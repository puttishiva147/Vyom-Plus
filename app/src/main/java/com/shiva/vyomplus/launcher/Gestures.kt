package com.shiva.vyomplus.launcher

/** Everything a gesture can do. The position in the list is the number saved in settings. */
val GESTURE_ACTIONS = listOf(
    "Nothing", "Notifications", "Control centre", "App Library", "Settings", "Lock screen",
    "Search", "Recent apps", "Screenshot", "Home menu", "Pages", "Flashlight", "Open an app",
)

const val ACTION_APP = 12

/** A gesture that can be assigned. [key] is the setting it is stored in. */
class GestureSlot(val key: String, val label: String, val current: () -> Int)

val GESTURE_SLOTS = listOf(
    GestureSlot("gestureUp", "Swipe up") { LP.gestureUp },
    GestureSlot("gestureDown", "Swipe down") { LP.gestureDown },
    GestureSlot("gestureTap", "Tap empty space") { LP.gestureTap },
    GestureSlot("gestureDoubleTap", "Double-tap empty space") { LP.gestureDoubleTap },
    GestureSlot("gestureLongPress", "Long-press empty space") { LP.gestureLongPress },
    GestureSlot("gestureTwoUp", "Two fingers up") { LP.gestureTwoUp },
    GestureSlot("gestureTwoDown", "Two fingers down") { LP.gestureTwoDown },
    GestureSlot("gestureTwoLeft", "Two fingers left") { LP.gestureTwoLeft },
    GestureSlot("gestureTwoRight", "Two fingers right") { LP.gestureTwoRight },
    GestureSlot("gesturePinch", "Pinch in") { LP.gesturePinch },
    GestureSlot("gestureDockLeft", "Swipe left on dock") { LP.gestureDockLeft },
    GestureSlot("gestureDockRight", "Swipe right on dock") { LP.gestureDockRight },
    GestureSlot("gestureEdgeLeft", "Swipe in from left edge") { LP.gestureEdgeLeft },
    GestureSlot("gestureEdgeRight", "Swipe in from right edge") { LP.gestureEdgeRight },
)
