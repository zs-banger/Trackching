package app.trackching

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.IntentCompat
import androidx.core.content.pm.PackageInfoCompat
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
actual fun rememberUpdateInstaller(): UpdateInstaller {
    val context = LocalContext.current
    val installer = AndroidUpdateInstaller.get(context)
    // Android's "Install" prompt is shown from the screen, not from the background: Android 10 and newer
    // don't let an app open a screen while it's in the background. If the app was away when the file
    // was ready, the prompt shows as soon as it's back.
    val prompt by installer.prompt.collectAsState()
    LaunchedEffect(prompt) {
        val intent = prompt ?: return@LaunchedEffect
        installer.prompt.value = null
        runCatching { context.startActivity(intent) }.onFailure { installer.fail(InstallProblem.Unreadable) }
    }
    return installer
}

/**
 * P6-10: one for the whole app, not one per screen, so a download keeps going when you switch tabs
 * or leave the app. It lives as long as the app's process.
 */
class AndroidUpdateInstaller private constructor(private val context: Context) : UpdateInstaller {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val _state = MutableStateFlow<InstallState>(InstallState.Idle)
    override val state: StateFlow<InstallState> = _state

    /** Android's "Install" prompt, waiting for the screen to show it. */
    val prompt = MutableStateFlow<Intent?>(null)

    private var job: Job? = null
    private val folder = File(context.cacheDir, "updates")
    private var waiting: File? = null // downloaded and checked, waiting for the permission

    init {
        folder.deleteRecursively() // a file left by an install that was cancelled or failed last time
    }

    override fun start(release: Release) {
        if (job?.isActive == true) return
        if (release.apkUrl.isBlank()) {
            _state.value = InstallState.Failed(InstallProblem.NoFile)
            return
        }
        job = scope.launch {
            _state.value = InstallState.Downloading(null)
            val file = File(folder, apkName(release.version))
            val hash = downloadApk(release.apkUrl, file) { percent -> _state.value = InstallState.Downloading(percent) }
            if (hash == null) {
                _state.value = InstallState.Failed(InstallProblem.Network)
                return@launch
            }
            _state.value = InstallState.Checking
            val problem = withContext(Dispatchers.IO) { check(file, digestMatches(release.apkDigest, hash)) }
            if (problem != null) {
                file.delete()
                _state.value = InstallState.Failed(problem)
                return@launch
            }
            if (!canInstall()) {
                waiting = file
                _state.value = InstallState.NeedsPermission
                return@launch
            }
            install(file)
        }
    }

    override fun cancel() {
        job?.cancel()
        job = null
        waiting = null
        folder.deleteRecursively()
        _state.value = InstallState.Idle
    }

    override fun allow() {
        if (Build.VERSION.SDK_INT < 26) return
        val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    override fun resume() {
        val file = waiting ?: return
        if (_state.value != InstallState.NeedsPermission || !canInstall()) return
        waiting = null
        job = scope.launch { install(file) }
    }

    override fun dismiss() {
        if (_state.value is InstallState.Failed) _state.value = InstallState.Idle
    }

    /** Called by [UpdateInstallReceiver] when Android's installer reports back. */
    fun fail(why: String) {
        _state.value = InstallState.Failed(why)
    }

    /** Before Android 8, installing from outside the store is one switch for the whole phone, and Android asks itself. */
    private fun canInstall(): Boolean =
        Build.VERSION.SDK_INT < 26 || context.packageManager.canRequestPackageInstalls()

    /** The checks before installing (see [installProblem]). Null when the file is fine. */
    private fun check(file: File, digestOk: Boolean): String? {
        val pm = context.packageManager
        val apk = archiveInfo(pm, file)
        val installed = pm.getPackageInfo(context.packageName, signingFlag())
        val sameKey = apk != null && signers(apk).intersect(signers(installed)).isNotEmpty()
        return installProblem(
            digestOk = digestOk,
            apkPackage = apk?.packageName,
            ourPackage = context.packageName,
            sameKey = sameKey,
            apkVersionCode = apk?.let { PackageInfoCompat.getLongVersionCode(it) } ?: 0,
            installedVersionCode = PackageInfoCompat.getLongVersionCode(installed),
        )
    }

    /**
     * Streams the file into a PackageInstaller session and commits it. Android then shows its own
     * "Install" prompt (through [UpdateInstallReceiver]). No FileProvider: the bytes go straight into
     * the session, so the file is never shared with another app.
     */
    private suspend fun install(file: File) {
        _state.value = InstallState.Installing
        val ok = withContext(Dispatchers.IO) {
            runCatching {
                val installer = context.packageManager.packageInstaller
                val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
                params.setAppPackageName(context.packageName)
                val id = installer.createSession(params)
                installer.openSession(id).use { session ->
                    file.inputStream().use { input ->
                        session.openWrite("trackching.apk", 0, file.length()).use { output ->
                            input.copyTo(output)
                            session.fsync(output)
                        }
                    }
                    val report = Intent(context, UpdateInstallReceiver::class.java).setPackage(context.packageName)
                    val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                        (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0) // the installer adds its result
                    session.commit(PendingIntent.getBroadcast(context, id, report, flags).intentSender)
                }
            }.isSuccess
        }
        file.delete() // the session has its own copy now
        if (!ok) _state.value = InstallState.Failed(InstallProblem.Unreadable)
    }

    companion object {
        @SuppressLint("StaticFieldLeak") // the application context, which lives as long as the app
        @Volatile private var instance: AndroidUpdateInstaller? = null

        fun get(context: Context): AndroidUpdateInstaller =
            instance ?: synchronized(this) {
                instance ?: AndroidUpdateInstaller(context.applicationContext).also { instance = it }
            }
    }
}

@Suppress("DEPRECATION") // GET_SIGNATURES before Android 9, where GET_SIGNING_CERTIFICATES doesn't exist
private fun signingFlag(): Int =
    if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES

private fun archiveInfo(pm: PackageManager, file: File): PackageInfo? =
    if (Build.VERSION.SDK_INT >= 33) {
        pm.getPackageArchiveInfo(file.path, PackageManager.PackageInfoFlags.of(signingFlag().toLong()))
    } else {
        @Suppress("DEPRECATION")
        pm.getPackageArchiveInfo(file.path, signingFlag())
    }

/** The certificates an app is signed with, past ones included, so a key rotation still counts as the same key. */
@Suppress("DEPRECATION")
private fun signers(info: PackageInfo): Set<String> =
    if (Build.VERSION.SDK_INT >= 28) {
        val signing = info.signingInfo ?: return emptySet()
        val certs = if (signing.hasMultipleSigners()) signing.apkContentsSigners else signing.signingCertificateHistory
        certs.orEmpty().map { it.toCharsString() }.toSet()
    } else {
        info.signatures.orEmpty().map { it.toCharsString() }.toSet()
    }

/**
 * P6-10: Android's installer reports here. "Pending user action" carries its Install prompt, which the
 * screen shows. Success needs nothing: Android replaces the app and it starts again.
 */
class UpdateInstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val installer = AndroidUpdateInstaller.get(context)
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val prompt = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
                if (prompt == null) installer.fail(InstallProblem.Unreadable) else installer.prompt.value = prompt
            }
            PackageInstaller.STATUS_SUCCESS -> Unit
            PackageInstaller.STATUS_FAILURE_ABORTED -> installer.cancel() // "Cancel" on Android's prompt
            else -> installer.fail(
                "Android didn't install the update" +
                    (intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)?.let { ": $it" } ?: "."),
            )
        }
    }
}
