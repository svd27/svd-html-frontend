@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package svd.ui.html.containers

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import svd.ui.html.SortDirection
import svd.ui.html.SortKey
import web.events.Event
import web.events.EventType
import web.html.HTMLElement
import web.html.HTMLInputElement
import kotlin.js.toJsString
import kotlin.js.unsafeCast

@Serializable
private data class Person(val id: Int, val name: String, val age: Int)

class RichTableTest : FunSpec({
    test("configuration builder requires the ID selector and data provider") {
        val builder = RichTableConfig.Builder<Person, Int>().apply {
            caption = "People"
            columns = listOf(richTableColumn(Person::name))
        }

        shouldThrow<IllegalArgumentException> { builder.build() }

        builder.idOf = Person::id
        shouldThrow<IllegalArgumentException> { builder.build() }

        builder.dataProvider = RichTableDataProvider {
            RichTablePage(emptyList(), pageIndex = 0, pageSize = 25, totalItems = 0, totalPages = 0)
        }
        builder.build().caption shouldBe "People"
    }

    test("selectable column publishes the selected row and marks it accessibly") {
        runTest {
            val people = listOf(Person(1, "Ada", 36), Person(2, "Grace", 85))
            val selections = mutableListOf<Int?>()
            val host = ComponentTestHost(this)
            val table = RichTable(
                caption = "People",
                idOf = Person::id,
                columns = listOf(
                    richTableColumn(key = "name", header = "Name", selectable = true) { person, _ ->
                        element.textContent = person.name
                    },
                ),
                dataProvider = RichTableDataProvider {
                    RichTablePage(people, pageIndex = 0, pageSize = 2, totalItems = 2, totalPages = 1)
                },
                onSelectionChange = { selections += it?.id },
            )
            host.addChild("table", table)
            table.refresh()
            runCurrent()

            val firstRow = table.table.element.querySelector("tbody tr[data-row-id='1']")
                ?.unsafeCast<HTMLElement>() ?: error("First row was not rendered")
            val firstSelector = firstRow.querySelector("[data-select-row]")
                ?.unsafeCast<HTMLElement>() ?: error("Selectable cell was not rendered")
            firstSelector.getAttribute("role") shouldBe "button"
            firstSelector.getAttribute("tabindex") shouldBe "0"
            firstSelector.getAttribute("aria-pressed") shouldBe "false"

            firstSelector.dispatchDomEvent("click")
            table.selectedItem shouldBe people.first()
            firstRow.getAttribute("aria-selected") shouldBe "true"
            firstSelector.getAttribute("aria-pressed") shouldBe "true"
            selections shouldContainExactly listOf(1)

            firstSelector.dispatchDomEvent("click")
            table.selectedItem shouldBe null
            firstRow.getAttribute("aria-selected") shouldBe "false"
            selections shouldContainExactly listOf(1, null)

            host.removeChild("table")
        }
    }

    test("programmatic selection restores the highlight without firing onSelectionChange") {
        runTest {
            val people = listOf(Person(1, "Ada", 36), Person(2, "Grace", 85))
            val selections = mutableListOf<Int?>()
            val host = ComponentTestHost(this)
            val table = RichTable(
                caption = "People",
                idOf = Person::id,
                columns = listOf(
                    richTableColumn(key = "name", header = "Name", selectable = true) { person, _ ->
                        element.textContent = person.name
                    },
                ),
                dataProvider = RichTableDataProvider {
                    RichTablePage(people, pageIndex = 0, pageSize = 2, totalItems = 2, totalPages = 1)
                },
                onSelectionChange = { selections += it?.id },
            )
            host.addChild("table", table)
            table.refresh()
            runCurrent()

            table.select(2)
            selections shouldBe emptyList()
            table.selectedItem shouldBe people[1]
            table.table.element.querySelector("tbody tr[data-row-id='2']")!!
                .getAttribute("aria-selected") shouldBe "true"
            table.table.element.querySelector("tbody tr[data-row-id='1']")!!
                .getAttribute("aria-selected") shouldBe "false"

            table.refresh()
            runCurrent()
            table.table.element.querySelector("tbody tr[data-row-id='2']")!!
                .getAttribute("aria-selected") shouldBe "true"
            table.selectedItem shouldBe people[1]

            table.select(null)
            selections shouldBe emptyList()
            table.selectedItem shouldBe null
            table.table.element.querySelector("tbody tr[data-row-id='2']")!!
                .getAttribute("aria-selected") shouldBe "false"

            host.removeChild("table")
        }
    }

    test("selectable columns cannot also be editable or duplicated") {
        shouldThrow<IllegalArgumentException> {
            richTableColumn(Person::name, selectable = true, edit = { person, name -> person.copy(name = name) })
        }

        val builder = RichTableConfig.Builder<Person, Int>().apply {
            caption = "People"
            idOf = Person::id
            columns = listOf(
                richTableColumn(Person::name, selectable = true),
                richTableColumn(Person::age, selectable = true),
            )
            dataProvider = RichTableDataProvider {
                RichTablePage(emptyList(), pageIndex = 0, pageSize = 25, totalItems = 0, totalPages = 0)
            }
        }

        shouldThrow<IllegalArgumentException> { builder.build() }
    }

    test("checkbox exposes a typed checked value") {
        val checkbox = Div().checkbox("role-checkbox") {
            checked = true
            element.disabled = true
        }

        checkbox.element.type shouldBe "checkbox"
        checkbox.checked shouldBe true
        checkbox.element.disabled shouldBe true

        checkbox.checked = false
        checkbox.element.checked shouldBe false
    }

    test("sort icon renderer receives the current sortable-header direction") {
        runTest {
            val host = ComponentTestHost(this)
            val table = RichTable(
                RichTableConfig.Builder<Person, Int>().apply {
                    caption = "People"
                    idOf = Person::id
                    columns = listOf(richTableColumn(Person::name))
                    dataProvider = RichTableDataProvider {
                        RichTablePage(emptyList(), pageIndex = 0, pageSize = 25, totalItems = 0, totalPages = 0)
                    }
                    sortKeys = setOf(SortKey("name"))
                    sortIconRenderer = { direction ->
                        element.textContent = when (direction) {
                            SortDirection.ASCENDING -> "ascending"
                            SortDirection.DESCENDING -> "descending"
                            null -> "unsorted"
                        }
                    }
                }.build(),
            )
            host.addChild("table", table)

            fun indicatorText() = table.element.querySelector("[data-sort-indicator-for=\"name\"]")?.textContent

            indicatorText() shouldBe "unsorted"
            table.sortBy(SortKey("name"))
            runCurrent()
            indicatorText() shouldBe "ascending"
            table.sortBy(SortKey("name"))
            runCurrent()
            indicatorText() shouldBe "descending"

            host.removeChild("table")
        }
    }

    test("uses accessible span sorting and link pagination with page icons and a page-size input") {
        runTest {
            val requests = mutableListOf<RichTablePageRequest>()
            val host = ComponentTestHost(this)
            val table = RichTable(
                RichTableConfig.Builder<Person, Int>().apply {
                    caption = "People"
                    idOf = Person::id
                    columns = listOf(richTableColumn(Person::name))
                    dataProvider = RichTableDataProvider { request ->
                        requests += request
                        val pages = maxOf(1, (20 + request.pageSize - 1) / request.pageSize)
                        RichTablePage(
                            emptyList(),
                            pageIndex = request.pageIndex.coerceAtMost(pages - 1),
                            pageSize = request.pageSize,
                            totalItems = 20,
                            totalPages = pages,
                        )
                    }
                    sortKeys = setOf(SortKey("name"))
                    pageSize = 2
                    pageIconRenderer = { control -> element.textContent = control.name.lowercase() }
                }.build(),
            )
            host.addChild("table", table)
            table.refresh()
            runCurrent()

            table.hasClass("richtable") shouldBe true
            table.table.element.tagName shouldBe "TABLE"

            val sortControl = table.element.querySelector("[data-sort-control-for=\"name\"]")
                ?.unsafeCast<HTMLElement>() ?: error("Sortable header control was not rendered")
            sortControl.tagName shouldBe "SPAN"
            sortControl.getAttribute("role") shouldBe "button"
            sortControl.getAttribute("tabindex") shouldBe "0"
            table.element.querySelector("th button") shouldBe null
            sortControl.dispatchDomEvent("click")
            runCurrent()
            requests.last().sortDirection shouldBe SortDirection.ASCENDING

            val enterEvent = js("new KeyboardEvent('keydown', { key: 'Enter', cancelable: true })").unsafeCast<Event>()
            sortControl.dispatchEvent(enterEvent)
            runCurrent()
            requests.last().sortDirection shouldBe SortDirection.DESCENDING
            enterEvent.defaultPrevented shouldBe true

            val previousLink = table.element.querySelector("[data-page-control=\"previous\"]")
                ?.unsafeCast<HTMLElement>() ?: error("Previous page link was not rendered")
            val nextLink = table.element.querySelector("[data-page-control=\"next\"]")
                ?.unsafeCast<HTMLElement>() ?: error("Next page link was not rendered")
            previousLink.tagName shouldBe "A"
            nextLink.tagName shouldBe "A"
            previousLink.getAttribute("aria-disabled") shouldBe "true"
            table.element.querySelector("[data-page-icon-for=\"previous\"]")?.textContent shouldBe "previous"
            table.element.querySelector("[data-page-icon-for=\"next\"]")?.textContent shouldBe "next"

            val nextClickEvent = js("new MouseEvent('click', { cancelable: true })").unsafeCast<Event>()
            nextLink.dispatchEvent(nextClickEvent) shouldBe false
            runCurrent()
            requests.last().pageIndex shouldBe 1
            previousLink.getAttribute("aria-disabled") shouldBe "false"

            val pageSizeInput = table.element.querySelector("input[aria-label=\"Rows per page\"]")
                ?.unsafeCast<HTMLInputElement>() ?: error("Page-size input was not rendered")
            pageSizeInput.type shouldBe "number"
            pageSizeInput.value = "5"
            pageSizeInput.dispatchDomEvent("change")
            runCurrent()
            requests.last().pageSize shouldBe 5
            requests.last().pageIndex shouldBe 0
            table.pageSize shouldBe 5

            pageSizeInput.value = "0"
            pageSizeInput.dispatchDomEvent("change")
            runCurrent()
            pageSizeInput.value shouldBe "5"
            requests.last().pageSize shouldBe 5

            host.removeChild("table")
        }
    }

    test("requests pages from the provider and preserves its order in accessible table markup") {
        runTest {
            val requests = mutableListOf<RichTablePageRequest>()
            val provider = RichTableDataProvider<Person> { request ->
                requests += request
                if (request.pageIndex == 0) {
                    RichTablePage(
                        items = listOf(Person(3, "Grace", 85), Person(1, "Ada", 36)),
                        pageIndex = 0,
                        pageSize = 2,
                        totalItems = 3,
                        totalPages = 2,
                    )
                } else {
                    RichTablePage(
                        items = listOf(Person(2, "Katherine", 101)),
                        pageIndex = 1,
                        pageSize = 2,
                        totalItems = 3,
                        totalPages = 2,
                    )
                }
            }
            val host = ComponentTestHost(this)
            val table = peopleTable(provider)
            host.addChild("table", table)

            table.refresh()
            runCurrent()
            requests shouldContainExactly listOf(RichTablePageRequest(0, 2, null, SortDirection.ASCENDING))
            table.currentPage shouldBe 1

            withContext(Dispatchers.Main) { delay(1) }
            runCurrent()
            val firstPageHtml = table.element.innerHTML.toString()
            (firstPageHtml.indexOf("data-row-id=\"3\"") < firstPageHtml.indexOf("data-row-id=\"1\"")) shouldBe true
            firstPageHtml shouldContain "<caption>People</caption>"
            firstPageHtml shouldContain "<thead>"
            firstPageHtml shouldContain "<tbody>"
            firstPageHtml shouldContain "scope=\"col\""
            firstPageHtml shouldContain "scope=\"row\""
            firstPageHtml shouldContain "aria-label=\"Table pagination\""

            table.sortBy(SortKey("name"))
            runCurrent()
            requests.last().sortKey shouldBe SortKey("name")
            requests.last().sortDirection shouldBe SortDirection.ASCENDING
            val ascendingHtml = table.element.innerHTML.toString()
            ascendingHtml shouldContain "aria-sort=\"ascending\""
            (ascendingHtml.indexOf("data-row-id=\"3\"") < ascendingHtml.indexOf("data-row-id=\"1\"")) shouldBe true

            table.nextPage()
            runCurrent()
            table.currentPage shouldBe 2
            withContext(Dispatchers.Main) { delay(1) }
            runCurrent()
            table.element.innerHTML.toString() shouldContain "Page 2 of 2 (3 rows)"
            table.element.innerHTML.toString() shouldContain "data-row-id=\"2\""

            table.sortBy(SortKey("name"))
            runCurrent()
            table.currentSortDirection shouldBe SortDirection.DESCENDING
            requests.last().sortDirection shouldBe SortDirection.DESCENDING
            table.currentPage shouldBe 1
            host.removeChild("table")
        }
    }

    test("an edit is persisted before the table requests the current page again") {
        runTest {
            val operations = mutableListOf<String>()
            var storedPerson = Person(1, "Ada", 36)
            val host = ComponentTestHost(this)
            val table = RichTable(
                caption = "People",
                idOf = Person::id,
                columns = listOf(
                    richTableColumn(Person::name, rowHeader = true) { person, value ->
                        person.copy(name = value)
                    },
                    richTableColumn(Person::age)
                ),
                dataProvider = RichTableDataProvider {
                    operations += "get"
                    RichTablePage(listOf(storedPerson), pageIndex = 0, pageSize = 2, totalItems = 1, totalPages = 1)
                },
                sortKeys = setOf(SortKey("name")),
                pageSize = 2,
                onEdit = { updated ->
                    operations += "update"
                    storedPerson = updated
                },
            )
            host.addChild("table", table)
            table.refresh()
            runCurrent()
            withContext(Dispatchers.Main) { delay(1) }
            runCurrent()

            val nameCell = table.table.element.querySelector("tbody [data-column-key=\"name\"]")
                ?.unsafeCast<HTMLElement>() ?: error("Editable name cell was not rendered")
            nameCell.dispatchDomEvent("dblclick")
            runCurrent()

            val input = table.table.element.querySelector("tbody input")
                ?.unsafeCast<HTMLInputElement>() ?: error("Editable cell input was not rendered")
            input.value shouldBe "Ada"
            table.table.element.querySelector("[data-rich-table-view=\"display\"]")
                ?.unsafeCast<HTMLElement>()?.hasAttribute("hidden") shouldBe true
            table.table.element.querySelector("[data-rich-table-view=\"editor\"]")
                ?.unsafeCast<HTMLElement>()?.hasAttribute("hidden") shouldBe false
            input.value = "Ada Lovelace"
            val changeEventType = "change".toJsString().unsafeCast<EventType<Event>>()
            input.dispatchEvent(Event(changeEventType))
            runCurrent()
            withContext(Dispatchers.Main) { delay(1) }
            runCurrent()

            operations shouldContainExactly listOf("get", "update", "get")
            table.element.innerHTML.toString() shouldContain "Ada Lovelace"
            table.totalItems shouldBe 1
            host.removeChild("table")
        }
    }

    test("updateRow persists visible and off-page items without reloading the current page") {
        runTest {
            val storedPeople = mutableMapOf(
                1 to Person(1, "Ada", 36),
                2 to Person(2, "Grace", 85),
            )
            val pageRequests = mutableListOf<RichTablePageRequest>()
            val updatedIds = mutableListOf<Int>()
            val host = ComponentTestHost(this)
            val table = RichTable(
                caption = "People",
                idOf = Person::id,
                columns = listOf(richTableColumn(Person::name, rowHeader = true)),
                dataProvider = RichTableDataProvider { request ->
                    pageRequests += request
                    val item = storedPeople.getValue(request.pageIndex + 1)
                    RichTablePage(listOf(item), request.pageIndex, 1, 2, 2)
                },
                pageSize = 1,
                onEdit = { updated ->
                    updatedIds += updated.id
                    storedPeople[updated.id] = updated
                },
            )
            host.addChild("table", table)

            table.refresh()
            runCurrent()
            table.nextPage()
            runCurrent()

            table.updateRow(Person(2, "Grace Hopper", 85))
            table.updateRow(Person(1, "Ada Lovelace", 36))

            updatedIds shouldContainExactly listOf(2, 1)
            pageRequests.map(RichTablePageRequest::pageIndex) shouldContainExactly listOf(0, 1)
            table.table.element.querySelector("tbody [data-row-id='2']")?.textContent shouldBe "Grace Hopper"

            host.removeChild("table")
        }
    }

    test("custom renderers and editors are available after a long press") {
        runTest {
            var storedPerson = Person(1, "Ada", 36)
            val host = ComponentTestHost(this)
            val table = RichTable(
                caption = "People",
                idOf = Person::id,
                columns = listOf(
                    richTableColumn(
                        Person::name,
                        renderer = { value -> element.textContent = "Rendered $value" },
                        editor = { person, onUpdate ->
                            textInput {
                                value = person.name
                                bindValues(valueChangesFlow().mapNotNull { name ->
                                    person.copy(name = name)
                                }) { updated -> onUpdate(updated) }
                            }
                        },
                    ),
                ),
                dataProvider = RichTableDataProvider {
                    RichTablePage(listOf(storedPerson), pageIndex = 0, pageSize = 2, totalItems = 1, totalPages = 1)
                },
                pageSize = 2,
                onEdit = { storedPerson = it },
            )
            host.addChild("table", table)
            table.refresh()
            runCurrent()
            withContext(Dispatchers.Main) { delay(1) }
            runCurrent()

            table.element.innerHTML.toString() shouldContain "Rendered Ada"
            val nameCell = table.table.element.querySelector("tbody [data-column-key=\"name\"]")
                ?.unsafeCast<HTMLElement>() ?: error("Custom name cell was not rendered")
            nameCell.querySelector("[data-rich-table-view=\"editor\"]")
                ?.unsafeCast<HTMLElement>()?.hasAttribute("hidden") shouldBe true

            nameCell.dispatchDomEvent("pointerdown")
            advanceTimeBy(499)
            runCurrent()
            nameCell.dispatchDomEvent("pointerup")
            runCurrent()
            advanceTimeBy(1)
            runCurrent()
            nameCell.querySelector("[data-rich-table-view=\"editor\"]")
                ?.unsafeCast<HTMLElement>()?.hasAttribute("hidden") shouldBe true

            nameCell.dispatchDomEvent("pointerdown")
            advanceTimeBy(499)
            runCurrent()
            nameCell.dispatchDomEvent("pointerleave")
            runCurrent()
            advanceTimeBy(1)
            runCurrent()
            nameCell.querySelector("[data-rich-table-view=\"editor\"]")
                ?.unsafeCast<HTMLElement>()?.hasAttribute("hidden") shouldBe true

            nameCell.dispatchDomEvent("pointerdown")
            advanceTimeBy(500)
            runCurrent()
            nameCell.querySelector("[data-rich-table-view=\"display\"]")
                ?.unsafeCast<HTMLElement>()?.hasAttribute("hidden") shouldBe true
            nameCell.querySelector("[data-rich-table-view=\"editor\"]")
                ?.unsafeCast<HTMLElement>()?.hasAttribute("hidden") shouldBe false

            host.removeChild("table")
        }
    }

    test("rejects invalid page requests and reports duplicate IDs returned by the provider") {
        runTest {
            val errors = mutableListOf<Exception>()
            val host = ComponentTestHost(this)
            val table = peopleTable(
                provider = RichTableDataProvider {
                    RichTablePage(
                        items = listOf(Person(1, "Ada", 36), Person(1, "Grace", 85)),
                        pageIndex = 0,
                        pageSize = 2,
                        totalItems = 2,
                        totalPages = 1,
                    )
                },
                onError = errors::add,
            )
            host.addChild("table", table)

            shouldThrow<IllegalArgumentException> { RichTablePageRequest(-1, 2, null, SortDirection.ASCENDING) }
            shouldThrow<IllegalArgumentException> { table.setPage(2) }
            table.refresh()
            runCurrent()
            errors.single().message shouldBe "Rich table row IDs must have unique data-row-id values"
            table.totalItems shouldBe 0
            host.removeChild("table")
        }
    }
})

private fun peopleTable(
    provider: RichTableDataProvider<Person>,
    onError: (Exception) -> Unit = {},
): RichTable<Person, Int> = RichTable(
    RichTableConfig.Builder<Person, Int>().apply {
        caption = "People"
        idOf = Person::id
        columns = listOf(
            richTableColumn(Person::name, rowHeader = true),
            richTableColumn(Person::age),
        )
        dataProvider = provider
        sortKeys = setOf(SortKey("name"), SortKey("age"))
        pageSize = 2
        this.onError = onError
    }.build(),
)

private fun HTMLElement.dispatchDomEvent(type: String) {
    dispatchEvent(Event(type.toJsString().unsafeCast<EventType<Event>>()))
}