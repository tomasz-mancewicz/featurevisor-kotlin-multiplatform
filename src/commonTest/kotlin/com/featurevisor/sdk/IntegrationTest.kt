package com.featurevisor.sdk

import com.featurevisor.types.*
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.test.assertFalse
import kotlin.test.assertNull

class IntegrationTest {

    @Test
    fun `complete feature flag evaluation flow works end-to-end`() {
        // Create a realistic datafile with all components
        val datafile = createTestDatafile()

        // Create instance with v2 events
        val instance = FeaturevisorInstance.createInstance(datafile = datafile)

        // Test context for a user who should be enabled
        val enabledUserContext = mapOf(
            "userId" to AttributeValue.StringValue("user-123"),
            "country" to AttributeValue.StringValue("US"),
            "age" to AttributeValue.IntValue(25),
            "browser" to AttributeValue.StringValue("chrome")
        )

        // Test context for a user who should be disabled
        val disabledUserContext = mapOf(
            "userId" to AttributeValue.StringValue("user-456"),
            "country" to AttributeValue.StringValue("CA"),
            "age" to AttributeValue.IntValue(17),
            "browser" to AttributeValue.StringValue("firefox")
        )

        // Test feature flag evaluation
        val enabledResult = instance.isEnabled("test_feature", enabledUserContext)
        val disabledResult = instance.isEnabled("test_feature", disabledUserContext)

        assertTrue(enabledResult, "Feature should be enabled for qualifying user")
        assertFalse(disabledResult, "Feature should be disabled for non-qualifying user")

        // Test variation evaluation
        val enabledVariation = instance.getVariation("test_feature", enabledUserContext)
        val disabledVariation = instance.getVariation("test_feature", disabledUserContext)

        enabledVariation shouldNotBe null
        assertNull(disabledVariation, "Disabled feature should return null variation")

        // Test variable evaluation
        val buttonColor = instance.getVariableString("test_feature", "button_color", enabledUserContext)
        val maxItems = instance.getVariableInteger("test_feature", "max_items", enabledUserContext)

        buttonColor shouldNotBe null
        maxItems shouldNotBe null

        instance.shutdown()
    }

    @Test
    fun `v2 events work correctly during evaluation lifecycle`() {
        var datafileSetEvents = 0
        var contextSetEvents = 0
        var stickySetEvents = 0

        val instance = FeaturevisorInstance.createInstance()

        // Subscribe to all v2 events
        val unsubscribeDatafile = instance.on(EventName.DATAFILE_SET) { payload ->
            datafileSetEvents++
            val revision = payload["revision"] as String
            val revisionChanged = payload["revisionChanged"] as Boolean
            assertTrue(revision.isNotEmpty(), "Revision should not be empty")
            assertTrue(revisionChanged, "Revision should have changed")
        }

        val unsubscribeContext = instance.on(EventName.CONTEXT_SET) { payload ->
            contextSetEvents++
            val replaced = payload["replaced"] as Boolean
            assertFalse(replaced, "Context should be appended, not replaced")
        }

        val unsubscribeSticky = instance.on(EventName.STICKY_SET) { payload ->
            stickySetEvents++
            val features = payload["features"] as List<*>
            assertTrue(features.isNotEmpty(), "Should have sticky features")
        }

        // Trigger events
        instance.setDatafile(createTestDatafile())
        instance.setContext(mapOf("userId" to AttributeValue.StringValue("test")))
        instance.setSticky(mapOf("test_feature" to OverrideFeature(enabled = true)))

        // Verify events were triggered
        datafileSetEvents shouldBe 1
        contextSetEvents shouldBe 1
        stickySetEvents shouldBe 1

        // Clean up
        unsubscribeDatafile()
        unsubscribeContext()
        unsubscribeSticky()
        instance.shutdown()
    }

