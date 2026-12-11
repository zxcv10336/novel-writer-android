#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""小说写作助手 启动图标生成：深蓝圆角底 + 金色书本 + 钢笔。
输出 5 档 mipmap PNG（48/72/96/144/192px），覆盖 mdpi/hdpi/xhdpi/xxhdpi/xxxhdpi。
"""
from PIL import Image, ImageDraw

OUT = "app/src/main/res"  # 相对仓库根目录

DARK = (19, 23, 34)      # 深蓝黑底
DARK2 = (30, 37, 54)     # 底渐变亮部
GOLD = (232, 181, 74)    # 暖金
GOLD2 = (246, 210, 132)  # 浅金（右页）
PEN = (240, 232, 214)    # 笔身白

def draw_icon(size):
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    s = size / 48.0  # 缩放因子（以 48 视口为基准）

    # 圆角底（直径 40/48，圆角 10/48）
    d.rounded_rectangle([2*s, 2*s, 46*s, 46*s], radius=10*s, fill=DARK)
    # 底部略亮渐变：叠加一个低透明度圆角（模拟渐变）
    overlay = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    od = ImageDraw.Draw(overlay)
    od.rounded_rectangle([2*s, 2*s, 46*s, 30*s], radius=10*s, fill=DARK2 + (110,))
    img = Image.alpha_composite(img, overlay)
    d = ImageDraw.Draw(img)

    # 书本（两页）
    d.rounded_rectangle([13*s, 11*s, 22.5*s, 33*s], radius=2*s, fill=GOLD)     # 左页
    d.rounded_rectangle([25.5*s, 11*s, 35*s, 33*s], radius=2*s, fill=GOLD2)    # 右页
    d.rectangle([22.5*s, 11*s, 25.5*s, 33*s], fill=DARK)                       # 书脊
    # 书页上的文字线（浅色横线，示意正文）
    for y in (16.5, 20.5, 24.5):
        d.rectangle([15.5*s, y*s, 21*s, (y+1.4)*s], fill=(120, 92, 40, 160))
    for y in (16.5, 20.5, 24.5):
        d.rectangle([27*s, y*s, 33*s, (y+1.4)*s], fill=(120, 92, 40, 140))
    # 右页翻角
    d.polygon([(35*s, 33*s), (35*s, 29.5*s), (31*s, 33*s)], fill=(120, 92, 40, 200))

    # 钢笔（斜放，从书右下伸向左上）
    d.line([(32*s, 36*s), (41.5*s, 14*s)], fill=PEN, width=int(3*s))
    d.line([(32*s, 36*s), (41.5*s, 14*s)], fill=(180, 168, 150), width=int(1*s))
    # 笔尖（金色三角）
    d.polygon([(41.5*s, 14*s), (43.5*s, 11*s), (40.2*s, 12.2*s)], fill=GOLD)

    return img

SIZES = [("mdpi", 48), ("hdpi", 72), ("xhdpi", 96), ("xxhdpi", 144), ("xxxhdpi", 192)]
for name, px in SIZES:
    icon = draw_icon(px)
    path = "{}/mipmap-{}/ic_launcher.png".format(OUT, name)
    icon.save(path, "PNG")
    print("wrote", path, icon.size)
