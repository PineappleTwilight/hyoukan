package tachiyomi.domain.feature.service

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Execution
import org.junit.jupiter.api.parallel.ExecutionMode
import tachiyomi.core.common.preference.InMemoryPreferenceStore
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.domain.feature.model.AppFeature

@Execution(ExecutionMode.CONCURRENT)
class AppFeaturePreferencesTest {

    private val store = CachedPreferenceStore()
    private val preferences = AppFeaturePreferences(store)

    @Test
    fun `an adult feature is gated by the master switch and its own switch`() {
        val ehentai = preferences.available(AppFeature.EHENTAI)
        val gate = preferences.gate(AppFeature.EHENTAI)

        gate.get() shouldBe false

        preferences.adultContentAllowed().set(true)
        gate.get() shouldBe true

        ehentai.set(false)
        gate.get() shouldBe false

        ehentai.set(true)
        gate.get() shouldBe true
    }

    @Test
    fun `a gated switch keeps its stored value while the feature is off`() {
        val stored = store.getBoolean("pref_test_switch", true)
        val gated = preferences.gated(stored, AppFeature.MTL)

        gated.get() shouldBe true

        preferences.available(AppFeature.MTL).set(false)
        gated.get() shouldBe false

        // Writes still land in the reader's own switch, never in the gate.
        gated.set(false)
        stored.get() shouldBe false
        gated.set(true)
        stored.get() shouldBe true

        preferences.available(AppFeature.MTL).set(true)
        gated.get() shouldBe true
    }
}

/** InMemoryPreferenceStore recreates accessors; caching them gives repeated pref reads real state. */
private class CachedPreferenceStore : PreferenceStore {
    private val delegate = InMemoryPreferenceStore()
    private val cached = mutableMapOf<String, Preference<*>>()

    override fun getString(key: String, defaultValue: String): Preference<String> = cached(key) {
        delegate.getString(key, defaultValue)
    }

    override fun getLong(key: String, defaultValue: Long): Preference<Long> = cached(key) {
        delegate.getLong(key, defaultValue)
    }

    override fun getInt(key: String, defaultValue: Int): Preference<Int> = cached(key) {
        delegate.getInt(key, defaultValue)
    }

    override fun getFloat(key: String, defaultValue: Float): Preference<Float> = cached(key) {
        delegate.getFloat(key, defaultValue)
    }

    override fun getBoolean(key: String, defaultValue: Boolean): Preference<Boolean> = cached(key) {
        delegate.getBoolean(key, defaultValue)
    }

    override fun getStringSet(key: String, defaultValue: Set<String>): Preference<Set<String>> = cached(key) {
        delegate.getStringSet(key, defaultValue)
    }

    override fun <T> getObjectFromString(
        key: String,
        defaultValue: T,
        serializer: (T) -> String,
        deserializer: (String) -> T,
    ): Preference<T> = cached(key) {
        delegate.getObjectFromString(key, defaultValue, serializer, deserializer)
    }

    override fun <T> getObjectFromInt(
        key: String,
        defaultValue: T,
        serializer: (T) -> Int,
        deserializer: (Int) -> T,
    ): Preference<T> = cached(key) {
        delegate.getObjectFromInt(key, defaultValue, serializer, deserializer)
    }

    override fun getAll(): Map<String, *> = cached

    @Suppress("UNCHECKED_CAST")
    private fun <T> cached(key: String, create: () -> Preference<T>): Preference<T> =
        cached.getOrPut(key, create) as Preference<T>
}
