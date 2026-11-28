package com.nexis.launcher

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.drawable.Drawable
import android.util.Xml
import org.xmlpull.v1.XmlPullParser

data class IconPackInfo(val packageName: String, val label: String)

class IconPackManager(private val context: Context) {

    private val packageManager = context.packageManager
    private var packContext: Context? = null
    private var selectedPackage = ""
    private val componentIcons = HashMap<String, String>()

    fun discover(): List<IconPackInfo> {
        val actions = listOf(
            "org.adw.launcher.THEMES",
            "com.novalauncher.THEME",
            "com.teslacoilsw.launcher.THEME"
        )
        val found = LinkedHashMap<String, IconPackInfo>()
        actions.forEach { action ->
            try {
                packageManager.queryIntentActivities(
                    Intent(action),
                    PackageManager.MATCH_ALL
                ).forEach { info ->
                    val packageName = info.activityInfo.packageName
                    if (packageName == context.packageName || found.containsKey(packageName)) return@forEach
                    val label = try {
                        info.loadLabel(packageManager).toString()
                    } catch (_: Exception) {
                        packageName.substringAfterLast('.')
                    }
                    found[packageName] = IconPackInfo(packageName, label)
                }
            } catch (_: Exception) {
                // Some Android builds restrict or reject individual theme actions.
            }
        }
        return found.values.sortedBy { it.label.lowercase() }
    }

    fun load(packageName: String) {
        selectedPackage = packageName
        packContext = null
        componentIcons.clear()
        if (packageName.isBlank()) return

        try {
            val external = context.createPackageContext(
                packageName,
                Context.CONTEXT_IGNORE_SECURITY
            )
            packContext = external
            val xmlId = external.resources.getIdentifier("appfilter", "xml", packageName)
            val input = if (xmlId != 0) {
                external.resources.openRawResource(xmlId)
            } else {
                external.assets.open("appfilter.xml")
            }
            input.use { stream ->
                val parser = Xml.newPullParser()
                parser.setInput(stream, "UTF-8")
                var event = parser.eventType
                while (event != XmlPullParser.END_DOCUMENT) {
                    if (event == XmlPullParser.START_TAG && parser.name == "item") {
                        val component = parser.getAttributeValue(null, "component")
                        val drawable = parser.getAttributeValue(null, "drawable")
                        if (!component.isNullOrBlank() && !drawable.isNullOrBlank()) {
                            val normalized = normalizeComponent(component)
                            if (normalized.isNotBlank()) componentIcons[normalized] = drawable
                        }
                    }
                    event = parser.next()
                }
            }
        } catch (error: Exception) {
            android.util.Log.w("NexisIconPack", "Unable to load icon pack $packageName", error)
            packContext = null
            componentIcons.clear()
        }
    }

    fun getIcon(info: ResolveInfo): Drawable? {
        val external = packContext ?: return null
        val activity = info.activityInfo
        val component = ComponentName(activity.packageName, activity.name).flattenToString()
        val drawableName = componentIcons[component] ?: return null

        return try {
            var resourceId = external.resources.getIdentifier(
                drawableName, "drawable", selectedPackage
            )
            if (resourceId == 0) {
                resourceId = external.resources.getIdentifier(
                    drawableName, "mipmap", selectedPackage
                )
            }
            if (resourceId == 0) null else external.resources.getDrawable(resourceId, null)
        } catch (error: Exception) {
            android.util.Log.w("NexisIconPack", "Unable to resolve $drawableName", error)
            null
        }
    }

    private fun normalizeComponent(raw: String): String {
        val value = raw.removePrefix("ComponentInfo{").removeSuffix("}")
        val parts = value.split('/', limit = 2)
        if (parts.size != 2 || parts[0].isBlank()) return ""
        val packageName = parts[0]
        val className = when {
            parts[1].startsWith(".") -> packageName + parts[1]
            !parts[1].contains('.') -> "$packageName.${parts[1]}"
            else -> parts[1]
        }
        return ComponentName(packageName, className).flattenToString()
    }
}
