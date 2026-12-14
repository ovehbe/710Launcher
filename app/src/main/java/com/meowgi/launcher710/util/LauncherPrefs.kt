package com.meowgi.launcher710.util

import android.content.Context
import android.content.res.ColorStateList
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.drawable.RippleDrawable
import org.json.JSONArray
import org.json.JSONObject

/** One search command: name + action (app or shortcut). */
data class SearchCommandData(
    val name: String,
    val actionType: Int,
    val actionPackage: String?,
    val intentUri: String?,
    val actionName: String?
)

class LauncherPrefs(context: Context) : PrintqPending.Store {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("meowgi_launcher710_settings", Context.MODE_PRIVATE)

    // --- Opacity (0–255 alpha) ---
    /** Main background overlay alpha. 0 = fully transparent (wallpaper visible), 255 = solid black. */
    var mainBackgroundAlpha: Int
        get() = prefs.getInt("mainBackgroundAlpha", 0)
        set(v) = prefs.edit().putInt("mainBackgroundAlpha", v).apply()

    var statusBarAlpha: Int
        get() = prefs.getInt("statusBarAlpha", 125)
        set(v) = prefs.edit().putInt("statusBarAlpha", v).apply()

    var headerAlpha: Int
        get() = prefs.getInt("headerAlpha", 125)
        set(v) = prefs.edit().putInt("headerAlpha", v).apply()

    var headerVisible: Boolean
        get() = prefs.getBoolean("headerVisible", true)
        set(v) = prefs.edit().putBoolean("headerVisible", v).apply()

    var headerShowDate: Boolean
        get() = prefs.getBoolean("headerShowDate", true)
        set(v) = prefs.edit().putBoolean("headerShowDate", v).apply()

    var headerShowClock: Boolean
        get() = prefs.getBoolean("headerShowClock", true)
        set(v) = prefs.edit().putBoolean("headerShowClock", v).apply()

    /** 0 = date left + clock right, 1 = clock left + date right, 2 = both centered */
    var headerLayout: Int
        get() = prefs.getInt("headerLayout", 0)
        set(v) = prefs.edit().putInt("headerLayout", v).apply()

    /** 0 = nothing, 1 = app (package), 2 = shortcut (intentUri) */
    var headerDateAction: Int
        get() = prefs.getInt("headerDateAction", 0)
        set(v) = prefs.edit().putInt("headerDateAction", v).apply()

    var headerDateActionPackage: String?
        get() = prefs.getString("headerDateActionPackage", null)
        set(v) = prefs.edit().putString("headerDateActionPackage", v).apply()

    var headerDateActionIntentUri: String?
        get() = prefs.getString("headerDateActionIntentUri", null)
        set(v) = prefs.edit().putString("headerDateActionIntentUri", v).apply()

    var headerDateActionName: String?
        get() = prefs.getString("headerDateActionName", null)
        set(v) = prefs.edit().putString("headerDateActionName", v).apply()

    var headerClockAction: Int
        get() = prefs.getInt("headerClockAction", 0)
        set(v) = prefs.edit().putInt("headerClockAction", v).apply()

    var headerClockActionPackage: String?
        get() = prefs.getString("headerClockActionPackage", null)
        set(v) = prefs.edit().putString("headerClockActionPackage", v).apply()

    var headerClockActionIntentUri: String?
        get() = prefs.getString("headerClockActionIntentUri", null)
        set(v) = prefs.edit().putString("headerClockActionIntentUri", v).apply()

    var headerClockActionName: String?
        get() = prefs.getString("headerClockActionName", null)
        set(v) = prefs.edit().putString("headerClockActionName", v).apply()

    // Long-press actions (separate from tap actions)
    var headerDateLongPressAction: Int
        get() = prefs.getInt("headerDateLongPressAction", 0)
        set(v) = prefs.edit().putInt("headerDateLongPressAction", v).apply()

    var headerDateLongPressActionPackage: String?
        get() = prefs.getString("headerDateLongPressActionPackage", null)
        set(v) = prefs.edit().putString("headerDateLongPressActionPackage", v).apply()

    var headerDateLongPressActionIntentUri: String?
        get() = prefs.getString("headerDateLongPressActionIntentUri", null)
        set(v) = prefs.edit().putString("headerDateLongPressActionIntentUri", v).apply()

    var headerDateLongPressActionName: String?
        get() = prefs.getString("headerDateLongPressActionName", null)
        set(v) = prefs.edit().putString("headerDateLongPressActionName", v).apply()

    var headerClockLongPressAction: Int
        get() = prefs.getInt("headerClockLongPressAction", 0)
        set(v) = prefs.edit().putInt("headerClockLongPressAction", v).apply()

    var headerClockLongPressActionPackage: String?
        get() = prefs.getString("headerClockLongPressActionPackage", null)
        set(v) = prefs.edit().putString("headerClockLongPressActionPackage", v).apply()

    var headerClockLongPressActionIntentUri: String?
        get() = prefs.getString("headerClockLongPressActionIntentUri", null)
        set(v) = prefs.edit().putString("headerClockLongPressActionIntentUri", v).apply()

    var headerClockLongPressActionName: String?
        get() = prefs.getString("headerClockLongPressActionName", null)
        set(v) = prefs.edit().putString("headerClockLongPressActionName", v).apply()

    var tabBarAlpha: Int
        get() = prefs.getInt("tabBarAlpha", 125)
        set(v) = prefs.edit().putInt("tabBarAlpha", v).apply()

    var dockAlpha: Int
        get() = prefs.getInt("dockAlpha", 115) // 45%
        set(v) = prefs.edit().putInt("dockAlpha", v).apply()

    var dockBackgroundColor: Int
        get() = prefs.getInt("dockBackgroundColor", 0xFF000000.toInt())
        set(v) = prefs.edit().putInt("dockBackgroundColor", v).apply()

    /** Opacity (0–255) for the tab bar highlight (selected tab background). */
    var tabBarHighlightAlpha: Int
        get() = prefs.getInt("tabBarHighlightAlpha", 92) // 36%
        set(v) = prefs.edit().putInt("tabBarHighlightAlpha", v.coerceIn(0, 255)).apply()

    /** true = use accent color for tab bar highlight; false = use tabBarHighlightCustomColor */
    var tabBarHighlightUseAccent: Boolean
        get() = prefs.getBoolean("tabBarHighlightUseAccent", false)
        set(v) = prefs.edit().putBoolean("tabBarHighlightUseAccent", v).apply()

    var tabBarHighlightCustomColor: Int
        get() = prefs.getInt("tabBarHighlightCustomColor", 0xFF000000.toInt())
        set(v) = prefs.edit().putInt("tabBarHighlightCustomColor", v).apply()

    var accentColor: Int
        get() = prefs.getInt("accentColor", 0xFF0073BC.toInt())
        set(v) = prefs.edit().putInt("accentColor", v).apply()

    /** Opacity (0–255) for the click/tap highlight ripple on launcher elements. */
    var clickHighlightAlpha: Int
        get() = prefs.getInt("clickHighlightAlpha", 64) // 25%
        set(v) = prefs.edit().putInt("clickHighlightAlpha", v.coerceIn(0, 255)).apply()

    /** true = use accent color for click highlight; false = use clickHighlightCustomColor */
    var clickHighlightUseAccent: Boolean
        get() = prefs.getBoolean("clickHighlightUseAccent", false)
        set(v) = prefs.edit().putBoolean("clickHighlightUseAccent", v).apply()

    var clickHighlightCustomColor: Int
        get() = prefs.getInt("clickHighlightCustomColor", 0xFFFFFFFF.toInt())
        set(v) = prefs.edit().putInt("clickHighlightCustomColor", v).apply()

    /** Returns a RippleDrawable for click feedback using the configured highlight color and opacity. Uses a rect mask to constrain the ripple and avoid chunky rectangular artifacts. */
    fun getClickHighlightRipple(context: Context): RippleDrawable {
        val baseColor = if (clickHighlightUseAccent) accentColor else clickHighlightCustomColor
        val color = Color.argb(clickHighlightAlpha, Color.red(baseColor), Color.green(baseColor), Color.blue(baseColor))
        val mask = android.graphics.drawable.GradientDrawable().apply {
            setShape(android.graphics.drawable.GradientDrawable.RECTANGLE)
            setColor(Color.WHITE)
        }
        return RippleDrawable(ColorStateList.valueOf(color), null, mask)
    }

    // --- Grid ---
    var gridColumns: Int
        get() = prefs.getInt("gridColumns", 6)
        set(v) = prefs.edit().putInt("gridColumns", v).apply()

    var iconSizeIndex: Int
        get() = prefs.getInt("iconSizeIndex", 2) // 0 = small, 1 = medium, 2 = large
        set(v) = prefs.edit().putInt("iconSizeIndex", v).apply()

    val iconSizeDp: Int
        get() = when (iconSizeIndex) { 0 -> 38; 2 -> 54; else -> 46 }

    // --- App View Mode ---
    var appViewMode: Int
        get() = prefs.getInt("appViewMode", 1) // 0 = grid, 1 = list (old school)
        set(v) = prefs.edit().putInt("appViewMode", v).apply()