    @Test
    fun `segment evaluation works correctly`() {
        val datafile = createTestDatafile()
        val instance = FeaturevisorInstance.createInstance(datafile = datafile)

        // User who matches segment criteria
        val matchingContext = mapOf(
            "country" to AttributeValue.StringValue("US"),
            "age" to AttributeValue.IntValue(25)
        )

        // User who doesn't match segment criteria
        val nonMatchingContext = mapOf(
            "country" to AttributeValue.StringValue("CA"),
            "age" to AttributeValue.IntValue(17)
        )

        val matchingResult = instance.isEnabled("test_feature", matchingContext)
        val nonMatchingResult = instance.isEnabled("test_feature", nonMatchingContext)

        assertTrue(matchingResult, "Should be enabled for matching segment")
        assertFalse(nonMatchingResult, "Should be disabled for non-matching segment")

        instance.shutdown()
    }

    @Test
    fun `variable overrides work correctly`() {
        val datafile = createTestDatafile()
        val instance = FeaturevisorInstance.createInstance(datafile = datafile)

        val overrideContext = mapOf(
            "userId" to AttributeValue.StringValue("premium-user"),
            "country" to AttributeValue.StringValue("US"),
            "age" to AttributeValue.IntValue(25),
            "subscription" to AttributeValue.StringValue("premium")
        )

        val defaultContext = mapOf(
            "userId" to AttributeValue.StringValue("regular-user"),
            "country" to AttributeValue.StringValue("US"),
            "age" to AttributeValue.IntValue(25),
            "subscription" to AttributeValue.StringValue("basic")
        )

        val overrideValue = instance.getVariableString("test_feature", "button_color", overrideContext)
        val defaultValue = instance.getVariableString("test_feature", "button_color", defaultContext)

        overrideValue shouldBe "premium-gold"
        defaultValue shouldBe "green"

        instance.shutdown()
    }

    @Test
    fun `sticky features override normal evaluation`() {
        val datafile = createTestDatafile()
        val instance = FeaturevisorInstance.createInstance(datafile = datafile)

        val context = mapOf(
            "userId" to AttributeValue.StringValue("test-user"),
            "country" to AttributeValue.StringValue("CA"), // Would normally be disabled
            "age" to AttributeValue.IntValue(17)
        )

        // Without sticky features - should be disabled
        val normalResult = instance.isEnabled("test_feature", context)
        assertFalse(normalResult, "Should be disabled without sticky features")

        // Set sticky features to force enable
        instance.setSticky(mapOf(
            "test_feature" to OverrideFeature(
                enabled = true,
                variation = "treatment",
                variables = mapOf(
                    "button_color" to VariableValue.StringValue("sticky-red"),
                    "max_items" to VariableValue.IntValue(999)
                )
            )
        ))

        // With sticky features - should be enabled
        val stickyResult = instance.isEnabled("test_feature", context)
        val stickyVariation = instance.getVariation("test_feature", context)
        val stickyButtonColor = instance.getVariableString("test_feature", "button_color", context)
        val stickyMaxItems = instance.getVariableInteger("test_feature", "max_items", context)

        assertTrue(stickyResult, "Should be enabled with sticky features")
        stickyVariation shouldBe "treatment"
        stickyButtonColor shouldBe "sticky-red"
        stickyMaxItems shouldBe 999

        instance.shutdown()
    }

    @Test
    fun `datafile updates work correctly`() {
        val instance = FeaturevisorInstance.createInstance()

        var eventCount = 0
        val unsubscribe = instance.on(EventName.DATAFILE_SET) { eventCount++ }

        // Initial state
        instance.getRevision() shouldBe "empty"

        // First update
        instance.setDatafile(createTestDatafile())
        instance.getRevision() shouldBe "test-revision-1"
        eventCount shouldBe 1

        // Second update with different revision
        val updatedDatafile = createTestDatafile().copy(revision = "test-revision-2")
        instance.setDatafile(updatedDatafile)
        instance.getRevision() shouldBe "test-revision-2"
        eventCount shouldBe 2

        unsubscribe()
        instance.shutdown()
    }

