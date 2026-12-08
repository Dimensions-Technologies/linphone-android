package org.linphone.activities.main.presence

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Only the user picking a presence profile saves it (WI #37910). The spinner's own first
 * selection, made while no presence is known, used to save the first profile at every cold start.
 */
class PresencePickerRulesTest {
    @Test
    fun `the spinner's first selection with no presence shown isn't saved`() {
        assertFalse(PresencePickerRules.isUserPick(shownId = null, selectedId = "available"))
    }

    @Test
    fun `moving to the profile already shown isn't saved`() {
        assertFalse(PresencePickerRules.isUserPick(shownId = "lunch", selectedId = "lunch"))
    }

    @Test
    fun `picking another profile is saved`() {
        assertTrue(PresencePickerRules.isUserPick(shownId = "available", selectedId = "lunch"))
    }
}
