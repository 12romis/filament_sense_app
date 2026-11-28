package com.filament.sense.domain.model

/** Result of a device command, already translated for the user. */
sealed interface CommandOutcome {
    /** [needsReview]: done, but the device flagged something the user should check. */
    data class Success(val message: String, val needsReview: Boolean = false) : CommandOutcome
    data class Failure(val code: String, val message: String) : CommandOutcome

    val isSuccess: Boolean get() = this is Success
    val text: String
        get() = when (this) {
            is Success -> message
            is Failure -> message
        }
}
