package com.obak.ai.device

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.io.ByteArrayOutputStream

/**
 * OBAK স্ক্রিন সেবা।
 * স্ক্রিনে থাকা অন্য অ্যাপের লেখা ও ছবি নেয়, স্ক্রল করে, এবং ঘড়ির বোতাম, সুইচ, সবুজ ✓ বা অবস্থান ধরে টোকা দেয়।
 */
class ObakScreenReader : AccessibilityService() {

    companion object {
        @Volatile
        private var instance: ObakScreenReader? = null

        /** শেষ টোকার অবস্থা। ব্যর্থ হলে কারণ জানায়। */
        @Volatile
        private var lastTap: String = ""

        /** শেষ যে অ্যাপ স্ক্রিনে এসেছিল (OBAK, সিস্টেম বার ও লঞ্চার বাদে)। */
        @Volatile
        private var lastAppPkg: String = ""

        /** শেষ ছবি তোলার ব্যর্থতার কারণ। */
        @Volatile
        var lastShotError: String = ""

        private const val MAX_CHARS = 1500
        private const val OWN_PACKAGE = "com.obak.ai"
        private const val SHOT_WIDTH = 720
        private const val SHOT_QUALITY = 70
        private val CLOCK_HINTS = listOf("clock", "alarm", "timer")
        private val SKIP_HINTS = listOf("systemui", "launcher", "miui.home", "inputmethod")

        fun isConnected(): Boolean = instance != null

        /** শেষ টোকার অবস্থা। */
        fun lastTapNote(): String = lastTap

        fun resetTapNote() {
            lastTap = ""
        }

        /**
         * এখন স্ক্রিনে থাকা অ্যাপের লেখা। যেমন YouTube খোলা থাকলে YouTube-এর লেখা।
         * OBAK নিজের স্ক্রিন পড়ে না।
         */
        fun readCurrentScreen(): String {
            val svc = instance
                ?: return "স্ক্রিন পড়ার অনুমতি চালু নেই। সেটিংস থেকে OBAK স্ক্রিন চালু করুন।"

            val root = targetAppRoot(svc)
                ?: return "এখন কোনো অ্যাপ স্ক্রিনে পাওয়া যাচ্ছে না। আগে অ্যাপটি খুলুন।"

            val out = StringBuilder()
            collectText(root, out, 0)
            val text = out.toString().trim()

            if (text.isEmpty()) return "স্ক্রিনে পড়ার মতো লেখা পাওয়া যায়নি।"
            return if (text.length > MAX_CHARS) text.substring(0, MAX_CHARS) else text
        }

        /**
         * পুরো স্ক্রিনের ছবি JPEG হিসেবে নেয়। অ্যান্ড্রয়েড ১১ বা তার উপরে কাজ করে।
         * ছবি তৈরি হলে onDone-এ JPEG বাইট যায়, না হলে null এবং কারণ lastShotError-এ থাকে।
         */
        fun captureJpeg(onDone: (ByteArray?) -> Unit) {
            lastShotError = ""

            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
                lastShotError = "এই পুরোনো ফোনে এই উপায়ে ছবি হয় না"
                onDone(null)
                return
            }

            val svc = instance
            if (svc == null) {
                lastShotError = "স্ক্রিন সেবা চালু নেই। সেটিংসে OBAK স্ক্রিন চালু করুন।"
                onDone(null)
                return
            }

            takeShot(svc, onDone)
        }

        /** ঘড়ির অ্যাপের স্ক্রিনে এই লেখাগুলোর কোনোটা আছে কিনা। */
        fun screenHas(words: List<String>): Boolean {
            val svc = instance ?: return false

            for (root in windowRoots(svc)) {
                if (CLOCK_HINTS.none { packageOf(root).contains(it) }) continue
                if (subtreeHasAnyWord(root, words, 0)) return true
            }
            return false
        }

