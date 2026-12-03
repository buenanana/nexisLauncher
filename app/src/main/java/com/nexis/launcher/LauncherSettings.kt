
package com.nexis.launcher

import android.content.Context

class LauncherSettings(context: Context) {

    private val preferences = context.getSharedPreferences(
        "nexis_launcher_settings",
        Context.MODE_PRIVATE
    )

    // Status bar and immersive display

    fun getStatusBarIconAppearance(): Int = preferences.getInt("status_bar_icon_appearance", 0).coerceIn(0, 2)
    fun setStatusBarIconAppearance(value: Int) { preferences.edit().putInt("status_bar_icon_appearance", value.coerceIn(0, 2)).apply() }
    fun isStatusBarHidden(): Boolean = preferences.getBoolean("status_bar_hidden", false)
    fun setStatusBarHidden(hidden: Boolean) { preferences.edit().putBoolean("status_bar_hidden", hidden).apply() }
    fun isNavigationBarHidden(): Boolean = preferences.getBoolean("navigation_bar_hidden", false)
    fun setNavigationBarHidden(hidden: Boolean) { preferences.edit().putBoolean("navigation_bar_hidden", hidden).apply() }
    fun isImmersiveStickyEnabled(): Boolean = preferences.getBoolean("immersive_sticky_enabled", true)
    fun setImmersiveStickyEnabled(enabled: Boolean) { preferences.edit().putBoolean("immersive_sticky_enabled", enabled).apply() }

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

    fun removePage(page: Int): List<Int> {
        val count = getPageCount()
        if (count <= 1 || page !in 0 until count) return emptyList()

        val removedWidgetIds = getWidgetIds(page)
        val editor = preferences.edit()
        for (index in page until count - 1) {
            val nextShortcuts = preferences.getString("home_shortcuts_${index + 1}", null)
            if (nextShortcuts == null) editor.remove("home_shortcuts_$index")
            else editor.putString("home_shortcuts_$index", nextShortcuts)

            val nextWidgets = preferences.getString("home_widgets_${index + 1}", null)
            if (nextWidgets == null) editor.remove("home_widgets_$index")
            else editor.putString("home_widgets_$index", nextWidgets)
        }
        editor.remove("home_shortcuts_${count - 1}")
        editor.remove("home_widgets_${count - 1}")
        editor.putInt("page_count", count - 1)
        editor.apply()
        return removedWidgetIds
    }

    fun getCurrentPage(): Int {
        return preferences.getInt("current_page", 0)
    }

    fun setCurrentPage(page: Int) {
        preferences.edit()
            .putInt("current_page", page.coerceAtLeast(0))
            .apply()
    }

    fun getDefaultHomePage(): Int =
        preferences.getInt("default_home_page", 0).coerceAtLeast(0)

