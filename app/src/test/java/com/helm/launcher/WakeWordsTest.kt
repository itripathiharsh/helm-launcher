package com.helm.launcher

import com.helm.launcher.talk.WakeWord
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

/** The engine refuses the whole list when one part is unknown to the model, and then "Hey Dashscape" never works. */
class WakeWordsTest {
    @Test fun everyPartIsKnownToTheModel() {
        val known = File("../voice/model/tokens.txt").readLines().map { it.substringBeforeLast(' ') }.toSet()
        val used = WakeWord.CALL.split('/').flatMap { it.split(' ') }.filterNot { it[0] in ":#@" }
        assertEquals(emptyList<String>(), used.filterNot { it in known })
    }
}
