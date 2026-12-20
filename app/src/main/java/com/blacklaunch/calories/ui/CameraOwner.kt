package com.blacklaunch.calories.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner

/**
 * Власний життєвий цикл для камери на одній вкладці. `controller.unbind()` вимикає ВСІ камери додатку —
 * при переході «Штрих-код» → «Етикетка» стара вкладка вимикала нову (чорний екран, ліхтарик мертвий).
 * Тепер кожна вкладка, зникаючи, закриває лише свій цикл, а з ним — лише свою камеру.
 */
@Composable
fun rememberCameraOwner(): LifecycleOwner {
    val parent = LocalLifecycleOwner.current
    val owner = remember {
        object : LifecycleOwner {
            val registry = LifecycleRegistry(this)
            override val lifecycle: Lifecycle get() = registry
        }
    }
    DisposableEffect(parent) {
        val observer = LifecycleEventObserver { _, event ->
            if (owner.registry.currentState != Lifecycle.State.DESTROYED && event != Lifecycle.Event.ON_DESTROY) {
                owner.registry.handleLifecycleEvent(event)
            }
        }
        parent.lifecycle.addObserver(observer)
        onDispose {
            parent.lifecycle.removeObserver(observer)
            if (owner.registry.currentState.isAtLeast(Lifecycle.State.CREATED)) {
                owner.registry.currentState = Lifecycle.State.DESTROYED
            }
        }
    }
    return owner
}
