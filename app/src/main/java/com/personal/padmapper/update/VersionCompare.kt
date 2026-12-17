package com.personal.padmapper.update

/** "v1.7.0", "1.7", "1.7.0-rc1" 같은 버전 문자열 비교. 순수 코틀린(안드로이드 비의존). */
object VersionCompare {

    /** 버전 문자열을 점(.)으로 나눈 정수 리스트로 바꾼다. 앞의 v/V, 뒤의 프리릴리스/빌드메타는 무시한다. */
    fun parts(version: String): List<Int> {
        val cleaned = version.trim().removePrefix("v").removePrefix("V")
        val base = cleaned.substringBefore('-').substringBefore('+')
        if (base.isBlank()) return listOf(0)
        return base.split(".").map { it.toIntOrNull() ?: 0 }
    }

    /** a 가 b 보다 크면 양수, 같으면 0, 작으면 음수 (자리수가 다르면 없는 자리는 0으로 간주) */
    fun compare(a: String, b: String): Int {
        val pa = parts(a); val pb = parts(b)
        val n = maxOf(pa.size, pb.size)
        for (i in 0 until n) {
            val x = pa.getOrElse(i) { 0 }
            val y = pb.getOrElse(i) { 0 }
            if (x != y) return x - y
        }
        return 0
    }

    fun isNewer(current: String, candidate: String): Boolean = compare(candidate, current) > 0

    /**
     * 버전 이름으로 우열을 가릴 수 없을 때(같은 이름이거나 둘 다 파싱 실패해 0으로 비교되는 경우)
     * versionCode 로 한 번 더 가른다. candidateVersionCode 가 없으면(알 수 없으면) 이름만으로 판단한다.
     */
    fun isNewer(
        currentVersionName: String,
        currentVersionCode: Int,
        candidateVersionName: String,
        candidateVersionCode: Int?
    ): Boolean {
        val c = compare(candidateVersionName, currentVersionName)
        if (c != 0) return c > 0
        if (candidateVersionCode != null) return candidateVersionCode > currentVersionCode
        return false
    }
}