        /** এখন কোন উইন্ডো দেখা যাচ্ছে, তার পাশে কী কী লেখা আছে। সমস্যা খোঁজার জন্য। */
        fun screenSummary(): String {
            val svc = instance ?: return "স্ক্রিন সেবা চালু নেই"
            val roots = windowRoots(svc)
            if (roots.isEmpty()) return "কোনো উইন্ডো দেখা যাচ্ছে না"

            val sb = StringBuilder()
            for (root in roots.take(3)) {
                val texts = mutableListOf<String>()
                collectTexts(root, texts, 0)
                sb.append(packageOf(root).ifEmpty { "অজানা" })
                sb.append(" [")
                sb.append(texts.take(6).joinToString(", "))
                sb.append("] ")
            }
            val s = sb.toString().trim()
            return if (s.length > 220) s.substring(0, 220) else s
        }

        /**
         * ফোনের ঘড়ি অ্যাপে (বা allowSystemUi হলে নোটিফিকেশন শেডে) এই লেখার বোতাম থাকলে সেটা চাপে।
         * সফলভাবে চাপলে true।
         */
        fun clickInClock(words: List<String>, allowSystemUi: Boolean): Boolean {
            val svc = instance ?: return false
            val wanted = words.map { it.trim().lowercase() }

            for (root in windowRoots(svc)) {
                val pkg = packageOf(root)
                val isClock = CLOCK_HINTS.any { pkg.contains(it) }
                val isShade = allowSystemUi && pkg.contains("systemui")
                if (!isClock && !isShade) continue

                val target = findButton(root, wanted) ?: continue
                if (target.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
            }
            return false
        }

        /**
         * লেখা ছাড়া আইকন চাপে। আইকন শুধু তখনই চাপে যখন স্ক্রিনে guardWords-এর কোনো লেখা থাকে।
         * top = true হলে উপরের অংশ, false হলে নিচের অংশ।
         * pickRight = true হলে ডানদিকের, false হলে বাঁদিকের আইকন।
         */
        fun clickIconIfScreenHas(guardWords: List<String>, top: Boolean, pickRight: Boolean): Boolean {
            val svc = instance ?: return false

            for (root in windowRoots(svc)) {
                if (CLOCK_HINTS.none { packageOf(root).contains(it) }) continue
                if (!subtreeHasAnyWord(root, guardWords, 0)) continue
                if (clickRegionIn(svc, root, top, pickRight)) return true
            }
            return false
        }

        /**
         * স্ক্রিনের নির্দিষ্ট অবস্থানে টোকা দেয়।
         * xFrac, yFrac হলো প্রস্থ ও উচ্চতার অনুপাত (০ থেকে ১)। টোকা পাঠানো গেলে true।
         */
        fun tapAt(xFrac: Float, yFrac: Float): Boolean {
            val svc = instance ?: return false
            val m = svc.resources.displayMetrics
            val x = m.widthPixels * xFrac
            val y = m.heightPixels * yFrac

            val path = Path().apply {
                moveTo(x, y)
                lineTo(x + 1f, y + 1f)
            }
            val stroke = GestureDescription.StrokeDescription(path, 0L, 120L)
            val gesture = GestureDescription.Builder().addStroke(stroke).build()

            val callback = object : AccessibilityService.GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    lastTap = "টোকা দেওয়া হয়েছে।"
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    lastTap = "টোকা বাতিল হয়েছে।"
                }
            }

