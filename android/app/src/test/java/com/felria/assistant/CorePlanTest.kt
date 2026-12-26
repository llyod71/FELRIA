package com.felria.assistant
import org.junit.Test
import org.junit.Assert.*

class CorePlanTest {
    @Test fun picksSinglePreferredSlot() {
        for ((q, id) in listOf("Write Kotlin code" to 0, "গণিত" to 0, "कविता लिखो" to 2,
            "Compare two poems" to 2, "Explain why ice floats" to 1)) {
            val order = CorePlan.order(q)
            assertEquals(id, order.first().ordinal)
            assertEquals(3, order.distinct().size)
        }
    }
    @Test fun restrictModelIdentifiers() {
        assertTrue(CorePlan.validModel("example-v2.1"))
        for (bad in listOf("", "../path", "a?b", "x".repeat(121))) assertFalse(CorePlan.validModel(bad))
    }
}
