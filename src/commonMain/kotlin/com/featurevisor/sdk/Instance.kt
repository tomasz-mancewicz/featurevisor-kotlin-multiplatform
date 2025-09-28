package com.featurevisor.sdk

import com.featurevisor.types.*
import com.featurevisor.types.EventName.*
import kotlinx.serialization.json.Json

typealias ConfigureBucketKey = (Feature, Context, BucketKey) -> BucketKey
typealias ConfigureBucketValue = (Feature, Context, BucketValue) -> BucketValue
typealias InterceptContext = (Context) -> Context

var emptyDatafile = DatafileContent(
    schemaVersion =  "1",
    revision = "unknown",
    attributes = emptyList(),
    segments = emptyList(),
    features = emptyList(),
)

class FeaturevisorInstance private constructor(
    datafile: DatafileContent?,
    options: InstanceOptions,
) {
    companion object {
        fun createInstance(
            datafile: DatafileContent? = null,
            options: InstanceOptions = InstanceOptions()
        ): FeaturevisorInstance {
            return FeaturevisorInstance(datafile, options)
        }

        var companionLogger: Logger? = null
    }

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    // Simple event emitter for refresh notifications
    internal val emitter: Emitter = Emitter()

    // Configuration
    internal val logger = options.logger?.also { companionLogger = it }
    internal val initialFeatures = options.initialFeatures
    internal val interceptContext = options.interceptContext
    internal var stickyFeatures = options.stickyFeatures
    internal var bucketKeySeparator = options.bucketKeySeparator
    internal var configureBucketKey = options.configureBucketKey
    internal var configureBucketValue = options.configureBucketValue

    // The main datafile reader
    internal var datafileReader: DatafileReader

    init {
        logger?.debug("Creating FeaturevisorInstance")

        // Initialize with provided datafile or empty one
        val initialDatafile = datafile ?: createEmptyDatafile()
        datafileReader = DatafileReader(initialDatafile)

        logger?.debug("FeaturevisorInstance created with ${initialDatafile.features.size} features")
    }

    /**
     * Update the datafile and notify listeners
     */
    fun setDatafile(datafileContent: DatafileContent) {
        val oldRevision = datafileReader.getRevision()
        datafileReader = DatafileReader(datafileContent)

        val newRevision = datafileContent.revision
        val revisionChanged = oldRevision != newRevision

        // Get list of all feature keys
        val features = datafileContent.features.map { it.key }

        logger?.debug("Datafile updated", mapOf(
            "oldRevision" to oldRevision,
            "newRevision" to newRevision,
            "features" to features.size
        ))

        // Emit v2 datafile_set event with proper payload structure
        emitter.emit(DATAFILE_SET, mapOf(
            "revision" to newRevision,
            "previousRevision" to oldRevision,
            "revisionChanged" to revisionChanged,
            "features" to features
        ))
    }

    /**
     * Subscribe to events - New v2 API
     */
    fun on(event: EventName, listener: EventListener): Unsubscribe {
        return emitter.addListener(event, listener)
    }

    /**
     * Update datafile from JSON string
     */
    fun setDatafile(datafileJSON: String) {
        try {
            val datafileContent = json.decodeFromString<DatafileContent>(datafileJSON)
            setDatafile(datafileContent)
        } catch (e: Exception) {
            logger?.error("Could not parse datafile JSON", mapOf("error" to e))
            throw e
        }
    }

    fun setSticky(stickyFeatures: StickyFeatures, replace: Boolean = false) {
        // TODO: Implement sticky features logic with replace behavior
        this.stickyFeatures = if (replace) {
            stickyFeatures
        } else {
            this.stickyFeatures?.let { existing ->
                existing + stickyFeatures
            } ?: stickyFeatures
        }

        val affectedFeatures = stickyFeatures.keys.toList()

        // Emit v2 sticky_set event
        emitter.emit(STICKY_SET, mapOf(
            "replaced" to replace,
            "features" to affectedFeatures
        ))

        logger?.debug("Sticky features updated", mapOf(
            "replaced" to replace,
            "affectedFeatures" to affectedFeatures.size
        ))
    }

    fun setContext(context: Context, replace: Boolean = false) {
        // TODO: Implement context management logic

        // Emit v2 context_set event
        emitter.emit(CONTEXT_SET, mapOf(
            "replaced" to replace,
            "context" to context
        ))

        logger?.debug("Context updated", mapOf(
            "replaced" to replace,
            "contextKeys" to context.keys.toList()
        ))
    }

    // Configuration methods
    fun setLogLevel(level: Logger.LogLevel) {
        logger?.setLevel(level)
    }

    fun setStickyFeatures(stickyFeatures: StickyFeatures?) {
        this.stickyFeatures = stickyFeatures
    }

    // Simple getters
    fun getRevision(): String = datafileReader.getRevision()

    // Clean shutdown
    fun shutdown() {
        emitter.removeAllListeners()
        logger?.debug("FeaturevisorInstance shut down")
    }

    private fun createEmptyDatafile() = DatafileContent(
        schemaVersion = "1",
        revision = "empty",
        attributes = emptyList(),
        segments = emptyList(),
        features = emptyList(),
    )
}