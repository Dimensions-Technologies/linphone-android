package org.linphone.services

import PresenceEventData
import org.linphone.models.realtime.CallRoutingState
import org.linphone.models.realtime.ForwardState
import org.linphone.models.realtime.PresenceIconState
import org.linphone.models.realtime.PresenceProfile
import org.linphone.models.realtime.RoutingState
import org.linphone.models.realtime.SetPresenceModel
import org.linphone.models.realtime.UserForwardStateOn

/**
 * The presence to show for the user's own profile once it has been saved, until the server's next
 * presenceEvent replaces it. Without it the chosen profile is lost when the server sends no event
 * (e.g. because that profile was already active).
 */
object SavedPresenceRules {
    /**
     * [previous] is the presence shown before the save, if any; its DND and call routing states
     * are kept, as the save doesn't say what the server makes of them.
     */
    fun presence(
        profile: PresenceProfile,
        saved: SetPresenceModel,
        previous: PresenceEventData?
    ): PresenceEventData {
        // The same colours as the presence picker: available is green, anything else yellow
        val iconState = if (profile.isAvailable) {
            PresenceIconState.Available.stateName
        } else {
            PresenceIconState.Unavailable.stateName
        }

        return PresenceEventData(
            availability = iconState,
            callRoutingState = previous?.callRoutingState
                ?: CallRoutingState("", null, false, false, null),
            dndState = previous?.dndState ?: RoutingState("", null, false, false),
            forwardingState = forwardingState(saved.forward),
            hideFromSelection = saved.hideFromSelection,
            iconState = iconState,
            message = saved.message.ifEmpty { profile.message },
            stateId = profile.id,
            stateName = profile.name,
            updatePersonalRoutingGroup = saved.enablePersonalRoutingGroup
        )
    }

    private fun forwardingState(forward: UserForwardStateOn?): ForwardState {
        val enabled = forward?.enabled == true
        return ForwardState(
            type = if (enabled) "UserForwardStateOn" else "UserForwardStateOff",
            timeout = null,
            enabled = enabled,
            personalRoutingGroupEnabled = forward?.personalRoutingGroupEnabled == true,
            requireKeyPress = forward?.requireKeyPress == true,
            destination = forward?.destination ?: "",
            directCallsOnly = forward?.directCallsOnly == true,
            keepCallId = forward?.keepCallId == true
        )
    }
}
