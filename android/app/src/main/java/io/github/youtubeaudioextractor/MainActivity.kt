package io.github.youtubeaudioextractor

import android.app.Application
import android.content.ContentValues
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import java.io.File

private const val PROCESS_ID = "extract"

class MainViewModel(private val app: Application) : AndroidViewModel(app) {
    var url by mutableStateOf("")
    var status by mutableStateOf("Getting ready…")
        private set
    var failed by mutableStateOf(false)
        private set
    var preparing by mutableStateOf(true)
        private set
    var running by mutableStateOf(false)
        private set

    /** Download progress 0..1, or null while it can't be measured. */
    var progress by mutableStateOf<Float?>(null)
        private set
    var saved by mutableStateOf<Uri?>(null)
        private set

    private var job: Job? = null

    private val ready = viewModelScope.async(Dispatchers.IO) {
        try {
            status = "Unpacking yt-dlp and FFmpeg…"
            YoutubeDL.init(app)
            FFmpeg.init(app)
            status = "Checking for a newer yt-dlp…"
            // YouTube changes often and the bundled yt-dlp ages. Offline, the current one is used.
            runCatching { YoutubeDL.updateYoutubeDL(app, YoutubeDL.UpdateChannel.STABLE) }
            if (!running) status = "Ready · yt-dlp ${YoutubeDL.version(app)}"
        } catch (e: Exception) {
            fail("Couldn't start yt-dlp: ${e.message}")
            throw e
        } finally {
            preparing = false
        }
    }

    fun onShared(text: String) {
        url = findUrl(text) ?: text
        download()
    }

    fun download() {
        if (running) return
        val link = findUrl(url) ?: return fail("Paste a YouTube link first.")
        running = true
        failed = false
        saved = null
        progress = null
        if (!preparing) status = "Starting…"
        job = viewModelScope.launch(Dispatchers.IO) {
            try {
                ready.await()
                status = "Starting…"
                val dir = File(app.cacheDir, "download").apply { deleteRecursively(); mkdirs() }
                val request = YoutubeDLRequest(link).apply {
                    // Same choices as the desktop app.
                    addOption("-f", "bestaudio/best")
                    addOption("--extract-audio")
                    addOption("--audio-format", "mp3")
                    addOption("--no-playlist")
                    addOption("--retries", 10)
                    addOption("--fragment-retries", 10)
                    addOption("-o", "${dir.absolutePath}/%(title)s.%(ext)s")
                }
                YoutubeDL.execute(request, PROCESS_ID) { percent, _, line ->
                    when {
                        line.startsWith("[ExtractAudio]") -> {
                            progress = null
                            status = "Converting to MP3…"
                        }
                        percent > 0 -> {
                            progress = percent / 100f
                            status = "Downloading… ${percent.toInt()}%"
                        }
                    }
                }
                val mp3 = dir.listFiles { f -> f.extension == "mp3" }?.firstOrNull()
                    ?: throw IllegalStateException("yt-dlp finished without an MP3.")
                saved = saveToMusic(mp3)
                status = "Saved to Music/Extractor\n${mp3.nameWithoutExtension}"
                dir.deleteRecursively()
            } catch (e: YoutubeDL.CanceledException) {
                status = "Stopped."
            } catch (e: CancellationException) {
                status = "Stopped."
            } catch (e: Exception) {
                fail(errorLine(e.message))
            } finally {
                running = false
                progress = null
            }
        }
    }

    fun stop() {
        job?.cancel() // still waiting for setup
        YoutubeDL.destroyProcessById(PROCESS_ID) // already downloading
    }

    /** Copies [file] into Music/Extractor, where music apps and Files find it. */
    private fun saveToMusic(file: File): Uri {
        val resolver = app.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME, file.name)
            put(MediaStore.Audio.Media.MIME_TYPE, "audio/mpeg")
            put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/Extractor")
            put(MediaStore.Audio.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values)
            ?: throw IllegalStateException("Couldn't create the file in Music.")
        try {
            val out = resolver.openOutputStream(uri) ?: throw IllegalStateException("Couldn't write to Music.")
            out.use { file.inputStream().use { input -> input.copyTo(it) } }
            resolver.update(uri, ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }, null, null)
        } catch (e: Exception) {
            resolver.delete(uri, null, null) // no half-written file left in Music
            throw e
        }
        return uri
    }

    private fun fail(message: String) {
        failed = true
        status = message
    }
}

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) handle(intent) // not again after a rotation
        setContent { ExtractorTheme { ExtractorScreen(vm, ::play) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND) intent.getStringExtra(Intent.EXTRA_TEXT)?.let(vm::onShared)
    }

    private fun play(uri: Uri) {
        runCatching { // no music player installed: nothing to open it with
            startActivity(
                Intent(Intent.ACTION_VIEW).setDataAndType(uri, "audio/mpeg")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
            )
        }
    }
}

private val Ink = Color(0xFF0A0A0C)
private val Lime = Color(0xFFD4F34A)
private val Colors = darkColorScheme(
    primary = Lime,
    onPrimary = Ink,
    secondaryContainer = Color(0xFF2A2A31),
    onSecondaryContainer = Lime,
    background = Ink,
    surface = Ink,
)

@Composable
private fun ExtractorTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Colors) { Surface(Modifier.fillMaxSize(), content = content) }
}

@Composable
private fun ExtractorScreen(vm: MainViewModel, onPlay: (Uri) -> Unit) {
    val clipboard = LocalClipboardManager.current
    // shortcut: no foreground service, so a download stops if Android kills the app; add one if that bites
    LocalView.current.keepScreenOn = vm.running
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Extractor", style = MaterialTheme.typography.headlineLarge)
        Text("Paste a YouTube link, or share a video to Extractor from the YouTube app.", color = muted)
        OutlinedTextField(
            value = vm.url,
            onValueChange = { vm.url = it },
            label = { Text("YouTube link") },
            singleLine = true,
            enabled = !vm.running,
            modifier = Modifier.fillMaxWidth(),
            trailingIcon = {
                TextButton(onClick = { clipboard.getText()?.let { vm.url = it.text } }, enabled = !vm.running) {
                    Text("Paste")
                }
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
            keyboardActions = KeyboardActions(onGo = { vm.download() }),
        )
        if (vm.running) {
            OutlinedButton(onClick = vm::stop, Modifier.fillMaxWidth().height(52.dp)) { Text("Stop") }
        } else {
            Button(onClick = vm::download, Modifier.fillMaxWidth().height(52.dp)) { Text("Download MP3") }
        }
        if (vm.running || vm.preparing) {
            val p = vm.progress
            if (p == null) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            } else {
                LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth())
            }
        }
        Text(vm.status, color = if (vm.failed) MaterialTheme.colorScheme.error else muted)
        vm.saved?.let { uri -> FilledTonalButton(onClick = { onPlay(uri) }) { Text("Play") } }
    }
}
