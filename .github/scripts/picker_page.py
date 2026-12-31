#!/usr/bin/env python3
"""Prints a page for the art picker's test in place of Google Images' (LibraryTestReceiver, "page"), as a data: address: a search field, and
two drawn pictures marked up as Google's results are. Google takes a test phone for a robot now and then, and shows it no pictures at all."""
import base64
import io
import urllib.parse

from PIL import Image, ImageDraw


def picture(sky, sun, hill):
    im = Image.new("RGB", (480, 480), sky)
    d = ImageDraw.Draw(im)
    d.ellipse((150, 90, 330, 270), fill=sun)
    d.polygon(((0, 480), (170, 250), (300, 400), (390, 320), (480, 480)), fill=hill)
    out = io.BytesIO()
    im.quantize(8, dither=Image.Dither.NONE).save(out, "PNG", optimize=True)
    return "data:image/png;base64," + base64.b64encode(out.getvalue()).decode()


def result(name, src):
    link = "https://example.invalid/imgres?" + urllib.parse.urlencode({"imgurl": src, "w": 480, "h": 480})
    return f'<a href="{link}"><img alt="{name}" src="{src}" style="width:44%;margin:2%"></a>'


page = (
    '<!doctype html><meta name=viewport content="width=device-width"><body style="margin:0;font:17px sans-serif">'
    '<input placeholder="Search here" style="width:80%;margin:12px;font-size:19px;padding:9px"><br>'
    + result("A moon", picture((52, 44, 92), (246, 226, 150), (24, 20, 44)))
    + result("A sun", picture((120, 190, 220), (250, 180, 80), (60, 120, 80)))
    + "".join(f'<p style="margin:10px 14px">Line {i} of the page' for i in range(1, 19))
)
print("data:text/html;base64," + base64.b64encode(page.encode()).decode(), end="")
