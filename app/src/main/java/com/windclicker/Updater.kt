package com.windclicker

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

class Release(val version: String, val apkUrl: String, val sha256: String?)

class ReleaseNotes(val version: String, val text: String)

/** Finds, downloads and installs new versions published as GitHub Releases. */
object Updater {
    private const val RELEASES = "https://api.github.com/repos/antoniod20/auto-app-clicker/releases"

    /** The latest release if it is newer than this app, or null. Throws [IOException] if GitHub can't be reached. */
    suspend fun check(): Release? = get("$RELEASES/latest")?.let(::parse)

    /** What changed in each published version, newest first. */
    suspend fun notes(): List<ReleaseNotes> {
        val releases = JSONArray(get(RELEASES) ?: return emptyList())
        return (0 until releases.length()).map(releases::getJSONObject).map {
            ReleaseNotes(it.getString("tag_name").removePrefix("v"), plainText(if (it.isNull("body")) "" else it.getString("body")))
        }
    }

    /** The notes are written in Markdown: turn its lists into bullets and drop headings and bold marks. */
    fun plainText(markdown: String): String = markdown.lines().joinToString("\n") { line ->
        line.trim().replace(Regex("^[-*]\\s+"), "• ").replace(Regex("^#+\\s+"), "").replace("**", "").replace("`", "")
    }.trim()

    private suspend fun get(url: String): String? = withContext(Dispatchers.IO) {
        val connection = open(url)
        try {
            when (val code = connection.responseCode) {
                HttpURLConnection.HTTP_OK -> connection.inputStream.bufferedReader().use { it.readText() }
                HttpURLConnection.HTTP_NOT_FOUND -> null // nothing published yet
                else -> throw IOException("GitHub: HTTP $code")
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun parse(body: String): Release? {
        val json = JSONObject(body)
        val version = json.getString("tag_name").removePrefix("v")
        if (!isNewer(version, BuildConfig.VERSION_NAME)) return null
        val assets = json.getJSONArray("assets")
        val apk = (0 until assets.length()).map(assets::getJSONObject)
            .firstOrNull { it.getString("name").endsWith(".apk", ignoreCase = true) } ?: return null
        val sha256 = apk.optString("digest").takeIf { it.startsWith("sha256:") }?.removePrefix("sha256:")
        return Release(version, apk.getString("browser_download_url"), sha256)
    }

    fun isNewer(candidate: String, current: String): Boolean {
        val a = numbers(candidate)
        val b = numbers(current)
        for (i in 0 until maxOf(a.size, b.size)) {
            val diff = a.getOrElse(i) { 0 }.compareTo(b.getOrElse(i) { 0 })
            if (diff != 0) return diff > 0
        }
        return false
    }

    private fun numbers(version: String) = Regex("\\d+").findAll(version).map { it.value.toInt() }.toList()

    suspend fun download(context: Context, release: Release): File = withContext(Dispatchers.IO) {
        val folder = File(context.cacheDir, "updates").apply {
            deleteRecursively()
            mkdirs()
        }
        val file = File(folder, "update.apk")
        val digest = MessageDigest.getInstance("SHA-256")
        val connection = open(release.apkUrl)
        try {
            if (connection.responseCode != HttpURLConnection.HTTP_OK) throw IOException("HTTP ${connection.responseCode}")
            connection.inputStream.use { input ->
                file.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        ensureActive()
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
                    }
                }
            }
        } finally {
            connection.disconnect()
        }
        val sha256 = digest.digest().joinToString("") { "%02x".format(it) }
        if (release.sha256 != null && !release.sha256.equals(sha256, ignoreCase = true)) {
            file.delete()
            throw IOException("Corrupted download")
        }
        file
    }

    /** Android asks the user to confirm, and refuses an APK signed with a different key. */
    fun install(context: Context, apk: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", apk)
        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
        )
    }

    private fun open(url: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 15_000
        readTimeout = 30_000
        setRequestProperty("User-Agent", "auto-app-clicker")
    }
}
