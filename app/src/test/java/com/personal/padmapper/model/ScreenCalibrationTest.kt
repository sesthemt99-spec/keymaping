package com.personal.padmapper.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class ScreenCalibrationTest {

    private val EPS = 0.01f
    private fun assertNear(expected: Float, actual: Float, msg: String) =
        assertTrue("$msg: expected≈$expected actual=$actual", abs(expected - actual) < EPS)

    // ── 실제 기기들을 대표하는 화면 크기 (px) ──
    private val phone = ScreenCalibration.ScreenSize(1080, 2340)              // 세로 폰 (19.5:9)
    private val phoneLandscape = ScreenCalibration.ScreenSize(2340, 1080)
    private val smallTabletLandscape = ScreenCalibration.ScreenSize(1920, 1200) // 소형 태블릿 (16:10)
    private val largeTabletLandscape = ScreenCalibration.ScreenSize(3040, 1904) // Y700 류 대형 태블릿
    private val wideExternalMonitor = ScreenCalibration.ScreenSize(3440, 1440)  // 21:9 와이드 외부 모니터
    private val fhdLandscape = ScreenCalibration.ScreenSize(1920, 1080)
    private val qhdLandscape = ScreenCalibration.ScreenSize(2560, 1440)         // FHD 와 같은 16:9 비율, 해상도만 큼

    @Test fun aspectAdjustIsIdentityWhenAspectRatioUnchanged() {
        // 같은 종횡비(16:9)면 해상도만 커져도(FHD → QHD) 좌표는 그대로 유지돼야 한다
        val (nx, ny) = ScreenCalibration.aspectAdjust(0.97f, 0.5f, fhdLandscape, qhdLandscape)
        assertNear(0.97f, nx, "x")
        assertNear(0.5f, ny, "y")
    }

    @Test fun aspectAdjustCentersAreUnaffected() {
        val (nx, ny) = ScreenCalibration.aspectAdjust(0.5f, 0.5f, largeTabletLandscape, phone)
        assertNear(0.5f, nx, "center x")
        assertNear(0.5f, ny, "center y")
    }

    @Test fun aspectAdjustPullsEdgeButtonCloserToCenterOnWiderScreen() {
        // 대형 태블릿(가로)에서 거의 오른쪽 끝(0.96)에 있던 버튼이, 훨씬 더 넓은 외부 모니터로
        // 옮겨지면 "중심에서의 물리적 거리(짧은 변 기준)"를 유지하려다 보니 상대적으로 중심에
        // 더 가까워져야 한다(화면이 넓어진 만큼 쓸데없이 더 밀려나지 않아야 함).
        val (nx, _) = ScreenCalibration.aspectAdjust(0.96f, 0.5f, largeTabletLandscape, wideExternalMonitor)
        assertTrue("더 넓은 화면에서는 중심과의 상대 거리가 줄어들어야 함 (nx=$nx)", nx < 0.96f)
        assertTrue("그래도 중심보다는 오른쪽에 있어야 함", nx > 0.5f)
    }

    @Test fun aspectAdjustSwapsAxesOnOrientationChange() {
        // 가로 화면의 "오른쪽 끝, 수직 중앙" 버튼은 세로 화면으로 가면 "아래쪽 끝, 수평 중앙"이 된다
        val (nx, ny) = ScreenCalibration.aspectAdjust(0.96f, 0.5f, largeTabletLandscape, phone)
        assertNear(0.5f, nx, "가로→세로 전환 후 x(수평 중앙)")
        assertTrue("가로→세로 전환 후 아래쪽으로 이동해야 함 (ny=$ny)", ny > 0.5f)
    }

    @Test fun aspectAdjustRoundTripsThroughOrientationSwapTwice() {
        // 가로 → 세로 → 다시 가로로 돌아오면 원래 좌표로 복원되어야 한다(같은 기기 기준)
        val (mx, my) = ScreenCalibration.aspectAdjust(0.82f, 0.30f, largeTabletLandscape, phone)
        val (bx, by) = ScreenCalibration.aspectAdjust(mx, my, phone, largeTabletLandscape)
        assertNear(0.82f, bx, "왕복 후 x")
        assertNear(0.30f, by, "왕복 후 y")
    }

    @Test fun marginForClampsOversizedControlToHalf() {
        val (mx, my) = ScreenCalibration.marginFor(5f, phone) // 터무니없이 큰 size
        assertEquals(0.5f, mx, 1e-6f)
        assertEquals(0.5f, my, 1e-6f)
    }

    @Test fun marginForIsSmallerOnLongAxisThanShortAxis() {
        // 세로로 긴 폰(short=1080=width, long=2340=height)에서 stick 반경(0.11)의 여백은
        // 가로(짧은 변 자체) 쪽이 세로(긴 변)쪽보다 비율상 더 커야 한다
        val (mx, my) = ScreenCalibration.marginFor(0.11f, phone)
        assertTrue("가로 여백(mx=$mx)이 세로 여백(my=$my)보다 커야 함", mx > my)
    }

    @Test fun clampToBoundsPullsPointsInsideSafeArea() {
        val (x, y) = ScreenCalibration.clampToBounds(0.99f, 0.01f, 0.1f, 0.2f)
        assertEquals(0.9f, x, 1e-6f)
        assertEquals(0.2f, y, 1e-6f)
    }

    @Test fun clampToBoundsLeavesInBoundsPointsUntouched() {
        val (x, y) = ScreenCalibration.clampToBounds(0.5f, 0.5f, 0.1f, 0.1f)
        assertEquals(0.5f, x, 1e-6f)
        assertEquals(0.5f, y, 1e-6f)
    }

    @Test fun calibrateSkipsAspectAdjustWhenRefIsNull() {
        // 기준 화면 정보가 없으면(예전 데이터) 종횡비 보정은 건너뛰고 경계 보정만 적용한다
        val (x, y) = ScreenCalibration.calibrate(0.97f, 0.5f, 0.05f, null, phone)
        val (mx, _) = ScreenCalibration.marginFor(0.05f, phone)
        assertEquals((0.97f).coerceIn(mx, 1f - mx), x, 1e-6f)
        assertEquals(0.5f, y, 1e-6f)
    }

    @Test fun calibrateNeverPlacesControlOutsideSafeAreaAcrossManyScreenCombos() {
        val screens = listOf(phone, phoneLandscape, smallTabletLandscape, largeTabletLandscape, wideExternalMonitor, fhdLandscape, qhdLandscape)
        val points = listOf(0.0f to 0.0f, 1.0f to 1.0f, 0.97f to 0.03f, 0.5f to 0.5f, 0.02f to 0.95f)
        for (ref in screens) for (cur in screens) for ((x, y) in points) {
            val (nx, ny) = ScreenCalibration.calibrate(x, y, 0.08f, ref, cur)
            val (mx, my) = ScreenCalibration.marginFor(0.08f, cur)
            assertTrue("x=$nx 가 안전영역[$mx,${1 - mx}] 밖임 (ref=$ref cur=$cur src=$x,$y)", nx in mx..(1f - mx))
            assertTrue("y=$ny 가 안전영역[$my,${1 - my}] 밖임 (ref=$ref cur=$cur src=$x,$y)", ny in my..(1f - my))
        }
    }

    @Test fun calibrateLayoutProducesIndependentCopyAndTransformsMacroSteps() {
        val original = Layout(
            controls = mutableListOf(
                Control(type = CType.TAP, x = 0.9f, y = 0.5f, size = 0.05f),
                Control(
                    type = CType.MACRO, x = 0.9f, y = 0.5f, size = 0.05f,
                    steps = mutableListOf(MacroStep(0.9f, 0.5f), MacroStep(0.95f, 0.55f))
                )
            )
        )
        val calibrated = ScreenCalibration.calibrateLayout(original, largeTabletLandscape, phone)

        // 원본은 전혀 바뀌지 않아야 한다
        assertEquals(0.9f, original.controls[0].x, 1e-6f)
        assertEquals(0.9f, original.controls[1].steps[0].x, 1e-6f)

        // 가로→세로 전환이므로 매크로 지점 좌표도 함께 옮겨졌어야 한다(원래 값 그대로 남아있지 않음)
        assertTrue(calibrated.controls[1].steps[0].x != 0.9f || calibrated.controls[1].steps[0].y != 0.5f)
        assertTrue(calibrated.controls[1].steps[1].x != 0.95f || calibrated.controls[1].steps[1].y != 0.55f)
    }

    @Test fun calibrateLayoutKeepsSceneNamesAndControlCount() {
        val original = Layout(
            sceneNames = mutableListOf("기본", "에임"),
            controls = mutableListOf(Control(type = CType.TAP), Control(type = CType.STICK))
        )
        val calibrated = ScreenCalibration.calibrateLayout(original, fhdLandscape, phone)
        assertEquals(original.sceneNames, calibrated.sceneNames)
        assertEquals(original.controls.size, calibrated.controls.size)
    }

    @Test fun screenSizeNeverThrowsOnNonPositiveDimensions() {
        val s = ScreenCalibration.ScreenSize(0, -5)
        assertEquals(1, s.safeW); assertEquals(1, s.safeH)
        assertEquals(1f, s.shortSide, 1e-6f)
    }
}
