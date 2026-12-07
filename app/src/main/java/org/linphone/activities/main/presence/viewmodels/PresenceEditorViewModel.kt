package org.linphone.activities.main.presence.viewmodels

import androidx.databinding.ObservableField
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.reactivex.rxjava3.core.Observable
import io.reactivex.rxjava3.disposables.Disposable
import kotlinx.coroutines.launch
import org.linphone.LinphoneApplication.Companion.coreContext
import org.linphone.R
import org.linphone.authentication.AuthStateManager
import org.linphone.core.ConsolidatedPresence
import org.linphone.models.AuthenticatedUser
import org.linphone.models.UserInfo
import org.linphone.models.realtime.PresenceIconState
import org.linphone.models.realtime.PresenceProfile
import org.linphone.models.realtime.SetPresenceModel
import org.linphone.services.CallWaitingService
import org.linphone.services.CallerIdChoice
import org.linphone.services.CallerIdOption
import org.linphone.services.CallerIdRules
import org.linphone.services.CallerIdService
import org.linphone.services.PresenceProfileService
import org.linphone.services.PresenceService
import org.linphone.services.UserService
import org.linphone.services.realtime.RealtimeUserService
import org.linphone.utils.Log

class PresenceEditorViewModel : ViewModel() {
    private val presenceService = PresenceService.getInstance(coreContext.context)
    private val presenceProfileService = PresenceProfileService.getInstance(coreContext.context)

    val userImageUrl = ObservableField<String>()

    val user = ObservableField<UserInfo>()

    val presenceStatus = MutableLiveData<ConsolidatedPresence>()

    val presenceProfile = MutableLiveData<PresenceProfile>()

    val statusMessage = MutableLiveData<String>()

    val callWaitingAvailable = MutableLiveData(false)

    val callWaitingEnabled = MutableLiveData(false)

    // Shown when the user's client profile allows it, as on the web client
    val callerIdAvailable = MutableLiveData(false)

    val callerIdChoice = MutableLiveData<CallerIdChoice>()

    // The caller ID is only changed through the realtime hub, so it can't be changed while that's down
    val callerIdEnabled = MutableLiveData(false)

    private val callerIdEnabledSubscription = RealtimeUserService.getInstance(coreContext.context).ready
        .distinctUntilChanged()
        .subscribe(
            { ready -> callerIdEnabled.postValue(ready) },
            { error -> Log.e("callerIdEnabledSubscription", error) }
        )

    private var presenceSubscription: Disposable? = null

    private val callWaitingSubscription = CallWaitingService.state.subscribe(
        { state ->
            callWaitingAvailable.postValue(state.available)
            callWaitingEnabled.postValue(state.enabled)
        },
        { error -> Log.e("callWaitingSubscription", error) }
    )

    private val callerIdSubscription = Observable.combineLatest(
        UserService.getInstance(coreContext.context).user,
        CallerIdService.callerIds,
        CallerIdService.current
    ) { user, callerIds, current ->
        val profile = user.clientProfileSettings
        val choice = CallerIdRules.choice(
            callerIds,
            user.externalCallerIdPolicy,
            profile.defaultExternalCallerIdEnabled,
            user.defaultExternalCallerIdLabel.takeUnless { it.isNullOrEmpty() }
                ?: coreContext.context.getString(R.string.presence_editor_caller_id_default),
            current
        )
        Pair(profile.externalCallIdEnabled, choice)
    }
        .distinctUntilChanged()
        .subscribe(
            { (available, choice) ->
                callerIdAvailable.postValue(available)
                callerIdChoice.postValue(choice)
            },
            { error -> Log.e("callerIdSubscription", error) }
        )

    init {

        presenceSubscription = Observable.combineLatest(
            presenceService.currentUserPresence,
            presenceProfileService.presenceProfiles
        ) { currentUserPresence, presenceProfiles -> Pair(currentUserPresence, presenceProfiles) }
            .subscribe { pair ->
                try {
                    if (pair.first.isPresent()) {
                        val eventData = pair.first.get()
                        presenceStatus.postValue(
                            PresenceIconState.toConsolidatedPresence(
                                PresenceIconState.fromString(eventData.iconState)
                            )
                        )

                        val selectedPresence = pair.second.single { it.id == eventData.stateId }
                        presenceProfile.postValue(selectedPresence)
                        statusMessage.postValue(eventData.message ?: "")
                    } else {
                        presenceStatus.postValue(
                            PresenceIconState.toConsolidatedPresence(
                                null
                            )
                        )
                    }
                } catch (e: Exception) {
                    Log.e("presenceSubscription", e)
                }
            }
    }

    fun applyPresence() {
        try {
            val userId = AuthStateManager.getInstance(coreContext.context).getUser().id
            if (userId.isNullOrBlank() || userId == AuthenticatedUser.UNINTIALIZED_AUTHENTICATEDUSER) {
                Log.i("applyPresence called with no authed user")
                return
            }

            val selectedProfile = presenceProfile.value
            val selectedProfileMessage = statusMessage.value
            if (selectedProfile != null) {
                val currentPresence = presenceService.getCurrent(userId)
                val currentPresenceHasChanged = currentPresence == null || currentPresence.stateId != selectedProfile.id

                if (currentPresence == null || currentPresenceHasChanged || currentPresence.message != selectedProfileMessage) {
                    val message = if (currentPresenceHasChanged) selectedProfile.message else selectedProfileMessage

                    val selectedMessage = statusMessage.value
                    val setPresenceModel = SetPresenceModel(
                        selectedProfile.id ?: "",
                        message ?: "",
                        selectedProfile.dnd,
                        selectedProfile.forward,
                        selectedProfile.callRouting,
                        selectedProfile.acd,
                        selectedProfile.enablePersonalRoutingGroup,
                        selectedProfile.hideFromSelection
                    )

                    presenceService.setPresenceState(userId, setPresenceModel, selectedProfile)
                }
            }
        } catch (e: Exception) {
            Log.e("applyPresence", e)
        }
    }

    fun setCallWaitingEnabled(enabled: Boolean) {
        if (enabled == callWaitingEnabled.value) return
        // Shown straight away. A failed save sends the old state back, which undoes it.
        callWaitingEnabled.value = enabled
        viewModelScope.launch { CallWaitingService.setEnabled(enabled) }
    }

    /** Returns false when the choice wasn't taken, so the list should go back to the current one. */
    fun setCallerId(option: CallerIdOption): Boolean = CallerIdService.setCurrent(option)

    override fun onCleared() {
        callWaitingSubscription.dispose()
        callerIdSubscription.dispose()
        callerIdEnabledSubscription.dispose()
        super.onCleared()
    }
}