    var appViewModeAllOnly: Boolean
        get() = prefs.getBoolean("appViewModeAllOnly", false)
        set(v) = prefs.edit().putBoolean("appViewModeAllOnly", v).apply()

    fun getListViewPages(): Set<String> {
        val data = prefs.getStringSet("listViewPages", null) ?: return setOf("frequent", "all")
        return data
    }

    fun setListViewPages(pages: Set<String>) {
        prefs.edit().putStringSet("listViewPages", pages).apply()
    }

    var listViewColumns: Int
        get() = prefs.getInt("listViewColumns", 3)
        set(v) = prefs.edit().putInt("listViewColumns", v).apply()

    var listViewBgAlpha: Int
        get() = prefs.getInt("listViewBgAlpha", 200)
        set(v) = prefs.edit().putInt("listViewBgAlpha", v).apply()

    /** true = use accent color for list icon bar; false = use listViewCustomColor */
    var listViewUseAccent: Boolean
        get() = prefs.getBoolean("listViewUseAccent", false)
        set(v) = prefs.edit().putBoolean("listViewUseAccent", v).apply()

    var listViewCustomColor: Int
        get() = prefs.getInt("listViewCustomColor", 0xFF000000.toInt())
        set(v) = prefs.edit().putInt("listViewCustomColor", v).apply()

    /** Opacity (0–255) for the colored icon bar background in list view */
    var listViewIconBarAlpha: Int
        get() = prefs.getInt("listViewIconBarAlpha", 77) // 30%
        set(v) = prefs.edit().putInt("listViewIconBarAlpha", v).apply()

    /** Opacity (0–255) for the name bar background in list view */
    var listViewNameBarAlpha: Int
        get() = prefs.getInt("listViewNameBarAlpha", prefs.getInt("listViewBgAlpha", 199)) // 78% default
        set(v) = prefs.edit().putInt("listViewNameBarAlpha", v).apply()

    // --- Icon pack ---
    var iconPackPackage: String?
        get() = prefs.getString("iconPackPackage", null)
        set(v) = prefs.edit().putString("iconPackPackage", v).apply()

    var allPageIconPackPackage: String?
        get() = prefs.getString("allPageIconPackPackage", null)
        set(v) = prefs.edit().putString("allPageIconPackPackage", v).apply()

    var dockIconPackPackage: String?
        get() = prefs.getString("dockIconPackPackage", null)
        set(v) = prefs.edit().putString("dockIconPackPackage", v).apply()

    fun getDockSwipeAction(slotIndex: Int): String? =
        prefs.getString("dockSwipeAction_$slotIndex", null)

    fun setDockSwipeAction(slotIndex: Int, value: String?) =
        prefs.edit().putString("dockSwipeAction_$slotIndex", value).apply()

    fun getPageIconPackPackage(pageId: String): String? {
        return prefs.getString("iconPack_$pageId", null)
    }

    fun setPageIconPackPackage(pageId: String, pkg: String?) {
        prefs.edit().putString("iconPack_$pageId", pkg).apply()
    }

    var iconFallbackShape: Int
        get() = prefs.getInt("iconFallbackShape", SHAPE_ROUNDED_SQUARE)
        set(v) = prefs.edit().putInt("iconFallbackShape", v).apply()

    /** 0 = default (no shaping), 1 = circle, 2 = rounded square, 3 = square, 4 = squircle */
    var iconGlobalShape: Int
        get() = prefs.getInt("iconGlobalShape", 0)
        set(v) = prefs.edit().putInt("iconGlobalShape", v).apply()

    // --- UI ---
    /** In-app BB-style status bar visibility. */
    var statusBarVisible: Boolean
        get() = prefs.getBoolean("statusBarVisible", false)
        set(v) = prefs.edit().putBoolean("statusBarVisible", v).apply()

    var statusBarShowClock: Boolean
        get() = prefs.getBoolean("statusBarShowClock", true)
        set(v) = prefs.edit().putBoolean("statusBarShowClock", v).apply()
    var statusBarShowBattery: Boolean
        get() = prefs.getBoolean("statusBarShowBattery", true)
        set(v) = prefs.edit().putBoolean("statusBarShowBattery", v).apply()
    var statusBarShowNetwork: Boolean
        get() = prefs.getBoolean("statusBarShowNetwork", true)
        set(v) = prefs.edit().putBoolean("statusBarShowNetwork", v).apply()
    var statusBarShowBluetooth: Boolean
        get() = prefs.getBoolean("statusBarShowBluetooth", false)
        set(v) = prefs.edit().putBoolean("statusBarShowBluetooth", v).apply()
    var statusBarShowAlarm: Boolean
        get() = prefs.getBoolean("statusBarShowAlarm", false)
        set(v) = prefs.edit().putBoolean("statusBarShowAlarm", v).apply()
    var statusBarShowDND: Boolean
        get() = prefs.getBoolean("statusBarShowDND", false)
        set(v) = prefs.edit().putBoolean("statusBarShowDND", v).apply()

    /** Native Android system status bar visibility. */
    var systemStatusBarVisible: Boolean
        get() = prefs.getBoolean("systemStatusBarVisible", true)
        set(v) = prefs.edit().putBoolean("systemStatusBarVisible", v).apply()

    var systemStatusBarAlpha: Int
        get() = prefs.getInt("systemStatusBarAlpha", 0)
        set(v) = prefs.edit().putInt("systemStatusBarAlpha", v).apply()

    /** Show system navigation bar; false = hidden (default, e.g. Zinwa Q25). */
    var navigationBarVisible: Boolean
        get() = prefs.getBoolean("navigationBarVisible", false)
        set(v) = prefs.edit().putBoolean("navigationBarVisible", v).apply()

    /** Opacity (0–255) for the action bar (ticker bar / top icons row). */
    var actionBarAlpha: Int
        get() = prefs.getInt("actionBarAlpha", 69) // 27%
        set(v) = prefs.edit().putInt("actionBarAlpha", v).apply()

    /** 0 = notification hub (default), 1 = app (package), 2 = shortcut (intentUri) */
    var actionBarCenterAction: Int
        get() = prefs.getInt("actionBarCenterAction", 0)
        set(v) = prefs.edit().putInt("actionBarCenterAction", v).apply()

    var actionBarCenterActionPackage: String?
        get() = prefs.getString("actionBarCenterActionPackage", null)
        set(v) = prefs.edit().putString("actionBarCenterActionPackage", v).apply()

    var actionBarCenterActionIntentUri: String?
        get() = prefs.getString("actionBarCenterActionIntentUri", null)
        set(v) = prefs.edit().putString("actionBarCenterActionIntentUri", v).apply()

    var actionBarCenterActionName: String?
        get() = prefs.getString("actionBarCenterActionName", null)
        set(v) = prefs.edit().putString("actionBarCenterActionName", v).apply()

    /** 0 = notification hub (default), 1 = app (package), 2 = shortcut (intentUri) */
    var actionBarCenterLongPressAction: Int
        get() = prefs.getInt("actionBarCenterLongPressAction", 0)
        set(v) = prefs.edit().putInt("actionBarCenterLongPressAction", v).apply()

    var actionBarCenterLongPressActionPackage: String?
        get() = prefs.getString("actionBarCenterLongPressActionPackage", null)
        set(v) = prefs.edit().putString("actionBarCenterLongPressActionPackage", v).apply()

    var actionBarCenterLongPressActionIntentUri: String?
        get() = prefs.getString("actionBarCenterLongPressActionIntentUri", null)
        set(v) = prefs.edit().putString("actionBarCenterLongPressActionIntentUri", v).apply()

    var actionBarCenterLongPressActionName: String?
        get() = prefs.getString("actionBarCenterLongPressActionName", null)
        set(v) = prefs.edit().putString("actionBarCenterLongPressActionName", v).apply()

    /** Opacity (0–255) for the notification hub overlay. */
    var notificationHubAlpha: Int
        get() = prefs.getInt("notificationHubAlpha", 179) // 70%
        set(v) = prefs.edit().putInt("notificationHubAlpha", v).apply()

    /** true = black background; false = use notificationHubCustomBackgroundColor (with alpha). */
    var notificationHubUseDefaultBackground: Boolean
        get() = prefs.getBoolean("notificationHubUseDefaultBackground", true)
        set(v) = prefs.edit().putBoolean("notificationHubUseDefaultBackground", v).apply()

    var notificationHubCustomBackgroundColor: Int
        get() = prefs.getInt("notificationHubCustomBackgroundColor", 0xFF000000.toInt())
        set(v) = prefs.edit().putInt("notificationHubCustomBackgroundColor", v).apply()

    /** Opacity (0–255) for the search overlay. */
    var searchOverlayAlpha: Int
        get() = prefs.getInt("searchOverlayAlpha", 179) // 70%
        set(v) = prefs.edit().putInt("searchOverlayAlpha", v).apply()

    var searchOverlayUseDefaultBackground: Boolean
        get() = prefs.getBoolean("searchOverlayUseDefaultBackground", true)
        set(v) = prefs.edit().putBoolean("searchOverlayUseDefaultBackground", v).apply()

    var searchOverlayCustomBackgroundColor: Int
        get() = prefs.getInt("searchOverlayCustomBackgroundColor", 0xFF000000.toInt())
        set(v) = prefs.edit().putInt("searchOverlayCustomBackgroundColor", v).apply()

