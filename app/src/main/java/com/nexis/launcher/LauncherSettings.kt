
package com.nexis.launcher

import android.content.Context

class LauncherSettings(context: Context) {

    private val preferences = context.getSharedPreferences(
        "nexis_launcher_settings",
        Context.MODE_PRIVATE
    )

    // Hidden applications

    fun getHiddenApps(): Set<String> {
        return preferences.getStringSet(
            "hidden_apps",
            emptySet()
        )?.toSet() ?: emptySet()
    }

    fun hideApp(packageName: String) {
        val hidden = getHiddenApps().toMutableSet()
        hidden.add(packageName)

        preferences.edit()
            .putStringSet("hidden_apps", hidden)
            .apply()
    }

    fun unhideApp(packageName: String) {
        val hidden = getHiddenApps().toMutableSet()
        hidden.remove(packageName)

        preferences.edit()
            .putStringSet("hidden_apps", hidden)
            .apply()
    }

    fun isAppHidden(packageName: String): Boolean {
        return getHiddenApps().contains(packageName)
    }

    // Home screen pages

    fun getPageCount(): Int {
        return preferences.getInt("page_count", 2)
    }

    fun setPageCount(count: Int) {
        preferences.edit()
            .putInt("page_count", count.coerceAtLeast(1))
            .apply()
    }

    fun getCurrentPage(): Int {
        return preferences.getInt("current_page", 0)
    }

    fun setCurrentPage(page: Int) {
        preferences.edit()
            .putInt("current_page", page.coerceAtLeast(0))
            .apply()
    }

    // Appearance

    fun getIconSize(): Int {
        return preferences.getInt("icon_size", 48)
    }

    fun setIconSize(size: Int) {
        preferences.edit()
            .putInt("icon_size", size.coerceIn(24, 96))
            .apply()
    }

    fun getGridColumns(): Int {
        return preferences.getInt("grid_columns", 4)
    }

    fun setGridColumns(columns: Int) {
        preferences.edit()
            .putInt("grid_columns", columns.coerceIn(3, 8))
            .apply()
    }

    fun getClockVisible(): Boolean {
        return preferences.getBoolean("clock_visible", true)
    }

    fun setClockVisible(visible: Boolean) {
        preferences.edit()
            .putBoolean("clock_visible", visible)
            .apply()
    }
}
