package com.navigator.app.controller

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

enum class ControllerScreen { IDLE, GRID, NOTIFICATIONS, DIRECTION, MUSIC }

/**
 * Which of the home screens is showing. Pure Kotlin (no Android dependencies);
 * everything that needs Android goes through [Actions].
 *
 * State is published through [state] as a [StateFlow] so Compose recomposes
 * only when something actually changes.
 *
 * The handlebar buttons are not handled here: the connection service acts on
 * them itself, so they work with the app closed (see its onHandlebarGesture).
 */
class ControllerStateMachine(private val actions: Actions) {

    interface Actions {
        fun playPauseMedia()
        fun nextTrack()
        fun previousTrack()
        fun minimizeToHome()
        fun openMaps()
        /** Open the Rides list (recorded routes + analytics). */
        fun openRides()
        /** Fully quit: stop the connection service (removes its notification) and kill the app task. */
        fun exitApp()
        /** Show the handlebar remote's mode picker (Controller / Music / Intercom / Bike off). */
        fun showRemoteModePicker()
        /** Open Rider Intercom, to start or join a call with the pillion. */
        fun openIntercom()
    }

    /** Immutable snapshot of everything the UI renders from. */
    data class UiState(
        val screen: ControllerScreen = ControllerScreen.IDLE,
    )

    // Joined to GridMenuScreen's `tiles` by POSITION ONLY - the screen draws
    // them, this list decides what each index does. Add a tile to one and not
    // the other and every tile after it silently opens the wrong screen.
    val gridItems = listOf("Notification", "Direction", "Music", "Intercom", "Rides", "Remote", "Home", "Exit")

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state

    private val screen: ControllerScreen get() = _state.value.screen

    private inline fun update(block: (UiState) -> UiState) {
        _state.value = block(_state.value)
    }

    /**
     * The system back press. Returns true if it moved
     * within the app (so the system back press is consumed); false when already
     * at the grid/idle top level (letting Android minimize the app as usual).
     */
    fun touchBack(): Boolean = when (screen) {
        ControllerScreen.NOTIFICATIONS, ControllerScreen.DIRECTION, ControllerScreen.MUSIC -> {
            update { it.copy(screen = ControllerScreen.GRID) }
            true
        }
        else -> false
    }

    /** A tap on grid tile [index]. */
    fun touchSelectGrid(index: Int) {
        if (index !in gridItems.indices) return
        update { it.copy(screen = ControllerScreen.GRID) }
        when (gridItems[index]) {
            "Notification" -> update { it.copy(screen = ControllerScreen.NOTIFICATIONS) }
            "Direction" -> update { it.copy(screen = ControllerScreen.DIRECTION) }
            "Music" -> update { it.copy(screen = ControllerScreen.MUSIC) }
            "Remote" -> {
                actions.showRemoteModePicker()
                update { it.copy(screen = ControllerScreen.IDLE) }
            }
            "Intercom" -> {
                actions.openIntercom()
                update { it.copy(screen = ControllerScreen.IDLE) }
            }
            "Rides" -> {
                actions.openRides()
                update { it.copy(screen = ControllerScreen.IDLE) }
            }
            "Home" -> {
                actions.minimizeToHome()
                update { it.copy(screen = ControllerScreen.IDLE) }
            }
            "Exit" -> {
                update { it.copy(screen = ControllerScreen.IDLE) }
                actions.exitApp()
            }
        }
    }

    /** Back to the home screen. */
    fun reset() {
        _state.value = UiState()
    }
}
