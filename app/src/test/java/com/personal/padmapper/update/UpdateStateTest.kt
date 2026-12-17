package com.personal.padmapper.update

import org.junit.Assert.assertEquals
import org.junit.Test

class UpdateStateTest {

    @Test fun percentNormalCase() {
        assertEquals(50, DownloadState.Progress(50, 100).percent)
        assertEquals(0, DownloadState.Progress(0, 100).percent)
        assertEquals(100, DownloadState.Progress(100, 100).percent)
    }

    @Test fun percentIsZeroWhenTotalUnknown() {
        // 서버가 Content-Length 를 안 주는 경우(total <= 0) 0%로 처리하고, 나누기 예외도 없어야 한다
        assertEquals(0, DownloadState.Progress(1234, 0).percent)
        assertEquals(0, DownloadState.Progress(0, -1).percent)
    }

    @Test fun percentClampsAboveHundred() {
        // 청크 전송 등으로 bytesRead 가 선언된 total 을 넘는 경우에도 100을 넘지 않아야 한다
        assertEquals(100, DownloadState.Progress(150, 100).percent)
    }

    @Test fun percentRoundsDownToWholeNumber() {
        assertEquals(33, DownloadState.Progress(1, 3).percent)
    }
}
