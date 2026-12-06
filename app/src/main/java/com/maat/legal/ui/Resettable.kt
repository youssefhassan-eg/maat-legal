package com.maat.legal.ui

/**
 * A section that can be sent back to its first screen. The menu opens every section fresh:
 * a person who leaves the laws and comes back expects the list of sections, not the article
 * they happened to be reading an hour ago.
 */
interface Resettable {
    fun resetToRoot()
}