            val sent = svc.dispatchGesture(gesture, callback, null)
            lastTap = if (sent) {
                ""
            } else {
                "স্ক্রিন সেবায় টোকা দেওয়ার অনুমতি নেই। সেটিংসে OBAK স্ক্রিন বন্ধ করে আবার চালু করুন।"
            }
            return sent
        }

        /**
         * স্ক্রিন নিচে (down = true) বা উপরে স্ক্রল করে।
         * আগে আঙুল দিয়ে টানার মতো সোয়াইপ দেয়, টিকটিকের মতো ভিডিও অ্যাপে এতেই পরের ভিডিও আসে।
         * সোয়াইপ না গেলে স্ক্রলযোগ্য অংশে নির্দেশ যায়।
         */
        fun scrollScreen(down: Boolean): String {
            val svc = instance
                ?: return "স্ক্রিন সেবা চালু নেই। সেটিংসে OBAK স্ক্রিন চালু করুন।"

            val root = targetAppRoot(svc)
                ?: return "স্ক্রল করার মতো অ্যাপ এখন স্ক্রিনে নেই।"

            val m = svc.resources.displayMetrics
            val x = m.widthPixels * 0.5f
            val fromY = m.heightPixels * (if (down) 0.78f else 0.28f)
            val toY = m.heightPixels * (if (down) 0.28f else 0.78f)

            val path = Path().apply {
                moveTo(x, fromY)
                lineTo(x, toY)
            }
            val stroke = GestureDescription.StrokeDescription(path, 0L, 250L)
            val gesture = GestureDescription.Builder().addStroke(stroke).build()

            if (svc.dispatchGesture(gesture, null, null)) {
                return if (down) "নিচে স্ক্রল করা হয়েছে।" else "উপরে স্ক্রল করা হয়েছে।"
            }

            val node = findScrollable(root, 0)
            if (node != null) {
                val action = if (down) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
                else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
                if (node.performAction(action)) {
                    return if (down) "নিচে স্ক্রল করা হয়েছে।" else "উপরে স্ক্রল করা হয়েছে।"
                }
            }

            return "স্ক্রল করা যায়নি। সেটিংসে OBAK স্ক্রিন বন্ধ করে আবার চালু করুন।"
        }

        /**
         * ঘড়ির অ্যালার্ম তালিকায় যে সুইচগুলো চালু আছে এবং পাশের লেখায় label আছে, সেগুলো বন্ধ করে।
         * বন্ধ করা অ্যালার্মের সংখ্যা ফেরত দেয়। সেবা চালু না থাকলে -1।
         */
        fun turnOffOwnAlarms(label: String): Int {
            val svc = instance ?: return -1

            var count = 0
            for (root in windowRoots(svc)) {
                if (CLOCK_HINTS.none { packageOf(root).contains(it) }) continue

                val toggles = mutableListOf<AccessibilityNodeInfo>()
                collectToggles(root, toggles, 0)

                for (sw in toggles) {
                    if (sw.isChecked && rowHasLabel(sw, label)) {
                        if (sw.performAction(AccessibilityNodeInfo.ACTION_CLICK)) count++
                    }
                }
            }
            return count
        }

        /** স্ক্রিনের ছবি তুলে JPEG বানায়। */
        @SuppressLint("NewApi")
        private fun takeShot(svc: ObakScreenReader, onDone: (ByteArray?) -> Unit) {
            svc.takeScreenshot(
                Display.DEFAULT_DISPLAY,
                svc.mainExecutor,
                object : AccessibilityService.TakeScreenshotCallback {
                    override fun onSuccess(result: AccessibilityService.ScreenshotResult) {
                        val hb = result.hardwareBuffer
                        try {
                            val hwBitmap = Bitmap.wrapHardwareBuffer(hb, result.colorSpace)
                            if (hwBitmap == null) {
                                lastShotError = "ছবির তথ্য পাওয়া যায়নি"
                                onDone(null)
                                return
                            }

                            val soft = hwBitmap.copy(Bitmap.Config.ARGB_8888, false)
                            hwBitmap.recycle()

                            if (soft == null) {
                                lastShotError = "ছবি প্রক্রিয়া করা যায়নি"
                                onDone(null)
                                return
                            }

                            val jpeg = toJpeg(soft)
                            soft.recycle()
                            onDone(jpeg)
                        } catch (e: Exception) {
                            lastShotError = "ছবি প্রক্রিয়া করতে সমস্যা: " + e.javaClass.simpleName
                            onDone(null)
                        } finally {
                            hb.close()
                        }
                    }

                    override fun onFailure(errorCode: Int) {
                        lastShotError = "ছবি নেওয়া যায়নি, কোড " + errorCode
                        onDone(null)
                    }
                }
            )
        }

        /** ছবি ছোট করে (প্রস্থ ৭২০) JPEG-এ বদলায়। */
        private fun toJpeg(src: Bitmap): ByteArray {
            val scaled = if (src.width > SHOT_WIDTH) {
                val h = src.height * SHOT_WIDTH / src.width
                Bitmap.createScaledBitmap(src, SHOT_WIDTH, h, true)
            } else {
                src
            }

            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, SHOT_QUALITY, out)

            if (scaled !== src) scaled.recycle()
            return out.toByteArray()
        }

        /**
         * এখন যে অ্যাপ সক্রিয় তার উইন্ডো। সক্রিয় উইন্ডো OBAK বা সিস্টেম হলে শেষ খোলা অন্য অ্যাপ নেয়।
         */
        private fun targetAppRoot(svc: ObakScreenReader): AccessibilityNodeInfo? {
            val active = svc.rootInActiveWindow
            if (active != null) {
                val pkg = packageOf(active)
                if (pkg.isNotEmpty() && pkg != OWN_PACKAGE && SKIP_HINTS.none { pkg.contains(it) }) {
                    return active
                }
            }

            val want = lastAppPkg
            if (want.isNotEmpty()) {
                for (root in windowRoots(svc)) {
                    if (packageOf(root) == want) return root
                }
            }
            return null
        }

        private fun packageOf(root: AccessibilityNodeInfo): String {
            return root.packageName?.toString()?.lowercase().orEmpty()
        }

        /** সব উইন্ডোর রুট। একই উইন্ডো দুবার না আসে সেজন্য উইন্ডোর তালিকাই আগে নেওয়া হয়। */
        private fun windowRoots(svc: ObakScreenReader): List<AccessibilityNodeInfo> {
            val list = mutableListOf<AccessibilityNodeInfo>()
            svc.windows?.forEach { w -> w.root?.let { list.add(it) } }
            if (list.isEmpty()) svc.rootInActiveWindow?.let { list.add(it) }
            return list
        }

        private fun findButton(node: AccessibilityNodeInfo, wanted: List<String>): AccessibilityNodeInfo? {
            val label = node.text?.toString()?.trim()?.lowercase().orEmpty()
            val desc = node.contentDescription?.toString()?.trim()?.lowercase().orEmpty()

            if (label in wanted || desc in wanted) {
                var cur: AccessibilityNodeInfo? = node
                var depth = 0
                while (cur != null && depth < 4) {
                    if (cur.isClickable) return cur
                    cur = cur.parent
                    depth++
                }
            }

            for (i in 0 until node.childCount) {
                val child = node.getChild(i) ?: continue
                val found = findButton(child, wanted)
                if (found != null) return found
            }
            return null
        }

        private fun findScrollable(node: AccessibilityNodeInfo, depth: Int): AccessibilityNodeInfo? {
            if (depth > 30) return null
            if (node.isScrollable) return node
            for (i in 0 until node.childCount) {
                val c = node.getChild(i) ?: continue
                val found = findScrollable(c, depth + 1)
                if (found != null) return found
            }
            return null
        }

        private fun clickRegionIn(
            svc: ObakScreenReader,
            root: AccessibilityNodeInfo,
            top: Boolean,
            pickRight: Boolean
        ): Boolean {
            val m = svc.resources.displayMetrics
            val w = m.widthPixels
            val h = m.heightPixels

            val cands = mutableListOf<AccessibilityNodeInfo>()
            collectIconCandidates(root, cands, 0)

            val region = cands.filter { n ->
                val r = Rect()
                n.getBoundsInScreen(r)
                if (top) {
                    r.centerY() < h / 4 && r.centerX() > w / 2
                } else {
                    r.centerY() > h * 2 / 3 && r.centerX() < w / 2
                }
            }

            val pick = if (pickRight) {
                region.maxByOrNull { centerX(it) }
            } else {
                region.minByOrNull { centerX(it) }
            }

            return pick?.performAction(AccessibilityNodeInfo.ACTION_CLICK) ?: false
        }

        private fun centerX(n: AccessibilityNodeInfo): Int {
            val r = Rect()
            n.getBoundsInScreen(r)
            return r.centerX()
        }

        /** চাপা যায় এমন, কিন্তু কোনো লেখা নেই এমন নোড। লেখাওয়ালা ট্যাব বাদ যায়। */
        private fun collectIconCandidates(node: AccessibilityNodeInfo, out: MutableList<AccessibilityNodeInfo>, depth: Int) {
            if (depth > 30) return
            if (node.isClickable && !hasAnyText(node, 0)) out.add(node)
            for (i in 0 until node.childCount) {
                val c = node.getChild(i) ?: continue
                collectIconCandidates(c, out, depth + 1)
            }
        }

        private fun hasAnyText(node: AccessibilityNodeInfo, depth: Int): Boolean {
            if (depth > 30) return false
            if (!node.text.isNullOrEmpty()) return true
            for (i in 0 until node.childCount) {
                val c = node.getChild(i) ?: continue
                if (hasAnyText(c, depth + 1)) return true
            }
            return false
        }

        private fun subtreeHasAnyWord(node: AccessibilityNodeInfo, words: List<String>, depth: Int): Boolean {
            if (depth > 30) return false
            val t = node.text?.toString().orEmpty()
            if (t.isNotEmpty() && words.any { t.contains(it, ignoreCase = true) }) return true
            for (i in 0 until node.childCount) {
                val c = node.getChild(i) ?: continue
                if (subtreeHasAnyWord(c, words, depth + 1)) return true
            }
            return false
        }

        private fun isToggle(node: AccessibilityNodeInfo): Boolean {
            val cls = node.className?.toString().orEmpty()
            return node.isCheckable ||
                    cls.contains("Switch") ||
                    cls.contains("ToggleButton") ||
                    cls.contains("CheckBox")
        }

        private fun collectToggles(node: AccessibilityNodeInfo, out: MutableList<AccessibilityNodeInfo>, depth: Int) {
            if (depth > 30) return
            if (isToggle(node)) out.add(node)
            for (i in 0 until node.childCount) {
                val c = node.getChild(i) ?: continue
                collectToggles(c, out, depth + 1)
            }
        }

        /**
         * সুইচের উপরের দিকের কন্টেইনারগুলোতে label আছে কিনা দেখে।
         * তালিকার বড় কন্টেইনারে একাধিক সুইচ থাকে, তাই সেখানে পৌঁছালে থেমে যায়।
         */
        private fun rowHasLabel(sw: AccessibilityNodeInfo, label: String): Boolean {
            var cur: AccessibilityNodeInfo? = sw.parent
            var depth = 0
            while (cur != null && depth < 6) {
                val toggles = mutableListOf<AccessibilityNodeInfo>()
                collectToggles(cur, toggles, 0)
                if (toggles.size > 1) return false
                if (subtreeHasText(cur, label, 0)) return true
                cur = cur.parent
                depth++
            }
            return false
        }

        private fun subtreeHasText(node: AccessibilityNodeInfo, label: String, depth: Int): Boolean {
            if (depth > 30) return false
            val t = node.text?.toString().orEmpty()
            if (t.contains(label, ignoreCase = true)) return true
            for (i in 0 until node.childCount) {
                val c = node.getChild(i) ?: continue
                if (subtreeHasText(c, label, depth + 1)) return true
            }
            return false
        }

        private fun collectTexts(node: AccessibilityNodeInfo, out: MutableList<String>, depth: Int) {
            if (depth > 20 || out.size > 40) return
            val t = node.text?.toString()?.trim()
            if (!t.isNullOrEmpty()) out.add(t)
            for (i in 0 until node.childCount) {
                val c = node.getChild(i) ?: continue
                collectTexts(c, out, depth + 1)
            }
        }

        private fun collectText(node: AccessibilityNodeInfo, out: StringBuilder, depth: Int) {
            if (depth > 30 || out.length > MAX_CHARS) return

            val t = node.text?.toString()?.trim()
            if (!t.isNullOrEmpty()) out.append(t).append('\n')

            for (i in 0 until node.childCount) {
                val c = node.getChild(i) ?: continue
                collectText(c, out, depth + 1)
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onUnbind(intent: Intent?): Boolean {
        instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }

    /** নতুন অ্যাপের স্ক্রিন এলে তার নাম মনে রাখে, যাতে পরে ওই অ্যাপের লেখা পড়া যায়। */
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val e = event ?: return
        if (e.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return

        val pkg = e.packageName?.toString()?.lowercase().orEmpty()
        if (pkg.isEmpty() || pkg == OWN_PACKAGE) return
        if (SKIP_HINTS.any { pkg.contains(it) }) return

        lastAppPkg = pkg
    }

    override fun onInterrupt() {
    }
}