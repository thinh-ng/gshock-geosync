package com.thinh.gshockgeo.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import com.thinh.gshockgeo.ui.Overview
import com.thinh.gshockgeo.ui.WatchModel
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Loads off the main thread, again whenever a key changes; null until the first load is done. */
@Composable
fun <T> rememberLoaded(vararg keys: Any?, load: suspend () -> T): State<T?> = produceState<T?>(null, *keys) {
    value = withContext(Dispatchers.Default) { load() }
}

@Composable
fun rememberOverview(model: WatchModel): State<Overview?> {
    val context = LocalContext.current
    return rememberLoaded(model.revision) { Overview.load(context) }
}

/** Changes at every full second. */
@Composable
fun currentTime(): Instant {
    val now by produceState(Instant.now()) {
        while (true) {
            delay(1000 - System.currentTimeMillis() % 1000)
            value = Instant.now()
        }
    }
    return now
}
