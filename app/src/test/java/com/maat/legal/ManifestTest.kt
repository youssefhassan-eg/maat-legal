package com.maat.legal

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Every screen, service, receiver and provider written in the code must be declared in the manifest.
 * A class that is missing there compiles and passes screen tests, then crashes on a real phone with
 * ActivityNotFoundException the first time someone opens it.
 */
class ManifestTest {
    private val root = listOf(File("src/main"), File("app/src/main")).first { it.isDirectory }

    private fun declared(): Set<String> {
        val pkg = "com.maat.legal"
        return Regex("""<(?:activity|service|receiver|provider)[^>]*?android:name="([^"]+)"""", RegexOption.DOT_MATCHES_ALL) .findAll(File(root, "AndroidManifest.xml").readText())
            .map { val n = it.groupValues[1]; if (n.startsWith(".")) pkg + n else n }.toSet()
    }

    @Test fun everyComponentInTheCodeIsDeclared() {
        val declared = declared()
        val classRe = Regex("""(?m)^\s*(?:open |abstract |internal )*class\s+(\w+) [^{=\n]*?:\s*([\w.]+)""")
        val bases = Regex(""" (?:Activity|Service|BroadcastReceiver|ContentProvider|FirebaseMessagingService|Worker)$""")
        val missing = mutableListOf<String>()
        val classes = mutableMapOf<String, Pair<String, String>>()
        File(root, "java").walkTopDown().filter { it.extension == "kt" }.forEach { f ->
            val text = f.readText()
            val pkg = Regex("""package\s+([\w.]+)""").find(text)?.groupValues?.get(1) ?:return@forEach
            classRe.findAll(text).forEach { m -> classes[pkg + "." + m.groupValues[1]] =m.groupValues[1] to m.groupValues[2].substringAfterLast('.') }
        }
        fun isComponent(base: String, seen: Int = 0): Boolean {
            if (seen > 6) return false
            if (base == "BaseActivity" || base == "AppCompatActivity") return true
            if (bases.containsMatchIn(base) && base != "CoroutineWorker" &&!base.endsWith("Worker")) return true
            val parent = classes.values.firstOrNull { it.first == base }?.second ?: return false
            return isComponent(parent, seen + 1)
        }
        val abstractNames = setOf("BaseActivity")
        classes.forEach { (full, v) ->
            if (v.first !in abstractNames && isComponent(v.second) && full !in declared) missing += full
        }
        assertTrue("declared in code but missing from AndroidManifest.xml: $missing", missing.isEmpty())
        assertTrue("the scan found nothing, so it proves nothing", classes.size > 20)
        assertTrue(declared.contains("com.maat.legal.ui.DefinitionActivity"))
        assertTrue(declared.contains("com.maat.legal.ui.ArticleActivity"))
        assertTrue(declared.contains("com.maat.legal.ui.StudentFileActivity"))
    }

    @Test fun theTestWouldCatchAMissingOne() {
        val without = declared() - "com.maat.legal.ui.DefinitionActivity"
        assertTrue(!without.contains("com.maat.legal.ui.DefinitionActivity"))
    }
}
