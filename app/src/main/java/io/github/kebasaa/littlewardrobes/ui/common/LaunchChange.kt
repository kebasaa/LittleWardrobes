package io.github.kebasaa.littlewardrobes.ui.common

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Makes a change that is completed even if the parents leave the screen right after the tap. */
internal fun ViewModel.launchChange(change: suspend () -> Unit) {
    viewModelScope.launch { withContext(NonCancellable) { change() } }
}
