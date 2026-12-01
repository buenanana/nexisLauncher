package com.nexis.launcher

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL

object UpdateChecker {
    data class Release(
        val version: String,
        val name: String,
        val notes: String,
        val url: String
    )

    sealed class Result {
        data class UpdateAvailable(val release: Release) : Result()
        data class UpToDate(val installedVersion: String) : Result()
        object Failed : Result()
    }

    @Volatile
    private var automaticCheckStarted = false

    fun check(context: Context, callback: (Result) -> Unit) {
        val appContext = context.applicationContext
        Thread {
            val result = try {
                fetchLatestResult(appContext)
            } catch (_: Exception) {
                Result.Failed
            }
            Handler(Looper.getMainLooper()).post { callback(result) }
        }.start()
    }

    fun checkAutomatically(activity: Activity) {
        synchronized(this) {
            if (automaticCheckStarted) return
            automaticCheckStarted = true
        }
        check(activity) { result ->
            if (result is Result.UpdateAvailable &&
                !activity.isFinishing &&
                !activity.isDestroyed
            ) {
                showUpdateDialog(activity, result.release)
            }
        }
    }

    private fun fetchLatestResult(context: Context): Result {
        val connection = (URL(
            "https://api.github.com/repos/buenanana/nexisLauncher/releases?per_page=30"
        ).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8000
            readTimeout = 8000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "nexis-Launcher-Android")
        }

        try {
            if (connection.responseCode !in 200..299) return Result.Failed
            val response = connection.inputStream.bufferedReader().use { it.readText() }
            val releases = JSONArray(response)
            var latest: Release? = null

            for (index in 0 until releases.length()) {
                val item = releases.optJSONObject(index) ?: continue
                if (item.optBoolean("draft") || !item.optBoolean("prerelease")) continue
                val tag = item.optString("tag_name").removePrefix("v").removePrefix("V")
                if (tag.isBlank()) continue

                latest = Release(
                    version = tag,
                    name = item.optString("name").ifBlank { "nexis Launcher $tag" },
                    notes = item.optString("body").ifBlank { "No release notes provided." },
                    url = item.optString("html_url")
                )
                break
            }

            val release = latest ?: return Result.Failed
            @Suppress("DEPRECATION")
            val installedVersion = context.packageManager
                .getPackageInfo(context.packageName, 0).versionName ?: "0"

            return if (compareVersions(release.version, installedVersion) > 0) {
                Result.UpdateAvailable(release)
            } else {
                Result.UpToDate(installedVersion)
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun compareVersions(first: String, second: String): Int {
        val left = first.removePrefix("v").removePrefix("V").split(".").map { part ->
            part.takeWhile { it.isDigit() }.toLongOrNull() ?: 0L
        }
        val right = second.removePrefix("v").removePrefix("V").split(".").map { part ->
            part.takeWhile { it.isDigit() }.toLongOrNull() ?: 0L
        }
        for (index in 0 until maxOf(left.size, right.size)) {
            val a = left.getOrElse(index) { 0L }
            val b = right.getOrElse(index) { 0L }
            if (a != b) return a.compareTo(b)
        }
        return 0
    }

    fun showUpdateDialog(activity: Activity, release: Release) {
        if (activity.isFinishing || activity.isDestroyed) return
        AlertDialog.Builder(activity)
            .setTitle("Update available")
            .setMessage(
                "nexis Launcher ${release.version} is available.\n\n" + release.notes
            )
            .setPositiveButton("View release") { _, _ ->
                if (release.url.isNotBlank()) {
                    activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(release.url)))
                }
            }
            .setNegativeButton("Later", null)
            .show()
    }
}
