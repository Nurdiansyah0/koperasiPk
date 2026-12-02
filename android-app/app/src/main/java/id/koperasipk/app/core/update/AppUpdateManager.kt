package id.koperasipk.app.core.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import id.koperasipk.app.BuildConfig
import id.koperasipk.app.core.designsystem.BrandEmeraldDark
import id.koperasipk.app.core.designsystem.BrandNavy
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request

@Serializable
data class GithubReleaseDto(
    @SerialName("tag_name") val tagName: String = "",
    val name: String = "",
    val body: String = "",
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    val assets: List<GithubAssetDto> = emptyList(),
)

@Serializable
data class GithubAssetDto(
    val name: String = "",
    val size: Long = 0L,
    @SerialName("browser_download_url") val browserDownloadUrl: String = "",
)

data class AppReleaseInfo(
    val versionName: String,
    val title: String,
    val notes: String,
    val downloadUrl: String,
    val sizeBytes: Long,
)

data class AppUpdateUiState(
    val isChecking: Boolean = false,
    val availableRelease: AppReleaseInfo? = null,
    val isDialogVisible: Boolean = false,
    val isDownloading: Boolean = false,
    val downloadProgress: Float = 0f,
    val downloadedFilePath: String? = null,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
)

class AppUpdateManager(
    private val appContext: Context,
    private val json: Json,
) {
    private val httpClient: OkHttpClient = OkHttpClient.Builder().build()

    private val _state = MutableStateFlow(AppUpdateUiState())
    val state: StateFlow<AppUpdateUiState> = _state.asStateFlow()

    @Volatile
    private var hasAutoCheckedThisSession: Boolean = false

    suspend fun autoCheckOnce() {
        if (hasAutoCheckedThisSession) return
        hasAutoCheckedThisSession = true
        checkForUpdate(manual = false)
    }

    suspend fun checkForUpdate(manual: Boolean = true): String? {
        if (_state.value.isChecking || _state.value.isDownloading) return null
        _state.update { it.copy(isChecking = true, errorMessage = null, statusMessage = null) }

        return try {
            val release = withContext(Dispatchers.IO) { fetchLatestRelease() }
            if (release == null) {
                _state.update { it.copy(isChecking = false) }
                if (manual) "Gagal memeriksa pembaruan dari server rilis" else null
            } else {
                val currentClean = cleanVersion(BuildConfig.VERSION_NAME)
                val remoteClean = cleanVersion(release.versionName)
                if (isRemoteNewer(current = currentClean, remote = remoteClean)) {
                    _state.update {
                        it.copy(
                            isChecking = false,
                            availableRelease = release,
                            isDialogVisible = true,
                        )
                    }
                    null
                } else {
                    _state.update { it.copy(isChecking = false, availableRelease = null, isDialogVisible = false) }
                    if (manual) "Aplikasi sudah versi terbaru (v$currentClean)" else null
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            _state.update { it.copy(isChecking = false) }
            if (manual) "Tidak dapat memeriksa pembaruan saat ini" else null
        }
    }

    fun dismissDialog() {
        if (_state.value.isDownloading) return
        _state.update { it.copy(isDialogVisible = false, errorMessage = null) }
    }

    suspend fun downloadAndInstall(context: Context) {
        val release = _state.value.availableRelease ?: return
        if (_state.value.isDownloading) return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !appContext.packageManager.canRequestPackageInstalls()) {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${appContext.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }
            _state.update {
                it.copy(
                    errorMessage = "Aktifkan izin 'Install aplikasi tidak dikenal' lalu ketuk Update Sekarang lagi."
                )
            }
            return
        }

        _state.update {
            it.copy(
                isDownloading = true,
                downloadProgress = 0f,
                errorMessage = null,
            )
        }

        try {
            val apkFile = withContext(Dispatchers.IO) {
                downloadApk(release) { progress ->
                    _state.update { s -> s.copy(downloadProgress = progress) }
                }
            }
            _state.update {
                it.copy(
                    isDownloading = false,
                    downloadProgress = 1f,
                    downloadedFilePath = apkFile.absolutePath,
                    isDialogVisible = false,
                )
            }
            launchApkInstaller(context, apkFile)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.update {
                it.copy(
                    isDownloading = false,
                    errorMessage = "Gagal mengunduh pembaruan: ${e.localizedMessage ?: "Periksa koneksi internet"}",
                )
            }
        }
    }

    private fun fetchLatestRelease(): AppReleaseInfo? {
        val req = Request.Builder()
            .url(GITHUB_LATEST_RELEASE_URL)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "KoperasiPK-Android/${BuildConfig.VERSION_NAME}")
            .build()

        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val bodyStr = resp.body?.string() ?: return null
            val dto = json.decodeFromString(GithubReleaseDto.serializer(), bodyStr)
            if (dto.draft || dto.tagName.isBlank()) return null

            val isDebugApp = BuildConfig.APPLICATION_ID.endsWith(".dev")
            val preferredAsset = if (isDebugApp) {
                dto.assets.firstOrNull { it.name.contains("debug", ignoreCase = true) && it.name.endsWith(".apk") }
                    ?: dto.assets.firstOrNull { it.name.endsWith(".apk") }
            } else {
                dto.assets.firstOrNull { it.name.contains("release", ignoreCase = true) && it.name.endsWith(".apk") }
                    ?: dto.assets.firstOrNull { it.name.endsWith(".apk") }
            } ?: return null

            return AppReleaseInfo(
                versionName = dto.tagName.removePrefix("v"),
                title = dto.name.ifBlank { "Koperasi PK Batam ${dto.tagName}" },
                notes = dto.body.trim(),
                downloadUrl = preferredAsset.browserDownloadUrl,
                sizeBytes = preferredAsset.size,
            )
        }
    }

    private fun downloadApk(
        release: AppReleaseInfo,
        onProgress: (Float) -> Unit,
    ): File {
        val updatesDir = File(appContext.cacheDir, "apk_updates")
        if (!updatesDir.exists()) {
            updatesDir.mkdirs()
        }
        updatesDir.listFiles()?.forEach { runCatching { it.delete() } }

        val targetFile = File(updatesDir, "koperasi-pk-${release.versionName}.apk")
        val req = Request.Builder()
            .url(release.downloadUrl)
            .header("User-Agent", "KoperasiPK-Android/${BuildConfig.VERSION_NAME}")
            .build()

        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("HTTP ${resp.code}")
            }
            val body = resp.body ?: throw IllegalStateException("File APK kosong")
            val totalBytes = body.contentLength().takeIf { it > 0 } ?: release.sizeBytes

            body.byteStream().use { input ->
                FileOutputStream(targetFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    var downloaded = 0L
                    var read: Int
                    while (input.read(buffer).also { read = it } != -1) {
                        output.write(buffer, 0, read)
                        downloaded += read
                        if (totalBytes > 0) {
                            onProgress((downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f))
                        }
                    }
                    output.flush()
                }
            }
        }
        return targetFile
    }

    private fun launchApkInstaller(context: Context, apkFile: File) {
        val authority = "${appContext.packageName}.fileprovider"
        val apkUri = FileProvider.getUriForFile(appContext, authority, apkFile)
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(installIntent)
    }

    companion object {
        private const val GITHUB_LATEST_RELEASE_URL =
            "https://api.github.com/repos/Nurdiansyah0/koperasiPk/releases/latest"

        internal fun cleanVersion(raw: String): String =
            raw.trim().removePrefix("v").substringBefore("-")

        internal fun isRemoteNewer(current: String, remote: String): Boolean {
            val curParts = current.split(".").map { it.toIntOrNull() ?: 0 }
            val remParts = remote.split(".").map { it.toIntOrNull() ?: 0 }
            val maxLen = maxOf(curParts.size, remParts.size)
            for (i in 0 until maxLen) {
                val c = curParts.getOrElse(i) { 0 }
                val r = remParts.getOrElse(i) { 0 }
                if (r > c) return true
                if (r < c) return false
            }
            return false
        }
    }
}

