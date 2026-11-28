package com.sirelon.marsroverphotos.domain.support

/** Outcome of re-checking the store account for earlier purchases. */
enum class RestoreResult {
    /** Ad-free is active afterwards. */
    Restored,

    /** The store answered, but the account owns no ad-free purchase. */
    NothingToRestore,

    /** The store could not be reached (offline, store problem); the account was not checked. */
    Failed,
}
