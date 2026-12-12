package com.rk.activities.terminal

import android.Manifest
import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.rk.exec.isTerminalInstalled
import com.rk.file.child
import com.rk.file.localBinDir
import com.rk.file.sandboxDir
import com.rk.resources.getString
import com.rk.resources.strings
import com.rk.remote.RemoteShellRegistry
import com.rk.terminal.BUNDLED_ROOTFS_ABI
import com.rk.terminal.BUNDLED_ROOTFS_ASSET
import com.rk.terminal.NEXT_STAGE
import com.rk.terminal.ROOTFS_ARM
import com.rk.terminal.ROOTFS_ARM64
import com.rk.terminal.ROOTFS_X64
import com.rk.terminal.SessionService
import com.rk.terminal.TerminalBackEnd
import com.rk.terminal.TerminalScreen
import com.rk.terminal.changeSession
import com.rk.terminal.getNextStage
import com.rk.terminal.terminalView
import com.rk.theme.XedTheme
import com.rk.utils.errorDialog
import com.rk.utils.getTempDir
import com.rk.utils.logError
import com.rk.utils.toast
import java.io.File
import java.lang.ref.WeakReference
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

class Terminal : AppCompatActivity() {
    var sessionBinder by mutableStateOf<WeakReference<SessionService.SessionBinder>?>(null)
    var isBound = false

    /** Set when this activity was opened for an SSH session instead of the local sandbox. */
    var sshConnectionId: String? = null
        private set

    var sshStartPath: String? = null
        private set

    var sshCommand: String? = null
        private set

    var sshSessionName: String? = null
        private set

