package com.personal.padmapper.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceParserTest {
    private val text = javaClass.classLoader!!.getResource("tablet_getevent_p.txt")!!.readText()
    private val devs = DeviceParser.parseGetevent(text).associateBy { it.name }
    private fun kind(n: String) = DeviceParser.classify(devs.getValue(n), emptySet()).first

    @Test fun parsesAll() { assertEquals(11, devs.size) }

    @Test fun builtinsIgnored() {
        for (n in listOf("NVTCapacitiveTouchScreen", "NVTCapacitivePen", "gpio-keys", "pmic_pwrkey", "hall_irq", "tuna-qrd-snd-card Button Jack"))
            assertEquals("$n should not be mapped", 0, kind(n))
    }

    @Test fun mouse() { assertEquals(DevInfo.KIND_MOUSE, kind("Logitech Gaming Mouse G502")) }

    @Test fun keyboard() { assertEquals(DevInfo.KIND_KBD, kind("Preflow Archon M1 PRO MAX")) }

    @Test fun xbox() {
        assertEquals(DevInfo.KIND_PAD, kind("Xbox Wireless Controller"))
        val d = devs.getValue("Xbox Wireless Controller")
        assertEquals(65535, d.ranges[0]!!.max)
        assertTrue(!d.abs.testBit(3))
    }

    @Test fun force() {
        val k = DeviceParser.classify(devs.getValue("hall_irq"), setOf("hall_irq")).first
        assertEquals(DevInfo.KIND_PAD, k)
    }
}
