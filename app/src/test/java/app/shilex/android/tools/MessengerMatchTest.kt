package app.shilex.android.tools

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MessengerMatchTest {
    @Test
    fun acceptsExactDisplayNameWithStatusSuffixButNotPrefixCollisions() {
        assertTrue(MessengerMatch.isExactRecipient("Rafi Ahmed · Active now", "Rafi Ahmed"))
        assertTrue(MessengerMatch.isExactRecipient("Ráfi Ahmed", "Rafi Ahmed"))
        assertFalse(MessengerMatch.isExactRecipient("Rafi Ahmed Jr", "Rafi Ahmed"))
        assertFalse(MessengerMatch.isExactRecipient("Rafi A.", "Rafi Ahmed"))
    }

    @Test
    fun keepsSearchLabelsSeparateFromMessagesAndStatuses() {
        assertTrue(MessengerMatch.isExactRecipient("Nadia Rahman\nActive 5m ago", "Nadia Rahman"))
        assertFalse(MessengerMatch.isExactRecipient("I am Nadia Rahman", "Nadia Rahman"))
    }
}
