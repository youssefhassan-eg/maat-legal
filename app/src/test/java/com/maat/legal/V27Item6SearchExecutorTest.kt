package com.maat.legal

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/**
 * البند السادس من قائمة العيوب: الشاشة كانت بتعمل مشغّل خيوط خاص بيها بدل مشغّل التطبيق المشترك.
 * Item 6 of the defect list: the screen made its own thread pool instead of using the app's shared one.
 */
class V27Item6SearchExecutorTest {

    private fun source(path: String): String {
        val f = listOf(File(path), File("../$path")).firstOrNull { it.exists() } ?: error("missing $path")
        return f.readText()
    }

    @Test fun theSearchScreenHasNoThreadPoolOfItsOwn() {
        val src = source("app/src/main/java/com/maat/legal/ui/SearchFragment.kt")
        assertFalse("مفيش مشغّل خاص بالشاشة / no pool of the screen's own", src.contains("Executors.newSingleThreadExecutor"))
        assertFalse("ومفيش قفل لمشغّل / nothing shuts a pool down", src.contains("io.shutdown()"))
        assertTrue("وبتستخدم المشغّل المشترك / it uses the shared executor", src.contains("AppExecutors.diskIO"))
    }
}
