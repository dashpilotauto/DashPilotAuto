package com.dashpilotauto.app.engine

/** Borrow the root. Every child returned by the visitor is owned by this walk.
 * No node may escape the visitor; callers that need a live action target use a separate path.
 */
internal object ScopedNodeTraversal {
    fun <T : Any> walk(
        root: T,
        limit: Int = Int.MAX_VALUE,
        release: (T) -> Unit,
        visit: (T, (T) -> Unit) -> Unit
    ): Boolean {
        require(limit > 0)
        val queue = java.util.ArrayDeque<T>()
        queue.add(root)
        var visited = 0
        try {
            while (queue.isNotEmpty() && visited < limit) {
                val node = queue.removeFirst()
                visited++
                try {
                    visit(node) { child -> queue.addLast(child) }
                } finally {
                    if (node !== root) release(node)
                }
            }
            return queue.isEmpty()
        } finally {
            while (queue.isNotEmpty()) {
                val node = queue.removeFirst()
                if (node !== root) release(node)
            }
        }
    }
}
