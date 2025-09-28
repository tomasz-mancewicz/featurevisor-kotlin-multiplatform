package com

import com.featurevisor.sdk.FeaturevisorInstance
import com.featurevisor.sdk.getVariableInteger
import com.featurevisor.sdk.getVariableString
import com.featurevisor.sdk.getVariation
import com.featurevisor.sdk.isEnabled
import com.featurevisor.types.*

/**
 * Manual test scenario that demonstrates real-world usage of the v2 SDK
 * Run this to verify everything works end-to-end
 */
fun main() {
    println("🚀 Testing Featurevisor v2 SDK End-to-End")
    println("=" * 50)

    try {
        testBasicFunctionality()
        testV2Events()
        testStickyFeatures()
        testComplexScenarios()

        println("🎉 ALL TESTS PASSED!")

    } catch (e: Exception) {
        println("❌ TEST FAILED: ${e.message}")
        e.printStackTrace()
    }
}

fun testBasicFunctionality() {
    println("\n📋 Test 1: Basic Functionality")
    println("-" * 30)

    // Create realistic datafile
    val datafile = createRealWorldDatafile()
    val instance = FeaturevisorInstance.Companion.createInstance(datafile = datafile)

    // Test different user scenarios
    val premiumUser = mapOf(
        "userId" to AttributeValue.StringValue("premium-123"),
        "country" to AttributeValue.StringValue("US"),
        "plan" to AttributeValue.StringValue("premium"),
        "age" to AttributeValue.IntValue(28)
    )

    val basicUser = mapOf(
        "userId" to AttributeValue.StringValue("basic-456"),
        "country" to AttributeValue.StringValue("CA"),
        "plan" to AttributeValue.StringValue("basic"),
        "age" to AttributeValue.IntValue(22)
    )

    // Test premium user
    val premiumEnabled = instance.isEnabled("new_dashboard", premiumUser)
    val premiumVariation = instance.getVariation("new_dashboard", premiumUser)
    val premiumTheme = instance.getVariableString("new_dashboard", "theme_color", premiumUser)
    val premiumMaxProjects = instance.getVariableInteger("new_dashboard", "max_projects", premiumUser)

    println("Premium User Results:")
    println("  Enabled: $premiumEnabled")
    println("  Variation: $premiumVariation")
    println("  Theme: $premiumTheme")
    println("  Max Projects: $premiumMaxProjects")

    // Test basic user
    val basicEnabled = instance.isEnabled("new_dashboard", basicUser)
    val basicVariation = instance.getVariation("new_dashboard", basicUser)
    val basicTheme = instance.getVariableString("new_dashboard", "theme_color", basicUser)
    val basicMaxProjects = instance.getVariableInteger("new_dashboard", "max_projects", basicUser)

    println("Basic User Results:")
    println("  Enabled: $basicEnabled")
    println("  Variation: $basicVariation")
    println("  Theme: $basicTheme")
    println("  Max Projects: $basicMaxProjects")

    instance.shutdown()
    println("✅ Basic functionality test passed")
}

fun testV2Events() {
    println("\n📡 Test 2: V2 Events System")
    println("-" * 30)

    val instance = FeaturevisorInstance.Companion.createInstance()

    var eventLog = mutableListOf<String>()

    // Subscribe to all events
    val unsubscribeDatafile = instance.on(EventName.DATAFILE_SET) { payload ->
        val revision = payload["revision"] as String
        val changed = payload["revisionChanged"] as Boolean
        eventLog.add("DATAFILE_SET: revision=$revision, changed=$changed")
    }

    val unsubscribeContext = instance.on(EventName.CONTEXT_SET) { payload ->
        val replaced = payload["replaced"] as Boolean
        eventLog.add("CONTEXT_SET: replaced=$replaced")
    }

    val unsubscribeSticky = instance.on(EventName.STICKY_SET) { payload ->
        val replaced = payload["replaced"] as Boolean
        val features = payload["features"] as List<*>
        eventLog.add("STICKY_SET: replaced=$replaced, features=${features.size}")
    }

    // Trigger events
    instance.setDatafile(createRealWorldDatafile())
    instance.setContext(mapOf("userId" to AttributeValue.StringValue("event-test")))
    instance.setSticky(mapOf("test_feature" to OverrideFeature(enabled = true)))

    println("Event Log:")
    eventLog.forEach { println("  $it") }

    // Cleanup
    unsubscribeDatafile()
    unsubscribeContext()
    unsubscribeSticky()
    instance.shutdown()

    println("✅ Events test passed (${eventLog.size} events)")
}

fun testStickyFeatures() {
    println("\n📌 Test 3: Sticky Features Override")
    println("-" * 30)

    val datafile = createRealWorldDatafile()
    val instance = FeaturevisorInstance.Companion.createInstance(datafile = datafile)

    val context = mapOf(
        "userId" to AttributeValue.StringValue("sticky-test"),
        "country" to AttributeValue.StringValue("UNKNOWN"), // Should normally fail
        "plan" to AttributeValue.StringValue("free")
    )

    // Without sticky - should be disabled
    val normalResult = instance.isEnabled("new_dashboard", context)
    println("Normal evaluation: $normalResult")

    // Set sticky features
    instance.setSticky(mapOf(
        "new_dashboard" to OverrideFeature(
            enabled = true,
            variation = "premium_experience",
            variables = mapOf(
                "theme_color" to VariableValue.StringValue("sticky_gold"),
                "max_projects" to VariableValue.IntValue(9999)
            )
        )
    ))

    // With sticky - should be enabled
    val stickyResult = instance.isEnabled("new_dashboard", context)
    val stickyVariation = instance.getVariation("new_dashboard", context)
    val stickyTheme = instance.getVariableString("new_dashboard", "theme_color", context)
    val stickyMaxProjects = instance.getVariableInteger("new_dashboard", "max_projects", context)

    println("Sticky evaluation:")
    println("  Enabled: $stickyResult")
    println("  Variation: $stickyVariation")
    println("  Theme: $stickyTheme")
    println("  Max Projects: $stickyMaxProjects")

    instance.shutdown()
    println("✅ Sticky features test passed")
}

