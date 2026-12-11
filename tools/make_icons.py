# 给砚台生成安卓图标
# 自适应图标：把画稿放大到 112% 盖满 108dp 画布，圆角露到画布外，遮罩怎么切都不会露出透明角
# 传统图标（API 26 以下）：自己套一个圆角矩形遮罩
from PIL import Image, ImageDraw

SRC = r'D:\Downloads\砚台_i.png'
RES = r'D:\AndroidDev\write\app\src\main\res'

FG = {'mdpi': 108, 'hdpi': 162, 'xhdpi': 216, 'xxhdpi': 324, 'xxxhdpi': 432}
LEG = {'mdpi': 48, 'hdpi': 72, 'xhdpi': 96, 'xxhdpi': 144, 'xxxhdpi': 192}

OVERSCAN = 1.12


def fill_square(src, px):
    """把 src 放大到能盖满 px 见方（按 112% 溢出），居中裁切"""
    w, h = src.size
    target = px * OVERSCAN
    scale = target / min(w, h)
    nw, nh = int(round(w * scale)), int(round(h * scale))
    big = src.resize((nw, nh), Image.LANCZOS)
    left = (nw - px) // 2
    top = (nh - px) // 2
    return big.crop((left, top, left + px, top + px))


def rounded(im, radius_ratio=0.225, supersample=4):
    px = im.size[0]
    big = px * supersample
    canvas = im.resize((big, big), Image.LANCZOS)
    mask = Image.new('L', (big, big), 0)
    d = ImageDraw.Draw(mask)
    r = int(big * radius_ratio)
    d.rounded_rectangle([0, 0, big - 1, big - 1], radius=r, fill=255)
    canvas.putalpha(mask)
    return canvas.resize((px, px), Image.LANCZOS)


src = Image.open(SRC).convert('RGBA')

for name, px in FG.items():
    fill_square(src, px).save(rf'{RES}\mipmap-{name}\ic_launcher_fg.png')

for name, px in LEG.items():
    rounded(fill_square(src, px)).save(rf'{RES}\mipmap-{name}\ic_launcher.png')

print('icons done')