    /** Opacity (0–255) for the sound profile overlay background. */
    var soundProfileOverlayAlpha: Int
        get() = prefs.getInt("soundProfileOverlayAlpha", 179) // 70%
        set(v) = prefs.edit().putInt("soundProfileOverlayAlpha", v).apply()

    var soundProfileOverlayUseDefaultBackground: Boolean
        get() = prefs.getBoolean("soundProfileOverlayUseDefaultBackground", true)
        set(v) = prefs.edit().putBoolean("soundProfileOverlayUseDefaultBackground", v).apply()

    var soundProfileOverlayCustomBackgroundColor: Int
        get() = prefs.getInt("soundProfileOverlayCustomBackgroundColor", 0xFF000000.toInt())
        set(v) = prefs.edit().putInt("soundProfileOverlayCustomBackgroundColor", v).apply()

    /** Opacity (0–255) for the sound profile selected row highlight. Default 92 = 36%. */
    var soundProfileHighlightAlpha: Int
        get() = prefs.getInt("soundProfileHighlightAlpha", 92)
        set(v) = prefs.edit().putInt("soundProfileHighlightAlpha", v.coerceIn(0, 255)).apply()

    /** true = use accent color for sound profile highlight; false = use soundProfileHighlightCustomColor */
    var soundProfileHighlightUseAccent: Boolean
        get() = prefs.getBoolean("soundProfileHighlightUseAccent", false)
        set(v) = prefs.edit().putBoolean("soundProfileHighlightUseAccent", v).apply()

    /** Sound profile row highlight color when not using accent. Default black. */
    var soundProfileHighlightCustomColor: Int
        get() = prefs.getInt("soundProfileHighlightCustomColor", 0xFF000000.toInt())
        set(v) = prefs.edit().putInt("soundProfileHighlightCustomColor", v).apply()

    /** Package names to show in hub/ticker; empty = all. */
    fun getNotificationAppWhitelist(): Set<String> =
        prefs.getStringSet("notificationAppWhitelist", null) ?: emptySet()

    fun setNotificationAppWhitelist(packages: Set<String>) =
        prefs.edit().putStringSet("notificationAppWhitelist", packages).apply()

    // --- Notification Applets ---
    var useNotificationApplets: Boolean
        get() = prefs.getBoolean("useNotificationApplets", false)
        set(v) = prefs.edit().putBoolean("useNotificationApplets", v).apply()

    var notificationAppletsAutoHide: Boolean
        get() = prefs.getBoolean("notificationAppletsAutoHide", false)
        set(v) = prefs.edit().putBoolean("notificationAppletsAutoHide", v).apply()

    fun getNotificationApplets(): List<String> {
        val data = prefs.getString("notificationApplets", null) ?: return emptyList()
        return try {
            val arr = org.json.JSONArray(data)
            (0 until arr.length()).map { arr.getString(it) }
        } catch (_: Exception) { emptyList() }
    }

    fun setNotificationApplets(packages: List<String>) {
        val arr = org.json.JSONArray()
        packages.forEach { arr.put(it) }
        prefs.edit().putString("notificationApplets", arr.toString()).apply()
    }

    fun getAppletCustomIcon(packageName: String): String? {
        val map = prefs.getString("appletCustomIcons", null) ?: return null
        return try { org.json.JSONObject(map).optString(packageName, "").takeIf { it.isNotEmpty() } } catch (_: Exception) { null }
    }

    fun getAppletCustomIconPack(packageName: String): String? {
        val map = prefs.getString("appletCustomIconPacks", null) ?: return null
        return try { org.json.JSONObject(map).optString(packageName, "").takeIf { it.isNotEmpty() } } catch (_: Exception) { null }
    }

    fun setAppletCustomIcon(packageName: String, drawableName: String?, packPackage: String? = null) {
        val obj = try { org.json.JSONObject(prefs.getString("appletCustomIcons", null) ?: "{}") } catch (_: Exception) { org.json.JSONObject() }
        val packObj = try { org.json.JSONObject(prefs.getString("appletCustomIconPacks", null) ?: "{}") } catch (_: Exception) { org.json.JSONObject() }
        if (drawableName != null) {
            obj.put(packageName, drawableName)
            if (packPackage != null) packObj.put(packageName, packPackage) else packObj.remove(packageName)
        } else {
            obj.remove(packageName)
            packObj.remove(packageName)
        }
        prefs.edit().putString("appletCustomIcons", obj.toString()).putString("appletCustomIconPacks", packObj.toString()).apply()
    }

    /** 0 = default (no shaping), 1 = circle, 2 = rounded square, 3 = square, 4 = squircle */
    var appletIconShape: Int
        get() = prefs.getInt("appletIconShape", 0)
        set(v) = prefs.edit().putInt("appletIconShape", v).apply()

    /** Horizontal spacing (dp) between notification applets. 0–20, default 4. */
    var notificationAppletsSpacingDp: Int
        get() = prefs.getInt("notificationAppletsSpacingDp", 4).coerceIn(0, 20)
        set(v) = prefs.edit().putInt("notificationAppletsSpacingDp", v.coerceIn(0, 20)).apply()

    /** 0 = small (20dp), 1 = medium (28dp), 2 = large (36dp) */
    var notificationAppletSizeIndex: Int
        get() = prefs.getInt("notificationAppletSizeIndex", 1).coerceIn(0, 2)
        set(v) = prefs.edit().putInt("notificationAppletSizeIndex", v.coerceIn(0, 2)).apply()

    val notificationAppletSizeDp: Int
        get() = when (notificationAppletSizeIndex) { 0 -> 20; 2 -> 36; else -> 28 }

    /** Icon pack for notification applets; uses same per-page key "applets". */
    fun getAppletIconPackPackage(): String? = getPageIconPackPackage("applets")
    fun setAppletIconPackPackage(pkg: String?) = setPageIconPackPackage("applets", pkg)

    // --- Behavior ---
    /** 0 = bottom bar only, 1 = anywhere on screen */
    var swipeMode: Int
        get() = prefs.getInt("swipeMode", 0)
        set(v) = prefs.edit().putInt("swipeMode", v).apply()

    /** Swipe down on the home screen expands the system notification shade. */
    var swipeDownNotifications: Boolean
        get() = prefs.getBoolean("swipeDownNotifications", true)
        set(v) = prefs.edit().putBoolean("swipeDownNotifications", v).apply()

    var defaultTab: Int
        get() = prefs.getInt("defaultTab", 1)
        set(v) = prefs.edit().putInt("defaultTab", v).apply()

    /** Page ID for default home tab (e.g. "favorites", "all", "frequent"). Resolves to position in filtered page order. */
    var defaultTabPageId: String
        get() {
            if (prefs.contains("defaultTabPageId")) return prefs.getString("defaultTabPageId", "favorites")!!
            val raw = getPageOrder()
            val idx = prefs.getInt("defaultTab", 1).coerceIn(0, (raw.size - 1).coerceAtLeast(0))
            val pageId = raw.getOrElse(idx) { "favorites" }
            prefs.edit().putString("defaultTabPageId", pageId).apply()
            return pageId
        }
        set(v) = prefs.edit().putString("defaultTabPageId", v).apply()

    /** Filtered page order (excludes hidden All/Frequent). */
    fun getFilteredPageOrder(): List<String> =
        getPageOrder().filter { pid -> if (pid == "all") !hideAllPage else if (pid == "frequent") !hideFrequentPage else true }

    /** 0 = alphabetical, 1 = last opened, 2 = last installed, 3 = most used */
    var appSortMode: Int
        get() = prefs.getInt("appSortMode", 0)
        set(v) = prefs.edit().putInt("appSortMode", v).apply()

    /** Empty or "__all__" = apply sort everywhere; else set of page IDs. */
    fun getSortApplyPages(): Set<String> {
        val data = prefs.getStringSet("sortApplyPages", null) ?: return emptySet()
        return data
    }

    fun setSortApplyPages(pages: Set<String>) {
        prefs.edit().putStringSet("sortApplyPages", pages).apply()
    }

    var doubleTapAction: Int
        get() = prefs.getInt("doubleTapAction", 0)
        set(v) = prefs.edit().putInt("doubleTapAction", v).apply()

    var searchOnType: Boolean
        get() = prefs.getBoolean("searchOnType", true)
        set(v) = prefs.edit().putBoolean("searchOnType", v).apply()

    var voiceSearchEnabled: Boolean
        get() = prefs.getBoolean("voiceSearchEnabled", true)
        set(v) = prefs.edit().putBoolean("voiceSearchEnabled", v).apply()

    var voiceSearchLongPress0: Boolean
        get() = prefs.getBoolean("voiceSearchLongPress0", true)
        set(v) = prefs.edit().putBoolean("voiceSearchLongPress0", v).apply()

