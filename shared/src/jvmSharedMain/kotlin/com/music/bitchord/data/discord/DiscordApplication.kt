package com.music.bitchord.data.discord

/**
 * AllCue's own Discord application, shared by the OAuth SDK and gateway presence.
 *
 * Discord reads more off this id than the code suggests. The local socket on
 * the desktop titles the activity with the application's registered name, some
 * Discord surfaces do the same for a gateway activity that carries it, and an
 * activity with no `large_image` shows the application's icon. Both come from
 * the developer portal entry, so the name there has to stay "AllCue".
 */
object DiscordApplication {
    const val ID = "1579150081473519730"
}
