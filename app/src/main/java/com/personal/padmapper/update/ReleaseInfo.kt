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
