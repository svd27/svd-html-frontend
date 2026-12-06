package svd.indexeddb

/** Typed failure contract; DOMExceptions never escape the wrapper. */
sealed class IndexedDbException(message: String, cause: Throwable? = null) : Exception(message, cause) {
    /** Unique index violation on put/add. */
    class Constraint(message: String, cause: Throwable? = null) : IndexedDbException(message, cause)
    class QuotaExceeded(message: String, cause: Throwable? = null) : IndexedDbException(message, cause)
    class NotFound(message: String, cause: Throwable? = null) : IndexedDbException(message, cause)
    class TransactionAborted(message: String, cause: Throwable? = null) : IndexedDbException(message, cause)
}
