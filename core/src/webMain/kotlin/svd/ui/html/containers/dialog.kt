package svd.ui.html.containers

import svd.ui.html.Tag
import web.html.HTMLDialogElement
import web.html.HTMLElement

/** A managed HTML `<dialog>` with native modal and non-modal display methods. */
class Dialog(id: String = "") : Container<HTMLDialogElement>(Tag.Dialog, id) {
    /** Whether the browser currently has this dialog open. */
    val isOpen: Boolean
        get() = element.open

    /** Opens this dialog without making the rest of the document inert. */
    fun show() = element.show()

    /** Opens this dialog modally in the browser's top layer. */
    fun showModal() = element.showModal()

    /** Closes this dialog, optionally setting its native return value. */
    fun close(returnValue: String = "") {
        if (returnValue.isEmpty()) element.close()
        else element.close(returnValue)
    }
}

/** Adds a managed HTML `<dialog>` that can be opened with [Dialog.show] or [Dialog.showModal]. */
fun <T : HTMLElement> Container<T>.dialog(id: String = "", init: Dialog.() -> Unit = {}): Dialog =
    add(id, Dialog::class, ::Dialog, init)