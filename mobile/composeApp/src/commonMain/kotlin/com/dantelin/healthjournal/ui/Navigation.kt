package com.dantelin.healthjournal.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

sealed interface Screen {
    data object Home : Screen
    data class Edit(val recordId: Long? = null, val copyFrom: Long? = null) : Screen
    data object History : Screen
    data object Sleep : Screen
    data object Settings : Screen
    data class MemberEdit(val memberId: Long? = null) : Screen
    data object Transfer : Screen
}

class Navigator {
    private val stack = mutableStateListOf<Screen>(Screen.Home)
    val current: Screen get() = stack.last()
    val canGoBack: Boolean get() = stack.size > 1

    /** A screen with unsaved input can ask first; returning true means it handled the back press. */
    var backInterceptor: (() -> Boolean)? by mutableStateOf(null)

    fun push(screen: Screen) { stack.add(screen) }

    fun replace(screen: Screen) { stack[stack.lastIndex] = screen }

    fun back() {
        if (backInterceptor?.invoke() == true) return
        pop()
    }

    fun pop() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
}