    /** Show Google query suggestions when a search matches nothing locally. */
    var searchWebSuggestions: Boolean
        get() = prefs.getBoolean("searchWebSuggestions", true)
        set(v) = prefs.edit().putBoolean("searchWebSuggestions", v).apply()
    /** Rank search results by launch frecency within each match-quality tier. */
    var searchUsageRanking: Boolean
        get() = prefs.getBoolean("searchUsageRanking", true)
        set(v) = prefs.edit().putBoolean("searchUsageRanking", v).apply()
    /** Show inline calculator when search text is an arithmetic expression. */
    var searchCalculatorEnabled: Boolean
        get() = prefs.getBoolean("searchCalculatorEnabled", true)
        set(v) = prefs.edit().putBoolean("searchCalculatorEnabled", v).apply()

    var searchCurrencyEnabled: Boolean
        get() = prefs.getBoolean("searchCurrencyEnabled", true)
        set(v) = prefs.edit().putBoolean("searchCurrencyEnabled", v).apply()

    fun getSearchCurrencyList(): List<String> {
        val json = prefs.getString("searchCurrencyList", null)
        if (json.isNullOrEmpty()) {
            return listOf("USD", "EUR", "TRY")
        }
        try {
            val arr = JSONArray(json)
            val result = mutableListOf<String>()
            for (i in 0 until arr.length()) {
                result.add(arr.getString(i))
            }
            return result
        } catch (e: Exception) {
            return listOf("USD", "EUR", "TRY")
        }
    }

    fun setSearchCurrencyList(currencies: List<String>) {
        val arr = JSONArray()
        for (currency in currencies) {
            arr.put(currency)
        }
        prefs.edit().putString("searchCurrencyList", arr.toString()).apply()
    }

    var notesDestinationApp: String?
        get() = prefs.getString("notesDestinationApp", null)
        set(v) = prefs.edit().putString("notesDestinationApp", v).apply()

    var notesDestinationPhone: String?
        get() = prefs.getString("notesDestinationPhone", null)
        set(v) = prefs.edit().putString("notesDestinationPhone", v).apply()

    var printqServerUrl: String
        get() = prefs.getString("printqServerUrl", null).orEmpty().ifBlank { PrintqConfig.DEFAULT_SERVER_URL }
        set(v) = prefs.edit().putString("printqServerUrl", v.trim().ifBlank { PrintqConfig.DEFAULT_SERVER_URL }).apply()

    var printqPrinter: String
        get() = prefs.getString("printqPrinter", null) ?: ""
        set(v) = prefs.edit().putString("printqPrinter", v).apply()

    override var printqAiTidy: Boolean
        get() = prefs.getBoolean("printqAiTidy", false)
        set(v) = prefs.edit().putBoolean("printqAiTidy", v).apply()

    override val printqPendingText: String?
        get() = prefs.getString("printqPendingText", null)

    override val printqPendingKey: String?
        get() = prefs.getString("printqPendingKey", null)

    override val printqPendingPayload: String?
        get() = prefs.getString("printqPendingPayload", null)

    override val printqPendingTidyFailed: Boolean
        get() = prefs.getBoolean("printqPendingTidyFailed", false)

    // Called on IO: commit the original and its exact request together before sending.
    override fun setPrintqPending(text: String?, request: PrintqPending.Request?): Boolean = prefs.edit()
        .putString("printqPendingText", text)
        .putString("printqPendingKey", request?.key)
        .putString("printqPendingPayload", request?.payload)
        .apply {
            if (request == null) remove("printqPendingTidyFailed")
            else putBoolean("printqPendingTidyFailed", request.tidyFailed)
        }
        .commit()

    // --- AI answers (the API key is in AiSecrets, never here) ---
    var aiEnabled: Boolean
        get() = prefs.getBoolean("aiEnabled", false)
        set(v) = prefs.edit().putBoolean("aiEnabled", v).apply()
    var aiBaseUrl: String
        get() = prefs.getString("aiBaseUrl", null) ?: com.meowgi.launcher710.ai.AiProtocol.DEFAULT_BASE_URL
        set(v) = prefs.edit().putString("aiBaseUrl", v).apply()
    var aiModel: String
        get() = prefs.getString("aiModel", null) ?: ""
        set(v) = prefs.edit().putString("aiModel", v).apply()
    var aiSystemPrompt: String
        get() = prefs.getString("aiSystemPrompt", null) ?: ""
        set(v) = prefs.edit().putString("aiSystemPrompt", v).apply()
    var aiAltEnter: Boolean
        get() = prefs.getBoolean("aiAltEnter", true)
        set(v) = prefs.edit().putBoolean("aiAltEnter", v).apply()
    /** Models from the last successful "Fetch models", offered in the model picker. */
    var aiFetchedModels: List<String>
        get() = prefs.getString("aiFetchedModels", null)?.split('\n')?.filter { it.isNotBlank() } ?: emptyList()
        set(v) = prefs.edit().putString("aiFetchedModels", v.joinToString("\n")).apply()

    /** 0 = built-in, 1 = launch app, 2 = launch with query, 3 = launch shortcut, 4 = launch and inject key, 5 = disabled */
    var searchEngineMode: Int
        get() = prefs.getInt("searchEngineMode", 0)
        set(v) = prefs.edit().putInt("searchEngineMode", v).apply()

    var searchEnginePackage: String?
        get() = prefs.getString("searchEnginePackage", null)
        set(v) = prefs.edit().putString("searchEnginePackage", v).apply()

    var searchEngineIntentUri: String?
        get() = prefs.getString("searchEngineIntentUri", null)
        set(v) = prefs.edit().putString("searchEngineIntentUri", v).apply()

    var searchEngineShortcutIntentUri: String?
        get() = prefs.getString("searchEngineShortcutIntentUri", null)
        set(v) = prefs.edit().putString("searchEngineShortcutIntentUri", v).apply()

    var searchEngineShortcutName: String?
        get() = prefs.getString("searchEngineShortcutName", null)
        set(v) = prefs.edit().putString("searchEngineShortcutName", v).apply()

    var searchEngineLaunchInjectIntentUri: String?
        get() = prefs.getString("searchEngineLaunchInjectIntentUri", null)
        set(v) = prefs.edit().putString("searchEngineLaunchInjectIntentUri", v).apply()

    var searchEngineLaunchInjectName: String?
        get() = prefs.getString("searchEngineLaunchInjectName", null)
        set(v) = prefs.edit().putString("searchEngineLaunchInjectName", v).apply()

    /** Delay in ms before injecting the key (default 50). Used only when wait-for-focus is off. Max 5000. */
    var searchEngineLaunchInjectDelayMs: Int
        get() = prefs.getInt("searchEngineLaunchInjectDelayMs", 50).coerceIn(0, 5000)
        set(v) = prefs.edit().putInt("searchEngineLaunchInjectDelayMs", v.coerceIn(0, 5000)).apply()

    /** When true, inject key when the launched app has an input focused (recommended). When false, use fixed delay. */
    var searchEngineLaunchInjectWaitForFocus: Boolean
        get() = prefs.getBoolean("searchEngineLaunchInjectWaitForFocus", true)
        set(v) = prefs.edit().putBoolean("searchEngineLaunchInjectWaitForFocus", v).apply()

    /** When true, use root shell "input keyevent" to inject (requires root). Ignores accessibility inject. */
    var searchEngineLaunchInjectUseRoot: Boolean
        get() = prefs.getBoolean("searchEngineLaunchInjectUseRoot", false)
        set(v) = prefs.edit().putBoolean("searchEngineLaunchInjectUseRoot", v).apply()

    /** When true (and root injection on), capture keys in a short window and inject as text. Off by default. */
    var searchEngineLaunchInjectAlternativeListener: Boolean
        get() = prefs.getBoolean("searchEngineLaunchInjectAlternativeListener", false)
        set(v) = prefs.edit().putBoolean("searchEngineLaunchInjectAlternativeListener", v).apply()

    /** Burst window (ms) for alternative listener: after this much idle time, inject captured text. 0–500, default 120. */
    var searchEngineLaunchInjectAlternativeWindowMs: Int
        get() = prefs.getInt("searchEngineLaunchInjectAlternativeWindowMs", 120).coerceIn(0, 500)
        set(v) = prefs.edit().putInt("searchEngineLaunchInjectAlternativeWindowMs", v.coerceIn(0, 500)).apply()

    /** 0 = Qwerty (BlackBerry Bold style), 1 = T9. Used by built-in search to convert letters to dial digits. */
    var dialerNumberLayout: Int
        get() = prefs.getInt("dialerNumberLayout", 0).coerceIn(0, 1)
        set(v) = prefs.edit().putInt("dialerNumberLayout", v.coerceIn(0, 1)).apply()

    /** When true, extended search includes contacts. Kept for backward compat; prefer searchContactsMode. */
    var searchContactsEnabled: Boolean
        get() = prefs.getBoolean("searchContactsEnabled", true)
        set(v) = prefs.edit().putBoolean("searchContactsEnabled", v).apply()

    /** 0 = enabled (always), 1 = disabled, 2 = @ prefix only. Migrates from old boolean on first read. */
    var searchContactsMode: Int
        get() {
            if (prefs.contains("searchContactsMode")) return prefs.getInt("searchContactsMode", 0)
            val legacy = prefs.getBoolean("searchContactsEnabled", true)
            val mode = if (legacy) 0 else 1
            prefs.edit().putInt("searchContactsMode", mode).apply()
            return mode
        }
        set(v) {
            prefs.edit().putInt("searchContactsMode", v.coerceIn(0, 2)).apply()
            prefs.edit().putBoolean("searchContactsEnabled", v != 1).apply()
        }

