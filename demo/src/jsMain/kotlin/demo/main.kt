@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)

package demo

import kotlinx.coroutines.flow.MutableStateFlow
import svd.ui.html.Application
import svd.ui.html.SortDirection
import svd.ui.html.SortKey
import svd.ui.html.containers.*
import svd.ui.html.containers.layout.tabPanel

private enum class PreviewAccent(val label: String) {
    OCEAN("Ocean"),
    LAVENDER("Lavender"),
    CITRUS("Citrus"),
}

private data class ShowcasePerson(val id: Int, val name: String, val role: String)

private val showcasePeople = listOf(
    ShowcasePerson(1, "Ada Lovelace", "Engineer"),
    ShowcasePerson(2, "Grace Hopper", "Admiral"),
    ShowcasePerson(3, "Katherine Johnson", "Mathematician"),
    ShowcasePerson(4, "Mary Jackson", "Engineer"),
)

fun main() {
    val clicks = MutableStateFlow(0)
    val accent = MutableStateFlow(PreviewAccent.OCEAN)
    val selectedStory = MutableStateFlow("Nothing selected yet")

    Application("demo-root") {
        addClass("demo-app")

        header("topbar") {
            div("brand") {
                span("brand-mark") { +"H" }
                div {
                    span("brand-name") { +"SVD HTML" }
                    span("brand-caption") { +"KOTLIN UI TOOLKIT" }
                }
            }
            span("topbar-label") { +"LIVE LIBRARY SHOWCASE" }
        }

        main("main-content") {
            section("hero") {
                span("eyebrow") { +"KOTLIN, MEET THE BROWSER" }
                h1 { +"Build interfaces with HTML in mind." }
                p("hero-copy") {
                    +"A small, typed Kotlin DSL for native HTML, with managed containers and reusable browser components."
                }
                div("hero-tags") {
                    span { +"Kotlin/JS" }
                    span { +"Typed HTML" }
                    span { +"Managed UI" }
                }
            }

            section("section-block") {
                div("section-heading") {
                    div {
                        span("eyebrow") { +"START WITH THE BASICS" }
                        h2 { +"Plain HTML, with useful types." }
                    }
                    p { +"Small building blocks stay close to the platform." }
                }

                div("example-grid") {
                    article("html-card") {
                        span("card-index") { +"01 / HTML DSL" }
                        h3 { +"Semantic elements" }
                        p { +"Use typed builders for familiar elements and compose them with ordinary Kotlin." }
                        div("mini-preview") {
                            h3 { +"A real heading" }
                            p { +"This preview is rendered with the same HTML DSL." }
                        }
                    }

                    article("interaction-card") {
                        span("card-index") { +"02 / REACTIVE BINDING" }
                        h3 { +"State stays in Kotlin" }
                        p { +"Click the button: a StateFlow updates only its bound content region." }
                        button("increment-button") {
                            onClick { clicks.value += 1 }
                            +"Add a click"
                        }
                        val clickOutput = p("click-output")
                        clickOutput.bindContent(clicks) { value -> setText("$value clicks") }
                        codeExample(
                            """
                            val clicks = MutableStateFlow(0)
                            button {
                                onClick { clicks.value += 1 }
                                +"Add a click"
                            }
                            p("click-output").bindContent(clicks) { count ->
                                setText("${'$'}count clicks")
                            }
                            """.trimIndent(),
                        )
                    }

                    article("typed-card") {
                        span("card-index") { +"03 / TYPED CONTROL" }
                        h3 { +"Enums, not magic strings" }
                        p { +"The selected option is a Kotlin enum value, while the browser keeps a native select." }
                        enumSelect<PreviewAccent>(
                            id = "accent-select",
                            optionLabel = PreviewAccent::label,
                        ) {
                            bindTypedValue(accent) { accent.value = it }
                        }
                        val accentOutput = p("accent-output")
                        accentOutput.bindContent(accent) { selected -> setText("Preview accent: ${selected.label}") }
                        codeExample(
                            """
                            enum class Accent(val label: String) {
                                OCEAN("Ocean"), LAVENDER("Lavender"), CITRUS("Citrus")
                            }

                            val accent = MutableStateFlow(Accent.OCEAN)
                            enumSelect<Accent>(optionLabel = Accent::label) {
                                bindTypedValue(accent) { accent.value = it }
                            }
                            val accentOutput = p("accent-output")
                            accentOutput.bindContent(accent) { selected -> setText("Preview accent: ${'$'}{selected.label}") }
                            """.trimIndent(),
                        )
                    }
                }
            }

            section("section-block component-block") {
                div("section-heading") {
                    div {
                        span("eyebrow") { +"COMPOSE MORE" }
                        h2 { +"Reusable components, ready to use." }
                    }
                    p { +"Optional pieces build on the same container lifecycle." }
                }

                carousel("component-carousel", ariaLabel = "SVD HTML components") {
                    card("carousel-card") {
                        span("card-index") { +"COMPONENT" }
                        h3 { +"Carousel" }
                        p { +"A keyboard-focusable, horizontally scrolling list with labelled controls." }
                        val carouselDialog = dialog("featured-stories-dialog") {
                            addClass("showcase-dialog")
                            element.setAttribute("aria-label", "Featured stories")
                        }
                        carouselDialog.div("showcase-dialog-heading") {
                            div {
                                h3 { +"Featured stories" }
                                p { +"Choose a story to update the selected value below." }
                            }
                            button("close-carousel-dialog") {
                                addClass("dialog-close")
                                element.setAttribute("type", "button")
                                onClick { carouselDialog.close() }
                                +"Close"
                            }
                        }
                        carouselDialog.showcaseFeaturedCarousel("featured-dialog-carousel", selectedStory)
                        div("component-preview") {
                            showcaseFeaturedCarousel("featured-preview", selectedStory)
                        }
                        val selectedStoryOutput = p("carousel-selection")
                        selectedStoryOutput.bindContent(selectedStory) { value ->
                            setText("Selected story: $value")
                        }
                        div("component-actions") {
                            button("open-carousel-dialog") {
                                element.setAttribute("type", "button")
                                onClick { carouselDialog.showModal() }
                                +"Open larger carousel"
                            }
                        }
                        codeExample(
                            """
                            carousel("featured", ariaLabel = "Featured stories") {
                                card("launch") { h3 { +"Launch" } }
                                card("updates") { h3 { +"Updates" } }
                            }
                            """.trimIndent(),
                        )
                    }
                    card("table-card") {
                        span("card-index") { +"COMPONENT" }
                        h3 { +"RichTable" }
                        p { +"Sortable, paged data with selection and editing hooks." }
                        val tableDialog = dialog("team-directory-dialog") {
                            addClass("showcase-dialog")
                            element.setAttribute("aria-label", "Expanded team directory table")
                        }
                        tableDialog.div("showcase-dialog-heading") {
                            div {
                                h3 { +"Team directory" }
                                p { +"A larger view of the sortable, paged table." }
                            }
                            button("close-table-dialog") {
                                addClass("dialog-close")
                                element.setAttribute("type", "button")
                                onClick { tableDialog.close() }
                                +"Close"
                            }
                        }
                        tableDialog.div("table-preview table-dialog-preview") {
                            showcasePeopleTable("team-directory-dialog-table", pageSize = 4)
                        }
                        div("component-preview table-preview") {
                            showcasePeopleTable("team-directory-preview", pageSize = 2)
                        }
                        div("component-actions") {
                            button("open-table-dialog") {
                                element.setAttribute("type", "button")
                                onClick { tableDialog.showModal() }
                                +"Open larger table"
                            }
                        }
                        codeExample(
                            """
                            data class Person(val id: Int, val name: String)

                            val people = listOf(Person(1, "Ada"))
                            val table = RichTable(
                                RichTableConfig.Builder<Person, Int>().apply {
                                    caption = "People"
                                    idOf = Person::id
                                    columns = listOf(richTableColumn(Person::name))
                                    dataProvider = RichTableDataProvider { request ->
                                        RichTablePage(
                                            people.drop(request.pageIndex * request.pageSize)
                                                .take(request.pageSize),
                                            request.pageIndex,
                                            request.pageSize,
                                            people.size,
                                            1,
                                        )
                                    }
                                }.build(),
                            )
                            """.trimIndent(),
                        )
                    }
                    card("layout-card") {
                        span("card-index") { +"LAYOUT" }
                        h3 { +"TabPanel" }
                        p { +"Managed views with accessible tab roles and arrow-key navigation." }
                        div("component-preview") {
                            val previewTabs = tabPanel("settings-preview", ariaLabel = "Settings preview")
                            previewTabs.addTab(
                                "profile",
                                "Profile",
                                featurePanel("Profile", "Name and account preferences."),
                            )
                            previewTabs.addTab(
                                "security",
                                "Security",
                                featurePanel("Security", "Password and sign-in options."),
                            )
                        }
                        codeExample(
                            """
                            val tabs = tabPanel("settings", ariaLabel = "Settings")
                            tabs.addTab("profile", "Profile", profilePanel)
                            tabs.addTab("security", "Security", securityPanel)
                            """.trimIndent(),
                        )
                    }
                }
            }

            section("section-block advanced-block") {
                div("section-heading") {
                    div {
                        span("eyebrow") { +"ADVANCED FEATURES" }
                        h2 { +"A managed component, not a black box." }
                    }
                    p { +"Explore accessible tabs and persistent views." }
                }

                val featureTabs = tabPanel("feature-tabs", ariaLabel = "Managed component features")
                featureTabs.addTab(
                    id = "lifecycle",
                    label = "Lifecycle",
                    view = featurePanel(
                        title = "Stable identity, automatic cleanup.",
                        description = "Managed children are reused across renders and disposed when removed, including their bindings and event handlers.",
                    ),
                )
                featureTabs.addTab(
                    id = "accessibility",
                    label = "Accessibility",
                    view = featurePanel(
                        title = "Keyboard and screen-reader semantics.",
                        description = "The tab panel connects each tab to its view, keeps focus in the tab sequence, and supports arrow, Home, and End keys.",
                    ),
                )
                featureTabs.addTab(
                    id = "composition",
                    label = "Composition",
                    view = featurePanel(
                        title = "Compose your own building blocks.",
                        description = "Custom components share the same managed lifecycle as the library's layouts and controls.",
                    ),
                )
            }
        }

        footer("site-footer") {
            span { +"SVD HTML · Kotlin Multiplatform" }
            span { +"CORE + COMPONENTS" }
        }
    }
}