    fun setDefaultHomePage(page: Int) {
        preferences.edit().putInt("default_home_page", page.coerceAtLeast(0)).apply()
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

    // Home Screen Studio
    fun getHomeIconSize(): Int = preferences.getInt("home_icon_size", 56).coerceIn(28, 84)
    fun setHomeIconSize(value: Int) { preferences.edit().putInt("home_icon_size", value.coerceIn(28, 84)).apply() }

    fun getHomeLabelsVisible(): Boolean = preferences.getBoolean("home_labels_visible", true)
    fun setHomeLabelsVisible(value: Boolean) { preferences.edit().putBoolean("home_labels_visible", value).apply() }

    fun getHomeLabelSize(): Int = preferences.getInt("home_label_size", 10).coerceIn(8, 16)
    fun setHomeLabelSize(value: Int) { preferences.edit().putInt("home_label_size", value.coerceIn(8, 16)).apply() }

    fun getHomeLabelSpacing(): Int = preferences.getInt("home_label_spacing", 5).coerceIn(0, 12)
    fun setHomeLabelSpacing(value: Int) { preferences.edit().putInt("home_label_spacing", value.coerceIn(0, 12)).apply() }

    fun getHomeItemSpacing(): Int = preferences.getInt("home_item_spacing", 3).coerceIn(0, 12)
    fun setHomeItemSpacing(value: Int) { preferences.edit().putInt("home_item_spacing", value.coerceIn(0, 12)).apply() }

    fun getHomeClockSize(): Int = preferences.getInt("home_clock_size", 54).coerceIn(32, 72)
    fun setHomeClockSize(value: Int) { preferences.edit().putInt("home_clock_size", value.coerceIn(32, 72)).apply() }

    fun getHomeDateVisible(): Boolean = preferences.getBoolean("home_date_visible", true)
    fun setHomeDateVisible(value: Boolean) { preferences.edit().putBoolean("home_date_visible", value).apply() }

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


    // Home screen folders

    fun createFolder(page: Int, firstPackage: String, secondPackage: String): String? {
        val slots = getHomeShortcutGrid(page, 64)
        val firstIndex = slots.indexOf(firstPackage)
        val secondIndex = slots.indexOf(secondPackage)
        if (firstIndex < 0 || secondIndex < 0 || firstIndex == secondIndex) return null
        if (firstPackage.startsWith("folder:") || secondPackage.startsWith("folder:")) return null
        val id = preferences.getInt("next_folder_id", 1)
        preferences.edit().putInt("next_folder_id", id + 1)
            .putString("folder_apps_$id", org.json.JSONArray(listOf(firstPackage, secondPackage)).toString())
            .putString("folder_name_$id", "Folder").apply()
        slots[firstIndex] = "folder:$id"
        slots[secondIndex] = ""
        setHomeShortcutGrid(page, slots, 64)
        return id.toString()
    }

    fun getFolderApps(id: String): List<String> {
        return try {
            val array = org.json.JSONArray(preferences.getString("folder_apps_$id", "[]"))
            (0 until array.length()).map { array.getString(it) }
        } catch (_: Exception) { emptyList() }
    }

    fun setFolderApps(id: String, packages: List<String>) {
        preferences.edit().putString("folder_apps_$id", org.json.JSONArray(packages).toString()).apply()
    }

    fun getFolderName(id: String): String =
        preferences.getString("folder_name_$id", "Folder") ?: "Folder"

    fun setFolderName(id: String, name: String) {
        preferences.edit().putString("folder_name_$id", name.trim().ifBlank { "Folder" }).apply()
    }

    fun addToFolder(id: String, packageName: String): Boolean {
        val items = getFolderApps(id).toMutableList()
        if (items.contains(packageName)) return false
        items.add(packageName)
        setFolderApps(id, items)
        return true
    }

    fun removeFromFolder(id: String, packageName: String) {
        setFolderApps(id, getFolderApps(id).filterNot { it == packageName })
    }

    fun deleteFolder(id: String) {
        preferences.edit()
            .remove("folder_apps_$id")
            .remove("folder_name_$id")
            .remove("folder_columns_$id")
            .remove("folder_rows_$id")
            .remove("folder_appearance_$id")
            .remove("folder_preview_style_$id")
            .remove("folder_radius_$id")
            .remove("folder_opacity_$id")
            .apply()
    }

    fun hasCustomDock(): Boolean =
        preferences.getBoolean("dock_customized", false)

    fun getDockPackages(): List<String> {
        return try {
            val array = org.json.JSONArray(preferences.getString("dock_packages", "[]"))
            (0 until array.length()).map { array.getString(it) }
        } catch (_: Exception) { emptyList() }
    }

    fun setDockPackages(packages: List<String>) {
        preferences.edit()
            .putBoolean("dock_customized", true)
            .putString("dock_packages", org.json.JSONArray(packages.distinct().take(getDockIconCount())).toString())
            .apply()
    }
    fun getDockIconCount(): Int = preferences.getInt("dock_icon_count", 6).coerceIn(2, 12)
    fun setDockIconCount(count: Int) {
        preferences.edit().putInt("dock_icon_count", count.coerceIn(2, 12)).apply()
        val current = getDockPackages()
        if (current.size > count) setDockPackages(current.take(count))
    }
    fun getDockColumns(): Int = preferences.getInt("dock_columns", 6).coerceIn(2, 6)
    fun setDockColumns(columns: Int) {
        preferences.edit().putInt("dock_columns", columns.coerceIn(2, 6)).apply()
    }

    // Widget appearance
    fun getWidgetBackgroundStyle(): Int = preferences.getInt("widget_background_style", 0).coerceIn(0, 2)
    fun setWidgetBackgroundStyle(value: Int) { preferences.edit().putInt("widget_background_style", value.coerceIn(0, 2)).apply() }
    fun getWidgetCornerRadius(): Int = preferences.getInt("widget_corner_radius", 14).coerceIn(8, 28)
    fun setWidgetCornerRadius(value: Int) { preferences.edit().putInt("widget_corner_radius", value.coerceIn(8, 28)).apply() }
    fun getWidgetBackgroundOpacity(): Int = preferences.getInt("widget_background_opacity", 15).coerceIn(0, 100)
    fun setWidgetBackgroundOpacity(value: Int) { preferences.edit().putInt("widget_background_opacity", value.coerceIn(0, 100)).apply() }
    fun isWidgetShadowEnabled(): Boolean = preferences.getBoolean("widget_shadow_enabled", true)
    fun setWidgetShadowEnabled(value: Boolean) { preferences.edit().putBoolean("widget_shadow_enabled", value).apply() }

    // Search appearance
    fun getSearchStyle(): Int = preferences.getInt("search_style", 0).coerceIn(0, 2)
    fun setSearchStyle(value: Int) { preferences.edit().putInt("search_style", value.coerceIn(0, 2)).apply() }
    fun getSearchHeight(): Int = preferences.getInt("search_height", 48).coerceIn(40, 60)
    fun setSearchHeight(value: Int) { preferences.edit().putInt("search_height", value.coerceIn(40, 60)).apply() }
    fun getSearchCornerRadius(): Int = preferences.getInt("search_corner_radius", 14).coerceIn(8, 28)
    fun setSearchCornerRadius(value: Int) { preferences.edit().putInt("search_corner_radius", value.coerceIn(8, 28)).apply() }
    fun isSearchSettingsButtonVisible(): Boolean = preferences.getBoolean("search_settings_button_visible", true)
    fun setSearchSettingsButtonVisible(value: Boolean) { preferences.edit().putBoolean("search_settings_button_visible", value).apply() }

    // Android home-screen widgets

    fun getWidgetIds(page: Int): List<Int> {
        return try {
            val array = org.json.JSONArray(preferences.getString("home_widgets_$page", "[]"))
            (0 until array.length()).map { array.getInt(it) }
        } catch (_: Exception) { emptyList() }
    }

    fun setWidgetIds(page: Int, ids: List<Int>) {
        preferences.edit().putString("home_widgets_$page", org.json.JSONArray(ids).toString()).apply()
    }

    fun getWidgetHeight(id: Int): Int =
        preferences.getInt("widget_height_$id", 180).coerceIn(100, 520)

    fun setWidgetHeight(id: Int, height: Int) {
        preferences.edit().putInt("widget_height_$id", height.coerceIn(100, 520)).apply()
    }

    fun getWidgetWidth(id: Int): Int =
        preferences.getInt("widget_width_$id", 320).coerceIn(150, 520)

    fun getWidgetPosition(id: Int): Pair<Int, Int> =
        Pair(preferences.getInt("widget_x_$id", -1), preferences.getInt("widget_y_$id", -1))

    fun setWidgetPosition(id: Int, x: Int, y: Int) {
        preferences.edit().putInt("widget_x_$id", x.coerceAtLeast(0))
            .putInt("widget_y_$id", y.coerceAtLeast(0)).apply()
    }

    fun setWidgetSize(id: Int, width: Int, height: Int) {
        preferences.edit().putInt("widget_width_$id", width.coerceIn(150, 520))
            .putInt("widget_height_$id", height.coerceIn(100, 520)).apply()
    }

    fun getWidgetGridLayout(id: Int): IntArray {
        return intArrayOf(
            preferences.getInt("widget_grid_column_$id", -1),
            preferences.getInt("widget_grid_row_$id", -1),
            preferences.getInt("widget_grid_columns_$id", 2),
            preferences.getInt("widget_grid_rows_$id", 2)
        )
    }

    fun setWidgetGridLayout(id: Int, column: Int, row: Int, columns: Int, rows: Int) {
        preferences.edit()
            .putInt("widget_grid_column_$id", column)
            .putInt("widget_grid_row_$id", row)
            .putInt("widget_grid_columns_$id", columns)
            .putInt("widget_grid_rows_$id", rows)
            .apply()
    }

    fun getFolderGridColumns(id: String): Int =
        preferences.getInt("folder_columns_$id", 3).coerceIn(2, 5)

    fun getFolderGridRows(id: String): Int =
        preferences.getInt("folder_rows_$id", 3).coerceIn(2, 5)

    fun setFolderGridSize(id: String, columns: Int, rows: Int) {
        preferences.edit().putInt("folder_columns_$id", columns.coerceIn(2, 5))
            .putInt("folder_rows_$id", rows.coerceIn(2, 5)).apply()
    }

    fun getFolderAppearance(id: String): Int =
        preferences.getInt("folder_appearance_$id", getDefaultFolderAppearance()).coerceIn(0, 2)

    fun getDefaultFolderAppearance(): Int = preferences.getInt("folder_default_appearance", 0).coerceIn(0, 2)
    fun setDefaultFolderAppearance(value: Int) {
        preferences.edit().putInt("folder_default_appearance", value.coerceIn(0, 2)).apply()
        forEachFolderId { id -> setFolderAppearance(id, value) }
    }

    fun getDefaultFolderPreviewStyle(): Int = preferences.getInt("folder_default_preview_style", 0).coerceIn(0, 2)
    fun setDefaultFolderPreviewStyle(value: Int) {
        preferences.edit().putInt("folder_default_preview_style", value.coerceIn(0, 2)).apply()
        forEachFolderId { id -> setFolderPreviewStyle(id, value) }
    }

    fun getDefaultFolderCornerRadius(): Int = preferences.getInt("folder_default_radius", 16).coerceIn(10, 28)
    fun setDefaultFolderCornerRadius(value: Int) {
        preferences.edit().putInt("folder_default_radius", value.coerceIn(10, 28)).apply()
        forEachFolderId { id -> setFolderCornerRadius(id, value) }
    }

    fun getDefaultFolderOpacity(): Int = preferences.getInt("folder_default_opacity", 92).coerceIn(50, 100)
    fun setDefaultFolderOpacity(value: Int) {
        preferences.edit().putInt("folder_default_opacity", value.coerceIn(50, 100)).apply()
        forEachFolderId { id -> setFolderOpacity(id, value) }
    }

    private fun forEachFolderId(action: (String) -> Unit) {
        val nextId = preferences.getInt("next_folder_id", 1)
        for (id in 1 until nextId) {
            if (preferences.contains("folder_apps_$id")) action(id.toString())
        }
    }

    fun setFolderAppearance(id: String, appearance: Int) {
        preferences.edit().putInt("folder_appearance_$id", appearance.coerceIn(0, 2)).apply()
    }

    fun getFolderPreviewStyle(id: String): Int =
        preferences.getInt("folder_preview_style_$id", getDefaultFolderPreviewStyle()).coerceIn(0, 2)

    fun setFolderPreviewStyle(id: String, style: Int) {
        preferences.edit().putInt("folder_preview_style_$id", style.coerceIn(0, 2)).apply()
    }

    fun getFolderCornerRadius(id: String): Int =
        preferences.getInt("folder_radius_$id", getDefaultFolderCornerRadius()).coerceIn(10, 28)

    fun setFolderCornerRadius(id: String, radius: Int) {
        preferences.edit().putInt("folder_radius_$id", radius.coerceIn(10, 28)).apply()
    }

    fun getFolderOpacity(id: String): Int =
        preferences.getInt("folder_opacity_$id", getDefaultFolderOpacity()).coerceIn(50, 100)

    fun setFolderOpacity(id: String, opacity: Int) {
        preferences.edit().putInt("folder_opacity_$id", opacity.coerceIn(50, 100)).apply()
    }

    fun getDockLabelsVisible(): Boolean =
        preferences.getBoolean("dock_labels_visible", true)

    fun setDockLabelsVisible(visible: Boolean) {
        preferences.edit().putBoolean("dock_labels_visible", visible).apply()
    }

    fun getDockIconScale(): Int =
        preferences.getInt("dock_icon_scale", 85).coerceIn(60, 110)

    fun setDockIconScale(scale: Int) {
        preferences.edit().putInt("dock_icon_scale", scale.coerceIn(60, 110)).apply()
    }

    fun getDockIconSize(): Int {
        val legacySize = (getIconSize() * getDockIconScale() / 100f).toInt().coerceIn(28, 76)
        return preferences.getInt("dock_icon_size", legacySize).coerceIn(28, 84)
    }

    fun setDockIconSize(size: Int) {
        preferences.edit().putInt("dock_icon_size", size.coerceIn(28, 84)).apply()
    }

    fun getDockLabelSize(): Int = preferences.getInt("dock_label_size", 9).coerceIn(8, 14)
    fun setDockLabelSize(size: Int) { preferences.edit().putInt("dock_label_size", size.coerceIn(8, 14)).apply() }

    fun getDockLabelSpacing(): Int = preferences.getInt("dock_label_spacing", 0).coerceIn(0, 10)
    fun setDockLabelSpacing(spacing: Int) { preferences.edit().putInt("dock_label_spacing", spacing.coerceIn(0, 10)).apply() }

    fun getDockItemSpacing(): Int = preferences.getInt("dock_item_spacing", 2).coerceIn(0, 12)
    fun setDockItemSpacing(spacing: Int) { preferences.edit().putInt("dock_item_spacing", spacing.coerceIn(0, 12)).apply() }

    fun getDockCornerRadius(): Int = preferences.getInt("dock_corner_radius", 22).coerceIn(12, 32)
    fun setDockCornerRadius(radius: Int) { preferences.edit().putInt("dock_corner_radius", radius.coerceIn(12, 32)).apply() }

    // Icon appearance

    fun getIconShape(): Int = preferences.getInt("icon_shape", 0).coerceIn(0, IconShapeMask.labels.lastIndex)
    fun setIconShape(value: Int) {
        preferences.edit().putInt("icon_shape", value.coerceIn(0, IconShapeMask.labels.lastIndex)).apply()
    }

    fun getInterfaceCornerStyle(): Int = preferences.getInt("interface_corner_style", 1).coerceIn(0, 2)
    fun setInterfaceCornerStyle(value: Int) {
        preferences.edit().putInt("interface_corner_style", value.coerceIn(0, 2)).apply()
    }

    // Icon packs

    fun getSelectedIconPack(): String =
        preferences.getString("selected_icon_pack", "") ?: ""

    fun setSelectedIconPack(packageName: String) {
        preferences.edit().putString("selected_icon_pack", packageName).apply()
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

    // Animation Studio

    fun getMotionPreset(): Int = preferences.getInt("motion_preset", 0).coerceIn(0, 7)
    fun setMotionPreset(value: Int) { preferences.edit().putInt("motion_preset", value.coerceIn(0, 7)).apply() }
    fun getMotionSpeed(): Int = preferences.getInt("motion_speed", 100).coerceIn(50, 150)
    fun setMotionSpeed(value: Int) { preferences.edit().putInt("motion_speed", value.coerceIn(50, 150)).apply() }
    fun getMotionEnabled(): Boolean = preferences.getBoolean("motion_enabled", true)
    fun setMotionEnabled(value: Boolean) { preferences.edit().putBoolean("motion_enabled", value).apply() }
    fun getMotionPreset(component: NexisMotion.Component): Int {
        if (preferences.contains("motion_preset")) return getMotionPreset()
        return preferences.getInt("motion_${component.key}_preset", 0).coerceIn(0, 7)
    }

    fun setMotionPreset(component: NexisMotion.Component, value: Int) {
        preferences.edit().putInt("motion_${component.key}_preset", value.coerceIn(0, 7)).apply()
    }

    fun getMotionSpeed(component: NexisMotion.Component): Int {
        if (preferences.contains("motion_speed")) return getMotionSpeed()
        return preferences.getInt("motion_${component.key}_speed", 100).coerceIn(50, 150)
    }

    fun setMotionSpeed(component: NexisMotion.Component, value: Int) {
        preferences.edit().putInt("motion_${component.key}_speed", value.coerceIn(50, 150)).apply()
    }

    fun getMotionComponentEnabled(component: NexisMotion.Component): Boolean =
        preferences.getBoolean("motion_${component.key}_enabled", true)

    fun setMotionComponentEnabled(component: NexisMotion.Component, value: Boolean) {
        preferences.edit().putBoolean("motion_${component.key}_enabled", value).apply()
    }

    fun resetMotionSettings() {
        val editor = preferences.edit()
            .remove("motion_preset")
            .remove("motion_speed")
            .remove("motion_enabled")
        NexisMotion.Component.values().forEach { component ->
            editor.remove("motion_${component.key}_preset")
                .remove("motion_${component.key}_speed")
                .remove("motion_${component.key}_enabled")
        }
        editor.apply()
    }

    // Customization engine

// Customization engine


    fun getSavedThemeLibrary(): String =
        preferences.getString("saved_theme_library", "[]") ?: "[]"

    fun setSavedThemeLibrary(value: String) {
        preferences.edit().putString("saved_theme_library", value).apply()
    }

    fun requestThemeRefresh() {
        preferences.edit().putBoolean("theme_refresh_pending", true).apply()
    }

    fun consumeThemeRefresh(): Boolean {
        val pending = preferences.getBoolean("theme_refresh_pending", false)
        if (pending) preferences.edit().remove("theme_refresh_pending").apply()
        return pending
    }

    fun getThemePresetId(): String = preferences.getString("theme_preset_id", "custom") ?: "custom"
    fun setThemePresetId(value: String) { preferences.edit().putString("theme_preset_id", value).apply() }

    fun getThemeMode(): Int = preferences.getInt("theme_mode", 0).coerceIn(0, 2)
    fun setThemeMode(value: Int) { preferences.edit().putInt("theme_mode", value.coerceIn(0, 2)).apply() }

    fun getAccentPreset(): Int = preferences.getInt("accent_preset", 0).coerceIn(0, 5)
    fun setAccentPreset(value: Int) { preferences.edit().putInt("accent_preset", value.coerceIn(0, 5)).apply() }

    fun getInterfaceRadiusScale(): Int = preferences.getInt("interface_radius_scale", 100).coerceIn(70, 140)
    fun setInterfaceRadiusScale(value: Int) { preferences.edit().putInt("interface_radius_scale", value.coerceIn(70, 140)).apply() }

    fun getHomeBackgroundStyle(): Int = preferences.getInt("home_background_style", 0).coerceIn(0, 1)
    fun setHomeBackgroundStyle(value: Int) { preferences.edit().putInt("home_background_style", value.coerceIn(0, 1)).apply() }

    fun getDockStyle(): Int = preferences.getInt("dock_style", 0).coerceIn(0, 2)
    fun setDockStyle(value: Int) { preferences.edit().putInt("dock_style", value.coerceIn(0, 2)).apply() }

    fun getDockOpacity(): Int = preferences.getInt("dock_opacity", 82).coerceIn(40, 100)
    fun setDockOpacity(value: Int) { preferences.edit().putInt("dock_opacity", value.coerceIn(40, 100)).apply() }

    fun getDrawerOpacity(): Int = preferences.getInt("drawer_opacity", 86).coerceIn(40, 100)
    fun setDrawerOpacity(value: Int) { preferences.edit().putInt("drawer_opacity", value.coerceIn(40, 100)).apply() }

    // Page swipe sensitivity
    fun getHomePageSensitivity(): Int = preferences.getInt("home_page_sensitivity", 50).coerceIn(1, 100)
    fun setHomePageSensitivity(value: Int) { preferences.edit().putInt("home_page_sensitivity", value.coerceIn(1, 100)).apply() }

    fun getDrawerPageSensitivity(): Int = preferences.getInt("drawer_page_sensitivity", 50).coerceIn(1, 100)
    fun setDrawerPageSensitivity(value: Int) { preferences.edit().putInt("drawer_page_sensitivity", value.coerceIn(1, 100)).apply() }

    // Context menu visibility and custom app presentation
    fun isContextActionVisible(key: String): Boolean = preferences.getBoolean("context_action_$key", true)
    fun setContextActionVisible(key: String, visible: Boolean) {
        preferences.edit().putBoolean("context_action_$key", visible).apply()
    }
    fun getCustomAppLabel(packageName: String): String = preferences.getString("custom_app_label_$packageName", "") ?: ""
    fun setCustomAppLabel(packageName: String, label: String) {
        preferences.edit().putString("custom_app_label_$packageName", label).apply()
    }
    fun getCustomAppIcon(packageName: String): String = preferences.getString("custom_app_icon_$packageName", "") ?: ""
    fun setCustomAppIcon(packageName: String, uri: String) {
        preferences.edit().putString("custom_app_icon_$packageName", uri).apply()
    }

    // Home screen gestures
    fun getSwipeUpAction(): Int = preferences.getInt("gesture_swipe_up", 1).coerceIn(0, 3)
    fun setSwipeUpAction(value: Int) { preferences.edit().putInt("gesture_swipe_up", value.coerceIn(0, 3)).apply() }
    fun getSwipeDownAction(): Int = preferences.getInt("gesture_swipe_down", 2).coerceIn(0, 3)
    fun setSwipeDownAction(value: Int) { preferences.edit().putInt("gesture_swipe_down", value.coerceIn(0, 3)).apply() }
    fun getDoubleTapAction(): Int = preferences.getInt("gesture_double_tap", 0).coerceIn(0, 3)
    fun setDoubleTapAction(value: Int) { preferences.edit().putInt("gesture_double_tap", value.coerceIn(0, 3)).apply() }

    // App Drawer Studio
    fun getDrawerLayout(): Int = preferences.getInt("drawer_layout", 0).coerceIn(0, 1)
    fun setDrawerLayout(value: Int) { preferences.edit().putInt("drawer_layout", value.coerceIn(0, 1)).apply() }

    fun isDemoModeEnabled(): Boolean = preferences.getBoolean("demo_mode_enabled", false)
    fun setDemoModeEnabled(enabled: Boolean) { preferences.edit().putBoolean("demo_mode_enabled", enabled).apply() }

    fun getDrawerColumns(): Int = preferences.getInt("drawer_columns", 4).coerceIn(3, 8)
    fun setDrawerColumns(value: Int) { preferences.edit().putInt("drawer_columns", value.coerceIn(3, 8)).apply() }

    fun getDrawerIconSize(): Int = preferences.getInt("drawer_icon_size", getIconSize()).coerceIn(24, 96)
    fun setDrawerIconSize(value: Int) { preferences.edit().putInt("drawer_icon_size", value.coerceIn(24, 96)).apply() }

    fun getDrawerLabelsVisible(): Boolean = preferences.getBoolean("drawer_labels_visible", true)
    fun setDrawerLabelsVisible(value: Boolean) { preferences.edit().putBoolean("drawer_labels_visible", value).apply() }

    fun getDrawerLabelSize(): Int = preferences.getInt("drawer_label_size", 10).coerceIn(8, 16)
    fun setDrawerLabelSize(value: Int) { preferences.edit().putInt("drawer_label_size", value.coerceIn(8, 16)).apply() }

    fun getDrawerItemSpacing(): Int = preferences.getInt("drawer_item_spacing", 12).coerceIn(0, 24)
    fun setDrawerItemSpacing(value: Int) { preferences.edit().putInt("drawer_item_spacing", value.coerceIn(0, 24)).apply() }

    fun getDrawerSortOrder(): Int = preferences.getInt("drawer_sort_order", 0).coerceIn(0, 2)
    fun setDrawerSortOrder(value: Int) { preferences.edit().putInt("drawer_sort_order", value.coerceIn(0, 2)).apply() }

    fun getDrawerSearchVisible(): Boolean = preferences.getBoolean("drawer_search_visible", true)
    fun setDrawerSearchVisible(value: Boolean) { preferences.edit().putBoolean("drawer_search_visible", value).apply() }

    fun isMonochromeIconsEnabled(): Boolean =
        preferences.getBoolean("monochrome_icons_enabled", false)

    fun setMonochromeIconsEnabled(enabled: Boolean) {
        preferences.edit().putBoolean("monochrome_icons_enabled", enabled).apply()
    }

    fun getDrawerOpenSensitivity(): Int =
        preferences.getInt("drawer_open_sensitivity", 50).coerceIn(1, 100)

    fun setDrawerOpenSensitivity(value: Int) {
        preferences.edit().putInt("drawer_open_sensitivity", value.coerceIn(1, 100)).apply()
    }

    fun getDrawerCloseSensitivity(): Int =
        preferences.getInt("drawer_close_sensitivity", 50).coerceIn(1, 100)

    fun setDrawerCloseSensitivity(value: Int) {
        preferences.edit().putInt("drawer_close_sensitivity", value.coerceIn(1, 100)).apply()
    }

    fun isCustomThemeEnabled(): Boolean =
        preferences.getBoolean("custom_theme_enabled", false)

    fun setCustomThemeEnabled(enabled: Boolean) {
        preferences.edit().putBoolean("custom_theme_enabled", enabled).apply()
    }

    fun setCustomThemeColor(key: String, color: String) {
        val allowed = setOf("background", "surface", "elevated", "accent", "button", "text", "muted", "divider", "danger", "section", "selected", "handle")
        if (key !in allowed) return
        preferences.edit().putString("custom_color_$key", color).apply()
    }

    fun clearCustomThemeColors() {
        preferences.edit()
            .remove("custom_color_background")
            .remove("custom_color_surface")
            .remove("custom_color_elevated")
            .remove("custom_color_accent")
            .remove("custom_color_button")
            .remove("custom_color_text")
            .remove("custom_color_muted")
            .remove("custom_color_divider")
            .remove("custom_color_danger")
            .remove("custom_color_section")
            .remove("custom_color_selected")
            .remove("custom_color_handle")
            .apply()
    }

    // First-start tutorial
    fun hasCompletedTutorial(): Boolean =
        preferences.getBoolean("tutorial_completed", false)

    fun setTutorialCompleted(completed: Boolean) {
        preferences.edit().putBoolean("tutorial_completed", completed).apply()
    }

}
    fun hasCompletedTutorial(): Boolean =
        preferences.getBoolean("tutorial_completed", false)

    fun setTutorialCompleted(completed: Boolean) {
        preferences.edit().putBoolean("tutorial_completed", completed).apply()
    }