    /** Contact source for search: "all", "favorites", or "accountType:accountName" (e.g. "com.google:user@gmail.com"). */
    var searchContactsSource: String?
        get() = prefs.getString("searchContactsSource", "all")?.takeIf { it.isNotEmpty() } ?: "all"
        set(v) = prefs.edit().putString("searchContactsSource", v ?: "all").apply()

    /** Custom contact icon: drawable name in the pack. When set with contactIconPackPackage, search shows this icon for contacts. */
    var contactIconDrawableName: String?
        get() = prefs.getString("contactIconDrawableName", null)?.takeIf { it.isNotEmpty() }
        set(v) = prefs.edit().putString("contactIconDrawableName", v ?: "").apply()

    /** Custom contact icon: icon pack package. When set with contactIconDrawableName, search uses this icon for contacts. */
    var contactIconPackPackage: String?
        get() = prefs.getString("contactIconPackPackage", null)?.takeIf { it.isNotEmpty() }
        set(v) = prefs.edit().putString("contactIconPackPackage", v ?: "").apply()

    // --- Search commands (trigger + list of commands; trigger disallows * # + @) ---
    /** Symbol(s) that start command mode in search (e.g. "./", "~"). Only symbols allowed; *, #, +, @ disallowed. */
    var searchCommandTrigger: String?
        get() = prefs.getString("searchCommandTrigger", null)?.takeIf { it.isNotEmpty() }
        set(v) {
            val toSave = when {
                v.isNullOrEmpty() -> ""
                isValidCommandTrigger(v) -> v
                else -> return
            }
            prefs.edit().putString("searchCommandTrigger", toSave).apply()
        }

    /** Returns true if trigger is valid: non-empty, only symbols, no * # + @. */
    fun isValidCommandTrigger(trigger: String): Boolean {
        if (trigger.isEmpty()) return false
        val disallowed = setOf('*', '#', '+', '@')
        return trigger.all { c ->
            !c.isLetterOrDigit() && !c.isWhitespace() && c !in disallowed
        }
    }

