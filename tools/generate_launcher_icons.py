#!/usr/bin/env python3
"""키싱크(KeySync) 런처 아이콘 PNG 리소스 생성 스크립트.

정사각형(또는 거의 정사각형)의 원본 아이콘 이미지 한 장으로부터
res/mipmap-mdpi .. mipmap-xxxhdpi 에 필요한 ic_launcher.png / ic_launcher_round.png
(레거시, API 25 이하 및 폴백용)와 ic_launcher_foreground.png
(API 26+ 어댑티브 아이콘 전경, 108dp 캔버스 안 72dp 안전 영역에 인셋)를 모두 생성한다.

요구 사항: Pillow (`pip install --break-system-packages pillow`)

사용법:
    python3 tools/generate_launcher_icons.py <원본 이미지 경로>

원본 이미지가 정사각형이 아니면 자동으로 중앙 기준 정사각형으로 크롭한다.
배경(바깥 여백) 색은 네 모서리 픽셀의 평균으로 추출해서 콘솔에 출력하는데,
이 값을 app/src/main/res/values/colors.xml 의 `ic_launcher_background` 색상과
맞춰 두면(필요시 수동으로 반영) 어댑티브 아이콘 배경과 이미지 여백이 자연스럽게
이어진다.

이 스크립트는 res/ 아래에 PNG만 생성한다. ic_launcher.xml / ic_launcher_round.xml
(mipmap-anydpi-v26) 과 AndroidManifest.xml의 android:icon/android:roundIcon 설정은
이미 @mipmap/ic_launcher, @mipmap/ic_launcher_round, @mipmap/ic_launcher_foreground,
@color/ic_launcher_background 를 참조하도록 구성되어 있으므로 다시 손댈 필요 없다.
"""
import os
import sys

from PIL import Image, ImageDraw

RES_DIR = os.path.join(os.path.dirname(__file__), "..", "app", "src", "main", "res")

LEGACY_SIZES = {
    "mipmap-mdpi": 48,
    "mipmap-hdpi": 72,
    "mipmap-xhdpi": 96,
    "mipmap-xxhdpi": 144,
    "mipmap-xxxhdpi": 192,
}
ADAPTIVE_CANVAS = {
    "mipmap-mdpi": 108,
    "mipmap-hdpi": 162,
    "mipmap-xhdpi": 216,
    "mipmap-xxhdpi": 324,
    "mipmap-xxxhdpi": 432,
}
SAFE_ZONE_RATIO = 72 / 108  # 72dp 안전 영역 / 108dp 캔버스


def center_square(im: Image.Image) -> Image.Image:
    w, h = im.size
    if w == h:
        return im
    if h > w:
        top = (h - w) // 2
        return im.crop((0, top, w, top + w))
    left = (w - h) // 2
    return im.crop((left, 0, left + h, h))


def corner_background_color(sq: Image.Image, patch: int = 8) -> str:
    rgb = sq.convert("RGB")
    s = rgb.size[0]
    import numpy as np

    arr = np.array(rgb)
    corners = [
        arr[0:patch, 0:patch],
        arr[0:patch, s - patch : s],
        arr[s - patch : s, 0:patch],
        arr[s - patch : s, s - patch : s],
    ]
    avg = sum((c.reshape(-1, 3).mean(axis=0) for c in corners)) / 4
    return "#%02X%02X%02X" % tuple(int(round(c)) for c in avg)


def main() -> None:
    if len(sys.argv) != 2:
        print("사용법: python3 tools/generate_launcher_icons.py <원본 이미지 경로>")
        sys.exit(1)

    src_path = sys.argv[1]
    im = Image.open(src_path).convert("RGBA")
    sq = center_square(im)

    bg_hex = corner_background_color(sq)
    print(f"추출된 바깥 여백 색: {bg_hex}")
    print("  -> app/src/main/res/values/colors.xml 의 ic_launcher_background 값과 비교해 보세요.")

    for bucket, size in LEGACY_SIZES.items():
        d = os.path.join(RES_DIR, bucket)
        os.makedirs(d, exist_ok=True)
        resized = sq.resize((size, size), Image.LANCZOS)
        resized.save(os.path.join(d, "ic_launcher.png"))

        mask = Image.new("L", (size, size), 0)
        ImageDraw.Draw(mask).ellipse((0, 0, size, size), fill=255)
        round_img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
        round_img.paste(resized, (0, 0), mask)
        round_img.save(os.path.join(d, "ic_launcher_round.png"))

    for bucket, canvas in ADAPTIVE_CANVAS.items():
        d = os.path.join(RES_DIR, bucket)
        os.makedirs(d, exist_ok=True)
        safe = round(canvas * SAFE_ZONE_RATIO)
        fg_art = sq.resize((safe, safe), Image.LANCZOS)
        fg_canvas = Image.new("RGBA", (canvas, canvas), (0, 0, 0, 0))
        off = (canvas - safe) // 2
        fg_canvas.paste(fg_art, (off, off), fg_art)
        fg_canvas.save(os.path.join(d, "ic_launcher_foreground.png"))

    print("완료: mipmap-mdpi .. mipmap-xxxhdpi 에 ic_launcher.png / ic_launcher_round.png / ic_launcher_foreground.png 생성됨.")


if __name__ == "__main__":
    main()
