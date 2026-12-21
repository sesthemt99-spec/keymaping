package com.personal.padmapper.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File

/**
 * 다운로드된 APK를 FileProvider + ACTION_VIEW 로 설치 화면에 넘긴다.
 * Android 8+ 는 "출처를 알 수 없는 앱 설치"를 앱 단위로 허용해야 해서, 그 권한도 같이 다룬다.
 */
object UpdateInstaller {

    /** 이 앱이 패키지 설치 화면을 띄울 수 있는지 (API 26+, "출처를 알 수 없는 앱 설치" 허용 여부) */
    fun canInstallUnknownApps(ctx: Context): Boolean = ctx.packageManager.canRequestPackageInstalls()

    /** "출처를 알 수 없는 앱 설치" 설정 화면으로 이동한다 (이 앱 전용) */
    fun openUnknownAppsSettings(ctx: Context) {
        val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK.let { if (ctx !is android.app.Activity) it else 0 })
        ctx.startActivity(intent)
    }

    /** FileProvider URI로 패키지 설치 화면을 연다 */
    fun install(ctx: Context, apkFile: File) {
        // 두 저장소(Grand-Library/keymaping) 공통 릴리스 계약(Grand-Library RELEASE_CONTRACT.md)이 요구하는 authority 이름.
        // AndroidManifest.xml 의 <provider android:authorities> 와 반드시 같은 값이어야 한다.
        val authority = "${ctx.packageName}.update_files"
        val uri = FileProvider.getUriForFile(ctx, authority, apkFile)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (ctx !is android.app.Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        ctx.startActivity(intent)
    }
}
