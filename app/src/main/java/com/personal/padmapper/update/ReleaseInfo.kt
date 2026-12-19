package com.personal.padmapper.update

import org.json.JSONObject

/** GitHub Releases 의 첨부 파일 (APK, 체크섬 파일 등) */
data class ReleaseAsset(
    val name: String,
    val downloadUrl: String,
    val size: Long
)

/** GitHub Releases API `GET /repos/{owner}/{repo}/releases/latest` 응답에서 필요한 부분만 뽑은 모델 */
data class ReleaseInfo(
    val tagName: String,
    val name: String,
    val body: String,
    val htmlUrl: String,
    val assets: List<ReleaseAsset>
) {
    /** 태그 이름(`v1.7.0` 등)에서 앞의 v/V 를 뗀 순수 버전 문자열 */
    val versionName: String get() = tagName.trim().removePrefix("v").removePrefix("V")

    /** `.apk` 로 끝나는 첫 번째 자산 (release.yml 이 올리는 릴리스 APK) */
    fun apkAsset(): ReleaseAsset? = assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }

    /**
     * ABI 를 고려해 이 기기에 맞는 APK 자산을 고른다.
     *
     * - 지금처럼(`release.yml`이 ABI 분할 없이 universal 단일 APK 만 올리는 경우) `.apk` 자산이
     *   하나뿐이면 ABI 이름과 무관하게 그 하나를 그대로 쓴다 — 기존 동작과 100% 동일하다.
     * - 나중에 여러 ABI 로 분할 빌드하게 되면, [preferredAbis] 순서대로 자산 이름에 해당 ABI
     *   문자열이 들어 있는지(대소문자 무관) 검사해 가장 먼저 맞는 것을 고른다.
     * - `.apk` 자산이 여러 개인데 [preferredAbis] 중 어느 것과도 안 맞으면 `null`을 돌려준다 —
     *   호출자는 이를 "이 기기에서 쓸 수 있는 자산이 없음"(UNSUPPORTED_ABI)으로 처리해야 한다.
     *
     * @param preferredAbis ABI 우선순위. 기본값은 요청된 계약대로 `arm64-v8a` → `universal`.
     */
    fun apkAssetFor(preferredAbis: List<String> = listOf("arm64-v8a", "universal")): ReleaseAsset? {
        val apks = assets.filter { it.name.endsWith(".apk", ignoreCase = true) }
        if (apks.size <= 1) return apks.firstOrNull()
        for (abi in preferredAbis) {
            val match = apks.firstOrNull { it.name.contains(abi, ignoreCase = true) }
            if (match != null) return match
        }
        return null
    }

    /** 주어진 자산과 짝을 이루는 체크섬 자산 (`<apk 이름>.sha256`) */
    fun checksumAssetFor(apk: ReleaseAsset): ReleaseAsset? =
        assets.firstOrNull { it.name.equals("${apk.name}.sha256", ignoreCase = true) }

    companion object {
        /** GitHub API 응답 JSON 문자열을 파싱한다. 필드가 없으면 빈 값/빈 리스트로 채운다. */
        fun fromJson(json: String): ReleaseInfo {
            val o = JSONObject(json)
            val assetsArr = o.optJSONArray("assets")
            val assets = ArrayList<ReleaseAsset>()
            if (assetsArr != null) {
                for (i in 0 until assetsArr.length()) {
                    val a = assetsArr.getJSONObject(i)
                    assets += ReleaseAsset(
                        name = a.optString("name"),
                        downloadUrl = a.optString("browser_download_url"),
                        size = a.optLong("size", 0L)
                    )
                }
            }
            return ReleaseInfo(
                tagName = o.optString("tag_name"),
                name = o.optString("name"),
                body = o.optString("body"),
                htmlUrl = o.optString("html_url"),
                assets = assets
            )
        }
    }
}
