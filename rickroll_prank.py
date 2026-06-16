import os
import platform
import subprocess
import sys
import tempfile
import urllib.request

from pynput import mouse

AUDIO_URL = "https://www.youtube.com/watch?v=dQw4w9WgXcQ"
LOCAL_AUDIO = os.path.join(tempfile.gettempdir(), "rickroll_prank.mp3")


def download_audio():
    if not os.path.exists(LOCAL_AUDIO):
        print("[*] Downloading audio...")
        try:
            urllib.request.urlretrieve(AUDIO_URL, LOCAL_AUDIO)
            print("[+] Audio saved to", LOCAL_AUDIO)
        except Exception as e:
            print(f"[!] Download error: {e}")


def play_audio():
    try:
        system = platform.system()
        if system == "Windows":
            os.startfile(LOCAL_AUDIO)
        elif system == "Darwin":
            subprocess.Popen(["open", LOCAL_AUDIO])
        else:
            subprocess.Popen(["xdg-open", LOCAL_AUDIO])
    except Exception as e:
        print(f"[!] Playback error: {e}")


def on_click(x, y, button, pressed):
    if pressed and button == mouse.Button.left:
        print(f"[*] Click at ({x}, {y}) — playing rickroll!")
        play_audio()


def main():
    download_audio()
    print("[+] Rickroll prank active! Left-click anywhere to trigger.")
    print("[+] Press Ctrl+C in this terminal to stop.")
    with mouse.Listener(on_click=on_click) as listener:
        listener.join()


if __name__ == "__main__":
    main()
