@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)

package svd.ui.html.containers

import kotlin.js.toJsString
import kotlin.test.Test
import kotlin.test.assertContains
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext

class TableTest {
    private data class Person(val name: String, val age: Int)

    @Test
    fun populateBuildsHeadersAndRowsWithPerColumnFactories() = runTest {
        val table = Table()
        table.populate(
            listOf(Person("Ada", 36), Person("Grace", 85)),
            listOf(
                tableColumn(Person::name),
                tableColumn(Person::age) { age ->
                    element.textContent = "Age: $age".toJsString()
                }
            )
        )

        withContext(Dispatchers.Main) { delay(1) }
        val html = table.element.innerHTML.toString()
        assertContains(html, "name</th>")
        assertContains(html, "age</th>")
        assertContains(html, "Ada</td>")
        assertContains(html, "Age: 36</td>")
        assertContains(html, "Grace</td>")
        assertContains(html, "Age: 85</td>")

        table.dispose()
    }
}