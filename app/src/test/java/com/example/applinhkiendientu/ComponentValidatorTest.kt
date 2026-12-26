package com.example.applinhkiendientu

import com.example.applinhkiendientu.util.ComponentValidator
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ComponentValidatorTest {

    @Test
    fun validateName_rejectsBlankOrTooShort_andAcceptsValid() {
        assertFalse(ComponentValidator.validateName("").isValid)
        assertFalse(ComponentValidator.validateName("   ").isValid)
        assertFalse(ComponentValidator.validateName("A").isValid)
        assertTrue(ComponentValidator.validateName("Intel Core i9-14900K").isValid)
    }

    @Test
    fun validateCode_rejectsBlankOrInvalidFormat_andAcceptsValid() {
        assertFalse(ComponentValidator.validateCode("").isValid)
        assertFalse(ComponentValidator.validateCode("CPU 01").isValid)
        assertFalse(ComponentValidator.validateCode("CPU@123").isValid)
        assertFalse(ComponentValidator.validateCode("UNKNOWN", requireKnownCategory = true).isValid)

        assertTrue(ComponentValidator.validateCode("cpu_01").isValid)
        assertTrue(ComponentValidator.validateCode("CPU", requireKnownCategory = true).isValid)
    }

    @Test
    fun validateQuantity_rejectsNegativeOrInvalidString_andAcceptsValid() {
        assertFalse(ComponentValidator.validateQuantity(-1).isValid)
        assertFalse(ComponentValidator.validateQuantity(10_001).isValid)
        assertFalse(ComponentValidator.validateQuantityInput("").isValid)
        assertFalse(ComponentValidator.validateQuantityInput("abc").isValid)
        assertFalse(ComponentValidator.validateQuantityInput("-5").isValid)

        assertTrue(ComponentValidator.validateQuantity(0).isValid)
        assertTrue(ComponentValidator.validateQuantityInput("15").isValid)
    }

    @Test
    fun validateComponentInput_checksAllFieldsTogether() {
        assertFalse(
            ComponentValidator.validateComponentInput("", "CPU", "10", requireKnownCategory = true).isValid
        )
        assertFalse(
            ComponentValidator.validateComponentInput("RTX 4070", "INVALID", "10", requireKnownCategory = true).isValid
        )
        assertFalse(
            ComponentValidator.validateComponentInput("RTX 4070", "VGA", "-2", requireKnownCategory = true).isValid
        )
        assertTrue(
            ComponentValidator.validateComponentInput("RTX 4070", "VGA", "10", requireKnownCategory = true).isValid
        )
    }
}