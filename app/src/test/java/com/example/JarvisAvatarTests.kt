package com.example

import androidx.compose.ui.unit.dp
import com.example.core.JarvisCoreState
import com.example.ui.components.AvatarColor
import com.example.ui.components.AvatarMood
import com.example.ui.components.AvatarShape
import com.example.ui.components.AvatarSize
import org.junit.Assert.assertEquals
import org.junit.Test

class JarvisAvatarTests {

    @Test
    fun avatarPresetsMatchExactSpec() {
        assertEquals(12, AvatarColor.entries.size)
        val expectedIds = setOf(
            "blue", "orange", "red", "green", "purple", "yellow",
            "cyan", "pink", "indigo", "lime", "turquoise", "violet"
        )
        assertEquals(expectedIds, AvatarColor.entries.map { it.id }.toSet())

        assertEquals(32.dp, AvatarSize.SM.dp)
        assertEquals(48.dp, AvatarSize.MD.dp)
        assertEquals(64.dp, AvatarSize.LG.dp)

        assertEquals(setOf(AvatarShape.CIRCLE, AvatarShape.SQUARE, AvatarShape.SQUIRCLE), AvatarShape.entries.toSet())
    }

    @Test
    fun avatarMoodClassifiesMessageSentiment() {
        assertEquals(AvatarMood.ERROR, AvatarMood.fromText("Sorry, something failed with an error."))
        assertEquals(AvatarMood.AFFECTION, AvatarMood.fromText("Thank you so much, love this!"))
        assertEquals(AvatarMood.PLAYFUL, AvatarMood.fromText("Haha that was a funny joke!"))
        assertEquals(AvatarMood.EXCITED, AvatarMood.fromText("Woohoo that's awesome, let's go!"))
        assertEquals(AvatarMood.SURPRISED, AvatarMood.fromText("Whoa no way!"))
        assertEquals(AvatarMood.HAPPY, AvatarMood.fromText("Good morning, glad to see you!"))
        assertEquals(AvatarMood.TECH, AvatarMood.fromText("Let's check the Kotlin Android build."))
        assertEquals(AvatarMood.THINKING, AvatarMood.fromText("Why is the sky blue?"))
        assertEquals(AvatarMood.IDLE, AvatarMood.fromText(""))
    }

    @Test
    fun avatarMoodMapsCoreStates() {
        assertEquals(AvatarMood.LISTENING, AvatarMood.fromCoreState(JarvisCoreState.LISTENING))
        assertEquals(AvatarMood.LISTENING, AvatarMood.fromCoreState(JarvisCoreState.ACTIVATING))
        assertEquals(AvatarMood.THINKING, AvatarMood.fromCoreState(JarvisCoreState.THINKING))
        assertEquals(AvatarMood.SPEAKING, AvatarMood.fromCoreState(JarvisCoreState.SPEAKING))
        assertEquals(AvatarMood.TECH, AvatarMood.fromCoreState(JarvisCoreState.EXECUTING))
        assertEquals(AvatarMood.ERROR, AvatarMood.fromCoreState(JarvisCoreState.ERROR))
        assertEquals(AvatarMood.HAPPY, AvatarMood.fromCoreState(JarvisCoreState.SUCCESS, "All done!"))
        assertEquals(AvatarMood.AFFECTION, AvatarMood.fromCoreState(JarvisCoreState.SUCCESS, "Love helping you"))
        assertEquals(AvatarMood.PLAYFUL, AvatarMood.fromCoreState(JarvisCoreState.IDLE, "haha nice one"))
    }
}
