#!/usr/bin/env python3
"""Walks through the release build on an emulator like a new student would."""
import os, re, subprocess, sys, time
import xml.etree.ElementTree as ET

PKG = "com.shikhi.education"
APK, SHOTS = sys.argv[1], sys.argv[2]
EMAIL, PASSWORD = os.environ["E2E_EMAIL"], os.environ["E2E_PASSWORD"]
os.makedirs(SHOTS, exist_ok=True)


def adb(*args, timeout=60, check=False, binary=False):
    r = subprocess.run(["adb", *args], capture_output=True, timeout=timeout)
    if check and r.returncode:
        raise RuntimeError(f"adb {args[0]} failed: {r.stderr.decode()[:300]}")
    return r.stdout if binary else r.stdout.decode("utf-8", "replace")


def nodes():
    for _ in range(6):
        adb("shell", "rm", "-f", "/sdcard/ui.xml")
        adb("shell", "uiautomator", "dump", "/sdcard/ui.xml")
        raw = adb("exec-out", "cat", "/sdcard/ui.xml")
        try:
            out = []
            for n in ET.fromstring(raw[raw.index("<"):]).iter("node"):
                b = list(map(int, re.findall(r"-?\d+", n.get("bounds"))))
                out.append({"text": n.get("text") or "", "desc": n.get("content-desc") or "", "cls": n.get("class"),
                            "x": (b[0] + b[2]) // 2, "y": (b[1] + b[3]) // 2, "h": b[3] - b[1], "enabled": n.get("enabled") == "true"})
            return out
        except (ET.ParseError, ValueError):
            time.sleep(1)
    raise RuntimeError("could not read the screen")


def crash_check():
    log = adb("logcat", "-d", "-b", "crash")
    if PKG in log:
        print(log[-4000:])
        sys.exit("::error::The app crashed")


def match(n, text, exact):
    return n["h"] > 0 and any(v == text if exact else text in v for v in (n["text"], n["desc"]))


def find(text, exact=False, wait=20, scroll=False):
    end = time.time() + wait
    while True:
        hit = [n for n in nodes() if match(n, text, exact)]
        if hit:
            return hit[-1] if exact else hit[0]
        if time.time() > end:
            crash_check()
            shot("failure")
            print([n["text"] or n["desc"] for n in nodes() if n["text"] or n["desc"]])
            sys.exit(f"::error::Not found on screen: {text}")
        if scroll:
            swipe()
        time.sleep(0.7)


def swipe(up=True):
    a, b = (1500, 900) if up else (900, 1500)
    adb("shell", "input", "swipe", "540", str(a), "540", str(b), "400")


def tap(text, **kw):
    n = find(text, **kw)
    adb("shell", "input", "tap", str(n["x"]), str(n["y"]))
    time.sleep(1)


def fields():
    return [n for n in nodes() if n["cls"] == "android.widget.EditText"]


def fill(index, value):
    f = fields()[index]
    adb("shell", "input", "tap", str(f["x"]), str(f["y"]))
    time.sleep(0.6)
    adb("shell", "input", "text", value)
    time.sleep(0.6)


def fill_label(label, value):
    tap(label, exact=True, scroll=True)
    adb("shell", "input", "text", value)
    time.sleep(0.6)


def shot(name):
    time.sleep(0.8)
    with open(f"{SHOTS}/{name}.png", "wb") as f:
        f.write(adb("exec-out", "screencap", "-p", binary=True))


def back():
    adb("shell", "input", "keyevent", "4")
    time.sleep(1)


def step(name):
    crash_check()
    print(f"✔ {name}", flush=True)


def answer_all(count, shot_name):
    for i in range(count):
        # Vary the choice so that both right and wrong answers occur.
        tap("কখগঘ"[i % 4], exact=True)
        if i == 0:
            shot(shot_name)
        tap("জমা দাও" if i == count - 1 else "পরের", exact=True)
    find("জমা দেবে?")
    tap("জমা দাও", exact=True)


adb("shell", "settings", "put", "secure", "show_ime_with_hard_keyboard", "0")
adb("install", "-r", APK, timeout=300, check=True)
adb("logcat", "-b", "all", "-c")
adb("shell", "am", "start", "-W", "-n", f"{PKG}/.MainActivity", timeout=90)
find("লগইন করো", wait=60)
shot("01-login")
step("login screen in Bangla")

tap("অ্যাকাউন্ট খোলো", exact=True)
find("নতুন অ্যাকাউন্ট খোলো")
fill_label("পূর্ণ নাম", "Test%sStudent")
fill_label("ডাকনাম (লিডারবোর্ডে দেখাবে)", "Tester")
tap("৮", exact=True, scroll=True)
shot("02-register")
fill_label("ইমেইল", EMAIL)
fill_label("পাসওয়ার্ড", PASSWORD)
fill_label("পাসওয়ার্ড আবার লেখো", PASSWORD)
tap("অ্যাকাউন্ট তৈরি করো", exact=True, scroll=True)
find("স্বাগতম", wait=60)
shot("03-home")
step("registration and profile saved, home screen")

tap("পড়া", exact=True)
find("অনুশীলন প্রশ্ন", wait=40)
shot("04-subjects")
tap("গণিত", exact=True, scroll=True)
find("অনুশীলন সেট", wait=30, scroll=True)
shot("05-practice-sets")
tap("অনুশীলন সেট")
find("অনুশীলন শুরু করো", scroll=True, wait=40)
tap("৫", exact=True)
tap("অনুশীলন শুরু করো", scroll=True)
find("প্রশ্ন ১", wait=20)
answer_all(5, "06-practice-question")
find("তোমার ফলাফল")
shot("07-practice-result")
swipe()
shot("08-practice-review")
step("offline question bank practice")
back(); back(); back()

tap("পরীক্ষা", exact=True)
find("আজকের চ্যালেঞ্জ")
shot("09-exams")
tap("আজকের চ্যালেঞ্জ", exact=True)
find("পরীক্ষা শুরু করো", wait=40)
shot("10-exam-intro")
tap("পরীক্ষা শুরু করো", exact=True)
find("প্রশ্ন ১", wait=40)
answer_all(10, "11-exam-question")
find("তোমার ফলাফল", wait=60)
shot("12-exam-result")
step("daily exam graded by the server")
subprocess.run(["node", "scripts/e2e-student.mjs", "verify"], check=True)
tap("লিডারবোর্ড দেখো", scroll=True)
find("তোমার অবস্থান", wait=40)
shot("13-leaderboard")
step("leaderboard")
back(); back()

tap("আমার অগ্রগতি", scroll=True)
find("গত ৭ দিন", scroll=True)
shot("14-progress")
step("progress")
back()

tap("AI টিউটর", exact=True)
find("AI টিউটর এখনো চালু হয়নি", wait=40)
tap("সেটিংস", exact=True)
find("Groq API key", scroll=True)
swipe(); time.sleep(1)
fill(0, os.environ["GROQ_API_KEY"].strip())
tap("সংরক্ষণ", scroll=True)
find("Key সংরক্ষিত আছে")
shot("15-settings")
back()
tap("হোম", exact=True)
tap("AI টিউটর", exact=True)
tap("ভগ্নাংশ যোগ করার নিয়ম শেখাও", wait=40)
find("ভুল মনে হচ্ছে?", wait=90, scroll=True)
shot("16-tutor")
step("AI tutor answered with the student's own key")

tap("প্রোফাইল", exact=True)
find("নির্ভুলতা", scroll=True)
shot("17-profile")
tap("সেটিংস", exact=True, scroll=True)
tap("ডার্ক", exact=True)
shot("18-dark")
back()
tap("লগআউট", exact=True, scroll=True)
find("বাতিল")
tap("লগআউট", exact=True)
find("পাসওয়ার্ড ভুলে গেছ?", wait=40)
fill(0, EMAIL); fill(1, PASSWORD)
tap("লগইন", exact=True)
find("স্বাগতম", wait=60)
step("sign out and sign in again")

tap("প্রোফাইল", exact=True)
tap("সেটিংস", exact=True, scroll=True)
tap("অ্যাকাউন্ট মুছে ফেলো", scroll=True, exact=True)
find("বাতিল")
tap("অ্যাকাউন্ট মুছে ফেলো", exact=True)
# Only the login screen has this link; "লগইন করো" also occurs in an error message.
find("পাসওয়ার্ড ভুলে গেছ?", wait=60)
subprocess.run(["node", "scripts/e2e-student.mjs", "gone"], check=True)
step("account deleted from the app, confirmed on the server")
print("End-to-end test passed.")
