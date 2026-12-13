package com.personal.padmapper.model

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class K2erImportTest {
    private val json = javaClass.classLoader!!.getResource("k2er_oncehuman.json")!!.readText()

    @Test fun convertsOnceHuman() {
        val bundle = JSONObject()
            .put("apps", org.json.JSONArray().put(JSONObject().put("packageName", "com.h73.jhqyna").put("appName", "ONCE HUMAN")))
            .put("keymaps", JSONObject().put("com.h73.jhqyna", JSONObject().put("user", json)))
        val res = K2erImport.convertBundle(bundle.toString())
        assertEquals(1, res.size)
        val r = res[0]
        val lay = r.profile.layouts["*"]!!
        println("converted=${r.converted} skipped=${r.skipped} aim=${r.aimToggleKeys}")
        lay.controls.forEach { println("${it.type} ${it.x} ${it.y} key=${Keys.name(it.key)} src=${it.source} size=${it.size}") }
        assertEquals("com.h73.jhqyna", r.profile.pkg)
        assertEquals(16, lay.controls.size)
        val stick = lay.controls.single { it.type == CType.STICK }
        assertEquals(Src.WASD, stick.source)
        assertTrue(stick.keys.contentEquals(intArrayOf(17, 31, 30, 32)))
        val aim = lay.controls.single { it.type == CType.AIM }
        assertEquals(Src.MOUSE, aim.source)
        assertTrue(274 in r.aimToggleKeys)
        assertTrue(lay.controls.any { it.type == CType.TAP && it.key == 272 })  // 마우스 왼쪽
        assertTrue(lay.controls.any { it.type == CType.TAP && it.key == 57 })   // 스페이스
        assertTrue(lay.controls.any { it.type == CType.TAP && it.key == 29 })   // 왼쪽 Ctrl
        assertEquals(0.205f, stick.x, 0.01f)
    }
}
