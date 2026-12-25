package cl.coders.faketraveler.engine

import cl.coders.faketraveler.engine.geo.GeoPoint
import cl.coders.faketraveler.engine.geo.MockFix

enum class MockFailure { MOCK_APP_NOT_SELECTED, PROVIDER_REJECTED, ROUTE_UNAVAILABLE }

/** What the engine is doing right now; the UI and the notification render from this. */
sealed interface EngineState {
    data object Idle : EngineState

    /** [track] is the route being played, empty for a fixed point. */
    data class Running(
        val fix: MockFix? = null,
        val track: List<GeoPoint> = emptyList(),
        val paused: Boolean = false,
    ) : EngineState

    data class Failed(val failure: MockFailure) : EngineState
}
