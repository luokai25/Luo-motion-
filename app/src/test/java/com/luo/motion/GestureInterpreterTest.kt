package com.luo.motion

import org.junit.Assert.assertTrue
import org.junit.Test

class GestureInterpreterTest {
    @Test fun resetIsSafe() {
        GestureInterpreter.reset()
        assertTrue(true)
    }
}
