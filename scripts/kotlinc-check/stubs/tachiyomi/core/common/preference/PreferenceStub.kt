package tachiyomi.core.common.preference

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

/** Offline stub for check.sh: the Preference surface the upscaling app layer touches. Never compiled into the app. */
interface Preference<T> {
    fun key(): String = "stub"
    fun get(): T
    fun set(value: T)
    fun isSet(): Boolean
    fun delete()
    fun defaultValue(): T = error("the stub has no default value")
    fun changes(): kotlinx.coroutines.flow.Flow<T>
    fun stateIn(scope: CoroutineScope): StateFlow<T> = changes().stateIn(scope, SharingStarted.Eagerly, get())

    companion object {
        fun appStateKey(key: String): String = "__APP_STATE_$key"
        fun privateKey(key: String): String = "__PRIVATE_$key"
    }
}

/** Offline stub for check.sh. Never compiled into the app. */
interface PreferenceStore {
    fun getString(key: String, defaultValue: String = ""): Preference<String>
    fun getLong(key: String, defaultValue: Long = 0): Preference<Long>
    fun getInt(key: String, defaultValue: Int = 0): Preference<Int>
    fun getFloat(key: String, defaultValue: Float = 0f): Preference<Float>
    fun getBoolean(key: String, defaultValue: Boolean = false): Preference<Boolean>
    fun getStringSet(key: String, defaultValue: Set<String> = emptySet()): Preference<Set<String>>
}
