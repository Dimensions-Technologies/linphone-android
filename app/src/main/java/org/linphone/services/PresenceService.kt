package org.linphone.services

import PresenceEventData
import PresenceObservable
import android.content.Context
import android.widget.Toast
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import io.reactivex.rxjava3.core.Observable
import io.reactivex.rxjava3.schedulers.Schedulers
import io.reactivex.rxjava3.subjects.PublishSubject
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.linphone.LinphoneApplication.Companion.coreContext
import org.linphone.R
import org.linphone.authentication.AuthStateManager
import org.linphone.models.AuthenticatedUser
import org.linphone.models.realtime.PresenceProfile
import org.linphone.models.realtime.RealtimeEventPresence
import org.linphone.models.realtime.RealtimeEventType
import org.linphone.models.realtime.SetPresenceModel
import org.linphone.services.realtime.RealtimeUserService
import org.linphone.utils.Log
import org.linphone.utils.Optional
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response

class PresenceService(val context: Context) : DefaultLifecycleObserver {
    private val destroy = PublishSubject.create<Unit>()
    private val authStateManager = AuthStateManager.getInstance(context)
    private val apiClient = APIClientService(context)
    private val realtimeUserService = RealtimeUserService.getInstance(context)
    private val unsubscribeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onDestroy(owner: LifecycleOwner) {
        super.onDestroy(owner)

        destroy.onNext(Unit)
        destroy.onComplete()
    }

    companion object {
        private const val TAG: String = "PresenceService"

        private val instance: AtomicReference<PresenceService> =
            AtomicReference<PresenceService>()

        fun getInstance(context: Context): PresenceService {
            var svc = instance.get()
            if (svc == null) {
                svc = PresenceService(context.applicationContext)
                instance.set(svc)
            }
            return svc
        }
    }

    private val presenceStreams = PresenceRouter()

    val currentUserPresence: Observable<Optional<PresenceEventData>> = authStateManager.user
        .filter { u -> u.id != null && u.id != AuthenticatedUser.UNINTIALIZED_AUTHENTICATEDUSER }
        .switchMap { user ->
            val result: Observable<Optional<PresenceEventData>>

            if (user.id.toString() != AuthenticatedUser.UNINTIALIZED_AUTHENTICATEDUSER) {
                result = withMissingPresenceWatchdog(user.id.toString())
                    .map {
                        Optional.of(it)
                    }
            } else {
                result = Observable.just(Optional.empty())
            }

            result
        }
        .replay(1)
        .autoConnect()

    init {

        // Every event, on the realtime connection's thread; the streams' subscribers post to
        // LiveData, so they don't mind the thread
        realtimeUserService.presenceEvent.subscribe(
            { event: RealtimeEventPresence ->
                try {
                    Log.d(RealtimeEventType.PresenceEvent.eventName, event)
                    presenceStreams.deliver(event.userId, event.data)
                } catch (e: Exception) {
                    Log.e(RealtimeEventType.PresenceEvent.eventName, e)
                }
            },
            { e -> Log.e(e, "Presence events failed") }
        )
    }

    /**
     * The user's own presence stream, which asks the server again while no presence has arrived
     * for them (see [MissingPresenceRules]). It's on this stream rather than where the stream is
     * made, so it still works when a contacts list subscribed to the user's own id first. The
     * watchdog is disposed with the stream.
     */
    private fun withMissingPresenceWatchdog(userId: String): Observable<PresenceEventData> =
        getUserPresenceStream(userId).publish { presence ->
            val watchdog = MissingPresenceRules.retries(presence.map { true }, Schedulers.computation())
                .doOnNext { attempt ->
                    Log.i("No presence received yet for $userId, asking again ($attempt)")
                    realtimeUserService.refreshSubscription(RealtimeEventType.PresenceEvent, userId)
                }
                .ignoreElements()
                .toObservable<PresenceEventData>()

            Observable.merge(presence, watchdog)
        }

    /**
     * Saves the user's presence. [profile] is the profile saved, shown once the save succeeds
     * until the server's next presenceEvent, which the server doesn't always send.
     */
    fun setPresenceState(userId: String, presence: SetPresenceModel, profile: PresenceProfile) {
        apiClient.getUCGatewayService().doSetPresence(userId, presence)
            .enqueue(object : Callback<Void> {
                override fun onFailure(call: Call<Void>, t: Throwable) {
                    Log.e("applyPresence", t)
                }

                override fun onResponse(
                    call: Call<Void>,
                    response: Response<Void>
                ) {
                    try {
                        if (response.isSuccessful) {
                            Log.i("Presence update succeeded")
                            val saved = SavedPresenceRules.presence(
                                profile,
                                presence,
                                presenceStreams.current(userId)
                            )
                            Log.i("Showing saved presence ${saved.stateName} until the server sends one")
                            presenceStreams.deliver(userId, saved)
                        } else {
                            Log.i("Presence update failed with ${response.code()}")
                            Toast.makeText(
                                coreContext.context,
                                context.getString(R.string.presenceservice_presence_update_failed),
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    } catch (e: Exception) {
                        Log.e("setPresenceState", e)
                    }
                }
            })
    }

    fun getUserPresenceStream(userId: String): Observable<PresenceEventData> {
        return presenceStreams.stream(userId) {
            PresenceObservable(
                { realtimeUserService.addSubscription(RealtimeEventType.PresenceEvent, userId) },
                { onObservableRemoved(userId) }
            )
        }.data
    }

    // FIXME: think of a better way of getting the current users PresenceEventData
    fun getCurrent(userId: String): PresenceEventData? {
        return presenceStreams.current(userId)
    }

    private fun onObservableRemoved(userId: String) {
        println("onObservableRemoved: $userId")

        // The unsubscribe is delayed, and streams are disposed on the main thread (e.g. when
        // ViewModels are cleared on logout), so it must not block the caller.
        unsubscribeScope.launch {
            realtimeUserService.removeSubscription(RealtimeEventType.PresenceEvent, userId, 5000)
        }
    }
}
