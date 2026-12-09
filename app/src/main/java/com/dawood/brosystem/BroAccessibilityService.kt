package com.dawood.brosystem
import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Path
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import org.json.JSONObject
class BroAccessibilityService : AccessibilityService() {
    companion object { var instance: BroAccessibilityService? = null }
    override fun onServiceConnected() { super.onServiceConnected(); instance = this }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}
    override fun onDestroy() { instance = null; super.onDestroy() }
    fun executeAction(cmd: JSONObject) {
        val action = cmd.optString("action", "none")
        val app = cmd.optString("app", "")
        val query = cmd.optString("query", "")
        val dir = cmd.optString("dir", "down")
        when (action) {
            "open_app" -> launchApp(app)
            "search_in_app" -> searchInApp(app, query)
            "tap_text" -> tapByText(query)
            "scroll" -> performScroll(dir)
            "back" -> performGlobalAction(GLOBAL_ACTION_BACK)
        }
    }
    private fun launchApp(appName: String) {
        val pm = packageManager
        val apps = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN, null).addCategory(Intent.CATEGORY_LAUNCHER), 0)
        val match = apps.firstOrNull { it.loadLabel(pm).toString().contains(appName, true) || it.activityInfo.packageName.contains(appName, true) }
        match?.let { pm.getLaunchIntentForPackage(it.activityInfo.packageName)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)?.let { i -> startActivity(i) } }
    }
    private fun searchInApp(appName: String, query: String) {
        if (appName.contains("youtube", true)) {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=" + Uri.encode(query))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        }
        launchApp(appName)
        Handler(Looper.getMainLooper()).postDelayed({
            val root = rootInActiveWindow ?: return@postDelayed
            val edits = findEdits(root)
            if (edits.isNotEmpty()) edits[0].performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, query) })
        }, 1800)
    }
    private fun tapByText(text: String) {
        val nodes = rootInActiveWindow?.findAccessibilityNodeInfosByText(text) ?: return
        for (node in nodes) {
            var t: AccessibilityNodeInfo? = node
            while (t != null && !t.isClickable) t = t.parent
            if (t != null) { t.performAction(AccessibilityNodeInfo.ACTION_CLICK); return }
        }
    }
    private fun performScroll(dir: String) {
        val dm = resources.displayMetrics
        val x = dm.widthPixels / 2f
        val y1 = if (dir == "up") dm.heightPixels * 0.3f else dm.heightPixels * 0.75f
        val y2 = if (dir == "up") dm.heightPixels * 0.75f else dm.heightPixels * 0.25f
        val path = Path().apply { moveTo(x, y1); lineTo(x, y2) }
        dispatchGesture(GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(path, 0, 280)).build(), null, null)
    }
    private fun findEdits(node: AccessibilityNodeInfo): List<AccessibilityNodeInfo> {
        val list = mutableListOf<AccessibilityNodeInfo>()
        if (node.isEditable) list.add(node)
        for (i in 0 until node.childCount) node.getChild(i)?.let { list.addAll(findEdits(it)) }
        return list
    }
}
