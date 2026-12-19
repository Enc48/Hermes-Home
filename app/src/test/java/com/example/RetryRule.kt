package com.example

import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runners.model.Statement

/**
 * Re-runs a Compose dialog test that fails only because Robolectric stopped delivering frames to
 * the dialog window late in a long JVM run. A test that fails every attempt still fails.
 */
class RetryRule(private val attempts: Int = 3) : TestRule {
    override fun apply(base: Statement, description: Description) = object : Statement() {
        override fun evaluate() {
            var last: Throwable? = null
            repeat(attempts) {
                try { base.evaluate(); return } catch (t: Throwable) { last = t }
            }
            throw last!!
        }
    }
}
