import eu.kanade.tachiyomi.source.model.Filter
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import xyz.nulldev.ts.api.http.serializer.FilterSerializer

private var failures = 0

private fun check(label: String, actual: Any?, expected: Any?) {
    val ok = actual == expected
    if (!ok) failures++
    println("${if (ok) "ok:" else "FAIL:"} $label (expected=$expected actual=$actual)")
}

private class TestText(name: String, state: String = "") : Filter.Text(name, state)

private class TestGroup(state: List<Any?>) : Filter.Group<Any?>("group", state)

@Suppress("UNCHECKED_CAST")
private fun Filter<*>.asAnyFilter(): Filter<Any?> = this as Filter<Any?>

fun main() {
    val serializer = FilterSerializer()

    // A saved filter tree outlives the source's filter list: entries are matched by position,
    // so a group that lost a child has stored entries past the end of the live group. Restore
    // what still lines up; indexing blindly used to throw IndexOutOfBoundsException and drop
    // the whole group.
    val stored = TestGroup(listOf(TestText("a", "A"), TestText("b", "B"), TestText("c", "C")))
    val live = TestGroup(listOf(TestText("a"), TestText("b")))
    serializer.deserialize(live.asAnyFilter(), serializer.serialize(stored.asAnyFilter()))
    check("stored tail beyond the live group is ignored", live.state.size, 2)
    check("first live child restored", (live.state[0] as Filter.Text).state, "A")
    check("second live child restored", (live.state[1] as Filter.Text).state, "B")

    // The other direction: the live group gained children since the tree was saved. The extra
    // ones keep their defaults instead of being fed a stored entry that belongs elsewhere.
    val liveLonger = TestGroup(listOf(TestText("a"), TestText("b"), TestText("c")))
    serializer.deserialize(
        liveLonger.asAnyFilter(),
        serializer.serialize(TestGroup(listOf(TestText("a", "A"))).asAnyFilter()),
    )
    check("only stored children are restored", (liveLonger.state[0] as Filter.Text).state, "A")
    check("live children without a stored entry keep defaults", (liveLonger.state[1] as Filter.Text).state, "")

    // A stored filter entry can land where the live group now holds a plain value: skip it
    // instead of a ClassCastException.
    val livePlain = TestGroup(listOf("not a filter"))
    serializer.deserialize(
        livePlain.asAnyFilter(),
        serializer.serialize(TestGroup(listOf(TestText("a", "A"))).asAnyFilter()),
    )
    check("non-filter live entry is left alone", livePlain.state[0], "not a filter")

    // A JsonNull marks a stored entry that was not a filter when saved: nothing to restore.
    val liveNull = TestGroup(listOf(TestText("a", "keep")))
    serializer.deserialize(
        liveNull.asAnyFilter(),
        serializer.serialize(TestGroup(listOf("raw value")).asAnyFilter()),
    )
    check("null stored entry leaves the live child alone", (liveNull.state[0] as Filter.Text).state, "keep")

    // Older or partial stored entries: a missing type marker has nothing to match, and a
    // missing mapping must only skip that field, not abort the filter.
    val untyped = TestText("t", "keep")
    serializer.deserialize(untyped.asAnyFilter(), buildJsonObject { put("name", "x") })
    check("entry without a type leaves the filter alone", untyped.state, "keep")

    val partial = TestText("t", "keep")
    val noState = JsonObject(serializer.serialize(TestText("name", "stored").asAnyFilter()) - "state")
    serializer.deserialize(partial.asAnyFilter(), noState)
    check("missing mapping keeps the field's current value", partial.state, "keep")

    if (failures == 0) {
        println("ALL PASS")
    } else {
        println("$failures FAILURES")
        kotlin.system.exitProcess(1)
    }
}
