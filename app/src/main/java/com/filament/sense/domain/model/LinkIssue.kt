package com.filament.sense.domain.model

/** Why a connection cannot be used even though the radio link works. */
enum class LinkIssue {
    NONE,
    /** Device rejected the bond: hold button 1 on the device for 3 s and connect again. */
    PAIRING_REQUIRED,
    /** No contract v2 service: old firmware or a different device. */
    PROTOCOL_MISMATCH,
}
