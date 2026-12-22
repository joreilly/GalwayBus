package dev.johnoreilly.galwaybus

import dev.johnoreilly.galwaybus.model.Stop
import kotlin.test.Test
import kotlin.test.assertEquals

class StopSearchTest {

    private fun stop(id: String, name: String, irish: String? = null) = Stop(id, id, name, irish, name, 53.27, -9.05)

    private val stops = listOf(
        stop("524371", "Eyre Square", "An Fhaiche Mhór"),
        stop("522311", "Spanish Arch", "An Póirse Caoch"),
        stop("635561", "Galway Tc Pk", "Prc Tc na Gaillimhe"),
        stop("522999", "Bóthar Chúil Each", "Bóthar Chúil Each"),
        stop("522201", "Archway", null)
    )

    private fun find(query: String) = searchStops(stops, query).map { it.long_name }

    @Test
    fun `finds a stop by its Irish name with or without fadas`() {
        assertEquals(listOf("Eyre Square"), find("Mhór"))
        assertEquals(listOf("Eyre Square"), find("mhor"))
        assertEquals(listOf("Eyre Square"), find("mho\u0301r"))
        assertEquals(listOf("Galway Tc Pk"), find("gaillimh"))
    }

    @Test
    fun `a fada typed where the name has none still matches`() {
        assertEquals(listOf("Spanish Arch"), find("Spánish"))
    }

    @Test
    fun `an Irish name in the default field matches without fadas`() {
        assertEquals(listOf("Bóthar Chúil Each"), find("bothar chuil"))
    }

    @Test
    fun `names that start with the query come first`() {
        assertEquals(listOf("Archway", "Spanish Arch"), find("arch"))
    }

    @Test
    fun `finds a stop by its code and ignores a one-letter query`() {
        assertEquals(listOf("Spanish Arch"), find(" 522311 "))
        assertEquals(emptyList(), find("e"))
        assertEquals(emptyList(), find("\u0301e"))
    }
}
