package com.filament.sense.domain.model

/** Automatic connection lifecycle (A1). */
enum class ConnectionPhase {
    /** No known device, or the user disconnected on purpose. */
    IDLE,
    CONNECTING,
    CONNECTED,
    /** Waiting before the next attempt. */
    RETRY_WAIT,
    /** All attempts failed: the UI offers "connect" / "scan". */
    FAILED,
    /** App in background: link dropped to save battery, resumes on foreground. */
    PAUSED,
}
