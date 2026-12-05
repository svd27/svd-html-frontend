package svd.ui.html.containers

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeSameInstanceAs
import svd.ui.html.Tag
import web.html.HTMLDivElement

private class ChatWindow : CustomComponent<HTMLDivElement>(Tag.Div)

private class ConfiguredChatWindow(
    title: String,
    clientInit: ConfiguredChatWindow.() -> Unit,
) : CustomComponent<HTMLDivElement>(Tag.Div) {
    private val bodyContainer: Div

    init {
        h2("header") { +title }
        bodyContainer = div("body")
        clientInit()
    }

    fun body(init: Div.() -> Unit) {
        bodyContainer.init()
    }
}

private class OtherComponent : CustomComponent<HTMLDivElement>(Tag.Div)

private class StackItem : CustomComponent<HTMLDivElement>(Tag.Div)

private class StackLayout : CustomContainer<HTMLDivElement>(Tag.Div)

private fun Container<*>.chatWindow(
    id: String,
    init: ChatWindow.() -> Unit = {},
): ChatWindow = managedComponent(
    id = id,
    componentType = ChatWindow::class,
    create = ::ChatWindow,
    init = init,
)

private fun Container<*>.configuredChatWindow(
    id: String,
    title: String,
    clientInit: ConfiguredChatWindow.() -> Unit,
): ConfiguredChatWindow = managedComponent(
    id = id,
    componentType = ConfiguredChatWindow::class,
    create = { ConfiguredChatWindow(title, clientInit) },
)

class ManagedComponentTest : FunSpec({
    test("creates custom containers and lets their initializer build the child tree") {
        val parent = Div()

        val chatWindow = parent.chatWindow("chat") {
            div("messages") { +"Hello" }
        }

        chatWindow.element.tagName shouldBe "DIV"
        chatWindow.element.textContent shouldBe "Hello"
        chatWindow.node shouldBeSameInstanceAs chatWindow.element
        parent.element.children.length shouldBe 1
        parent.dispose()
    }

    test("custom containers retain imperative children across renders and dispose them on removal") {
        val stack = StackLayout()
        stack.render {
            stack.div("header") { +"Before" }
        }
        stack.getChild("header") shouldBe null
        val child = stack.addChild("item", StackItem())
        stack.getChild("item") shouldBeSameInstanceAs child

        stack.render {
            stack.div("header") { +"After" }
        }

        child.element.parentNode shouldBe stack.element
        child.isDisposed shouldBe false
        stack.removeChild("item") shouldBe true
        stack.getChild("item") shouldBe null
        child.isDisposed shouldBe true
        stack.removeChild("item") shouldBe false
        stack.dispose()
    }

    test("custom containers dispose imperative children with their owner") {
        val stack = StackLayout()
        val child = stack.addChild("item", StackItem())

        stack.dispose()

        child.isDisposed shouldBe true
    }

    test("custom container additions reject duplicate, attached, and declarative child keys") {
        val stack = StackLayout()
        val otherStack = StackLayout()
        val child = StackItem()
        stack.addChild("item", child)

        shouldThrow<IllegalStateException> { stack.addChild("item", StackItem()) }
        shouldThrow<IllegalStateException> { otherStack.addChild("other", child) }
        shouldThrow<IllegalStateException> {
            stack.render {
                stack.div("item") {}
            }
        }
        shouldThrow<IllegalStateException> {
            stack.render {
                stack.addChild("during-render", StackItem())
            }
        }

        stack.dispose()
        otherStack.dispose()
    }

    test("supports constructor-injected dependencies and component-owned content DSL") {
        val parent = Div()

        val chatWindow = parent.configuredChatWindow("chat", "Assistant") {
            body {
                div("messages") { +"Ready" }
            }
        }

        chatWindow.element.children.length shouldBe 2
        chatWindow.element.children.item(0)?.textContent shouldBe "Assistant"
        chatWindow.element.children.item(1)?.textContent shouldBe "Ready"

        val reused = parent.configuredChatWindow("chat", "Changed title") {
            body { div("messages") { +"Changed content" } }
        }

        reused shouldBeSameInstanceAs chatWindow
        reused.element.children.item(0)?.textContent shouldBe "Assistant"
        reused.element.children.item(1)?.textContent shouldBe "Ready"
        parent.dispose()
    }

    test("reuses a custom container and reconciles its initialized children") {
        val parent = Div()
        var creations = 0
        var messages: Div? = null
        val first = parent.managedComponent(
            id = "chat",
            componentType = ChatWindow::class,
            create = { creations++; ChatWindow() },
        ) {
            messages = div("messages") { +"First" }
        }
        val firstMessages = messages

        val reused = parent.managedComponent(
            id = "chat",
            componentType = ChatWindow::class,
            create = { creations++; ChatWindow() },
        ) {
            messages = div("messages") { +"Updated" }
        }

        reused shouldBeSameInstanceAs first
        messages shouldBeSameInstanceAs firstMessages
        reused.element.textContent shouldBe "Updated"
        creations shouldBe 1
        parent.dispose()
    }

    test("rejects blank keys and a different type for an existing key") {
        val parent = Div()

        shouldThrow<IllegalArgumentException> {
            parent.managedComponent("", ChatWindow::class, ::ChatWindow) {}
        }
        parent.managedComponent("shared", ChatWindow::class, ::ChatWindow) {}
        shouldThrow<IllegalStateException> {
            parent.managedComponent("shared", OtherComponent::class, ::OtherComponent) {}
        }

        parent.dispose()
    }

    test("rejects duplicate component keys in one render pass") {
        val parent = Div()

        shouldThrow<IllegalArgumentException> {
            parent.renderBindingPass {
                parent.chatWindow("duplicate") {}
                parent.chatWindow("duplicate") {}
            }
        }

        parent.dispose()
    }

    test("disposes custom children omitted from a parent render") {
        val parent = Div()
        lateinit var chatWindow: ChatWindow

        parent.renderBindingPass {
            chatWindow = parent.chatWindow("chat") {
                div("messages") { +"Hello" }
            }
        }
        chatWindow.isDisposed shouldBe false

        parent.renderBindingPass {}

        chatWindow.isDisposed shouldBe true
        parent.dispose()
    }

    test("disposes custom children with their parent") {
        val parent = Div()
        val chatWindow = parent.chatWindow("chat") {}

        parent.dispose()

        chatWindow.isDisposed shouldBe true
    }
})