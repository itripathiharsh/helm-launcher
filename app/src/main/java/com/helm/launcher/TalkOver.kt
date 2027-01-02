package com.helm.launcher

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.helm.launcher.data.Motion
import com.helm.launcher.theme.LocalHelm
import com.helm.launcher.ui.TalkCard
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.flow.first

/** The voice card alone, over whatever app is open, so "Hey Dashscape" doesn't take that app away. */
class TalkOver : ComponentActivity() {
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val stage = graph.stage
        val theme = stage?.theme
        if (theme == null) { MainActivity.front(this); return finish() }
        val assistant = stage.assistant
        val moves = graph.store.config.value.motion == Motion.Full
        setContent {
            val talk by assistant.talk.collectAsStateWithLifecycle()
            LaunchedEffect(Unit) {
                stage.talk()
                assistant.talk.dropWhile { it == null }.first { it == null }
                finish()
            }
            BackHandler { assistant.close() }
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density * stage.scale, 1f), LocalHelm provides theme, com.helm.launcher.theme.LocalMotion provides moves) {
                talk?.let { Box { TalkCard(it, { assistant.level.value }, moves, assistant::enough, stage.talk, assistant::pick, assistant::close) } }
            }
        }
    }

    /** An app was opened, or the driver went elsewhere. The microphone never stays open behind it. */
    override fun onStop() {
        super.onStop()
        graph.stage?.assistant?.let { if (it.talk.value?.listening == true) it.close() }
        finish()
    }

    override fun finish() { super.finish(); @Suppress("DEPRECATION") overridePendingTransition(0, 0) }
}
