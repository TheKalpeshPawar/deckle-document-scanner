package com.thekalpeshpawar.documentscanner.core.common

/** Failures of data sources: the network or local storage. */
sealed interface DataError : Error {
    /** Failures of a network call. */
    enum class Network : DataError {
        BAD_REQUEST,
        REQUEST_TIMEOUT,
        UNAUTHORIZED,
        FORBIDDEN,
        NOT_FOUND,
        CONFLICT,
        TOO_MANY_REQUESTS,
        NO_INTERNET,
        PAYLOAD_TOO_LARGE,
        SERVER_ERROR,
        SERVICE_UNAVAILABLE,
        SERIALIZATION,
        UNKNOWN,
    }

    /** Failures of local storage: database or files. */
    enum class Local : DataError {
        DISK_FULL,
        NOT_FOUND,
        UNSUPPORTED_FORMAT,
        UNKNOWN,
    }
}
