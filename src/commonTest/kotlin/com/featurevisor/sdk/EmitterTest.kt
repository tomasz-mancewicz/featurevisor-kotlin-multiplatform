package com.featurevisor.sdk

import com.featurevisor.types.EventName
import com.featurevisor.types.EventName.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EmitterTest {

    private val systemUnderTest = Emitter()

    @Test
    fun `add listeners and confirm they are invoked`() {
        var datafileSetCalled = false
        var contextSetCalled = false
        var stickySetCalled = false

        systemUnderTest.addListener(DATAFILE_SET) { datafileSetCalled = true }
        systemUnderTest.addListener(CONTEXT_SET) { contextSetCalled = true }
        systemUnderTest.addListener(STICKY_SET) { stickySetCalled = true }

        // Emit each event with proper payload structure
        systemUnderTest.emit(DATAFILE_SET, mapOf("revision" to "test"))
        systemUnderTest.emit(CONTEXT_SET, mapOf("replaced" to false))
        systemUnderTest.emit(STICKY_SET, mapOf("replaced" to true))

        assertTrue(datafileSetCalled, "datafileSetCallback should be called")
        assertTrue(contextSetCalled, "contextSetCallback should be called")
        assertTrue(stickySetCalled, "stickySetCallback should be called")
    }

    @Test
    fun `removed listener is no longer invoked`() {
        var datafileSetCalled = false
        var contextSetCalled = false
        var stickySetCalled = false

        val unsubscribeDatafile = systemUnderTest.addListener(DATAFILE_SET) { datafileSetCalled = true }
        systemUnderTest.addListener(CONTEXT_SET) { contextSetCalled = true }
        systemUnderTest.addListener(STICKY_SET) { stickySetCalled = true }

        // Unsubscribe using returned function
        unsubscribeDatafile()

        // Emit all events
        systemUnderTest.emit(DATAFILE_SET, mapOf("revision" to "test"))
        systemUnderTest.emit(CONTEXT_SET, mapOf("replaced" to false))
        systemUnderTest.emit(STICKY_SET, mapOf("replaced" to true))

        assertFalse(datafileSetCalled, "datafileSetCallback should not be called after unsubscribe")
        assertTrue(contextSetCalled, "contextSetCallback should still be called")
        assertTrue(stickySetCalled, "stickySetCallback should still be called")
    }

    @Test
    fun `removeListener method works correctly`() {
        var datafileSetCalled = false
        var contextSetCalled = false

        val datafileListener: EventListener = { datafileSetCalled = true }
        val contextListener: EventListener = { contextSetCalled = true }

        systemUnderTest.addListener(DATAFILE_SET, datafileListener)
        systemUnderTest.addListener(CONTEXT_SET, contextListener)

        // Remove using direct method
        systemUnderTest.removeListener(DATAFILE_SET, datafileListener)

        systemUnderTest.emit(DATAFILE_SET, mapOf("revision" to "test"))
        systemUnderTest.emit(CONTEXT_SET, mapOf("replaced" to false))

        assertFalse(datafileSetCalled, "datafileSetCallback should not be called after removal")
        assertTrue(contextSetCalled, "contextSetCallback should still be called")
    }

    @Test
    fun `removeAllListeners works correctly`() {
        var datafileSetCalled = false
        var contextSetCalled = false
        var stickySetCalled = false

        systemUnderTest.addListener(DATAFILE_SET) { datafileSetCalled = true }
        systemUnderTest.addListener(CONTEXT_SET) { contextSetCalled = true }
        systemUnderTest.addListener(STICKY_SET) { stickySetCalled = true }

        systemUnderTest.removeAllListeners()

        // Emit all events
        systemUnderTest.emit(DATAFILE_SET, mapOf("revision" to "test"))
        systemUnderTest.emit(CONTEXT_SET, mapOf("replaced" to false))
        systemUnderTest.emit(STICKY_SET, mapOf("replaced" to true))

        assertFalse(datafileSetCalled, "datafileSetCallback should not be called after removeAllListeners")
        assertFalse(contextSetCalled, "contextSetCallback should not be called after removeAllListeners")
        assertFalse(stickySetCalled, "stickySetCallback should not be called after removeAllListeners")
    }

    @Test
    fun `removeAllListeners for specific event works correctly`() {
        var datafileSetCalled = false
        var contextSetCalled = false

        systemUnderTest.addListener(DATAFILE_SET) { datafileSetCalled = true }
        systemUnderTest.addListener(CONTEXT_SET) { contextSetCalled = true }

        // Remove all listeners for specific event
        systemUnderTest.removeAllListeners(DATAFILE_SET)

        systemUnderTest.emit(DATAFILE_SET, mapOf("revision" to "test"))
        systemUnderTest.emit(CONTEXT_SET, mapOf("replaced" to false))

        assertFalse(datafileSetCalled, "datafileSetCallback should not be called after removeAllListeners(DATAFILE_SET)")
        assertTrue(contextSetCalled, "contextSetCallback should still be called")
    }

    @Test
    fun `multiple listeners for same event work correctly`() {
        var firstCallbackCalled = false
        var secondCallbackCalled = false

        systemUnderTest.addListener(DATAFILE_SET) { firstCallbackCalled = true }
        systemUnderTest.addListener(DATAFILE_SET) { secondCallbackCalled = true }

        systemUnderTest.emit(DATAFILE_SET, mapOf("revision" to "test"))

        assertTrue(firstCallbackCalled, "First callback should be called")
        assertTrue(secondCallbackCalled, "Second callback should be called")
    }

    @Test
    fun `unsubscribe function prevents memory leaks`() {
        var firstCallbackCallCount = 0
        var secondCallbackCallCount = 0

        val unsubscribe1 = systemUnderTest.addListener(DATAFILE_SET) { firstCallbackCallCount++ }
        val unsubscribe2 = systemUnderTest.addListener(DATAFILE_SET) { secondCallbackCallCount++ }

        // First emit - both should be called
        systemUnderTest.emit(DATAFILE_SET, mapOf("revision" to "test"))

        assertEquals(1, firstCallbackCallCount, "First callback should be called once")
        assertEquals(1, secondCallbackCallCount, "Second callback should be called once")

        // Unsubscribe first listener
        unsubscribe1()

        // Second emit - only second should be called
        systemUnderTest.emit(DATAFILE_SET, mapOf("revision" to "test2"))

        assertEquals(1, firstCallbackCallCount, "First callback should still be called only once")
        assertEquals(2, secondCallbackCallCount, "Second callback should be called twice")

        // Unsubscribe second listener
        unsubscribe2()

        // Third emit - neither should be called
        systemUnderTest.emit(DATAFILE_SET, mapOf("revision" to "test3"))

        assertEquals(1, firstCallbackCallCount, "First callback should still be called only once")
        assertEquals(2, secondCallbackCallCount, "Second callback should still be called only twice")
    }

    @Test
    fun `payload structure is preserved correctly`() {
        var receivedPayload: Map<String, Any>? = null

        systemUnderTest.addListener(DATAFILE_SET) { payload ->
            receivedPayload = payload
        }

        val testPayload = mapOf(
            "revision" to "test-123",
            "previousRevision" to "test-122",
            "revisionChanged" to true,
            "features" to listOf("feature1", "feature2")
        )

        systemUnderTest.emit(DATAFILE_SET, testPayload)

        assertEquals(testPayload, receivedPayload, "Payload should be preserved correctly")
    }
}