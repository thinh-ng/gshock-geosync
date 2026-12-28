package com.thinh.gshockgeo

import kotlinx.coroutines.TimeoutCancellationException

/** A timeout is a CancellationException, which would end the caller's coroutine without an error. */
inline fun <T> failOnTimeout(block: () -> T): T = try {
    block()
} catch (e: TimeoutCancellationException) {
    throw IllegalStateException("the watch did not answer in time", e)
}