private fun Container<*>.showcaseFeaturedCarousel(id: String, selectedStory: MutableStateFlow<String>) {
    carousel(id, ariaLabel = "Featured stories") {
        card("$id-launch") {
            button("$id-select-launch") {
                addClass("story-card")
                element.setAttribute("type", "button")
                onClick { selectedStory.value = "Launch" }
                span("preview-tag") { +"01" }
                h3 { +"Launch" }
                p { +"A new release is here." }
            }
        }
        card("$id-updates") {
            button("$id-select-updates") {
                addClass("story-card")
                element.setAttribute("type", "button")
                onClick { selectedStory.value = "Updates" }
                span("preview-tag") { +"02" }
                h3 { +"Updates" }
                p { +"See what changed." }
            }
        }
        card("$id-community") {
            button("$id-select-community") {
                addClass("story-card")
                element.setAttribute("type", "button")
                onClick { selectedStory.value = "Community" }
                span("preview-tag") { +"03" }
                h3 { +"Community" }
                p { +"Build together." }
            }
        }
    }
}

private fun Container<*>.showcasePeopleTable(id: String, pageSize: Int) {
    richTable(
        caption = "Team directory",
        idOf = ShowcasePerson::id,
        columns = listOf(
            richTableColumn(ShowcasePerson::name, header = "Name", rowHeader = true),
            richTableColumn(ShowcasePerson::role, header = "Role"),
        ),
        dataProvider = RichTableDataProvider { request ->
            val sortedPeople = when (request.sortKey?.name) {
                "name" -> showcasePeople.sortedBy(ShowcasePerson::name)
                "role" -> showcasePeople.sortedBy(ShowcasePerson::role)
                else -> showcasePeople
            }
            val orderedPeople = if (
                request.sortKey != null && request.sortDirection == SortDirection.DESCENDING
            ) {
                sortedPeople.reversed()
            } else {
                sortedPeople
            }
            val totalPages = (orderedPeople.size + request.pageSize - 1) / request.pageSize
            val firstItem = request.pageIndex * request.pageSize
            RichTablePage(
                items = orderedPeople.drop(firstItem).take(request.pageSize),
                pageIndex = request.pageIndex,
                pageSize = request.pageSize,
                totalItems = orderedPeople.size,
                totalPages = totalPages,
            )
        },
        sortKeys = setOf(SortKey("name"), SortKey("role")),
        pageSize = pageSize,
        id = id,
    ).refresh()
}

private fun Container<*>.codeExample(source: String) {
    span {
        addClass("code-label")
        +"KOTLIN EXAMPLE"
    }
    pre {
        addClass("component-example")
        code { +source }
    }
}

private fun featurePanel(title: String, description: String): Div = Div().apply {
    addClass("feature-panel")
    h3 { +title }
    p { +description }
}