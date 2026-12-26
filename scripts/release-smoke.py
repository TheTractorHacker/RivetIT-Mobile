#!/usr/bin/env python3
"""Drives the MINIFIED release build against a stand-in server on this machine.

It launches the app, connects and signs in, checks that an error message sent by the server
reaches the screen (R8 once removed it), then restarts the app and checks it is still signed in.

Run by release-smoke.sh after it has installed the release APK. Standard library, openssl and adb.
The stand-in's data is made up.
"""
import hashlib
import json
import os
import re
import ssl
import subprocess
import sys
import tempfile
import threading
import time
import xml.etree.ElementTree as ET
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

PKG = "com.foleyit.itflow.internal"
ADB = os.environ.get("ADB", "adb")
PORT = int(os.environ.get("SMOKE_PORT", "18443"))
# Words the app never produces itself, so seeing them means the server's message got through.
MARKER = "Smoke server message 7Q4"


class Handler(BaseHTTPRequestHandler):
    def reply(self, code, body):
        data = json.dumps(body).encode()
        self.send_response(code)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)

    def route(self):
        return self.path.split("?")[0].split("/api/v1/")[-1]

    def do_GET(self):
        route = self.route()
        if route == "auth":
            self.reply(200, {})
        elif route == "dashboard":
            self.reply(200, {"my_open": 0, "all_open": 0, "overdue": 0, "unread": 0, "queue": []})
        elif route == "tickets":
            self.reply(400, {"error": MARKER})
        else:
            self.reply(404, {"error": "not here"})

    def do_POST(self):
        self.rfile.read(int(self.headers.get("Content-Length") or 0))
        if self.route() == "auth":
            self.reply(200, {"token": "smoke-token", "user": {
                "id": 1, "name": "Smoke Tester", "email": "smoke@example.com", "type": 1}})
        else:
            self.reply(404, {"error": "not here"})

    def log_message(self, *args):
        pass


def serve(cert, key):
    server = ThreadingHTTPServer(("127.0.0.1", PORT), Handler)
    context = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
    context.load_cert_chain(cert, key)
    server.socket = context.wrap_socket(server.socket, server_side=True)
    threading.Thread(target=server.serve_forever, daemon=True).start()


def adb(*args):
    return subprocess.run([ADB, *args], capture_output=True, text=True, errors="replace",
                          timeout=180).stdout


def nodes():
    adb("shell", "rm", "-f", "/sdcard/smoke.xml")
    adb("shell", "uiautomator", "dump", "/sdcard/smoke.xml")
    try:
        root = ET.fromstring(adb("exec-out", "cat", "/sdcard/smoke.xml"))
    except ET.ParseError:
        return []
    found = []
    for node in root.iter("node"):
        left, top, right, bottom = map(int, re.findall(r"\d+", node.get("bounds", "[0,0][0,0]")))
        found.append(((node.get("text") or node.get("content-desc") or ""),
                      node.get("class", ""), (left + right) // 2, (top + bottom) // 2))
    return found


def find(pattern=None, field=False):
    return [n for n in nodes()
            if (not field or n[1].endswith("EditText")) and (pattern is None or re.search(pattern, n[0]))]


def fail(message):
    print(f"FAIL: {message}")
    print(adb("logcat", "-d", "-b", "crash")[:4000])
    sys.exit(1)


def check_alive():
    if f"Process: {PKG}" in adb("logcat", "-d", "-b", "crash"):
        fail("fatal exception in the release build")


def wait(pattern=None, field=False, seconds=150):
    end = time.time() + seconds
    while time.time() < end:
        found = find(pattern, field)
        if found:
            return found
        check_alive()
        # A slow emulator can report another app as hung over the top of ours.
        for dialog in find("^Wait$"):
            tap(dialog)
        time.sleep(2)
    fail(f"never saw {pattern or 'a text field'}; on screen: {[n[0] for n in nodes() if n[0]]}")


def tap(node, pause=2):
    adb("shell", "input", "tap", str(node[2]), str(node[3]))
    time.sleep(pause)


def hide_keyboard():
    # Back with no keyboard showing would leave the screen or close the dialog.
    if "mInputShown=true" in adb("shell", "dumpsys", "input_method"):
        adb("shell", "input", "keyevent", "4")
        time.sleep(2)


def type_into(node, text):
    tap(node)
    adb("shell", "input", "keyevent", "123")  # end of line
    adb("shell", "input", "text", text)
    time.sleep(2)


def restart():
    adb("shell", "am", "force-stop", PKG)
    adb("logcat", "-b", "all", "-c")
    adb("shell", "monkey", "-p", PKG, "-c", "android.intent.category.LAUNCHER", "1")
    time.sleep(8)
    check_alive()


def sign_in(fingerprint):
    type_into(wait(field=True)[0], f"10.0.2.2:{PORT}")
    hide_keyboard()
    tap(wait("^Connect$")[-1], 4)
    # The certificate dialog asks for the last three bytes of the fingerprint.
    wait("^Untrusted Certificate$")
    tap(wait(field=True)[-1])
    for char in fingerprint[-8:]:
        adb("shell", "input", "text", char)
        time.sleep(0.5)
    hide_keyboard()
    tap(wait("^Trust & Connect$")[-1], 4)
    wait("^Username or email$")
    type_into(wait(field=True)[0], "smoke@example.com")
    type_into(wait(field=True)[1], "smoke-password")
    hide_keyboard()
    tap(wait("^Sign [Ii]n$")[-1], 6)


def main():
    with tempfile.TemporaryDirectory() as tmp:
        cert, key = os.path.join(tmp, "cert.pem"), os.path.join(tmp, "key.pem")
        subprocess.run(["openssl", "req", "-x509", "-newkey", "rsa:2048", "-nodes", "-days", "2",
                        "-subj", "/CN=10.0.2.2", "-addext", "subjectAltName=IP:10.0.2.2",
                        "-keyout", key, "-out", cert], check=True, capture_output=True)
        with open(cert) as handle:
            digest = hashlib.sha256(ssl.PEM_cert_to_DER_cert(handle.read())).hexdigest().upper()
        serve(cert, key)

        print("Launch, connect and sign in")
        adb("shell", "pm", "grant", PKG, "android.permission.POST_NOTIFICATIONS")
        # On a slow runner "isn't responding" boxes (often the launcher's) cover the app under test.
        # Crashes are still read from the log, and a hung app still times out below.
        adb("shell", "settings", "put", "global", "hide_error_dialogs", "1")
        restart()
        sign_in(":".join(digest[i:i + 2] for i in range(0, len(digest), 2)))
        tickets = wait("^Tickets$")

        print("A server error message reaches the screen")
        tap(max(tickets, key=lambda n: n[3]), 3)
        wait(re.escape(MARKER))

        print("Restart: still signed in")
        restart()
        wait("^Tickets$")
        if find("^Username or email$"):
            fail("signed out by a restart")
    print("OK: minified release build launched, showed the server's message and stayed signed in")


if __name__ == "__main__":
    main()