@Composable
fun AppUpdateDialog(
    state: AppUpdateUiState,
    onUpdateClick: () -> Unit,
    onDismiss: () -> Unit,
) {
    val release = state.availableRelease ?: return
    if (!state.isDialogVisible) return

    val sizeMb = if (release.sizeBytes > 0) {
        String.format("%.1f MB", release.sizeBytes / (1024f * 1024f))
    } else {
        "~7.5 MB"
    }

    AlertDialog(
        onDismissRequest = { if (!state.isDownloading) onDismiss() },
        shape = RoundedCornerShape(20.dp),
        icon = {
            Icon(
                imageVector = Icons.Rounded.SystemUpdate,
                contentDescription = null,
                tint = BrandEmeraldDark,
                modifier = Modifier.size(32.dp),
            )
        },
        title = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "Pembaruan Tersedia (v${release.versionName})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "Versi saat ini: v${BuildConfig.VERSION_NAME} • Ukuran $sizeMb",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Pembaruan akan langsung dipasang tanpa menghapus sesi login atau data lokal Anda.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(12.dp),
                    )
                }

                if (state.isDownloading) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        val pct = (state.downloadProgress * 100).toInt()
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "Mengunduh pembaruan...",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "$pct%",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = BrandEmeraldDark,
                            )
                        }
                        LinearProgressIndicator(
                            progress = { state.downloadProgress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp),
                            color = BrandEmeraldDark,
                        )
                    }
                }

                state.errorMessage?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onUpdateClick,
                enabled = !state.isDownloading,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = BrandNavy),
            ) {
                if (state.isDownloading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = Color.White,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Mengunduh...")
                } else {
                    Text("Update Sekarang", fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            if (!state.isDownloading) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("Nanti")
                }
            }
        },
    )
}
