package io.github.kebasaa.littlewardrobes.ui.backup.restore

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.data.backup.restore.DocumentSource
import io.github.kebasaa.littlewardrobes.data.backup.restore.ImportRunner
import io.github.kebasaa.littlewardrobes.data.backup.restore.ImportState
import kotlinx.coroutines.flow.StateFlow

/** The import itself runs in [ImportRunner], also when this screen is left. */
class ImportViewModel(private val runner: ImportRunner) : ViewModel() {
    val state: StateFlow<ImportState> = runner.state

    init {
        runner.clearInterrupted()
    }

    /** @param uri of the file that the user has chosen. */
    fun open(context: Context, uri: Uri) = runner.open(DocumentSource(context.applicationContext, uri))

    fun start(bringBackDeleted: Boolean) = runner.start(bringBackDeleted)

    fun cancel() = runner.cancel()

    fun dismiss() = runner.dismiss()

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                ImportViewModel((this[APPLICATION_KEY] as LittleWardrobesApp).container.imports)
            }
        }
    }
}
