package com.shopcreditor.ui

import org.junit.Assert.*
import org.junit.Test

class PhoneValidationTest {
    @Test fun acceptsE164IndianNumber(){assertTrue(AppViewModel.validPhone("+919876543210"))}
    @Test fun rejectsNumberWithoutCountryCode(){assertFalse(AppViewModel.validPhone("9876543210"))}
    @Test fun rejectsTooShortNumber(){assertFalse(AppViewModel.validPhone("+91123"))}
}
