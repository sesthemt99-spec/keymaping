package com.personal.padmapper.model

import org.json.JSONArray
import org.json.JSONObject

/**
 * 프로필 전체를 한 JSON 파일로 내보내고/가져오는 포맷. 안드로이드에 의존하지 않는 순수 로직이라
 * JVM 단위 테스트로 왕복(export → parse)을 그대로 검증할 수 있다.
 *
 * 형식: {"padmapperBackup": 1, "exportedAt": <epoch millis>, "profiles": [...Profile.toJson()...]}
 */
object ProfileBackup {
    const val FORMAT_VERSION = 1

    fun export(profiles: List<Profile>, exportedAt: Long): String {
        val arr = JSONArray()
        profiles.forEach { arr.put(it.toJson()) }
        return JSONObject()
            .put("padmapperBackup", FORMAT_VERSION)
            .put("exportedAt", exportedAt)
            .put("profiles", arr)
            .toString(2)
    }

    /** 결과: 가져올 수 있는 프로필 목록. 형식이 전혀 안 맞으면 null */
    fun parse(json: String): List<Profile>? {
        val root = try { JSONObject(json) } catch (_: Throwable) { return null }
        val arr = root.optJSONArray("profiles") ?: return null
        val out = mutableListOf<Profile>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            try { out += Profile.fromJson(o) } catch (_: Throwable) { /* 이 항목만 건너뜀 */ }
        }
        return out
    }
}
