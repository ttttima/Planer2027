package com.tima.planer2027.ui.settings

import android.net.Uri
import android.util.Log
import com.tima.planer2027.PlanerApp
import com.tima.planer2027.notify.DayResults
import com.tima.planer2027.tr
import com.tima.planer2027.track.Trackers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.time.Instant

sealed interface BackupState {
    data object Idle : BackupState
    data class Working(val text: String) : BackupState
    /** Checked and ready; waits for the user's yes. */
    data class Confirm(val file: BackupFile) : BackupState
    data class Done(val text: String) : BackupState
    data class Failed(val text: String) : BackupState
}

/** One per process, so a backup survives rotating or leaving the screen. */
object BackupJob {
    private const val MAX_BYTES = 32 * 1024 * 1024
    private val _state = MutableStateFlow<BackupState>(BackupState.Idle)
    val state: StateFlow<BackupState> = _state.asStateFlow()

    fun export(app: PlanerApp, uri: Uri) = run(app, tr("Writing the backup...", "Zapisuję kopię zapasową..."), tr("The backup was not saved. Do not rely on that file. ", "Kopia zapasowa nie została zapisana. Nie polegaj na tym pliku. ")) {
        val text = Backup.encode(app.repo.exportTables(), app.settings.settings.value, Instant.now())
        // "wt" also empties an older, longer backup that is being overwritten.
        val out = app.contentResolver.openOutputStream(uri, "wt") ?: throw IOException(tr("The file could not be opened.", "Nie udało się otworzyć pliku."))
        out.use { it.write(text.toByteArray()) }
        BackupState.Done(tr("Backup saved.", "Kopia zapasowa zapisana."))
    }

    fun read(app: PlanerApp, uri: Uri) = run(app, tr("Checking the backup...", "Sprawdzam kopię zapasową..."), tr("Nothing was changed. ", "Nic się nie zmieniło. ")) {
        val input = app.contentResolver.openInputStream(uri) ?: throw IOException(tr("The file could not be opened.", "Nie udało się otworzyć pliku."))
        val bytes = input.use {
            val all = ByteArrayOutputStream()
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val n = it.read(buffer)
                if (n < 0) break
                all.write(buffer, 0, n)
                if (all.size() > MAX_BYTES) throw BackupException(tr("The file is too big to be a backup.", "Plik jest za duży jak na kopię zapasową."))
            }
            all.toByteArray()
        }
        BackupState.Confirm(Backup.decode(bytes.decodeToString()))
    }

    fun restore(app: PlanerApp) {
        val file = (state.value as? BackupState.Confirm)?.file ?: return
        run(app, tr("Restoring...", "Przywracam..."), tr("Nothing was changed. ", "Nic się nie zmieniło. ")) {
            app.repo.importTables(file.tables)
            app.settings.update { file.settings.copy(homeReminder = it.homeReminder, home = it.home, homeApps = it.homeApps, trackTrail = it.trackTrail, lang = it.lang) }
            Trackers.onImported(app)
            // The data is in by now: trouble here must not read as "nothing was changed".
            runCatching { DayResults.schedule(app); Trackers.start(app) }.onFailure { Log.w("Backup", "restart failed", it) }
            BackupState.Done(tr("Backup restored.", "Kopia zapasowa przywrócona."))
        }
    }

    fun cancel() { if (state.value is BackupState.Confirm) _state.value = BackupState.Idle }
    fun failed(text: String) { _state.value = BackupState.Failed(text) }

    private fun run(app: PlanerApp, working: String, onError: String, work: suspend () -> BackupState) {
        if (state.value is BackupState.Working) return
        _state.value = BackupState.Working(working)
        app.scope.launch(Dispatchers.IO) {
            _state.value = try {
                work()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("Backup", "failed", e)
                BackupState.Failed(onError + if (e is BackupException || e is IOException) e.message.orEmpty() else tr("The phone refused it (${e.javaClass.simpleName}).", "Telefon odmówił (${e.javaClass.simpleName})."))
            }
        }
    }
}