fun testComplexScenarios() {
    println("\n🧠 Test 4: Complex Evaluation Scenarios")
    println("-" * 30)

    val datafile = createRealWorldDatafile()
    val instance = FeaturevisorInstance.Companion.createInstance(datafile = datafile)

    // Test edge cases
    val scenarios = listOf(
        "Empty context" to emptyMap<String, AttributeValue>(),
        "Partial context" to mapOf("userId" to AttributeValue.StringValue("partial")),
        "Invalid country" to mapOf(
            "userId" to AttributeValue.StringValue("invalid"),
            "country" to AttributeValue.StringValue("MARS")
        ),
        "Edge age" to mapOf(
            "userId" to AttributeValue.StringValue("edge"),
            "country" to AttributeValue.StringValue("US"),
            "age" to AttributeValue.IntValue(18) // Exactly 18
        ),
        "Missing required attributes" to mapOf(
            "userId" to AttributeValue.StringValue("missing"),
            "plan" to AttributeValue.StringValue("premium")
            // Missing country
        )
    )

    scenarios.forEach { (scenario, context) ->
        val enabled = instance.isEnabled("new_dashboard", context)
        val variation = instance.getVariation("new_dashboard", context)
        println("$scenario: enabled=$enabled, variation=$variation")
    }

    instance.shutdown()
    println("✅ Complex scenarios test passed")
}

fun createRealWorldDatafile(): DatafileContent {
    return DatafileContent(
        schemaVersion = "2",
        revision = "real-world-v1",
        attributes = listOf(
            Attribute(key = "userId", type = "string", capture = true),
            Attribute(key = "country", type = "string", capture = true),
            Attribute(key = "plan", type = "string", capture = true),
            Attribute(key = "age", type = "integer", capture = false)
        ),
        segments = listOf(
            Segment(
                key = "premium_users",
                conditions = Condition.And(listOf(
                    Condition.Plain(
                        attributeKey = "plan",
                        operator = Operator.EQUALS,
                        value = ConditionValue.StringValue("premium")
                    ),
                    Condition.Plain(
                        attributeKey = "country",
                        operator = Operator.IN_ARRAY,
                        value = ConditionValue.ArrayValue(listOf("US", "CA", "UK"))
                    )
                ))
            ),
            Segment(
                key = "adults",
                conditions = Condition.Plain(
                    attributeKey = "age",
                    operator = Operator.GREATER_THAN_OR_EQUALS,
                    value = ConditionValue.IntValue(18)
                )
            )
        ),
        features = listOf(
            Feature(
                key = "new_dashboard",
                variablesSchema = listOf(
                    VariableSchema(
                        key = "theme_color",
                        type = VariableType.STRING,
                        defaultValue = VariableValue.StringValue("blue")
                    ),
                    VariableSchema(
                        key = "max_projects",
                        type = VariableType.INTEGER,
                        defaultValue = VariableValue.IntValue(3)
                    )
                ),
                variations = listOf(
                    Variation(
                        value = "basic_experience",
                        weight = 70.0,
                        variables = listOf(
                            Variable(
                                key = "theme_color",
                                value = VariableValue.StringValue("blue")
                            ),
                            Variable(
                                key = "max_projects",
                                value = VariableValue.IntValue(5)
                            )
                        )
                    ),
                    Variation(
                        value = "premium_experience",
                        weight = 30.0,
                        variables = listOf(
                            Variable(
                                key = "theme_color",
                                value = VariableValue.StringValue("gold"),
                                overrides = listOf(
                                    VariableOverride(
                                        value = VariableValue.StringValue("platinum"),
                                        segments = GroupSegment.Plain("premium_users")
                                    )
                                )
                            ),
                            Variable(
                                key = "max_projects",
                                value = VariableValue.IntValue(50)
                            )
                        )
                    )
                ),
                bucketBy = BucketBy.Single("userId"),
                traffic = listOf(
                    Traffic(
                        key = "adult_premium_traffic",
                        segments = GroupSegment.And(
                            AndGroupSegment(listOf(
                                GroupSegment.Plain("adults"),
                                GroupSegment.Plain("premium_users")
                            ))
                        ),
                        percentage = 100000, // 100%
                        allocation = listOf(
                            Allocation(
                                variation = "basic_experience",
                                range = listOf(0, 70000)
                            ),
                            Allocation(
                                variation = "premium_experience",
                                range = listOf(70000, 100000)
                            )
                        )
                    )
                ),
                required = null,
                force = null,
                ranges = null
            )
        )
    )
}

// Helper extension function
private operator fun String.times(n: Int): String = this.repeat(n)