    fun getSearchCommands(): List<SearchCommandData> {
        val data = prefs.getString("searchCommands", null) ?: return emptyList()
        return try {
            val arr = org.json.JSONArray(data)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                SearchCommandData(
                    name = o.optString("name", ""),
                    actionType = o.optInt("actionType", 0),
                    actionPackage = o.optString("actionPackage", "").takeIf { it.isNotEmpty() },
                    intentUri = o.optString("intentUri", "").takeIf { it.isNotEmpty() },
                    actionName = o.optString("actionName", "").takeIf { it.isNotEmpty() }
                )
            }
        } catch (_: Exception) { emptyList() }
    }

    fun setSearchCommands(commands: List<SearchCommandData>) {
        val arr = org.json.JSONArray()
        commands.forEach { c ->
            arr.put(org.json.JSONObject().apply {
                put("name", c.name)
                put("actionType", c.actionType)
                put("actionPackage", c.actionPackage ?: "")
                put("intentUri", c.intentUri ?: "")
                put("actionName", c.actionName ?: "")
            })
        }
        prefs.edit().putString("searchCommands", arr.toString()).apply()
    }

    /** Custom icon for search commands: drawable name in the pack. */
    var commandIconDrawableName: String?
        get() = prefs.getString("commandIconDrawableName", null)?.takeIf { it.isNotEmpty() }
        set(v) = prefs.edit().putString("commandIconDrawableName", v ?: "").apply()

    /** Custom icon for search commands: icon pack package. */
    var commandIconPackPackage: String?
        get() = prefs.getString("commandIconPackPackage", null)?.takeIf { it.isNotEmpty() }
        set(v) = prefs.edit().putString("commandIconPackPackage", v ?: "").apply()

    // --- Key shortcuts (recorded key codes) ---
    var keyShortcutsEnabled: Boolean
        get() = prefs.getBoolean("keyShortcutsEnabled", false)
        set(v) = prefs.edit().putBoolean("keyShortcutsEnabled", v).apply()

    var keyCodeHome: Int
        get() = prefs.getInt("keyCodeHome", android.view.KeyEvent.KEYCODE_HOME)
        set(v) = prefs.edit().putInt("keyCodeHome", v).apply()

    var keyCodeBack: Int
        get() = prefs.getInt("keyCodeBack", android.view.KeyEvent.KEYCODE_BACK)
        set(v) = prefs.edit().putInt("keyCodeBack", v).apply()

    var keyCodeRecents: Int
        get() = prefs.getInt("keyCodeRecents", android.view.KeyEvent.KEYCODE_APP_SWITCH)
        set(v) = prefs.edit().putInt("keyCodeRecents", v).apply()

    // --- Custom icons ---
    fun getCustomIcon(componentName: String, pageId: String? = null): String? {
        // First check per-page custom icon
        if (pageId != null) {
            val pageMap = prefs.getString("customIcons_$pageId", null)
            if (pageMap != null) {
                try {
                    val obj = org.json.JSONObject(pageMap)
                    if (obj.has(componentName)) return obj.getString(componentName)
                } catch (_: Exception) { }
            }
        }
        // Fall back to global custom icon
        val map = prefs.getString("customIcons", null) ?: return null
        return try {
            val obj = org.json.JSONObject(map)
            if (obj.has(componentName)) obj.getString(componentName) else null
        } catch (_: Exception) { null }
    }

    fun setCustomIcon(componentName: String, drawableName: String?, pageId: String? = null) {
        if (pageId != null) {
            // Store per-page custom icon
            val obj = try { org.json.JSONObject(prefs.getString("customIcons_$pageId", null) ?: "{}") } catch (_: Exception) { org.json.JSONObject() }
            if (drawableName != null) obj.put(componentName, drawableName) else obj.remove(componentName)
            prefs.edit().putString("customIcons_$pageId", obj.toString()).apply()
        } else {
            // Store global custom icon
            val obj = try { org.json.JSONObject(prefs.getString("customIcons", null) ?: "{}") } catch (_: Exception) { org.json.JSONObject() }
            if (drawableName != null) obj.put(componentName, drawableName) else obj.remove(componentName)
            prefs.edit().putString("customIcons", obj.toString()).apply()
        }
    }

    // --- Custom labels (same pattern as custom icons: per-page or global) ---
    fun getCustomLabel(componentName: String, pageId: String? = null): String? {
        if (pageId != null) {
            val pageMap = prefs.getString("customLabels_$pageId", null) ?: return null
            return try { org.json.JSONObject(pageMap).optString(componentName, "").takeIf { it.isNotEmpty() } } catch (_: Exception) { null }
        }
        val map = prefs.getString("customLabels", null) ?: return null
        return try { org.json.JSONObject(map).optString(componentName, "").takeIf { it.isNotEmpty() } } catch (_: Exception) { null }
    }

    fun setCustomLabel(componentName: String, label: String?, pageId: String? = null) {
        if (pageId != null) {
            val obj = try { org.json.JSONObject(prefs.getString("customLabels_$pageId", null) ?: "{}") } catch (_: Exception) { org.json.JSONObject() }
            if (label != null) obj.put(componentName, label) else obj.remove(componentName)
            prefs.edit().putString("customLabels_$pageId", obj.toString()).apply()
        } else {
            val obj = try { org.json.JSONObject(prefs.getString("customLabels", null) ?: "{}") } catch (_: Exception) { org.json.JSONObject() }
            if (label != null) obj.put(componentName, label) else obj.remove(componentName)
            prefs.edit().putString("customLabels", obj.toString()).apply()
        }
    }

    // --- Pages ---
    var customPages: String?
        get() = prefs.getString("customPages", null)
        set(v) = prefs.edit().putString("customPages", v).apply()

    fun getPageOrder(): List<String> {
        val data = prefs.getString("pageOrder", null) ?: return listOf("frequent", "favorites", "all")
        return try { val arr = org.json.JSONArray(data); (0 until arr.length()).map { arr.getString(it) } }
        catch (_: Exception) { listOf("frequent", "favorites", "all") }
    }

    fun setPageOrder(order: List<String>) {
        val arr = org.json.JSONArray()
        order.forEach { arr.put(it) }
        prefs.edit().putString("pageOrder", arr.toString()).apply()
    }

    // --- Per-page app membership (for Favorites and custom pages) ---
    fun getPageApps(pageId: String): Set<String> {
        return prefs.getStringSet("pageApps_$pageId", null) ?: emptySet()
    }

    fun setPageApps(pageId: String, apps: Set<String>) {
        prefs.edit().putStringSet("pageApps_$pageId", apps).apply()
    }

    fun isAppOnPage(componentName: String, pageId: String): Boolean {
        if (pageId == "favorites") {
            // Legacy: check the Room DB isFavorite flag too (handled in AppRepository)
            return getPageApps(pageId).contains(componentName)
        }
        return getPageApps(pageId).contains(componentName)
    }

    fun toggleAppOnPage(componentName: String, pageId: String): Boolean {
        val current = getPageApps(pageId).toMutableSet()
        val added = if (current.contains(componentName)) {
            current.remove(componentName)
            false
        } else {
            current.add(componentName)
            true
        }
        setPageApps(pageId, current)
        return added
    }

    var hideAllPage: Boolean
        get() = prefs.getBoolean("hideAllPage", false)
        set(v) = prefs.edit().putBoolean("hideAllPage", v).apply()

    var hideFrequentPage: Boolean
        get() = prefs.getBoolean("hideFrequentPage", false)
        set(v) = prefs.edit().putBoolean("hideFrequentPage", v).apply()

    fun getHiddenApps(): Set<String> = prefs.getStringSet("hiddenApps", null) ?: emptySet()

    fun setHiddenApps(apps: Set<String>) = prefs.edit().putStringSet("hiddenApps", apps).apply()

    fun hideApp(componentName: String) {
        val current = getHiddenApps().toMutableSet()
        current.add(componentName)
        setHiddenApps(current)
    }

    fun unhideApp(componentName: String) {
        val current = getHiddenApps().toMutableSet()
        current.remove(componentName)
        setHiddenApps(current)
    }

    /** Ordered list of favorite app component names (for drag-to-reorder on Favorites tab). */
    fun getFavoriteOrder(): List<String> {
        val data = prefs.getString("favoriteOrder", null) ?: return emptyList()
        return try {
            val arr = org.json.JSONArray(data)
            (0 until arr.length()).map { arr.getString(it) }
        } catch (_: Exception) { emptyList() }
    }

    fun setFavoriteOrder(componentNames: List<String>) {
        val arr = org.json.JSONArray()
        componentNames.forEach { arr.put(it) }
        prefs.edit().putString("favoriteOrder", arr.toString()).apply()
    }

    /** Ordered list of app component names for custom pages (drag-to-reorder). */
    fun getPageAppOrder(pageId: String): List<String> {
        val data = prefs.getString("pageAppOrder_$pageId", null) ?: return emptyList()
        return try {
            val arr = org.json.JSONArray(data)
            (0 until arr.length()).map { arr.getString(it) }
        } catch (_: Exception) { emptyList() }
    }

    fun setPageAppOrder(pageId: String, componentNames: List<String>) {
        val arr = org.json.JSONArray()
        componentNames.forEach { arr.put(it) }
        prefs.edit().putString("pageAppOrder_$pageId", arr.toString()).apply()
    }

    fun isPageScrollable(pageId: String): Boolean {
        val default = pageId == "all" || pageId == "frequent"
        return prefs.getBoolean("pageScroll_$pageId", default)
    }
    fun setPageScrollable(pageId: String, value: Boolean) = prefs.edit().putBoolean("pageScroll_$pageId", value).apply()

    /** true = widgets appear below app grid; false = above (default) */
    fun isPageWidgetsBelowApps(pageId: String): Boolean = prefs.getBoolean("widgetsBelowApps_$pageId", false)
    fun setPageWidgetsBelowApps(pageId: String, value: Boolean) = prefs.edit().putBoolean("widgetsBelowApps_$pageId", value).apply()

    // --- Per-page app shortcuts (ShortcutInfo pins) ---
    /** Returns list of "packageName|shortcutId" for the page. */
    fun getPageShortcuts(pageId: String): List<String> {
        val data = prefs.getString("pageShortcuts_$pageId", null) ?: return emptyList()
        return try {
            val arr = org.json.JSONArray(data)
            (0 until arr.length()).map { arr.getString(it) }
        } catch (_: Exception) { emptyList() }
    }

    fun setPageShortcuts(pageId: String, items: List<String>) {
        val arr = org.json.JSONArray()
        items.forEach { arr.put(it) }
        prefs.edit().putString("pageShortcuts_$pageId", arr.toString()).apply()
    }

    fun addShortcutToPage(pageId: String, packageName: String, shortcutId: String) {
        val key = "$packageName|$shortcutId"
        val current = getPageShortcuts(pageId).toMutableList()
        if (key !in current) {
            current.add(key)
            setPageShortcuts(pageId, current)
        }
    }

    fun removeShortcutFromPage(pageId: String, packageName: String, shortcutId: String) {
        val key = "$packageName|$shortcutId"
        val current = getPageShortcuts(pageId).filter { it != key }
        setPageShortcuts(pageId, current)
    }

    // --- Per-page intent shortcuts (from system "Add shortcut" / "All shortcuts" flow) ---
    /** Returns JSON array of { "name", "intentUri", "iconFile"? } */
    fun getPageIntentShortcuts(pageId: String): String? =
        prefs.getString("pageIntentShortcuts_$pageId", null)

    fun setPageIntentShortcuts(pageId: String, json: String) =
        prefs.edit().putString("pageIntentShortcuts_$pageId", json).apply()

    fun addIntentShortcutToPage(pageId: String, name: String, intentUri: String, iconFilePath: String? = null) {
        val arr = try {
            org.json.JSONArray(getPageIntentShortcuts(pageId) ?: "[]")
        } catch (_: Exception) { org.json.JSONArray() }
        val obj = org.json.JSONObject().apply {
            put("name", name)
            put("intentUri", intentUri)
            if (iconFilePath != null) put("iconFile", iconFilePath)
        }
        arr.put(obj)
        setPageIntentShortcuts(pageId, arr.toString())
    }

    fun removeIntentShortcutFromPage(pageId: String, intentUri: String) {
        val arr = try {
            org.json.JSONArray(getPageIntentShortcuts(pageId) ?: "[]")
        } catch (_: Exception) { org.json.JSONArray() }
        val newArr = org.json.JSONArray()
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            if (obj.optString("intentUri") != intentUri) newArr.put(obj)
        }
        setPageIntentShortcuts(pageId, newArr.toString())
    }

    // --- Widgets (per-page) ---
    fun getPageWidgetData(pageId: String): String? = prefs.getString("widgetData_$pageId", null)
    fun setPageWidgetData(pageId: String, data: String?) = prefs.edit().putString("widgetData_$pageId", data).apply()
    fun getPageWidgetHeights(pageId: String): String? = prefs.getString("widgetHeights_$pageId", null)
    fun setPageWidgetHeights(pageId: String, data: String?) = prefs.edit().putString("widgetHeights_$pageId", data).apply()
    /** JSON object: {"widgetId":{"w":widthPx,"h":heightPx}}. Used for resize; falls back to widgetHeights for h if missing. */
    fun getPageWidgetSizes(pageId: String): String? = prefs.getString("widgetSizes_$pageId", null)
    fun setPageWidgetSizes(pageId: String, data: String?) = prefs.edit().putString("widgetSizes_$pageId", data).apply()

    @Deprecated("Use per-page widget data")
    var widgetData: String?
        get() = prefs.getString("widgetData", null)
        set(v) = prefs.edit().putString("widgetData", v).apply()

    @Deprecated("Use per-page widget heights")
    var widgetHeights: String?
        get() = prefs.getString("widgetHeights", null)
        set(v) = prefs.edit().putString("widgetHeights", v).apply()

    // --- Vertical scroll ---
    var verticalScrollEnabled: Boolean
        get() = prefs.getBoolean("verticalScrollEnabled", false)
        set(v) = prefs.edit().putBoolean("verticalScrollEnabled", v).apply()

    // --- Grid positions (sparse grid placement for Fav/Custom pages) ---
    /** Returns map of itemKey → cellIndex for the given page. Empty map = no positions saved yet. */
    fun getPageGridPositions(pageId: String): Map<String, Int> {
        val data = prefs.getString("gridPositions_$pageId", null) ?: return emptyMap()
        return try {
            val obj = org.json.JSONObject(data)
            val map = mutableMapOf<String, Int>()
            for (key in obj.keys()) map[key] = obj.getInt(key)
            map
        } catch (_: Exception) { emptyMap() }
    }

    fun setPageGridPositions(pageId: String, positions: Map<String, Int>) {
        val obj = org.json.JSONObject()
        positions.forEach { (k, v) -> obj.put(k, v) }
        prefs.edit().putString("gridPositions_$pageId", obj.toString()).apply()
    }

    fun resetAll() {
        prefs.edit().clear().apply()
    }

    /** Set of keys that have fixed names (not dynamic like pageApps_*). Export explicitly includes these so defaults are captured. */
    private val fixedExportKeys: Set<String> = setOf(
        "mainBackgroundAlpha", "statusBarAlpha", "headerAlpha", "headerVisible", "headerShowDate", "headerShowClock", "headerLayout",
        "headerDateAction", "headerDateActionPackage", "headerDateActionIntentUri", "headerDateActionName",
        "headerClockAction", "headerClockActionPackage", "headerClockActionIntentUri", "headerClockActionName",
        "headerDateLongPressAction", "headerDateLongPressActionPackage", "headerDateLongPressActionIntentUri", "headerDateLongPressActionName",
        "headerClockLongPressAction", "headerClockLongPressActionPackage", "headerClockLongPressActionIntentUri", "headerClockLongPressActionName",
        "tabBarAlpha", "tabBarHighlightAlpha", "tabBarHighlightUseAccent", "tabBarHighlightCustomColor", "dockAlpha", "dockBackgroundColor", "accentColor",
        "clickHighlightAlpha", "clickHighlightUseAccent", "clickHighlightCustomColor",
        "gridColumns", "iconSizeIndex", "appViewMode", "appViewModeAllOnly", "listViewPages", "listViewColumns", "listViewBgAlpha",
        "listViewUseAccent", "listViewCustomColor", "listViewIconBarAlpha", "listViewNameBarAlpha",
        "iconPackPackage", "allPageIconPackPackage", "dockIconPackPackage", "iconFallbackShape", "iconGlobalShape",
        "statusBarVisible", "statusBarShowClock", "statusBarShowBattery", "statusBarShowNetwork", "statusBarShowBluetooth",
        "statusBarShowAlarm", "statusBarShowDND", "systemStatusBarVisible", "systemStatusBarAlpha", "navigationBarVisible",
        "actionBarAlpha", "actionBarCenterAction", "actionBarCenterActionPackage", "actionBarCenterActionIntentUri", "actionBarCenterActionName",
        "actionBarCenterLongPressAction", "actionBarCenterLongPressActionPackage", "actionBarCenterLongPressActionIntentUri", "actionBarCenterLongPressActionName", "notificationHubAlpha", "notificationHubUseDefaultBackground", "notificationHubCustomBackgroundColor",
        "searchOverlayAlpha", "searchOverlayUseDefaultBackground", "searchOverlayCustomBackgroundColor",
        "soundProfileOverlayAlpha", "soundProfileOverlayUseDefaultBackground", "soundProfileOverlayCustomBackgroundColor", "soundProfileHighlightAlpha", "soundProfileHighlightUseAccent", "soundProfileHighlightCustomColor", "notificationAppWhitelist",
        "useNotificationApplets", "notificationAppletsAutoHide", "notificationApplets", "appletCustomIcons", "appletCustomIconPacks", "appletIconShape", "notificationAppletsSpacingDp", "notificationAppletSizeIndex",
        "swipeMode", "defaultTab", "defaultTabPageId", "appSortMode", "sortApplyPages", "doubleTapAction", "searchOnType",
        "searchEngineMode", "searchEnginePackage", "searchEngineIntentUri", "searchEngineShortcutIntentUri", "searchEngineShortcutName",
        "searchEngineLaunchInjectIntentUri", "searchEngineLaunchInjectName", "searchEngineLaunchInjectDelayMs",
        "searchEngineLaunchInjectWaitForFocus", "searchEngineLaunchInjectUseRoot", "searchEngineLaunchInjectAlternativeListener",
        "searchEngineLaunchInjectAlternativeWindowMs", "dialerNumberLayout", "searchContactsEnabled", "searchContactsMode", "searchContactsSource", "contactIconDrawableName", "contactIconPackPackage",
        "searchCommandTrigger", "searchCommands", "commandIconDrawableName", "commandIconPackPackage",
        "keyShortcutsEnabled", "keyCodeHome", "keyCodeBack", "keyCodeRecents",
        "customIcons", "customLabels", "customPages", "pageOrder", "favoriteOrder", "verticalScrollEnabled",
        "hideAllPage", "hideFrequentPage", "hiddenApps",
        "widgetData", "widgetHeights"
    )

    private fun putEntry(arr: JSONArray, k: String, t: String, v: Any?) {
        if (v == null && t != "s") return
        val obj = JSONObject()
        obj.put("k", k)
        obj.put("t", t)
        when (t) {
            "s" -> obj.put("v", v?.toString() ?: "")
            "i" -> obj.put("v", (v as? Number)?.toInt() ?: 0)
            "l" -> obj.put("v", (v as? Number)?.toLong() ?: 0L)
            "f" -> obj.put("v", (v as? Number)?.toDouble() ?: 0.0)
            "b" -> obj.put("v", v as? Boolean ?: false)
            "set" -> obj.put("v", JSONArray((v as? Set<*>)?.map { it.toString() }?.toList() ?: emptyList<String>()))
            else -> return
        }
        arr.put(obj)
    }

    /** Export all settings to a JSON string (for backup/restore and import on another device). Includes every fixed key at current value plus all dynamic keys from prefs. */
    fun exportToJson(): String {
        val arr = JSONArray()
        // 1) Export every fixed key with its current value (so defaults are included)
        putEntry(arr, "mainBackgroundAlpha", "i", mainBackgroundAlpha)
        putEntry(arr, "statusBarAlpha", "i", statusBarAlpha)
        putEntry(arr, "headerAlpha", "i", headerAlpha)
        putEntry(arr, "headerVisible", "b", headerVisible)
        putEntry(arr, "headerShowDate", "b", headerShowDate)
        putEntry(arr, "headerShowClock", "b", headerShowClock)
        putEntry(arr, "headerLayout", "i", headerLayout)
        putEntry(arr, "headerDateAction", "i", headerDateAction)
        putEntry(arr, "headerDateActionPackage", "s", headerDateActionPackage)
        putEntry(arr, "headerDateActionIntentUri", "s", headerDateActionIntentUri)
        putEntry(arr, "headerDateActionName", "s", headerDateActionName)
        putEntry(arr, "headerClockAction", "i", headerClockAction)
        putEntry(arr, "headerClockActionPackage", "s", headerClockActionPackage)
        putEntry(arr, "headerClockActionIntentUri", "s", headerClockActionIntentUri)
        putEntry(arr, "headerClockActionName", "s", headerClockActionName)
        putEntry(arr, "headerDateLongPressAction", "i", headerDateLongPressAction)
        putEntry(arr, "headerDateLongPressActionPackage", "s", headerDateLongPressActionPackage)
        putEntry(arr, "headerDateLongPressActionIntentUri", "s", headerDateLongPressActionIntentUri)
        putEntry(arr, "headerDateLongPressActionName", "s", headerDateLongPressActionName)
        putEntry(arr, "headerClockLongPressAction", "i", headerClockLongPressAction)
        putEntry(arr, "headerClockLongPressActionPackage", "s", headerClockLongPressActionPackage)
        putEntry(arr, "headerClockLongPressActionIntentUri", "s", headerClockLongPressActionIntentUri)
        putEntry(arr, "headerClockLongPressActionName", "s", headerClockLongPressActionName)
        putEntry(arr, "tabBarAlpha", "i", tabBarAlpha)
        putEntry(arr, "tabBarHighlightAlpha", "i", tabBarHighlightAlpha)
        putEntry(arr, "tabBarHighlightUseAccent", "b", tabBarHighlightUseAccent)
        putEntry(arr, "tabBarHighlightCustomColor", "i", tabBarHighlightCustomColor)
        putEntry(arr, "clickHighlightAlpha", "i", clickHighlightAlpha)
        putEntry(arr, "clickHighlightUseAccent", "b", clickHighlightUseAccent)
        putEntry(arr, "clickHighlightCustomColor", "i", clickHighlightCustomColor)
        putEntry(arr, "dockAlpha", "i", dockAlpha)
        putEntry(arr, "dockBackgroundColor", "i", dockBackgroundColor)
        putEntry(arr, "accentColor", "i", accentColor)
        putEntry(arr, "gridColumns", "i", gridColumns)
        putEntry(arr, "iconSizeIndex", "i", iconSizeIndex)
        putEntry(arr, "appViewMode", "i", appViewMode)
        putEntry(arr, "appViewModeAllOnly", "b", appViewModeAllOnly)
        putEntry(arr, "listViewPages", "set", getListViewPages())
        putEntry(arr, "listViewColumns", "i", listViewColumns)
        putEntry(arr, "listViewBgAlpha", "i", listViewBgAlpha)
        putEntry(arr, "listViewUseAccent", "b", listViewUseAccent)
        putEntry(arr, "listViewCustomColor", "i", listViewCustomColor)
        putEntry(arr, "listViewIconBarAlpha", "i", listViewIconBarAlpha)
        putEntry(arr, "listViewNameBarAlpha", "i", listViewNameBarAlpha)
        putEntry(arr, "iconPackPackage", "s", iconPackPackage)
        putEntry(arr, "allPageIconPackPackage", "s", allPageIconPackPackage)
        putEntry(arr, "dockIconPackPackage", "s", dockIconPackPackage)
        putEntry(arr, "iconFallbackShape", "i", iconFallbackShape)
        putEntry(arr, "iconGlobalShape", "i", iconGlobalShape)
        putEntry(arr, "statusBarVisible", "b", statusBarVisible)
        putEntry(arr, "statusBarShowClock", "b", statusBarShowClock)
        putEntry(arr, "statusBarShowBattery", "b", statusBarShowBattery)
        putEntry(arr, "statusBarShowNetwork", "b", statusBarShowNetwork)
        putEntry(arr, "statusBarShowBluetooth", "b", statusBarShowBluetooth)
        putEntry(arr, "statusBarShowAlarm", "b", statusBarShowAlarm)
        putEntry(arr, "statusBarShowDND", "b", statusBarShowDND)
        putEntry(arr, "systemStatusBarVisible", "b", systemStatusBarVisible)
        putEntry(arr, "systemStatusBarAlpha", "i", systemStatusBarAlpha)
        putEntry(arr, "navigationBarVisible", "b", navigationBarVisible)
        putEntry(arr, "actionBarAlpha", "i", actionBarAlpha)
        putEntry(arr, "actionBarCenterAction", "i", actionBarCenterAction)
        putEntry(arr, "actionBarCenterActionPackage", "s", actionBarCenterActionPackage)
        putEntry(arr, "actionBarCenterActionIntentUri", "s", actionBarCenterActionIntentUri)
        putEntry(arr, "actionBarCenterActionName", "s", actionBarCenterActionName)
        putEntry(arr, "actionBarCenterLongPressAction", "i", actionBarCenterLongPressAction)
        putEntry(arr, "actionBarCenterLongPressActionPackage", "s", actionBarCenterLongPressActionPackage)
        putEntry(arr, "actionBarCenterLongPressActionIntentUri", "s", actionBarCenterLongPressActionIntentUri)
        putEntry(arr, "actionBarCenterLongPressActionName", "s", actionBarCenterLongPressActionName)
        putEntry(arr, "notificationHubAlpha", "i", notificationHubAlpha)
        putEntry(arr, "notificationHubUseDefaultBackground", "b", notificationHubUseDefaultBackground)
        putEntry(arr, "notificationHubCustomBackgroundColor", "i", notificationHubCustomBackgroundColor)
        putEntry(arr, "searchOverlayAlpha", "i", searchOverlayAlpha)
        putEntry(arr, "searchOverlayUseDefaultBackground", "b", searchOverlayUseDefaultBackground)
        putEntry(arr, "searchOverlayCustomBackgroundColor", "i", searchOverlayCustomBackgroundColor)
        putEntry(arr, "soundProfileOverlayAlpha", "i", soundProfileOverlayAlpha)
        putEntry(arr, "soundProfileOverlayUseDefaultBackground", "b", soundProfileOverlayUseDefaultBackground)
        putEntry(arr, "soundProfileOverlayCustomBackgroundColor", "i", soundProfileOverlayCustomBackgroundColor)
        putEntry(arr, "soundProfileHighlightAlpha", "i", soundProfileHighlightAlpha)
        putEntry(arr, "soundProfileHighlightUseAccent", "b", soundProfileHighlightUseAccent)
        putEntry(arr, "soundProfileHighlightCustomColor", "i", soundProfileHighlightCustomColor)
        putEntry(arr, "notificationAppWhitelist", "set", getNotificationAppWhitelist())
        putEntry(arr, "useNotificationApplets", "b", useNotificationApplets)
        putEntry(arr, "notificationAppletsAutoHide", "b", notificationAppletsAutoHide)
        putEntry(arr, "notificationApplets", "s", prefs.getString("notificationApplets", null))
        putEntry(arr, "appletCustomIcons", "s", prefs.getString("appletCustomIcons", null))
        putEntry(arr, "appletCustomIconPacks", "s", prefs.getString("appletCustomIconPacks", null))
        putEntry(arr, "appletIconShape", "i", appletIconShape)
        putEntry(arr, "notificationAppletsSpacingDp", "i", notificationAppletsSpacingDp)
        putEntry(arr, "notificationAppletSizeIndex", "i", notificationAppletSizeIndex)
        putEntry(arr, "swipeMode", "i", swipeMode)
        putEntry(arr, "defaultTab", "i", defaultTab)
        putEntry(arr, "defaultTabPageId", "s", defaultTabPageId)
        putEntry(arr, "appSortMode", "i", appSortMode)
        putEntry(arr, "sortApplyPages", "set", getSortApplyPages())
        putEntry(arr, "doubleTapAction", "i", doubleTapAction)
        putEntry(arr, "searchOnType", "b", searchOnType)
        putEntry(arr, "searchEngineMode", "i", searchEngineMode)
        putEntry(arr, "searchEnginePackage", "s", searchEnginePackage)
        putEntry(arr, "searchEngineIntentUri", "s", searchEngineIntentUri)
        putEntry(arr, "searchEngineShortcutIntentUri", "s", searchEngineShortcutIntentUri)
        putEntry(arr, "searchEngineShortcutName", "s", searchEngineShortcutName)
        putEntry(arr, "searchEngineLaunchInjectIntentUri", "s", searchEngineLaunchInjectIntentUri)
        putEntry(arr, "searchEngineLaunchInjectName", "s", searchEngineLaunchInjectName)
        putEntry(arr, "searchEngineLaunchInjectDelayMs", "i", searchEngineLaunchInjectDelayMs)
        putEntry(arr, "searchEngineLaunchInjectWaitForFocus", "b", searchEngineLaunchInjectWaitForFocus)
        putEntry(arr, "searchEngineLaunchInjectUseRoot", "b", searchEngineLaunchInjectUseRoot)
        putEntry(arr, "searchEngineLaunchInjectAlternativeListener", "b", searchEngineLaunchInjectAlternativeListener)
        putEntry(arr, "searchEngineLaunchInjectAlternativeWindowMs", "i", searchEngineLaunchInjectAlternativeWindowMs)
        putEntry(arr, "dialerNumberLayout", "i", dialerNumberLayout)
        putEntry(arr, "searchContactsEnabled", "b", searchContactsEnabled)
        putEntry(arr, "searchContactsMode", "i", searchContactsMode)
        putEntry(arr, "searchContactsSource", "s", searchContactsSource)
        putEntry(arr, "contactIconDrawableName", "s", contactIconDrawableName)
        putEntry(arr, "contactIconPackPackage", "s", contactIconPackPackage)
        putEntry(arr, "searchCommandTrigger", "s", prefs.getString("searchCommandTrigger", null))
        putEntry(arr, "searchCommands", "s", prefs.getString("searchCommands", null))
        putEntry(arr, "commandIconDrawableName", "s", commandIconDrawableName)
        putEntry(arr, "commandIconPackPackage", "s", commandIconPackPackage)
        putEntry(arr, "keyShortcutsEnabled", "b", keyShortcutsEnabled)
        putEntry(arr, "keyCodeHome", "i", keyCodeHome)
        putEntry(arr, "keyCodeBack", "i", keyCodeBack)
        putEntry(arr, "keyCodeRecents", "i", keyCodeRecents)
        putEntry(arr, "customIcons", "s", prefs.getString("customIcons", null))
        putEntry(arr, "customLabels", "s", prefs.getString("customLabels", null))
        putEntry(arr, "customPages", "s", customPages)
        putEntry(arr, "pageOrder", "s", prefs.getString("pageOrder", null))
        putEntry(arr, "favoriteOrder", "s", prefs.getString("favoriteOrder", null))
        putEntry(arr, "hideAllPage", "b", hideAllPage)
        putEntry(arr, "hideFrequentPage", "b", hideFrequentPage)
        putEntry(arr, "hiddenApps", "set", getHiddenApps())
        putEntry(arr, "verticalScrollEnabled", "b", verticalScrollEnabled)
        putEntry(arr, "widgetData", "s", prefs.getString("widgetData", null))
        putEntry(arr, "widgetHeights", "s", prefs.getString("widgetHeights", null))
        // 2) Export all dynamic keys from prefs (pageApps_*, pageAppOrder_*, dockSwipeAction_*, iconPack_*, etc.) that aren't fixed
        for ((k, v) in prefs.all) {
            if (k in fixedExportKeys) continue
            val obj = JSONObject()
            obj.put("k", k)
            when (v) {
                is String -> { obj.put("t", "s"); obj.put("v", v) }
                is Int, is java.lang.Integer -> { obj.put("t", "i"); obj.put("v", (v as Number).toInt()) }
                is Long, is java.lang.Long -> { obj.put("t", "l"); obj.put("v", (v as Number).toLong()) }
                is Float, is Double, is java.lang.Float, is java.lang.Double -> { obj.put("t", "f"); obj.put("v", (v as Number).toDouble()) }
                is Boolean -> { obj.put("t", "b"); obj.put("v", v) }
                is Set<*> -> {
                    obj.put("t", "set")
                    obj.put("v", JSONArray(v.map { it.toString() }))
                }
                else -> continue
            }
            arr.put(obj)
        }
        return JSONObject().put("entries", arr).put("version", 1).toString()
    }

    /** Import settings from a JSON string (from exportToJson). Clears current prefs first. Returns true on success. */
    fun importFromJson(json: String): Boolean {
        return try {
            val root = JSONObject(json)
            val entries = root.getJSONArray("entries")
            val edit = prefs.edit()
            edit.clear()
            for (i in 0 until entries.length()) {
                val o = entries.getJSONObject(i)
                val k = o.getString("k")
                when (o.getString("t")) {
                    "s" -> edit.putString(k, o.getString("v"))
                    "i" -> edit.putInt(k, o.getInt("v"))
                    "l" -> edit.putLong(k, o.getLong("v"))
                    "f" -> edit.putFloat(k, o.getDouble("v").toFloat())
                    "b" -> edit.putBoolean(k, o.getBoolean("v"))
                    "set" -> {
                        val arr = o.getJSONArray("v")
                        val set = (0 until arr.length()).mapTo(mutableSetOf()) { arr.getString(it) }
                        edit.putStringSet(k, set)
                    }
                    else -> { }
                }
            }
            edit.apply()
            true
        } catch (_: Exception) {
            false
        }
    }

    companion object {
        const val SHAPE_CIRCLE = 0
        const val SHAPE_ROUNDED_SQUARE = 1
        const val SHAPE_SQUARE = 2
        const val SHAPE_SQUIRCLE = 3
    }
}
