package com.helm.launcher.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.helm.launcher.R
import com.helm.launcher.system.Readout
import com.helm.launcher.theme.LocalHelm

/** CarReadout's own icon, cut the way a launcher cuts it. */
@Composable
fun ReadoutIcon(size: Dp) = Box(Modifier.size(size).clip(RoundedCornerShape(size * 0.24f)), Alignment.Center) {
    for (layer in listOf(R.drawable.carreadout_ground, R.drawable.carreadout_mark)) Image(painterResource(layer), null, Modifier.requiredSize(size * 1.5f))
}

/** Tells about CarReadout: once by itself while parked, and whenever it is tapped in My car. */
@Composable
fun ReadoutSheet(onGet: () -> Unit, onClose: () -> Unit) = Sheet("Know your car better", onClose, wide = true) {
    val t = LocalHelm.current
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), Arrangement.spacedBy(20.dp), Alignment.CenterVertically) {
        ReadoutIcon(84.dp)
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            Plain("CarReadout", t.title(32.sp))
            HText("A free app from the maker of Dashscape", t.body(21.sp, t.colors.muted), maxLines = 2)
        }
    }
    // The buttons come before the details, so a low screen shows them without scrolling.
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), Arrangement.spacedBy(10.dp)) {
        PillButton("Get it", Modifier.weight(1f), Icon.Save, primary = true) { onClose(); onGet() }
        PillButton("Not now", Modifier.weight(1f), onClick = onClose)
    }
    @Composable fun Point(icon: Icon, text: String) = Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), Arrangement.spacedBy(18.dp), Alignment.CenterVertically) {
        HelmIcon(icon, t.colors.primary, 32.dp); HText(text, t.body(22.sp), Modifier.weight(1f), maxLines = 3)
    }
    Point(Icon.Engine, "Reads the car's fault codes and explains the common ones")
    Point(Icon.Gauge, "Shows live values from the engine")
    Point(Icon.Check, "Guides you through checking a used car, or a new one before you accept it")
    HText("Live values need an OBD2 adapter in the car. Without one, you can look around with a demo car.", t.label(), Modifier.padding(horizontal = 12.dp), maxLines = 3)
    HText("For your phone: ${Readout.SITE}", t.label(), Modifier.padding(horizontal = 12.dp), maxLines = 2)
}
