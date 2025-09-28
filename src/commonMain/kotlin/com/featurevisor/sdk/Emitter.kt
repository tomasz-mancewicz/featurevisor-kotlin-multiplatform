package com.featurevisor.sdk

import com.featurevisor.types.EventName

typealias EventListener = (Map<String, Any>) -> Unit
typealias Unsubscribe = () -> Unit

class Emitter {

    private val listeners = mutableMapOf<EventName, MutableList<EventListener>>()

    fun addListener(event: EventName, listener: EventListener): Unsubscribe {
        if (!listeners.containsKey(event)) {
            listeners[event] = mutableListOf()
        }
        listeners[event]?.add(listener)

        return {
            listeners[event]?.remove(listener)
            if (listeners[event]?.isEmpty() == true) {
                listeners.remove(event)
            }
        }
    }

    fun removeListener(event: EventName, listener: EventListener) {
        listeners[event]?.remove(listener)
        if (listeners[event]?.isEmpty() == true) {
            listeners.remove(event)
        }
    }

    fun removeAllListeners() {
        listeners.clear()
    }

    fun removeAllListeners(event: EventName) {
        listeners.remove(event)
    }

    fun emit(event: EventName, payload: Map<String, Any>) {
        listeners[event]?.forEach { listener ->
            listener(payload)
        }
    }
}