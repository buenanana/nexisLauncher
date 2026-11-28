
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
            .putInt("page_count", count.coerceIn(1, 10))
            .apply()
    }

    fun removePage(page: Int) {
        val count = getPageCount()
        if (count <= 1 || page !in 0 until count) return

        val editor = preferences.edit()
        for (index in page until count - 1) {
            val nextPage = preferences.getString("home_shortcuts_${index + 1}", null)
            if (nextPage == null) {
                editor.remove("home_shortcuts_$index")
            } else {
                editor.putString("home_shortcuts_$index", nextPage)
            }
        }
        editor.remove("home_shortcuts_${count - 1}")
        editor.putInt("page_count", count - 1)
        editor.apply()
    }

    fun getCurrentPage(): Int {
        return preferences.getInt("current_page", 0)
    }

    fun setCurrentPage(page: Int) {
        preferences.edit()
            .putInt("current_page", page.coerceAtLeast(0))
            .apply()
    }

    // Home screen shortcuts

    fun getHomeShortcuts(page: Int): List<String> {
        val stored = preferences.getString("home_shortcuts_$page", null)
            ?: return emptyList()
        return try {
            val array = org.json.JSONArray(stored)
            (0 until array.length()).map { array.getString(it) }.filter { it.isNotBlank() }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun getHomeShortcutGrid(page: Int, capacity: Int): MutableList<String> {
        val stored = preferences.getString("home_shortcuts_$page", null)
        val slots = try {
            if (stored == null) getHomeShortcuts(page).toMutableList()
            else {
                val array = org.json.JSONArray(stored)
                (0 until array.length()).map { array.getString(it) }.toMutableList()
            }
        } catch (_: Exception) {
            getHomeShortcuts(page).toMutableList()
        }
        while (slots.size < capacity) slots.add("")
        return slots.take(capacity).toMutableList()
    }

    fun setHomeShortcutGrid(page: Int, slots: List<String>, capacity: Int) {
        val array = org.json.JSONArray()
        (0 until capacity).forEach { index -> array.put(slots.getOrElse(index) { "" }) }
        preferences.edit().putString("home_shortcuts_$page", array.toString()).apply()
    }

    fun getHomeGridColumns(): Int {
        return preferences.getInt("home_grid_columns", 4).coerceIn(2, 8)
    }

    fun setHomeGridColumns(columns: Int) {
        preferences.edit()
            .putInt("home_grid_columns", columns.coerceIn(2, 8))
            .apply()
    }

    fun getHomeGridRows(): Int {
        return preferences.getInt("home_grid_rows", 5).coerceIn(2, 8)
    }

    fun setHomeGridRows(rows: Int) {
        preferences.edit()
            .putInt("home_grid_rows", rows.coerceIn(2, 8))
            .apply()
    }

    fun addHomeShortcut(page: Int, packageName: String): Boolean {
        val capacity = getHomeGridColumns() * getHomeGridRows()
        val slots = getHomeShortcutGrid(page, capacity)
        if (slots.contains(packageName)) return false
        val empty = slots.indexOfFirst { it.isBlank() }
        if (empty < 0) return false
        slots[empty] = packageName
        setHomeShortcutGrid(page, slots, capacity)
        return true
    }

    fun removeHomeShortcut(page: Int, packageName: String) {
        val capacity = 64
        val slots = getHomeShortcutGrid(page, capacity)
        val index = slots.indexOf(packageName)
        if (index >= 0) {
            slots[index] = ""
            setHomeShortcutGrid(page, slots, capacity)
        }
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