    val serviceConnection =
        object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
                val binder = service as SessionService.SessionBinder
                sessionBinder = WeakReference(binder)
                // sessionBinder = WeakReference(binder)
                isBound = true
                handleIntent(intent)
            }

            override fun onServiceDisconnected(name: ComponentName?) {
                isBound = false
                sessionBinder = null
            }
        }

    override fun onStart() {
        super.onStart()
        ContextCompat.startForegroundService(this, Intent(this, SessionService::class.java))

        Intent(this, SessionService::class.java).also { intent ->
            bindService(intent, serviceConnection, BIND_AUTO_CREATE)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readSshExtras(intent)
        if (sshConnectionId != null) {
            openSshSession()
        } else {
            handleIntent(intent)
        }
    }

    /** Reads the SSH session extras sent by the SSH feature. */
    private fun readSshExtras(intent: Intent) {
        sshConnectionId = intent.getStringExtra(EXTRA_SSH_CONNECTION)
        sshStartPath = intent.getStringExtra(EXTRA_SSH_START_PATH)
        sshCommand = intent.getStringExtra(EXTRA_SSH_COMMAND)
        sshSessionName = intent.getStringExtra(EXTRA_SSH_NAME)
    }

    private var sshOpening = false

    /**
     * Opens the SSH shell and turns it into a regular terminal session.
     *
     * The connection is established off the main thread; when it fails the terminal falls back to a local session.
     */
    private fun openSshSession() {
        val connectionId = sshConnectionId ?: return
        val binder = sessionBinder?.get() ?: return
        val provider = RemoteShellRegistry.open
        if (provider == null) {
            toast(strings.ssh_connection_failed)
            installNextStage = NEXT_STAGE.NONE
            return
        }
        if (sshOpening) return

        sshOpening = true
        val sessionId = sshSessionName?.takeIf { it.isNotBlank() } ?: "ssh"

        lifecycleScope.launch {
            val shell =
                withContext(Dispatchers.IO) { runCatching { provider(connectionId) }.getOrNull() }
            sshOpening = false

            if (shell == null) {
                toast(strings.ssh_connection_failed)
                installNextStage = NEXT_STAGE.NONE
                return@launch
            }

            val client = TerminalBackEnd()
            binder.createRemoteSession(sessionId, client, shell, sshStartPath, sshCommand)
            binder.getService().currentSession.value = sessionId
            installNextStage = NEXT_STAGE.NONE
            changeSession(sessionId)
        }
    }

    override fun onResume() {
        super.onResume()
        instance = this
    }

    fun handleIntent(intent: Intent) {
        this.intent = intent
        val pwd = intent.getStringExtra("cwd") ?: return
        val binder = sessionBinder?.get() ?: return
        terminalView.get() ?: return

        val sessionId = File(pwd).name

        lifecycleScope.launch(Dispatchers.Main) {
            val client = TerminalBackEnd()
            val info = binder.getSessionInfoByPwd(pwd) ?: binder.createSession(sessionId, client, this@Terminal)

            this@Terminal.changeSession(info.id)
            setIntent(intent)
        }
    }

    override fun onStop() {
        super.onStop()
        if (isBound) {
            unbindService(serviceConnection)
            isBound = false
        }
    }

    private fun needsNotificationPermission(): Boolean {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
    }

    companion object {
        /** SSH session extras, filled in by the SSH feature when a remote file is run. */
        const val EXTRA_SSH_CONNECTION = "ssh_connection_id"

        const val EXTRA_SSH_START_PATH = "ssh_start_path"
        const val EXTRA_SSH_COMMAND = "ssh_command"
        const val EXTRA_SSH_NAME = "ssh_session_name"

        private var activityRef = WeakReference<Terminal?>(null)
        var instance: Terminal?
            get() = activityRef.get()
            private set(value) {
                activityRef = WeakReference(value)
            }
    }

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> }

    @OptIn(DelicateCoroutinesApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        instance = this
        readSshExtras(intent)

        if (needsNotificationPermission()) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        setContent {
            XedTheme {
                Surface {
                    if (sessionBinder != null) {
                        TerminalScreenHost(this)
                    } else {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("Error: No service connection")
                        }
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        if (!isFinishing) {
            super.onDestroy()
            return
        }

        super.onDestroy()
    }

    var progressText by mutableStateOf(strings.installing.getString())
    var installNextStage by mutableStateOf<NEXT_STAGE?>(null)

    @OptIn(DelicateCoroutinesApi::class)
    @Composable
    fun TerminalScreenHost(context: Context) {
        var progress by remember { mutableFloatStateOf(0f) }
        var needsDownload by remember { mutableStateOf(false) }
        var currentFileName by remember { mutableStateOf("") }
        var downloadedBytes by remember { mutableLongStateOf(0L) }
        var totalBytes by remember { mutableLongStateOf(0L) }

        // Helper function to format bytes to MB string
        fun formatBytesToMB(bytes: Long): String {
            return "%.2f".format(bytes / (1024.0 * 1024.0))
        }

        LaunchedEffect(Unit) {
            try {
                // SSH sessions use the remote shell directly, so no rootfs setup is needed.
                if (sshConnectionId != null) {
                    openSshSession()
                    return@LaunchedEffect
                }

                val abi = Build.SUPPORTED_ABIS
                val installed = isTerminalInstalled()

                // The rootfs for arm64 devices ships inside the APK, so first run needs no network at all.
                val bundledRootfsAsset =
                    if (
                        !installed &&
                            abi.contains(BUNDLED_ROOTFS_ABI) &&
                            assetExists(context, BUNDLED_ROOTFS_ASSET)
                    ) {
                        BUNDLED_ROOTFS_ASSET
                    } else {
                        null
                    }

                val filesToDownload = mutableListOf<DownloadFile>()

                if (!installed && bundledRootfsAsset == null) {
                    filesToDownload.add(
                        DownloadFile(
                            url =
                                if (abi.contains("x86_64")) {
                                    ROOTFS_X64
                                } else if (abi.contains("arm64-v8a")) {
                                    ROOTFS_ARM64
                                } else if (abi.contains("armeabi-v7a")) {
                                    ROOTFS_ARM
                                } else {
                                    throw RuntimeException("Unsupported CPU")
                                },
                            outputFile = getTempDir().child("sandbox.tar.gz"),
                        )
                    )
                }

                needsDownload =
                    bundledRootfsAsset != null || filesToDownload.any { file -> file.outputFile.exists().not() }

                setupEnvironment(
                    context = context,
                    filesToDownload = filesToDownload,
                    bundledRootfsAsset = bundledRootfsAsset,
                    onProgress = { fileName, downloaded, total ->
                        downloadedBytes = downloaded
                        totalBytes = total
                        currentFileName = fileName

                        // Bundled assets are copied from the APK, not downloaded, so keep the
                        // generic "Installing…" label for them.
                        if (total > 0 && bundledRootfsAsset == null) {
                            val downloadedMB = formatBytesToMB(downloaded)
                            val totalMB = formatBytesToMB(total)
                            progressText =
                                "${strings.downloading.getString()} ${fileName.removeSuffix(".so").removePrefix("lib")} ($downloadedMB/$totalMB MB)"
                        }
                    },
                    onComplete = { installNextStage = it },
                    onError = { error, file ->
                        when (error) {
                            is UnknownHostException -> {
                                toast(strings.network_err.getString())
                            }

                            is SocketTimeoutException -> {
                                errorDialog(strings.timeout)
                            }

                            else -> {
                                logError(error)
                                GlobalScope.launch(Dispatchers.IO) {
                                    if (file?.absolutePath?.contains(localBinDir().absolutePath) == true) {
                                        localBinDir().deleteRecursively()
                                    }

                                    if (file?.name == "sandbox.tar.gz") {
                                        sandboxDir().deleteRecursively()
                                        File(getTempDir(), "sandbox.tar.gz").delete()
                                    }
                                }
                                errorDialog(msg = "Setup failed: ${error.message}")
                            }
                        }
                        finish()
                    },
                )
            } catch (e: Exception) {
                if (e is UnknownHostException) {
                    toast(strings.network_err.getString())
                } else if (e is SocketTimeoutException) {
                    errorDialog(strings.timeout)
                } else {
                    logError(e)
                    toast("Setup failed: ${e.message}")
                }
                finish()
            }
        }

        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val context = LocalContext.current
            val activity = context as? Activity

            DisposableEffect(Unit) {
                activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

                onDispose { activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
            }

            if (installNextStage == null) {
                if (needsDownload) {
                    Box(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                        Column(
                            modifier = Modifier.align(Alignment.Center),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(text = progressText, style = MaterialTheme.typography.bodyLarge)

                            Spacer(modifier = Modifier.height(16.dp))

                            // The bundled rootfs is a compressed asset, so its size (and therefore a
                            // percentage) is not always known. Fall back to an indeterminate bar.
                            if (totalBytes > 0) {
                                val percent = (downloadedBytes.toFloat() / totalBytes * 100).toInt()
                                progress = downloadedBytes.toFloat() / totalBytes

                                LinearProgressIndicator(
                                    progress = { progress },
                                    modifier = Modifier.fillMaxWidth(0.8f),
                                )

                                Text(
                                    text = "$percent%",
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.padding(top = 8.dp),
                                )
                            } else {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth(0.8f))
                            }
                        }

                        Text(
                            text = stringResource(strings.warn_dont_leave_setup),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp),
                            textAlign = TextAlign.Center,
                        )
                    }
                } else if (sshConnectionId != null) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(text = strings.ssh_connecting.getString())
                    }
                }
            } else {
                TerminalScreen(terminalActivity = this@Terminal)
            }
        }
    }

    data class DownloadFile(val url: String, val outputFile: File)

    @OptIn(DelicateCoroutinesApi::class)
    private suspend fun setupEnvironment(
        context: Context,
        filesToDownload: List<DownloadFile>,
        bundledRootfsAsset: String? = null,
        onProgress: (fileName: String, downloadedBytes: Long, totalBytes: Long) -> Unit,
        onComplete: (NEXT_STAGE) -> Unit,
        onError: (Exception, File?) -> Unit,
    ) {
        var currentFile: File? = null

        withContext(Dispatchers.IO) {
            try {
                if (bundledRootfsAsset != null) {
                    // Play Store builds ship the rootfs inside the APK, so just stage it for extraction.
                    val outputFile = getTempDir().child("sandbox.tar.gz")
                    currentFile = outputFile
                    outputFile.parentFile?.mkdirs()

                    copyAsset(
                        context = context,
                        assetPath = bundledRootfsAsset,
                        outputFile = outputFile,
                        onProgress = { downloaded, total -> onProgress(outputFile.name, downloaded, total) },
                    )

                    runCatching { outputFile.setExecutable(true) }.onFailure { logError(it) }
                } else {
                    filesToDownload.forEach { file ->
                        val outputFile = file.outputFile
                        currentFile = outputFile

                        outputFile.parentFile?.mkdirs()

                        if (!outputFile.exists()) {
                            downloadFile(
                                url = file.url,
                                outputFile = outputFile,
                                onProgress = { downloaded, total ->
                                    onProgress(file.outputFile.name, downloaded, total)
                                },
                            )
                        } else {
                            // Report existing file as already downloaded
                            onProgress(file.outputFile.name, outputFile.length(), outputFile.length())
                        }

                        runCatching { outputFile.setExecutable(true) }.onFailure { logError(it) }
                    }
                }

                val stage = getNextStage(this@Terminal)
                onComplete(stage)
            } catch (e: Exception) {
                logError(e)
                withContext(Dispatchers.Main) { onError(e, currentFile) }
                // Read into a local so it can be smart-cast: `currentFile` is mutated by the
                // lambdas above, which blocks a smart cast on the captured variable itself.
                val failedFile = currentFile
                if (failedFile?.exists() == true) {
                    failedFile.delete()
                }
            }
        }
    }

    /** Returns true when [assetPath] is packaged inside the APK. */
    private fun assetExists(context: Context, assetPath: String): Boolean =
        runCatching { context.assets.open(assetPath).close() }.isSuccess

    /** Copies an asset bundled in the APK to [outputFile], reporting progress as it goes. */
    private suspend fun copyAsset(
        context: Context,
        assetPath: String,
        outputFile: File,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit,
    ) {
        withContext(Dispatchers.IO) {
            // openFd() only works for uncompressed assets, so fall back to a length-less stream.
            val totalBytes = runCatching { context.assets.openFd(assetPath).use { it.length } }.getOrDefault(0L)

            var copiedBytes = 0L
            context.assets.open(assetPath).use { input ->
                outputFile.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var bytesRead: Int

                    while (input.read(buffer).also { bytesRead = it } != -1) {
                        output.write(buffer, 0, bytesRead)
                        copiedBytes += bytesRead
                        withContext(Dispatchers.Main) { onProgress(copiedBytes, totalBytes) }
                    }
                }
            }
        }
    }

    private suspend fun downloadFile(
        url: String,
        outputFile: File,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit,
    ) {
        withContext(Dispatchers.IO) {
            val client =
                OkHttpClient.Builder()
                    .connectTimeout(1, TimeUnit.MINUTES)
                    .readTimeout(1, TimeUnit.MINUTES)
                    .writeTimeout(1, TimeUnit.MINUTES)
                    .callTimeout(10, TimeUnit.MINUTES)
                    .build()
            val request = Request.Builder().url(url).build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw Exception("Failed to download file: ${response.code}")
                }

                val body = response.body
                val totalBytes = body.contentLength()

                var downloadedBytes = 0L

                outputFile.outputStream().use { output ->
                    body.byteStream().use { input ->
                        val buffer = ByteArray(8 * 1024)
                        var bytesRead: Int

                        while (input.read(buffer).also { bytesRead = it } != -1) {
                            output.write(buffer, 0, bytesRead)
                            downloadedBytes += bytesRead
                            withContext(Dispatchers.Main) { onProgress(downloadedBytes, totalBytes) }
                        }
                    }
                }
            }
        }
    }
}
