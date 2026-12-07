package org.linphone.services

import io.reactivex.rxjava3.core.Observable
import io.reactivex.rxjava3.core.Scheduler
import java.util.concurrent.TimeUnit

/**
 * When to ask the server again for presence that hasn't arrived. The server sometimes sends no
 * presenceEvent after a subscribe (it misses the first one, or sends nothing when the chosen
 * profile is already active), which leaves the user's own status empty. As on the web client: ask
 * after 10 s, then every 60 s, up to 10 times, and stop as soon as any presence arrives.
 */
object MissingPresenceRules {
    const val FIRST_RETRY_SECONDS = 10L
    const val RETRY_INTERVAL_SECONDS = 60L
    const val MAX_RETRIES = 10L

    /**
     * Emits the retry number (1 to [MAX_RETRIES]) each time presence should be asked for again,
     * until [hasPresence] emits true. Nothing is emitted if it is already true when subscribed.
     */
    fun retries(hasPresence: Observable<Boolean>, scheduler: Scheduler): Observable<Long> =
        Observable.interval(FIRST_RETRY_SECONDS, RETRY_INTERVAL_SECONDS, TimeUnit.SECONDS, scheduler)
            .take(MAX_RETRIES)
            .map { it + 1 }
            // takeUntil subscribes to its trigger first, so presence already known stops it at once
            .takeUntil(hasPresence.filter { it })
}
