package com.featurevisor.sdk

import com.featurevisor.types.AttributeValue
import com.featurevisor.types.DatafileContent
import com.featurevisor.types.EventName
import com.featurevisor.types.OverrideFeature
import io.kotest.matchers.shouldBe
import kotlin.test.Test
import kotlin.test.assertTrue

class EventsTest {

    @Test
    fun `all v2 events work correctly together`() {
        // Create instance
        val instance = FeaturevisorInstance.createInstance()

        var datafileSetCalled = false
        var contextSetCalled = false
        var stickySetCalled = false

        // Subscribe to datafile_set event
        val unsubscribeDatafile = instance.on(EventName.DATAFILE_SET) { payload ->
            datafileSetCalled = true
            println("Datafile set event received:")
            println("  Revision: ${payload["revision"]}")
            println("  Previous: ${payload["previousRevision"]}")
            println("  Changed: ${payload["revisionChanged"]}")
            println("  Features: ${(payload["features"] as List<*>).size}")
        }

        // Subscribe to context_set event
        val unsubscribeContext = instance.on(EventName.CONTEXT_SET) { payload ->
            contextSetCalled = true
            println("Context set event received:")
            println("  Replaced: ${payload["replaced"]}")
            println("  Context keys: ${(payload["context"] as Map<*, *>).keys}")
        }

        // Subscribe to sticky_set event
        val unsubscribeSticky = instance.on(EventName.STICKY_SET) { payload ->
            stickySetCalled = true
            println("Sticky set event received:")
            println("  Replaced: ${payload["replaced"]}")
            println("  Features: ${payload["features"]}")
        }

        // Test datafile_set event
        val testDatafile = DatafileContent(
            schemaVersion = "2",
            revision = "test-revision-123",
            attributes = emptyList(),
            segments = emptyList(),
            features = emptyList()
        )

        instance.setDatafile(testDatafile)

        // Test context_set event
        instance.setContext(mapOf(
            "userId" to AttributeValue.StringValue("test-user"),
            "country" to AttributeValue.StringValue("nl")
        ))

        // Test sticky_set event
        instance.setSticky(mapOf(
            "testFeature" to OverrideFeature(
                enabled = true,
                variation = "control"
            )
        ))

        // Verify all events were called
        assertTrue(datafileSetCalled, "datafile_set event was not triggered")
        assertTrue(contextSetCalled, "context_set event was not triggered")
        assertTrue(stickySetCalled, "sticky_set event was not triggered")

        // Test unsubscribe
        unsubscribeDatafile()
        unsubscribeContext()
        unsubscribeSticky()

        println("All v2 events working correctly!")

        // Clean shutdown
        instance.shutdown()
    }

    @Test
    fun `datafile_set event has correct payload structure`() {
        val instance = FeaturevisorInstance.createInstance()
        var receivedPayload: Map<String, Any>? = null

        val unsubscribe = instance.on(EventName.DATAFILE_SET) { payload ->
            receivedPayload = payload
        }

        val testDatafile = DatafileContent(
            schemaVersion = "2",
            revision = "new-revision",
            attributes = emptyList(),
            segments = emptyList(),
            features = emptyList()
        )

        instance.setDatafile(testDatafile)

        receivedPayload shouldBe mapOf(
            "revision" to "new-revision",
            "previousRevision" to "empty",
            "revisionChanged" to true,
            "features" to emptyList<String>()
        )

        unsubscribe()
        instance.shutdown()
    }

    @Test
    fun `context_set event has correct payload structure`() {
        val instance = FeaturevisorInstance.createInstance()
        var receivedPayload: Map<String, Any>? = null

        val unsubscribe = instance.on(EventName.CONTEXT_SET) { payload ->
            receivedPayload = payload
        }

        val testContext = mapOf(
            "userId" to AttributeValue.StringValue("test-123")
        )

        instance.setContext(testContext, replace = false)

        receivedPayload?.get("replaced") shouldBe false
        receivedPayload?.get("context") shouldBe testContext

        unsubscribe()
        instance.shutdown()
    }

    @Test
    fun `sticky_set event has correct payload structure`() {
        val instance = FeaturevisorInstance.createInstance()
        var receivedPayload: Map<String, Any>? = null

        val unsubscribe = instance.on(EventName.STICKY_SET) { payload ->
            receivedPayload = payload
        }

        val stickyFeatures = mapOf(
            "feature1" to OverrideFeature(enabled = true),
            "feature2" to OverrideFeature(enabled = false, variation = "control")
        )

        instance.setSticky(stickyFeatures, replace = true)

        receivedPayload?.get("replaced") shouldBe true
        receivedPayload?.get("features") shouldBe listOf("feature1", "feature2")

        unsubscribe()
        instance.shutdown()
    }

    @Test
    fun `multiple subscribers to same event work correctly`() {
        val instance = FeaturevisorInstance.createInstance()
        var firstCalled = false
        var secondCalled = false

        val unsubscribe1 = instance.on(EventName.DATAFILE_SET) { _ ->
            firstCalled = true
        }

        val unsubscribe2 = instance.on(EventName.DATAFILE_SET) { _ ->
            secondCalled = true
        }

        val testDatafile = DatafileContent(
            schemaVersion = "2",
            revision = "test",
            attributes = emptyList(),
            segments = emptyList(),
            features = emptyList()
        )

        instance.setDatafile(testDatafile)

        assertTrue(firstCalled, "First subscriber not called")
        assertTrue(secondCalled, "Second subscriber not called")

        unsubscribe1()
        unsubscribe2()
        instance.shutdown()
    }

    @Test
    fun `unsubscribe prevents further event notifications`() {
        val instance = FeaturevisorInstance.createInstance()
        var callCount = 0

        val unsubscribe = instance.on(EventName.DATAFILE_SET) { _ ->
            callCount++
        }

        // First datafile update
        instance.setDatafile(DatafileContent(
            schemaVersion = "2",
            revision = "1",
            attributes = emptyList(),
            segments = emptyList(),
            features = emptyList()
        ))

        callCount shouldBe 1

        // Unsubscribe
        unsubscribe()

        // Second datafile update (should not trigger callback)
        instance.setDatafile(DatafileContent(
            schemaVersion = "2",
            revision = "2",
            attributes = emptyList(),
            segments = emptyList(),
            features = emptyList()
        ))

        callCount shouldBe 1 // Should still be 1, not 2

        instance.shutdown()
    }
}