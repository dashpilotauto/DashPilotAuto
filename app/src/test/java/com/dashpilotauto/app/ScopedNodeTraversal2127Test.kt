package com.dashpilotauto.app

import com.dashpilotauto.app.engine.ScopedNodeTraversal
import org.junit.Assert.*
import org.junit.Test

class ScopedNodeTraversal2127Test {
    private class Node(val id: Int, vararg val children: Node)

    @Test fun breadthFirstAndBorrowedRoot() {
        val root = Node(0, Node(1, Node(3)), Node(2))
        val visited = mutableListOf<Int>()
        val released = mutableListOf<Int>()
        assertTrue(ScopedNodeTraversal.walk(root, release = { released.add(it.id) }) { node, enqueue ->
            visited.add(node.id)
            node.children.forEach(enqueue)
        })
        assertEquals(listOf(0, 1, 2, 3), visited)
        assertEquals(listOf(1, 2, 3), released)
    }

    @Test fun capReleasesUnvisitedChildren() {
        val root = Node(0, Node(1), Node(2))
        val released = mutableListOf<Int>()
        assertFalse(ScopedNodeTraversal.walk(root, limit = 1, release = { released.add(it.id) }) { node, enqueue ->
            node.children.forEach(enqueue)
        })
        assertEquals(listOf(1, 2), released)
    }

    @Test fun visitorFailureStillReleasesCurrentAndQueued() {
        val root = Node(0, Node(1, Node(3)), Node(2))
        val released = mutableListOf<Int>()
        try {
            ScopedNodeTraversal.walk(root, release = { released.add(it.id) }) { node, enqueue ->
                node.children.forEach(enqueue)
                if (node.id == 1) error("test")
            }
            fail("expected failure")
        } catch (expected: IllegalStateException) {
            assertEquals("test", expected.message)
        }
        assertEquals(listOf(1, 2, 3), released)
    }

    @Test fun exactCapWithEmptyQueueIsComplete() {
        val root = Node(0, Node(1))
        assertTrue(ScopedNodeTraversal.walk(root, limit = 2, release = {}) { node, enqueue ->
            node.children.forEach(enqueue)
        })
    }
}
