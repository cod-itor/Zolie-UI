package com.zolie.app

import com.zolie.app.core.ui.callingName
import org.junit.Assert.assertEquals
import org.junit.Test

class CallingNameTest {
    @Test fun oneWordIsTheWholeName() = assertEquals("Dita", callingName("Dita"))
    @Test fun twoWordsUseTheLast() = assertEquals("Rector", callingName("Dita Rector"))
    @Test fun threeWordsUseTheLast() = assertEquals("Dara", callingName("Sok Chan Dara"))
    @Test fun khmerScriptUsesTheLast() = assertEquals("សុភា", callingName("ចាន់ សុភា"))
    @Test fun extraSpacesAreIgnored() = assertEquals("Rector", callingName("  Dita   Rector  "))
    @Test fun oneWordIsTrimmed() = assertEquals("Dita", callingName("  Dita "))
    @Test fun blankStaysBlank() = assertEquals("", callingName("   "))
}