    @Test
    fun `evaluation with missing features returns correct defaults`() {
        val datafile = createTestDatafile()
        val instance = FeaturevisorInstance.createInstance(datafile = datafile)

        val context = mapOf("userId" to AttributeValue.StringValue("test"))

        // Test non-existent feature
        val missingFeatureFlag = instance.isEnabled("non_existent_feature", context)
        val missingFeatureVariation = instance.getVariation("non_existent_feature", context)
        val missingFeatureVariable = instance.getVariable("non_existent_feature", "some_var", context)

        assertFalse(missingFeatureFlag, "Missing feature should default to false")
        assertNull(missingFeatureVariation, "Missing feature variation should be null")
        assertNull(missingFeatureVariable, "Missing feature variable should be null")

        // Test non-existent variable on existing feature
        val missingVariable = instance.getVariable("test_feature", "non_existent_variable", context)
        assertNull(missingVariable, "Missing variable should be null")

        instance.shutdown()
    }

    private fun createTestDatafile(): DatafileContent {
        return DatafileContent(
            schemaVersion = "2",
            revision = "test-revision-1",
            attributes = listOf(
                Attribute(key = "userId", type = "string", capture = true),
                Attribute(key = "country", type = "string", capture = true),
                Attribute(key = "age", type = "integer", capture = false),
                Attribute(key = "browser", type = "string", capture = false),
                Attribute(key = "subscription", type = "string", capture = true)
            ),
            segments = listOf(
                Segment(
                    key = "us_adults",
                    conditions = Condition.And(listOf(
                        Condition.Plain(
                            attributeKey = "country",
                            operator = Operator.EQUALS,
                            value = ConditionValue.StringValue("US")
                        ),
                        Condition.Plain(
                            attributeKey = "age",
                            operator = Operator.GREATER_THAN_OR_EQUALS,
                            value = ConditionValue.IntValue(18)
                        )
                    ))
                ),
                Segment(
                    key = "premium_users",
                    conditions = Condition.Plain(
                        attributeKey = "subscription",
                        operator = Operator.EQUALS,
                        value = ConditionValue.StringValue("premium")
                    )
                )
            ),
            features = listOf(
                Feature(
                    key = "test_feature",
                    deprecated = false,
                    variablesSchema = listOf(
                        VariableSchema(
                            key = "button_color",
                            type = VariableType.STRING,
                            defaultValue = VariableValue.StringValue("blue")
                        ),
                        VariableSchema(
                            key = "max_items",
                            type = VariableType.INTEGER,
                            defaultValue = VariableValue.IntValue(10)
                        )
                    ),
                    variations = listOf(
                        Variation(
                            value = "control",
                            weight = 50.0,
                            variables = listOf(
                                Variable(
                                    key = "button_color",
                                    value = VariableValue.StringValue("blue"),
                                    overrides = listOf(
                                        VariableOverride(
                                            value = VariableValue.StringValue("premium-gold"),
                                            conditions = Condition.Plain(
                                                attributeKey = "subscription",
                                                operator = Operator.EQUALS,
                                                value = ConditionValue.StringValue("premium")
                                            )
                                        )
                                    )
                                ),
                                Variable(
                                    key = "max_items",
                                    value = VariableValue.IntValue(10)
                                )
                            )
                        ),
                        Variation(
                            value = "treatment",
                            weight = 50.0,
                            variables = listOf(
                                Variable(
                                    key = "button_color",
                                    value = VariableValue.StringValue("green"),
                                    overrides = listOf(
                                        VariableOverride(
                                            value = VariableValue.StringValue("premium-gold"),
                                            segments = GroupSegment.Plain("premium_users")
                                        )
                                    )
                                ),
                                Variable(
                                    key = "max_items",
                                    value = VariableValue.IntValue(20)
                                )
                            )
                        )
                    ),
                    bucketBy = BucketBy.Single("userId"),
                    required = null,
                    traffic = listOf(
                        Traffic(
                            key = "us_adults_traffic",
                            segments = GroupSegment.Plain("us_adults"),
                            percentage = 100000, // 100% in the 0-100000 scale
                            allocation = listOf(
                                Allocation(
                                    variation = "control",
                                    range = listOf(0, 50000)
                                ),
                                Allocation(
                                    variation = "treatment",
                                    range = listOf(50000, 100000)
                                )
                            )
                        )
                    ),
                    force = null,
                    ranges = null
                )
            )
        )
    }
}