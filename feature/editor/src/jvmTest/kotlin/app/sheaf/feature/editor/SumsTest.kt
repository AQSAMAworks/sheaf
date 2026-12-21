// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SumsTest {
    private fun check(vararg cases: Pair<String, String?>, names: List<String> = emptyList()) {
        val values = namedValues(names)
        for ((typed, result) in cases) assertEquals(result, sumBefore(typed, values), typed)
    }

    @Test
    fun arithmetic() = check(
        "12*3=" to "36",
        "(4.5+2)×3 =" to "19.5",
        "2+3*4=" to "14",
        "2 + 3 - 10 =" to "-5",
        "20÷8=" to "2.5",
        "7−9=" to "-2",
        "-5+3=" to "-2",
        "5*-3=" to "-15",
        "((1+2)*(3+4))=" to "21",
        "8/2/2=" to "2",
        "10-2-3=" to "5",
        ".5+.25=" to "0.75",
        "5-5=" to "0",
        "1.50*2=" to "3",
    )

    @Test
    fun decimalsAreExactAndTrimmed() = check(
        "0.1+0.2=" to "0.3",
        "1.1*1.1=" to "1.21",
        "1/3*3=" to "1",
        "10/3=" to "3.333333",
        "2/3=" to "0.666667",
        "1/30000=" to "0.0000333333",
        "1/1024=" to "0.0009765625",
        "100*1000=" to "100000",
    )

    @Test
    fun percentages() = check(
        "200+15%=" to "230",
        "200-15%=" to "170",
        "200*15%=" to "30",
        "15%*200=" to "30",
        "100+10%+10%=" to "121",
        "200+(15%)=" to "200.15",
        "٢٠٠+١٥٪=" to "٢٣٠",
        "15%=" to null,
    )

    @Test
    fun theResultIsWrittenAsTheSumWas() = check(
        "1,250*2=" to "2,500",
        "1250*2=" to "2500",
        "1,234,567+0.5=" to "1,234,567.5",
        "١٢×٣=" to "٣٦",
        "٤٫٥+٢=" to "٦٫٥",
        "٧/٢=" to "٣٫٥",
        "١٬٥٠٠×٢=" to "٣٬٠٠٠",
        "۱۲*۲=" to "۲۴",
        "٣-٥=" to "-٢",
    )

    @Test
    fun wordsMayComeBeforeASum() = check(
        "Tickets 3*40=" to "120",
        "Total: 5+5=" to "10",
        "Room 12 3*4=" to "12",
        "(5+3=" to "8",
        "12*3=36+4=" to "40",
        "المجموع ١٢+٨=" to "٢٠",
        "التذاكر:٣×٤٠=" to "١٢٠",
    )

    @Test
    fun whatIsNotASumHasNoResult() = check(
        "" to null,
        "=" to null,
        "12*3" to null,
        "500=" to null,
        "-5=" to null,
        "(5)=" to null,
        "rent=" to null,
        "a+5*3=" to null,
        "a - 5+3=" to null,
        "5+=" to null,
        "(5+3))=" to null,
        "5 6=" to null,
        "f(2+3)=" to null,
        "B2-4=" to null,
        "1,23+5=" to null,
        "2^3+1=" to null,
        "5*3==" to null,
        "10:30-5=" to null,
    )

    @Test
    fun datesPhoneNumbersAndAddressesAreLeftAlone() = check(
        "2026-12-21=" to null,
        "Due 2026-12-21=" to null,
        "٢٠٢٦-١٢-٢١=" to null,
        "21/12/2026=" to null,
        "1/2/26=" to null,
        "21.12.2026=" to null,
        "0770-123-4567=" to null,
        "555-1234=" to null,
        "1-800-555-1234=" to null,
        "(555) 123-4567=" to null,
        "+964-770-123-4567=" to null,
        "0770 12-34-56=" to null,
        "https://example.org/a?b=3*4=" to null,
        "example.org/12-3=" to null,
        "192.168.1.1=" to null,
        // Close to those, but sums.
        "30-10-10=" to "10",
        "2000 - 10 - 20 =" to "1970",
        "12/2/3=" to "2",
        "100-20-30=" to "50",
    )

    @Test
    fun whatHasNoUsefulAnswerShowsNothing() = check(
        "5/0=" to null,
        "5/(3-3)=" to null,
        "999999999999*999999999999=" to null,
        "0.0000000001*0.0000000001=" to null,
        "9".repeat(150) + "*9=" to null,
    )

    @Test
    fun namesHoldWhatTheLinesAboveGaveThem() {
        check(
            "rent*12=" to "6000",
            "Rent * 12 =" to "6000",
            "Yearly: rent*12=" to "6000",
            "(rent + food)/2=" to "550",
            "monthly pay-rent=" to "1500",
            "total+1=" to "6001",
            "rent+tax=" to "575",
            "rents*2=" to null,
            "phone*2=" to null,
            "start*2=" to null,
            "unknown*2=" to null,
            names = listOf(
                "Budget", "rent = 400", "Rent = 500", "food = 20*30=600", "monthly pay = 2000", "total = rent*12=",
                "tax=15%", "phone = 0770-123-4567", "start = 2026-12-21", "unknown = five",
            ),
        )
        check(
            "الإيجار*١٢=" to "٦٠٠٠",
            "الإيجار*12=" to "6000",
            "كراء الشقة+الإيجار=" to "٧٥٠",
            names = listOf("الإيجار = ٥٠٠", "كراء الشقة = ٢٥٠"),
        )
        check("price*2=" to "3,000.5", names = listOf("price = 1,500.25"))
        assertNull(namedValues(listOf("12*3=36", "= 5", "a = ", "2026 = 5"))[""])
        assertEquals(setOf("x"), namedValues(listOf("12*3=36", "= 5", "a = ", "2026 = 5", "x = 1/4")).keys)
    }
}
