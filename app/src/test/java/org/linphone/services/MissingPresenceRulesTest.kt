package org.linphone.services

import io.reactivex.rxjava3.schedulers.TestScheduler
import io.reactivex.rxjava3.subjects.BehaviorSubject
import java.util.concurrent.TimeUnit
import org.junit.Test

/**
 * When the user's own presence is asked for again while the server hasn't sent any after
 * subscribing (WI #37910), as on the web client.
 */
class MissingPresenceRulesTest {
    private val scheduler = TestScheduler()
    private val hasPresence = BehaviorSubject.create<Boolean>()

    @Test
    fun `nothing is asked for before 10 seconds`() {
        val retries = MissingPresenceRules.retries(hasPresence, scheduler).test()

        scheduler.advanceTimeTo(9_999, TimeUnit.MILLISECONDS)

        retries.assertNoValues().assertNotComplete()
    }

    @Test
    fun `asks again at 10 seconds then every 60 seconds`() {
        val retries = MissingPresenceRules.retries(hasPresence, scheduler).test()

        scheduler.advanceTimeTo(10, TimeUnit.SECONDS)
        retries.assertValues(1L)

        scheduler.advanceTimeTo(69, TimeUnit.SECONDS)
        retries.assertValues(1L)

        scheduler.advanceTimeTo(70, TimeUnit.SECONDS)
        retries.assertValues(1L, 2L)
    }

    @Test
    fun `asks at most 10 times`() {
        val retries = MissingPresenceRules.retries(hasPresence, scheduler).test()

        scheduler.advanceTimeTo(1, TimeUnit.HOURS)

        retries.assertValues(1L, 2L, 3L, 4L, 5L, 6L, 7L, 8L, 9L, 10L).assertComplete()
    }

    @Test
    fun `stops once presence arrives`() {
        val retries = MissingPresenceRules.retries(hasPresence, scheduler).test()

        scheduler.advanceTimeTo(10, TimeUnit.SECONDS)
        hasPresence.onNext(true)
        scheduler.advanceTimeTo(1, TimeUnit.HOURS)

        retries.assertValues(1L).assertComplete()
    }

    @Test
    fun `asks nothing when presence is already known`() {
        hasPresence.onNext(true)

        val retries = MissingPresenceRules.retries(hasPresence, scheduler).test()
        scheduler.advanceTimeTo(1, TimeUnit.HOURS)

        retries.assertNoValues().assertComplete()
    }
}
