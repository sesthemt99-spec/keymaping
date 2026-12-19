package com.personal.padmapper.ui

import android.app.Activity
import android.app.AlertDialog
import com.personal.padmapper.update.ReleaseInfo
import com.personal.padmapper.update.UpdateErrorCode
import com.personal.padmapper.update.UpdateFlowState
import com.personal.padmapper.update.UpdateInstaller
import com.personal.padmapper.update.UpdateManager
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 설정 화면의 "업데이트 확인" 관련 다이얼로그/문구를 모아 둔 곳 (MainActivity 에서 호출) */
object UpdateUi {

    fun lastCheckedLabel(store: Store): String {
        val t = store.lastUpdateCheckAt
        if (t <= 0L) return "확인한 적 없음"
        return SimpleDateFormat("MM/dd HH:mm", Locale.getDefault()).format(Date(t))
    }

    /** 설정 화면의 "지금 업데이트 확인" 버튼 */
    fun checkManually(act: Activity, store: Store, onDone: () -> Unit) {
        act.toast("업데이트 확인 중...")
        UpdateManager.checkForUpdate(act.applicationContext, store, manual = true) { state ->
            when (state) {
                UpdateFlowState.Checking -> {} // 이미 "업데이트 확인 중..." 토스트를 띄웠으므로 조용히 넘어간다
                is UpdateFlowState.UpToDate -> { onDone(); act.toast("최신 버전이에요 (${state.currentVersion})") }
                is UpdateFlowState.Available -> { onDone(); showAvailableDialog(act, store, state.release) }
                is UpdateFlowState.Failed -> {
                    onDone()
                    Ui.show(
                        AlertDialog.Builder(act).setTitle("업데이트 확인 실패")
                            .setMessage(state.message)
                            .setPositiveButton("확인", null),
                        false
                    )
                }
                else -> onDone() // Downloading/Verifying/ReadyToInstall/Idle 은 확인 단계에서는 오지 않는다
            }
        }
    }

    /** 앱 시작 시 자동 확인 (설정이 켜져 있을 때만, 세션당 한 번만 실행됨 — UpdateManager 가 보장) */
    fun autoCheckIfNeeded(act: Activity, store: Store, onDone: () -> Unit = {}) {
        UpdateManager.checkForUpdateOnceAutomatically(act.applicationContext, store) { state ->
            if (state is UpdateFlowState.Available) { onDone(); showAvailableDialog(act, store, state.release) }
            else if (state !is UpdateFlowState.Checking) onDone()
            // UpToDate/Failed 는 자동 확인에서는 조용히 넘어간다 (사용자가 요청한 게 아니므로)
        }
    }

    private fun showAvailableDialog(act: Activity, store: Store, release: ReleaseInfo) {
        val apk = release.apkAsset()
        val sizeText = apk?.let { "%.1fMB".format(it.size / 1024f / 1024f) } ?: "알 수 없음"
        val notes = release.body.trim().take(500).ifBlank { "(릴리스 설명 없음)" }
        Ui.show(
            AlertDialog.Builder(act)
                .setTitle("새 버전 ${release.versionName} 있어요")
                .setMessage("다운로드 크기: $sizeText\n\n$notes")
                .setPositiveButton("업데이트") { _, _ -> startDownload(act, store, release) }
                .setNegativeButton("나중에", null),
            false
        )
    }

    private fun startDownload(act: Activity, store: Store, release: ReleaseInfo) {
        val tc = Ui.themed(act)
        val box = Ui.vbox(tc)
        val status = Ui.text(tc, "다운로드 준비 중...")
        val bar = android.widget.ProgressBar(tc, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100; isIndeterminate = false; progress = 0
        }
        box.addView(status); box.addView(bar)
        var dialog: AlertDialog? = null
        dialog = Ui.show(
            AlertDialog.Builder(tc).setTitle("업데이트 다운로드").setView(box).setCancelable(false),
            false
        )

        UpdateManager.downloadAndVerify(act.applicationContext, release) { state ->
            when (state) {
                is UpdateFlowState.Downloading -> {
                    bar.progress = state.percent
                    val mb = { b: Long -> "%.1f".format(b / 1024f / 1024f) }
                    status.text = "다운로드 중... ${state.percent}% (${mb(state.bytesRead)}MB / ${mb(state.totalBytes)}MB)"
                }
                is UpdateFlowState.Verifying -> status.text = "체크섬 확인 중..."
                is UpdateFlowState.ReadyToInstall -> {
                    dialog?.dismiss()
                    promptInstall(act, store, File(state.filePath))
                }
                is UpdateFlowState.Failed -> {
                    dialog?.dismiss()
                    val title = if (state.code == UpdateErrorCode.CHECKSUM_MISMATCH) "체크섬 검증 실패" else "다운로드 실패"
                    Ui.show(
                        AlertDialog.Builder(act).setTitle(title).setMessage(state.message)
                            .setPositiveButton("확인", null),
                        false
                    )
                }
                else -> {} // Idle/Checking/Available/UpToDate 는 다운로드 단계에서는 오지 않는다
            }
        }
    }

    private fun promptInstall(act: Activity, store: Store, apkFile: File) {
        if (!UpdateInstaller.canInstallUnknownApps(act)) {
            Ui.show(
                AlertDialog.Builder(act).setTitle("설치 권한 필요")
                    .setMessage("'출처를 알 수 없는 앱 설치' 권한이 필요해요. 설정에서 키싱크를 허용해 주세요.")
                    .setPositiveButton("설정 열기") { _, _ -> UpdateInstaller.openUnknownAppsSettings(act) }
                    .setNegativeButton("취소", null),
                false
            )
            return
        }
        Ui.show(
            AlertDialog.Builder(act).setTitle("다운로드 완료")
                .setMessage("새 버전을 설치할까요? 기존 프로필, K2er로 가져온 키매핑, 배치 설정은 그대로 유지돼요.")
                .setPositiveButton("설치") { _, _ ->
                    // 설치 인텐트를 띄우기 직전에 기록해 둔다 — 다음 번 앱 시작 때 cleanupStaleDownloads 가
                    // 이 경로를 보고 "이미 설치를 넘긴 캐시 APK"로 간주해 나이와 무관하게 정리한다.
                    store.lastInstallRequestedApkPath = apkFile.absolutePath
                    UpdateInstaller.install(act, apkFile)
                }
                .setNegativeButton("나중에", null),
            false
        )
    }
}
