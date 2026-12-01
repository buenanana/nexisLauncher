package com.nexis.launcher

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.drawable.Drawable
import android.util.Log
import android.util.Xml
import org.xmlpull.v1.XmlPullParser

data class IconPackInfo(val packageName: String, val label: String)

class IconPackManager(private val context: Context) {

    private val packageManager = context.packageManager
    private var packContext: Context? = null
    private var selectedPackage = ""
    private val componentIcons = HashMap<String, String>()
    private val packageIcons = HashMap<String, String>()

    fun discover(): List<IconPackInfo> {
        val actions = listOf(
            "org.adw.launcher.THEMES",
            "org.adw.ActivityStarter.THEMES",
            "com.novalauncher.THEME",
            "com.teslacoilsw.launcher.THEME",
            "app.lawnchair.icons.THEMED_ICON"
        )
        val found = LinkedHashMap<String, IconPackInfo>()
        actions.forEach { action ->
            try {
                packageManager.queryIntentActivities(
                    Intent(action),
                    PackageManager.MATCH_ALL
                ).forEach resultLoop@ { info ->
                    val packageName = info.activityInfo.packageName
                    if (packageName == context.packageName || found.containsKey(packageName)) {
                        return@resultLoop
                    }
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
        packageIcons.clear()
        if (packageName.isBlank()) return

        try {
            val external = context.createPackageContext(
                packageName,
                Context.CONTEXT_IGNORE_SECURITY
            )

            val xmlId = external.resources.getIdentifier("appfilter", "xml", packageName)
            val rawId = external.resources.getIdentifier("appfilter", "raw", packageName)
            val sources = listOfNotNull(
                if (xmlId != 0) ({ external.resources.openRawResource(xmlId) }) else null,
                if (rawId != 0) ({ external.resources.openRawResource(rawId) }) else null,
                ({ external.assets.open("appfilter.xml") })
            )

            var loaded = false
            var lastError: Exception? = null
            for (openSource in sources) {
                try {
                    openSource().use { stream ->
                        parseAppFilter(stream)
                    }
                    if (componentIcons.isNotEmpty() || packageIcons.isNotEmpty()) {
                        loaded = true
                        break
                    }
                } catch (error: Exception) {
                    lastError = error
                }
            }

            if (!loaded) {
                throw lastError ?: IllegalStateException("No icon mappings found in appfilter.xml")
            }

            packContext = external
            Log.i(
                "NexisIconPack",
                "Loaded $packageName: ${componentIcons.size} component mappings, ${packageIcons.size} package mappings"
            )
        } catch (error: Exception) {
            Log.w("NexisIconPack", "Unable to load icon pack $packageName", error)
            packContext = null
            componentIcons.clear()
            packageIcons.clear()
        }
    }

    private fun parseAppFilter(stream: java.io.InputStream) {
        val parser = Xml.newPullParser()
        parser.setInput(stream, "UTF-8")
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && parser.name == "item") {
                val component = parser.getAttributeValue(null, "component")
                val drawable = parser.getAttributeValue(null, "drawable")
                    ?.trim()
                    ?.removePrefix("@drawable/")
                    ?.removePrefix("@mipmap/")
                if (!drawable.isNullOrBlank()) {
                    if (!component.isNullOrBlank()) {
                        val normalized = normalizeComponent(component)
                        if (normalized.isNotBlank()) componentIcons[normalized] = drawable
                    }

                    val packageName = parser.getAttributeValue(null, "package")
                    if (!packageName.isNullOrBlank()) packageIcons[packageName] = drawable
                }
            }
            event = parser.next()
        }
    }

    fun getIcon(info: ResolveInfo): Drawable? {
        val external = packContext ?: return null
        val activity = info.activityInfo
        val candidates = buildList {
            add(ComponentName(activity.packageName, activity.name).flattenToString())
            activity.targetActivity?.let {
                add(ComponentName(activity.packageName, it).flattenToString())
            }
        }
        val drawableName = candidates.firstNotNullOfOrNull { componentIcons[it] }
            ?: packageIcons[activity.packageName]
            ?: return null

        return try {
            val resourceName = drawableName.substringAfterLast('/')
            var resourceId = external.resources.getIdentifier(
                resourceName, "drawable", selectedPackage
            )
            if (resourceId == 0) {
                resourceId = external.resources.getIdentifier(
                    resourceName, "mipmap", selectedPackage
                )
            }
            if (resourceId == 0) {
                resourceId = external.resources.getIdentifier(
                    resourceName, null, selectedPackage
                )
            }
            if (resourceId == 0) {
                Log.w("NexisIconPack", "No drawable resource named $resourceName in $selectedPackage")
                null
            } else {
                external.resources.getDrawable(resourceId, external.theme)
            }
        } catch (error: Exception) {
            Log.w("NexisIconPack", "Unable to resolve $drawableName from $selectedPackage", error)
            null
        }
    }

    private fun normalizeComponent(raw: String): String {
        val value = raw.trim()
            .removePrefix("ComponentInfo{")
            .removeSuffix("}")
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
