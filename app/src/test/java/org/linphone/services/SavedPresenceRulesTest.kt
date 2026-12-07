package org.linphone.services

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.linphone.models.realtime.PresenceProfile
import org.linphone.models.realtime.SetPresenceModel
import org.linphone.models.realtime.UserForwardStateOn

/** The presence shown for the user's own profile after it's saved (WI #37910). */
class SavedPresenceRulesTest {
    private fun profile(isAvailable: Boolean, message: String = "Profile message") = PresenceProfile(
        id = "profile-1",
        name = "Lunch",
        isAvailable = isAvailable,
        message = message,
        forward = UserForwardStateOn()
    )

    @Test
    fun `an available profile shows as available`() {
        val saved = SavedPresenceRules.presence(profile(true), SetPresenceModel("profile-1"), null)

        assertEquals("available", saved.iconState)
        assertEquals("profile-1", saved.stateId)
        assertEquals("Lunch", saved.stateName)
    }

    @Test
    fun `an unavailable profile shows as unavailable`() {
        val saved = SavedPresenceRules.presence(profile(false), SetPresenceModel("profile-1"), null)

        assertEquals("unavailable", saved.iconState)
    }

    @Test
    fun `the saved message is shown`() {
        val saved = SavedPresenceRules.presence(
            profile(true),
            SetPresenceModel("profile-1", message = "Back at 2"),
            null
        )

        assertEquals("Back at 2", saved.message)
    }

    @Test
    fun `the profile's message is shown when none was saved`() {
        val saved = SavedPresenceRules.presence(profile(true), SetPresenceModel("profile-1"), null)

        assertEquals("Profile message", saved.message)
    }

    @Test
    fun `the saved forward state is shown`() {
        val forward = UserForwardStateOn(enabled = true, destination = "1234")

        val saved = SavedPresenceRules.presence(
            profile(true),
            SetPresenceModel("profile-1", forward = forward),
            null
        )

        assertTrue(saved.forwardingState.enabled)
        assertEquals("1234", saved.forwardingState.destination)
        assertEquals("UserForwardStateOn", saved.forwardingState.type)
    }

    @Test
    fun `no forward saved shows forwarding off`() {
        val saved = SavedPresenceRules.presence(profile(true), SetPresenceModel("profile-1"), null)

        assertFalse(saved.forwardingState.enabled)
        assertEquals("UserForwardStateOff", saved.forwardingState.type)
    }
}
