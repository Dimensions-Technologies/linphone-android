package org.linphone.activities.main.presence

/**
 * Which presence spinner selections are the user choosing a profile, and so are saved. The spinner
 * also reports a selection when it's filled, and when it's moved to the current profile. With no
 * presence known yet it falls back to showing its first profile, and saving that would overwrite
 * the user's real presence on the server. As on the web client, only a pick is saved.
 */
object PresencePickerRules {
    /**
     * [shownId] is the profile the spinner showed before this selection, or null if it showed none
     * yet (its first selection is its own fallback, not a pick). Selecting the profile already
     * shown is the spinner catching up with the current presence, so nothing new to save.
     */
    fun isUserPick(shownId: String?, selectedId: String): Boolean = shownId != null && shownId != selectedId
}
