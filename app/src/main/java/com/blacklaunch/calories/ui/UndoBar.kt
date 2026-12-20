package com.blacklaunch.calories.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.blacklaunch.calories.R
import com.blacklaunch.calories.ui.theme.Palette
import com.blacklaunch.calories.ui.theme.Space
import kotlinx.coroutines.delay

/** «Видалено · Повернути» — спільна для всіх екранів, над нижньою панеллю, нічого не зсуває. */
@Composable
fun UndoBar(vm: AppViewModel, visible: Boolean, modifier: Modifier = Modifier) {
    val deleted = vm.lastDeleted
    LaunchedEffect(deleted) {
        if (deleted != null) {
            delay(4000)
            vm.clearUndo()
        }
    }
    AnimatedVisibility(visible && deleted != null, enter = fadeIn(), exit = fadeOut(), modifier = modifier) {
        Row(
            Modifier
                .clip(RoundedCornerShape(24.dp))
                .background(Palette.Ink)
                .padding(start = Space.l, end = Space.xs, top = Space.xs, bottom = Space.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val text = (deleted as? Undo.WaterAdd)?.let { "+" + waterAmount(it.ml) } ?: stringResource(R.string.deleted)
            Text(text, color = Color.White, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.width(Space.s))
            Text(
                stringResource(R.string.undo),
                color = Palette.Mint,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.clip(RoundedCornerShape(20.dp)).clickable { vm.undoDelete() }.padding(horizontal = Space.m, vertical = Space.s),
            )
        }
    }
}
