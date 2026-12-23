#!/usr/bin/env python3
"""A stand-in RomM server for the walk: a dozen made-up games with drawn covers, and files that arrive slowly enough to be seen
arriving. It answers what the app asks (domain/catalog/Romm.kt): the list, a cover, a game's file. Usage: fake_romm.py <port> <covers>"""
import json
import os
import re
import sys
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import parse_qs, unquote, urlparse

PORT, COVERS = int(sys.argv[1]), sys.argv[2]
GAMES = [(n, slug, ext) for slug, ext, names in (
    ("gba", "gba", ["Kite Season", "Harvest Relay", "Copper Canyon", "Night Ferry"]), ("snes", "sfc", ["Glacier Run", "Tin Soldier Saga", "Paper Kingdom"]),
    ("n64", "z64", ["Cloudline", "Rocket Orchard"]), ("nds", "nds", ["Pocket Harbor", "Signal Garden"]), ("psx", "chd", ["Asphalt Letters"])) for n in names]
SIZE, SPEED = 6 << 20, 700 << 10  # bytes, and bytes a second


def item(i):
    name, slug, ext = GAMES[i]
    return {"id": i + 1, "name": name, "fs_name": f"{name}.{ext}", "fs_name_no_ext": name, "fs_size_bytes": SIZE, "platform_slug": slug, "platform_fs_slug": slug,
            "platform_display_name": slug.upper(), "path_cover_large": f"/cover/{i + 1}.jpg", "path_cover_small": f"/cover/{i + 1}.jpg", "has_multiple_files": False,
            "summary": f"{name} is made up for this walk: a stand-in with a drawn cover and an empty file."}


class Romm(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"

    def send(self, kind, body):
        self.send_response(200)
        self.send_header("Content-Type", kind)
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def do_GET(self):
        url = urlparse(self.path)
        if url.path == "/api/roms":
            q = parse_qs(url.query)
            at, n = int(q.get("offset", ["0"])[0]), int(q.get("limit", ["50"])[0])
            return self.send("application/json", json.dumps({"items": [item(i) for i in range(len(GAMES))][at:at + n], "total": len(GAMES)}).encode())
        found = re.match(r"/cover/(\d+)\.jpg", url.path)
        if found:
            path = os.path.join(COVERS, GAMES[int(found[1]) - 1][0] + ".jpg")
            if os.path.isfile(path):
                return self.send("image/jpeg", open(path, "rb").read())
        if re.match(r"/api/roms/\d+/content/", unquote(url.path)):
            self.send_response(200)
            self.send_header("Content-Type", "application/octet-stream")
            self.send_header("Content-Length", str(SIZE))
            self.end_headers()
            piece = bytes(SPEED // 10)
            left = SIZE
            while left > 0:
                self.wfile.write(piece[:min(left, len(piece))])
                left -= len(piece)
                time.sleep(0.1)
            return None
        self.send_response(404)
        self.send_header("Content-Length", "0")
        self.end_headers()
        return None

    def log_message(self, *args):
        print("romm:", self.command, self.path, flush=True)


if __name__ == "__main__":
    ThreadingHTTPServer(("0.0.0.0", PORT), Romm).serve_forever()
