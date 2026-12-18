package com.example

import com.example.automation.ActionType
import com.example.tools.CalculatorEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class JarvisUnitTests {

    @Test
    fun calculator_evaluatesScientificExpressions() {
        val res = CalculatorEngine.evaluate("sqrt(144) + 2 ^ 3 * 5 - sin(30) * 10")
        assertTrue(res.isSuccess)
        assertEquals(47.0, res.getOrThrow(), 1e-6)
    }

    @Test
    fun calculator_rejectsInvalidExpression() {
        val res = CalculatorEngine.evaluate("10 / 0")
        assertTrue(res.isFailure)
    }

    @Test
    fun actionType_containsConfirmationGate() {
        assertTrue(ActionType.entries.contains(ActionType.CONFIRM_EXTERNAL_ACTION))
    }
}
