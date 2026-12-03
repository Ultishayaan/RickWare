import json
import threading
import time
import tkinter as tk
from tkinter import ttk, messagebox, scrolledtext
from tkinter import double
import requests
from datetime import datetime, timedelta

CONFIG_FILE = "firebase_config.json"

DEFAULT_CONFIG = {
    "database_url": "",
    "api_key": "",
    "device_id": "default",
    "mvb_entity_id": "",
    "mvb_api_key": ""
}


def load_config():
    try:
        with open(CONFIG_FILE, "r") as f:
            return json.load(f)
    except FileNotFoundError:
        save_config(DEFAULT_CONFIG)
        return DEFAULT_CONFIG.copy()


def save_config(config):
    with open(CONFIG_FILE, "w") as f:
        json.dump(config, f, indent=2)


class FirebaseSync:
    def __init__(self, database_url, api_key):
        self.base_url = database_url.rstrip("/")
        self.api_key = api_key

    def get(self, path=""):
        url = f"{self.base_url}/{path}.json"
        if self.api_key:
            url += f"?auth={self.api_key}"
        resp = requests.get(url, timeout=10)
        resp.raise_for_status()
        return resp.json()

    def put(self, path, data):
        url = f"{self.base_url}/{path}.json"
        if self.api_key:
            url += f"?auth={self.api_key}"
        resp = requests.put(url, json=data, timeout=10)
        resp.raise_for_status()
        return resp.json()

    def patch(self, path, data):
        url = f"{self.base_url}/{path}.json"
        if self.api_key:
            url += f"?auth={self.api_key}"
        resp = requests.patch(url, json=data, timeout=10)
        resp.raise_for_status()
        return resp.json()

    def delete(self, path):
        url = f"{self.base_url}/{path}.json"
        if self.api_key:
            url += f"?auth={self.api_key}"
        resp = requests.delete(url, timeout=10)
        resp.raise_for_status()


class MyViewBoardAPI:
    BASE_URL = "https://oapi.myviewboard.com"

    def __init__(self, entity_id, api_key):
        self.entity_id = entity_id
        self.api_key = api_key

    def _headers(self):
        return {
            "Authorization": f"bearer {self.api_key}",
            "Content-Type": "application/json",
            "Accept": "application/json"
        }

    def get_devices(self):
        resp = requests.get(
            f"{self.BASE_URL}/devices",
            params={"entity_id": self.entity_id},
            headers=self._headers(),
            timeout=15
        )
        resp.raise_for_status()
        return resp.json()

    def get_groups(self):
        resp = requests.get(
            f"{self.BASE_URL}/groups",
            params={"entity_id": self.entity_id},
            headers=self._headers(),
            timeout=15
        )
        resp.raise_for_status()
        return resp.json()

    def get_group_devices(self, group_id):
        resp = requests.get(
            f"{self.BASE_URL}/groups/devices",
            params={"entity_id": self.entity_id, "group_id": group_id},
            headers=self._headers(),
            timeout=15
        )
        resp.raise_for_status()
        return resp.json()

    def broadcast_webpage(self, device_ids, url, forbidden=True, continuous=False, loops=0):
        payload = {
            "entityId": self.entity_id,
            "deviceIds": device_ids,
            "webpage": url,
            "forbidden": forbidden,
            "continuous": continuous,
            "loops": loops
        }
        resp = requests.post(
            f"{self.BASE_URL}/devices/broadcast/webpage",
            json=payload,
            headers=self._headers(),
            timeout=15
        )
        resp.raise_for_status()
        return resp.json()

    def broadcast_message(self, device_ids, message, msg_type="standard", loops=0, siren=False):
        payload = {
            "entityId": self.entity_id,
            "deviceIds": device_ids,
            "type": msg_type,
            "message": message,
            "loops": loops,
            "siren": siren
        }
        resp = requests.post(
            f"{self.BASE_URL}/devices/broadcast",
            json=payload,
            headers=self._headers(),
            timeout=15
        )
        resp.raise_for_status()
        return resp.json()

    def stop_broadcast(self, device_ids):
        payload = {
            "entityId": self.entity_id,
            "deviceIds": device_ids
        }
        resp = requests.post(
            f"{self.BASE_URL}/devices/broadcast/stop",
            json=payload,
            headers=self._headers(),
            timeout=15
        )
        resp.raise_for_status()
        return resp.json()

    def get_usage(self):
        resp = requests.get(
            f"{self.BASE_URL}/devices/usage",
            params={"entity_id": self.entity_id},
            headers=self._headers(),
            timeout=15
        )
        resp.raise_for_status()
        return resp.json()

    def get_statistics(self):
        resp = requests.get(
            f"{self.BASE_URL}/devices/statistics",
            params={"entity_id": self.entity_id},
            headers=self._headers(),
            timeout=15
        )
        resp.raise_for_status()
        return resp.json()


class AdminApp:
    def __init__(self, root):
        self.root = root
        self.root.title("RickWare Admin Panel")
        self.root.geometry("950x750")
        self.root.configure(bg="#1A1A2E")
        self.root.resizable(True, True)

        self.config = load_config()
        self.firebase = None
        self.mvb = None
        self.connected = False
        self.mvb_connected = False
        self.devices = {}
        self.mvb_devices = []
        self.mvb_groups = []
        self.selected_device = tk.StringVar(value="default")
        self.auto_refresh = tk.BooleanVar(value=False)
        self.scheduled_pranks = []
        self.rickroll_url = "https://www.youtube.com/watch?v=dQw4w9WgXcQ"

        self.setup_ui()
        self.try_connect()

    def setup_ui(self):
        style = ttk.Style()
        style.theme_use("clam")
        style.configure("Dark.TFrame", background="#1A1A2E")
        style.configure("Card.TFrame", background="#252547")
        style.configure("Dark.TLabel", background="#1A1A2E", foreground="#FFFFFF", font=("Segoe UI", 10))
        style.configure("Card.TLabel", background="#252547", foreground="#FFFFFF", font=("Segoe UI", 10))
        style.configure("Title.TLabel", background="#1A1A2E", foreground="#E94560", font=("Segoe UI", 20, "bold"))
        style.configure("Section.TLabel", background="#1A1A2E", foreground="#E94560", font=("Segoe UI", 12, "bold"))
        style.configure("Accent.TButton", font=("Segoe UI", 10, "bold"))
        style.configure("Dark.TCheckbutton", background="#252547", foreground="#FFFFFF")

        main = ttk.Frame(self.root, style="Dark.TFrame")
        main.pack(fill=tk.BOTH, expand=True, padx=16, pady=16)

        header = ttk.Frame(main, style="Dark.TFrame")
        header.pack(fill=tk.X, pady=(0, 12))
        ttk.Label(header, text="RickWare Admin", style="Title.TLabel").pack(side=tk.LEFT)

        self.status_label = ttk.Label(header, text="Disconnected", foreground="#FF4444", background="#1A1A2E", font=("Segoe UI", 10))
        self.status_label.pack(side=tk.RIGHT)

        conn_frame = ttk.Frame(main, style="Card.TFrame")
        conn_frame.pack(fill=tk.X, pady=(0, 8))
        inner = ttk.Frame(conn_frame, style="Card.TFrame")
        inner.pack(padx=12, pady=8, fill=tk.X)

        ttk.Label(inner, text="Firebase URL:", style="Card.TLabel").grid(row=0, column=0, sticky=tk.W, padx=(0, 8))
        self.url_entry = ttk.Entry(inner, width=40)
        self.url_entry.grid(row=0, column=1, sticky=tk.EW, padx=(0, 8))
        self.url_entry.insert(0, self.config.get("database_url", ""))

        ttk.Label(inner, text="API Key:", style="Card.TLabel").grid(row=1, column=0, sticky=tk.W, padx=(0, 8), pady=(4, 0))
        self.key_entry = ttk.Entry(inner, width=40, show="*")
        self.key_entry.grid(row=1, column=1, sticky=tk.EW, padx=(0, 8), pady=(4, 0))
        self.key_entry.insert(0, self.config.get("api_key", ""))

        ttk.Label(inner, text="Device ID:", style="Card.TLabel").grid(row=2, column=0, sticky=tk.W, padx=(0, 8), pady=(4, 0))
        self.device_entry = ttk.Entry(inner, width=40)
        self.device_entry.grid(row=2, column=1, sticky=tk.EW, padx=(0, 8), pady=(4, 0))
        self.device_entry.insert(0, self.config.get("device_id", "default"))

        ttk.Label(inner, text="myViewBoard Entity ID:", style="Card.TLabel").grid(row=0, column=2, sticky=tk.W, padx=(16, 8))
        self.mvb_entity_entry = ttk.Entry(inner, width=40)
        self.mvb_entity_entry.grid(row=0, column=3, sticky=tk.EW)
        self.mvb_entity_entry.insert(0, self.config.get("mvb_entity_id", ""))

        ttk.Label(inner, text="myViewBoard API Key:", style="Card.TLabel").grid(row=1, column=2, sticky=tk.W, padx=(16, 8), pady=(4, 0))
        self.mvb_key_entry = ttk.Entry(inner, width=40, show="*")
        self.mvb_key_entry.grid(row=1, column=3, sticky=tk.EW, pady=(4, 0))
        self.mvb_key_entry.insert(0, self.config.get("mvb_api_key", ""))

        btn_frame = ttk.Frame(inner, style="Card.TFrame")
        btn_frame.grid(row=2, column=1, columnspan=3, sticky=tk.E, pady=(8, 0))
        ttk.Button(btn_frame, text="Connect Firebase", command=self.connect).pack(side=tk.LEFT, padx=(0, 8))
        ttk.Button(btn_frame, text="Connect myViewBoard", command=self.connect_mvb).pack(side=tk.LEFT, padx=(0, 8))
        ttk.Button(btn_frame, text="Save Config", command=self.save_config_ui).pack(side=tk.LEFT)

        inner.columnconfigure(1, weight=1)
        inner.columnconfigure(3, weight=1)

        notebook = ttk.Notebook(main)
        notebook.pack(fill=tk.BOTH, expand=True, pady=(8, 0))

        single_tab = ttk.Frame(notebook, style="Dark.TFrame")
        notebook.add(single_tab, text="Single Device")
        self.setup_single_device_tab(single_tab)

        bulk_tab = ttk.Frame(notebook, style="Dark.TFrame")
        notebook.add(bulk_tab, text="Bulk Edit")
        self.setup_bulk_tab(bulk_tab)

        devices_tab = ttk.Frame(notebook, style="Dark.TFrame")
        notebook.add(devices_tab, text="All Devices")
        self.setup_devices_tab(devices_tab)

        mvb_tab = ttk.Frame(notebook, style="Dark.TFrame")
        notebook.add(mvb_tab, text="myViewBoard")
        self.setup_mvb_tab(mvb_tab)

        schedule_tab = ttk.Frame(notebook, style="Dark.TFrame")
        notebook.add(schedule_tab, text="Schedule")
        self.setup_schedule_tab(schedule_tab)

    def setup_single_device_tab(self, parent):
        canvas = tk.Canvas(parent, bg="#1A1A2E", highlightthickness=0)
        scrollbar = ttk.Scrollbar(parent, orient="vertical", command=canvas.yview)
        scroll_frame = ttk.Frame(canvas, style="Dark.TFrame")

        scroll_frame.bind("<Configure>", lambda e: canvas.configure(scrollregion=canvas.bbox("all")))
        canvas.create_window((0, 0), window=scroll_frame, anchor="nw")
        canvas.configure(yscrollcommand=scrollbar.set)

        canvas.pack(side="left", fill="both", expand=True)
        scrollbar.pack(side="right", fill="y")

        self.single_vars = {}

        rickroll_frame = ttk.Frame(scroll_frame, style="Card.TFrame")
        rickroll_frame.pack(fill=tk.X, padx=8, pady=4)
        inner = ttk.Frame(rickroll_frame, style="Card.TFrame")
        inner.pack(padx=12, pady=8, fill=tk.X)

        ttk.Label(inner, text="RICKROLL", style="Section.TLabel").pack(anchor=tk.W)

        self.single_vars["rickroll_enabled"] = tk.BooleanVar(value=True)
        ttk.Checkbutton(inner, text="Enable Click Rickroll", variable=self.single_vars["rickroll_enabled"], style="Dark.TCheckbutton").pack(anchor=tk.W, pady=2)

        self.single_vars["max_volume_enabled"] = tk.BooleanVar(value=True)
        ttk.Checkbutton(inner, text="Max Volume", variable=self.single_vars["max_volume_enabled"], style="Dark.TCheckbutton").pack(anchor=tk.W, pady=2)

        self.single_vars["block_ir_enabled"] = tk.BooleanVar(value=True)
        ttk.Checkbutton(inner, text="Block IR remote & all keys", variable=self.single_vars["block_ir_enabled"], style="Dark.TCheckbutton").pack(anchor=tk.W, pady=2)

        self.single_vars["lockdown_enabled"] = tk.BooleanVar(value=False)
        ttk.Checkbutton(inner, text="Lockdown Mode (hide icon)", variable=self.single_vars["lockdown_enabled"], style="Dark.TCheckbutton").pack(anchor=tk.W, pady=2)

        self.single_vars["escalate_enabled"] = tk.BooleanVar(value=True)
        ttk.Checkbutton(inner, text="Escalation ladder (6 gags)", variable=self.single_vars["escalate_enabled"], style="Dark.TCheckbutton").pack(anchor=tk.W, pady=2)

        self.single_vars["word_gag_enabled"] = tk.BooleanVar(value=True)
        ttk.Checkbutton(inner, text="Context word gags", variable=self.single_vars["word_gag_enabled"], style="Dark.TCheckbutton").pack(anchor=tk.W, pady=2)

        self.single_vars["whisper_enabled"] = tk.BooleanVar(value=True)
        ttk.Checkbutton(inner, text="Hourly whisper", variable=self.single_vars["whisper_enabled"], style="Dark.TCheckbutton").pack(anchor=tk.W, pady=2)

        self.single_vars["fake_battery_enabled"] = tk.BooleanVar(value=True)
        ttk.Checkbutton(inner, text="Fake low-battery toast", variable=self.single_vars["fake_battery_enabled"], style="Dark.TCheckbutton").pack(anchor=tk.W, pady=2)

        self.single_vars["rickroll_manual_override"] = tk.BooleanVar(value=False)
        ttk.Checkbutton(inner, text="Skip 3-day sound delay", variable=self.single_vars["rickroll_manual_override"], style="Dark.TCheckbutton").pack(anchor=tk.W, pady=2)

        ttk.Label(inner, text="Audio Chance (%):", style="Card.TLabel").pack(anchor=tk.W, pady=(8, 0))
        self.single_vars["audio_chance"] = tk.DoubleVar(value=25.0)
        ttk.Scale(inner, from_=0, to=100, variable=self.single_vars["audio_chance"], orient=tk.HORIZONTAL).pack(fill=tk.X)

        ttk.Label(inner, text="Click Cooldown (seconds):", style="Card.TLabel").pack(anchor=tk.W, pady=(8, 0))
        self.single_vars["countdown_seconds"] = tk.IntVar(value=0)
        ttk.Scale(inner, from_=0, to=60, variable=self.single_vars["countdown_seconds"], orient=tk.HORIZONTAL).pack(fill=tk.X)

        text_frame = ttk.Frame(scroll_frame, style="Card.TFrame")
        text_frame.pack(fill=tk.X, padx=8, pady=4)
        inner2 = ttk.Frame(text_frame, style="Card.TFrame")
        inner2.pack(padx=12, pady=8, fill=tk.X)

        ttk.Label(inner2, text="TEXT REPLACEMENT", style="Section.TLabel").pack(anchor=tk.W)

        self.single_vars["text_replace_enabled"] = tk.BooleanVar(value=False)
        ttk.Checkbutton(inner2, text="Enable Text Replace", variable=self.single_vars["text_replace_enabled"], style="Dark.TCheckbutton").pack(anchor=tk.W, pady=2)

        ttk.Label(inner2, text="Replacement Text:", style="Card.TLabel").pack(anchor=tk.W, pady=(8, 0))
        self.single_vars["custom_replacement_text"] = tk.StringVar(value="ABHISHEK SHAWARMA")
        ttk.Entry(inner2, textvariable=self.single_vars["custom_replacement_text"], width=40).pack(fill=tk.X)

        ttk.Label(inner2, text="Text Replace Chance (%):", style="Card.TLabel").pack(anchor=tk.W, pady=(8, 0))
        self.single_vars["text_chance"] = tk.DoubleVar(value=25.0)
        ttk.Scale(inner2, from_=0, to=100, variable=self.single_vars["text_chance"], orient=tk.HORIZONTAL).pack(fill=tk.X)

        self.single_vars["text_manual_override"] = tk.BooleanVar(value=False)
        ttk.Checkbutton(inner2, text="Skip 7-day text delay", variable=self.single_vars["text_manual_override"], style="Dark.TCheckbutton").pack(anchor=tk.W, pady=2)

        btn_frame = ttk.Frame(scroll_frame, style="Dark.TFrame")
        btn_frame.pack(fill=tk.X, padx=8, pady=8)
        ttk.Button(btn_frame, text="Push to Device", command=self.push_single).pack(side=tk.LEFT, padx=(0, 8))
        ttk.Button(btn_frame, text="Pull from Device", command=self.pull_single).pack(side=tk.LEFT)

    def setup_bulk_tab(self, parent):
        inner = ttk.Frame(parent, style="Dark.TFrame")
        inner.pack(fill=tk.BOTH, expand=True, padx=8, pady=8)

        ttk.Label(inner, text="Bulk Edit - Apply settings to all devices", style="Section.TLabel").pack(anchor=tk.W, pady=(0, 8))

        self.bulk_vars = {}

        rickroll_frame = ttk.Frame(inner, style="Card.TFrame")
        rickroll_frame.pack(fill=tk.X, pady=4)
        rf = ttk.Frame(rickroll_frame, style="Card.TFrame")
        rf.pack(padx=12, pady=8, fill=tk.X)

        ttk.Label(rf, text="RICKROLL SETTINGS", style="Section.TLabel").pack(anchor=tk.W)

        self.bulk_vars["rickroll_enabled"] = tk.BooleanVar(value=True)
        ttk.Checkbutton(rf, text="Enable Rickroll", variable=self.bulk_vars["rickroll_enabled"], style="Dark.TCheckbutton").pack(anchor=tk.W, pady=2)

        self.bulk_vars["max_volume_enabled"] = tk.BooleanVar(value=True)
        ttk.Checkbutton(rf, text="Max Volume", variable=self.bulk_vars["max_volume_enabled"], style="Dark.TCheckbutton").pack(anchor=tk.W, pady=2)

        self.bulk_vars["block_ir_enabled"] = tk.BooleanVar(value=True)
        ttk.Checkbutton(rf, text="Block IR remote & all keys", variable=self.bulk_vars["block_ir_enabled"], style="Dark.TCheckbutton").pack(anchor=tk.W, pady=2)

        self.bulk_vars["lockdown_enabled"] = tk.BooleanVar(value=False)
        ttk.Checkbutton(rf, text="Lockdown Mode (hide icon)", variable=self.bulk_vars["lockdown_enabled"], style="Dark.TCheckbutton").pack(anchor=tk.W, pady=2)

        self.bulk_vars["escalate_enabled"] = tk.BooleanVar(value=True)
        ttk.Checkbutton(rf, text="Escalation ladder (6 gags)", variable=self.bulk_vars["escalate_enabled"], style="Dark.TCheckbutton").pack(anchor=tk.W, pady=2)

        self.bulk_vars["word_gag_enabled"] = tk.BooleanVar(value=True)
        ttk.Checkbutton(rf, text="Context word gags", variable=self.bulk_vars["word_gag_enabled"], style="Dark.TCheckbutton").pack(anchor=tk.W, pady=2)

        self.bulk_vars["whisper_enabled"] = tk.BooleanVar(value=True)
        ttk.Checkbutton(rf, text="Hourly whisper", variable=self.bulk_vars["whisper_enabled"], style="Dark.TCheckbutton").pack(anchor=tk.W, pady=2)

        self.bulk_vars["fake_battery_enabled"] = tk.BooleanVar(value=True)
        ttk.Checkbutton(rf, text="Fake low-battery toast", variable=self.bulk_vars["fake_battery_enabled"], style="Dark.TCheckbutton").pack(anchor=tk.W, pady=2)

        self.bulk_vars["rickroll_manual_override"] = tk.BooleanVar(value=False)
        ttk.Checkbutton(rf, text="Skip 3-day sound delay", variable=self.bulk_vars["rickroll_manual_override"], style="Dark.TCheckbutton").pack(anchor=tk.W, pady=2)

        ttk.Label(rf, text="Audio Chance (%):", style="Card.TLabel").pack(anchor=tk.W, pady=(8, 0))
        self.bulk_vars["audio_chance"] = tk.DoubleVar(value=25.0)
        ttk.Scale(rf, from_=0, to=100, variable=self.bulk_vars["audio_chance"], orient=tk.HORIZONTAL).pack(fill=tk.X)

        ttk.Label(rf, text="Click Cooldown (seconds):", style="Card.TLabel").pack(anchor=tk.W, pady=(8, 0))
        self.bulk_vars["countdown_seconds"] = tk.IntVar(value=0)
        ttk.Scale(rf, from_=0, to=60, variable=self.bulk_vars["countdown_seconds"], orient=tk.HORIZONTAL).pack(fill=tk.X)

        text_frame = ttk.Frame(inner, style="Card.TFrame")
        text_frame.pack(fill=tk.X, pady=4)
        tf = ttk.Frame(text_frame, style="Card.TFrame")
        tf.pack(padx=12, pady=8, fill=tk.X)

        ttk.Label(tf, text="TEXT SETTINGS", style="Section.TLabel").pack(anchor=tk.W)

        self.bulk_vars["text_replace_enabled"] = tk.BooleanVar(value=False)
        ttk.Checkbutton(tf, text="Enable Text Replace", variable=self.bulk_vars["text_replace_enabled"], style="Dark.TCheckbutton").pack(anchor=tk.W, pady=2)

        ttk.Label(tf, text="Replacement Text:", style="Card.TLabel").pack(anchor=tk.W, pady=(8, 0))
        self.bulk_vars["custom_replacement_text"] = tk.StringVar(value="ABHISHEK SHAWARMA")
        ttk.Entry(tf, textvariable=self.bulk_vars["custom_replacement_text"], width=40).pack(fill=tk.X)

        ttk.Label(tf, text="Text Replace Chance (%):", style="Card.TLabel").pack(anchor=tk.W, pady=(8, 0))
        self.bulk_vars["text_chance"] = tk.DoubleVar(value=25.0)
        ttk.Scale(tf, from_=0, to=100, variable=self.bulk_vars["text_chance"], orient=tk.HORIZONTAL).pack(fill=tk.X)

        self.bulk_vars["text_manual_override"] = tk.BooleanVar(value=False)
        ttk.Checkbutton(tf, text="Skip 7-day text delay", variable=self.bulk_vars["text_manual_override"], style="Dark.TCheckbutton").pack(anchor=tk.W, pady=2)

        btn_frame = ttk.Frame(inner, style="Dark.TFrame")
        btn_frame.pack(fill=tk.X, pady=12)
        ttk.Button(btn_frame, text="Push to ALL Devices", command=self.push_bulk).pack(side=tk.LEFT, padx=(0, 8))
        ttk.Button(btn_frame, text="Pull from ALL Devices", command=self.pull_bulk).pack(side=tk.LEFT)

    def setup_devices_tab(self, parent):
        inner = ttk.Frame(parent, style="Dark.TFrame")
        inner.pack(fill=tk.BOTH, expand=True, padx=8, pady=8)

        ttk.Label(inner, text="All Connected Devices", style="Section.TLabel").pack(anchor=tk.W, pady=(0, 8))

        self.devices_text = scrolledtext.ScrolledText(inner, bg="#252547", fg="#FFFFFF", font=("Consolas", 10), insertbackground="#FFFFFF")
        self.devices_text.pack(fill=tk.BOTH, expand=True)
        self.devices_text.insert(tk.END, "Connect to Firebase to see devices...")
        self.devices_text.config(state=tk.DISABLED)

        btn_frame = ttk.Frame(inner, style="Dark.TFrame")
        btn_frame.pack(fill=tk.X, pady=8)
        ttk.Button(btn_frame, text="Refresh Devices", command=self.refresh_devices).pack(side=tk.LEFT)
        ttk.Button(btn_frame, text="Auto-Refresh", command=self.toggle_auto_refresh).pack(side=tk.LEFT, padx=(8, 0))

    def setup_mvb_tab(self, parent):
        canvas = tk.Canvas(parent, bg="#1A1A2E", highlightthickness=0)
        scrollbar = ttk.Scrollbar(parent, orient="vertical", command=canvas.yview)
        scroll_frame = ttk.Frame(canvas, style="Dark.TFrame")

        scroll_frame.bind("<Configure>", lambda e: canvas.configure(scrollregion=canvas.bbox("all")))
        canvas.create_window((0, 0), window=scroll_frame, anchor="nw")
        canvas.configure(yscrollcommand=scrollbar.set)

        canvas.pack(side="left", fill="both", expand=True)
        scrollbar.pack(side="right", fill="y")

        ttk.Label(scroll_frame, text="myViewBoard Remote Control", style="Section.TLabel").pack(anchor=tk.W, padx=8, pady=(8, 4))

        status_frame = ttk.Frame(scroll_frame, style="Card.TFrame")
        status_frame.pack(fill=tk.X, padx=8, pady=4)
        sf = ttk.Frame(status_frame, style="Card.TFrame")
        sf.pack(padx=12, pady=8, fill=tk.X)

        self.mvb_status_label = ttk.Label(sf, text="Not connected", foreground="#FF4444", background="#252547")
        self.mvb_status_label.pack(anchor=tk.W)

        ttk.Button(sf, text="Refresh Devices", command=self.refresh_mvb_devices).pack(anchor=tk.W, pady=(4, 0))

        devices_frame = ttk.Frame(scroll_frame, style="Card.TFrame")
        devices_frame.pack(fill=tk.X, padx=8, pady=4)
        df = ttk.Frame(devices_frame, style="Card.TFrame")
        df.pack(padx=12, pady=8, fill=tk.X)

        ttk.Label(df, text="IFP DEVICES", style="Section.TLabel").pack(anchor=tk.W)

        self.mvb_devices_listbox = tk.Listbox(df, bg="#1A1A2E", fg="#FFFFFF", font=("Consolas", 10), selectbackground="#E94560", height=8)
        self.mvb_devices_listbox.pack(fill=tk.X)

        self.mvb_select_all_var = tk.BooleanVar(value=False)
        ttk.Checkbutton(df, text="Select All", variable=self.mvb_select_all_var, command=self.toggle_select_all_mvb, style="Dark.TCheckbutton").pack(anchor=tk.W, pady=(4, 0))

        rickroll_frame = ttk.Frame(scroll_frame, style="Card.TFrame")
        rickroll_frame.pack(fill=tk.X, padx=8, pady=4)
        rf = ttk.Frame(rickroll_frame, style="Card.TFrame")
        rf.pack(padx=12, pady=8, fill=tk.X)

        ttk.Label(rf, text="REMOTE RICKROLL", style="Section.TLabel").pack(anchor=tk.W)

        ttk.Label(rf, text="YouTube URL:", style="Card.TLabel").pack(anchor=tk.W, pady=(4, 0))
        self.rickroll_url_entry = ttk.Entry(rf, width=60)
        self.rickroll_url_entry.pack(fill=tk.X)
        self.rickroll_url_entry.insert(0, self.rickroll_url)

        btn_row = ttk.Frame(rf, style="Card.TFrame")
        btn_row.pack(fill=tk.X, pady=(8, 0))
        ttk.Button(btn_row, text="Rickroll Selected", command=self.rickroll_selected).pack(side=tk.LEFT, padx=(0, 8))
        ttk.Button(btn_row, text="Rickroll ALL", command=self.rickroll_all).pack(side=tk.LEFT, padx=(0, 8))
        ttk.Button(btn_row, text="Stop Broadcast", command=self.stop_mvb_broadcast).pack(side=tk.LEFT)

        msg_frame = ttk.Frame(scroll_frame, style="Card.TFrame")
        msg_frame.pack(fill=tk.X, padx=8, pady=4)
        mf = ttk.Frame(msg_frame, style="Card.TFrame")
        mf.pack(padx=12, pady=8, fill=tk.X)

        ttk.Label(mf, text="BROADCAST MESSAGE", style="Section.TLabel").pack(anchor=tk.W)

        self.mvb_msg_type = tk.StringVar(value="standard")
        ttk.Radiobutton(mf, text="Standard", variable=self.mvb_msg_type, value="standard").pack(anchor=tk.W)
        ttk.Radiobutton(mf, text="Urgent", variable=self.mvb_msg_type, value="urgent").pack(anchor=tk.W)

        self.mvb_msg_entry = ttk.Entry(mf, width=60)
        self.mvb_msg_entry.pack(fill=tk.X)
        self.mvb_msg_entry.insert(0, "Never gonna give you up!")

        btn_row2 = ttk.Frame(mf, style="Card.TFrame")
        btn_row2.pack(fill=tk.X, pady=(8, 0))
        ttk.Button(btn_row2, text="Send to Selected", command=self.send_msg_selected).pack(side=tk.LEFT, padx=(0, 8))
        ttk.Button(btn_row2, text="Send to ALL", command=self.send_msg_all).pack(side=tk.LEFT)

        stats_frame = ttk.Frame(scroll_frame, style="Card.TFrame")
        stats_frame.pack(fill=tk.X, padx=8, pady=4)
        stf = ttk.Frame(stats_frame, style="Card.TFrame")
        stf.pack(padx=12, pady=8, fill=tk.X)

        ttk.Label(stf, text="DEVICE STATUS", style="Section.TLabel").pack(anchor=tk.W)

        self.mvb_stats_text = scrolledtext.ScrolledText(stf, bg="#1A1A2E", fg="#FFFFFF", font=("Consolas", 9), height=6)
        self.mvb_stats_text.pack(fill=tk.X)
        self.mvb_stats_text.insert(tk.END, "Click 'Refresh Devices' to load...")
        self.mvb_stats_text.config(state=tk.DISABLED)

        ttk.Button(stf, text="Refresh Status", command=self.refresh_mvb_stats).pack(anchor=tk.W, pady=(4, 0))

    def setup_schedule_tab(self, parent):
        inner = ttk.Frame(parent, style="Dark.TFrame")
        inner.pack(fill=tk.BOTH, expand=True, padx=8, pady=8)

        ttk.Label(inner, text="Scheduled Pranks", style="Section.TLabel").pack(anchor=tk.W, pady=(0, 8))

        form_frame = ttk.Frame(inner, style="Card.TFrame")
        form_frame.pack(fill=tk.X, pady=4)
        ff = ttk.Frame(form_frame, style="Card.TFrame")
        ff.pack(padx=12, pady=8, fill=tk.X)

        ttk.Label(ff, text="Schedule Time (HH:MM):", style="Card.TLabel").grid(row=0, column=0, sticky=tk.W, padx=(0, 8))
        self.schedule_time_entry = ttk.Entry(ff, width=10)
        self.schedule_time_entry.grid(row=0, column=1, sticky=tk.W)
        self.schedule_time_entry.insert(0, "09:00")

        ttk.Label(ff, text="Action:", style="Card.TLabel").grid(row=1, column=0, sticky=tk.W, padx=(0, 8), pady=(4, 0))
        self.schedule_action = tk.StringVar(value="rickroll_all")
        actions = ttk.Combobox(ff, textvariable=self.schedule_action, values=[
            "rickroll_all", "rickroll_selected", "msg_all", "msg_selected"
        ], state="readonly", width=20)
        actions.grid(row=1, column=1, sticky=tk.W, pady=(4, 0))

        ttk.Label(ff, text="Repeat:", style="Card.TLabel").grid(row=2, column=0, sticky=tk.W, padx=(0, 8), pady=(4, 0))
        self.schedule_repeat = tk.StringVar(value="once")
        repeats = ttk.Combobox(ff, textvariable=self.schedule_repeat, values=[
            "once", "daily", "weekdays"
        ], state="readonly", width=20)
        repeats.grid(row=2, column=1, sticky=tk.W, pady=(4, 0))

        btn_row = ttk.Frame(ff, style="Card.TFrame")
        btn_row.grid(row=3, column=0, columnspan=2, sticky=tk.W, pady=(8, 0))
        ttk.Button(btn_row, text="Add Schedule", command=self.add_schedule).pack(side=tk.LEFT, padx=(0, 8))
        ttk.Button(btn_row, text="Clear All", command=self.clear_schedules).pack(side=tk.LEFT)

        list_frame = ttk.Frame(inner, style="Card.TFrame")
        list_frame.pack(fill=tk.BOTH, expand=True, pady=4)
        lf = ttk.Frame(list_frame, style="Card.TFrame")
        lf.pack(padx=12, pady=8, fill=tk.BOTH, expand=True)

        self.schedule_listbox = tk.Listbox(lf, bg="#1A1A2E", fg="#FFFFFF", font=("Consolas", 10), height=10)
        self.schedule_listbox.pack(fill=tk.BOTH, expand=True)

        self.schedule_active_label = ttk.Label(lf, text="Scheduler: Stopped", foreground="#FF4444", background="#252547")
        self.schedule_active_label.pack(anchor=tk.W, pady=(4, 0))

        sched_btn_row = ttk.Frame(lf, style="Card.TFrame")
        sched_btn_row.pack(fill=tk.X, pady=(4, 0))
        ttk.Button(sched_btn_row, text="Start Scheduler", command=self.start_scheduler).pack(side=tk.LEFT, padx=(0, 8))
        ttk.Button(sched_btn_row, text="Stop Scheduler", command=self.stop_scheduler).pack(side=tk.LEFT, padx=(0, 8))
        ttk.Button(sched_btn_row, text="Test Now", command=self.test_selected_schedule).pack(side=tk.LEFT)

    def toggle_select_all_mvb(self):
        if self.mvb_select_all_var.get():
            self.mvb_devices_listbox.select_set(0, tk.END)
        else:
            self.mvb_devices_listbox.selection_clear(0, tk.END)

    def get_selected_mvb_device_ids(self):
        selected = self.mvb_devices_listbox.curselection()
        if not selected:
            return []
        return [self.mvb_devices[i]["id"] for i in selected if i < len(self.mvb_devices)]

    def try_connect(self):
        if self.config.get("database_url"):
            threading.Thread(target=self.connect, daemon=True).start()
        if self.config.get("mvb_entity_id") and self.config.get("mvb_api_key"):
            threading.Thread(target=self.connect_mvb, daemon=True).start()

    def connect(self):
        url = self.url_entry.get().strip()
        key = self.key_entry.get().strip()
        device = self.device_entry.get().strip() or "default"

        if not url:
            return

        if not url.startswith("https://"):
            messagebox.showerror("Error", "Firebase URL must use HTTPS")
            return

        self.config["database_url"] = url
        self.config["api_key"] = key
        self.config["device_id"] = device
        save_config(self.config)

        def _do_connect():
            try:
                self.firebase = FirebaseSync(url, key)
                self.firebase.get("")
                self.connected = True
                self.root.after(0, lambda: self.status_label.config(text="Firebase: Connected", foreground="#00AA00"))
                self.pull_single()
                self.refresh_devices()
            except Exception as e:
                self.connected = False
                self.root.after(0, lambda: self.status_label.config(text="Firebase: Error", foreground="#FF4444"))

        threading.Thread(target=_do_connect, daemon=True).start()

    def connect_mvb(self):
        entity = self.mvb_entity_entry.get().strip()
        key = self.mvb_key_entry.get().strip()

        if not entity or not key:
            return

        self.config["mvb_entity_id"] = entity
        self.config["mvb_api_key"] = key
        save_config(self.config)

        def _do_connect():
            try:
                self.mvb = MyViewBoardAPI(entity, key)
                self.mvb.get_devices()
                self.mvb_connected = True
                self.root.after(0, lambda: self.mvb_status_label.config(text="Connected to myViewBoard", foreground="#00AA00"))
                self.refresh_mvb_devices()
            except Exception as e:
                self.mvb_connected = False
                self.root.after(0, lambda: self.mvb_status_label.config(text=f"Error: {str(e)[:40]}", foreground="#FF4444"))

        threading.Thread(target=_do_connect, daemon=True).start()

    def save_config_ui(self):
        self.config["database_url"] = self.url_entry.get().strip()
        self.config["api_key"] = self.key_entry.get().strip()
        self.config["device_id"] = self.device_entry.get().strip()
        self.config["mvb_entity_id"] = self.mvb_entity_entry.get().strip()
        self.config["mvb_api_key"] = self.mvb_key_entry.get().strip()
        save_config(self.config)
        messagebox.showinfo("Saved", "Config saved")

    def refresh_mvb_devices(self):
        if not self.mvb_connected:
            return
        def _fetch():
            try:
                self.mvb_devices = self.mvb.get_devices()
                self.root.after(0, self._update_mvb_devices_list)
            except Exception as e:
                self.root.after(0, lambda: self.mvb_status_label.config(text=f"Error: {str(e)[:40]}", foreground="#FF4444"))
        threading.Thread(target=_fetch, daemon=True).start()

    def _update_mvb_devices_list(self):
        self.mvb_devices_listbox.delete(0, tk.END)
        for dev in self.mvb_devices:
            status = "ONLINE" if dev.get("status") else "OFFLINE"
            name = dev.get("name", "Unknown")
            model = dev.get("model", "")
            self.mvb_devices_listbox.insert(tk.END, f"[{status}] {name} ({model})")

    def refresh_mvb_stats(self):
        if not self.mvb_connected:
            return
        def _fetch():
            try:
                devices = self.mvb.get_devices()
                stats = self.mvb.get_statistics()
                usage = self.mvb.get_usage()
                self.root.after(0, lambda: self._update_mvb_stats(devices, stats, usage))
            except Exception as e:
                pass
        threading.Thread(target=_fetch, daemon=True).start()

    def _update_mvb_stats(self, devices, stats, usage):
        self.mvb_stats_text.config(state=tk.NORMAL)
        self.mvb_stats_text.delete("1.0", tk.END)
        online = sum(1 for d in devices if d.get("status"))
        self.mvb_stats_text.insert(tk.END, f"Total: {len(devices)} | Online: {online} | Offline: {len(devices) - online}\n\n")
        for dev in devices:
            name = dev.get("name", "?")
            status = "ON" if dev.get("status") else "OFF"
            model = dev.get("model", "")
            ip = dev.get("local_ip_address", "?")
            vol = dev.get("volume", "?")
            self.mvb_stats_text.insert(tk.END, f"[{status}] {name} | {model} | {ip} | Vol: {vol}\n")
        self.mvb_stats_text.config(state=tk.DISABLED)

    def rickroll_selected(self):
        ids = self.get_selected_mvb_device_ids()
        if not ids:
            messagebox.showwarning("Warning", "Select devices first")
            return
        url = self.rickroll_url_entry.get().strip() or self.rickroll_url
        threading.Thread(target=self._broadcast_url, args=(ids, url), daemon=True).start()

    def rickroll_all(self):
        if not self.mvb_devices:
            messagebox.showwarning("Warning", "No devices loaded")
            return
        ids = [d["id"] for d in self.mvb_devices]
        url = self.rickroll_url_entry.get().strip() or self.rickroll_url
        threading.Thread(target=self._broadcast_url, args=(ids, url), daemon=True).start()

    def _broadcast_url(self, device_ids, url):
        try:
            result = self.mvb.broadcast_webpage(device_ids, url, forbidden=True)
            count = result.get("numberOfDevices", 0)
            self.root.after(0, lambda: messagebox.showinfo("Success", f"Broadcasting to {count} device(s)"))
        except Exception as e:
            self.root.after(0, lambda: messagebox.showerror("Error", str(e)))

    def stop_mvb_broadcast(self):
        ids = self.get_selected_mvb_device_ids()
        if not ids:
            ids = [d["id"] for d in self.mvb_devices]
        if not ids:
            return
        threading.Thread(target=self._stop_broadcast, args=(ids,), daemon=True).start()

    def _stop_broadcast(self, device_ids):
        try:
            self.mvb.stop_broadcast(device_ids)
            self.root.after(0, lambda: messagebox.showinfo("Success", "Broadcast stopped"))
        except Exception as e:
            self.root.after(0, lambda: messagebox.showerror("Error", str(e)))

    def send_msg_selected(self):
        ids = self.get_selected_mvb_device_ids()
        if not ids:
            messagebox.showwarning("Warning", "Select devices first")
            return
        msg = self.mvb_msg_entry.get().strip()
        msg_type = self.mvb_msg_type.get()
        threading.Thread(target=self._send_msg, args=(ids, msg, msg_type), daemon=True).start()

    def send_msg_all(self):
        if not self.mvb_devices:
            messagebox.showwarning("Warning", "No devices loaded")
            return
        ids = [d["id"] for d in self.mvb_devices]
        msg = self.mvb_msg_entry.get().strip()
        msg_type = self.mvb_msg_type.get()
        threading.Thread(target=self._send_msg, args=(ids, msg, msg_type), daemon=True).start()

    def _send_msg(self, device_ids, message, msg_type):
        try:
            result = self.mvb.broadcast_message(device_ids, message, msg_type)
            count = result.get("numberOfDevices", 0)
            self.root.after(0, lambda: messagebox.showinfo("Success", f"Message sent to {count} device(s)"))
        except Exception as e:
            self.root.after(0, lambda: messagebox.showerror("Error", str(e)))

    def add_schedule(self):
        time_str = self.schedule_time_entry.get().strip()
        action = self.schedule_action.get()
        repeat = self.schedule_repeat.get()
        entry = {"time": time_str, "action": action, "repeat": repeat, "enabled": True}
        self.scheduled_pranks.append(entry)
        self._update_schedule_list()

    def clear_schedules(self):
        self.scheduled_pranks.clear()
        self._update_schedule_list()

    def _update_schedule_list(self):
        self.schedule_listbox.delete(0, tk.END)
        for i, s in enumerate(self.scheduled_pranks):
            status = "ON" if s["enabled"] else "OFF"
            self.schedule_listbox.insert(tk.END, f"[{status}] {s['time']} | {s['action']} | {s['repeat']}")

    def start_scheduler(self):
        self.scheduler_running = True
        self.schedule_active_label.config(text="Scheduler: Running", foreground="#00AA00")
        threading.Thread(target=self._scheduler_loop, daemon=True).start()

    def stop_scheduler(self):
        self.scheduler_running = False
        self.schedule_active_label.config(text="Scheduler: Stopped", foreground="#FF4444")

    def _scheduler_loop(self):
        while self.scheduler_running:
            now = datetime.now().strftime("%H:%M")
            for s in self.scheduled_pranks:
                if s["enabled"] and s["time"] == now:
                    self._execute_schedule(s)
            time.sleep(1)

    def _execute_schedule(self, schedule):
        action = schedule["action"]
        if "rickroll" in action:
            if not hasattr(self, 'mvb') or not hasattr(self, 'mvb_devices') or not self.mvb_devices:
                return
            ids = [d["id"] for d in self.mvb_devices]
            url = self.rickroll_url
            try:
                self.mvb.broadcast_webpage(ids, url, forbidden=True)
            except:
                pass
        if schedule["repeat"] == "once":
            schedule["enabled"] = False
            self.root.after(0, self._update_schedule_list)

    def test_selected_schedule(self):
        sel = self.schedule_listbox.curselection()
        if not sel:
            messagebox.showwarning("Warning", "Select a schedule")
            return
        idx = sel[0]
        if idx < len(self.scheduled_pranks):
            self._execute_schedule(self.scheduled_pranks[idx])
            messagebox.showinfo("Test", "Schedule executed")

    def get_device_settings(self):
        data = {}
        for key, var in self.single_vars.items():
            val = var.get()
            if isinstance(val, bool):
                data[key] = val
            elif isinstance(val, float):
                if "chance" in key:
                    data[key] = int(val * 10)
                else:
                    data[key] = int(val)
            else:
                data[key] = val
        return data

    def push_single(self):
        if not self.connected:
            messagebox.showerror("Error", "Not connected to Firebase")
            return
        device = self.device_entry.get().strip() or "default"
        settings = self.get_device_settings()
        threading.Thread(target=self._push, args=(device, settings), daemon=True).start()

    def _push(self, device, settings):
        try:
            self.firebase.patch(f"devices/{device}/settings", settings)
            self.root.after(0, lambda: messagebox.showinfo("Success", f"Settings pushed to {device}"))
        except Exception as e:
            self.root.after(0, lambda: messagebox.showerror("Error", str(e)))

    def pull_single(self):
        if not self.connected:
            return
        device = self.device_entry.get().strip() or "default"
        threading.Thread(target=self._pull, args=(device,), daemon=True).start()

    def _pull(self, device):
        try:
            data = self.firebase.get(f"devices/{device}/settings")
            if data:
                self.root.after(0, lambda: self._apply_settings(data))
        except:
            pass

    def _apply_settings(self, data):
        for key, var in self.single_vars.items():
            if key in data:
                val = data[key]
                if isinstance(var, tk.BooleanVar):
                    var.set(bool(val))
                elif isinstance(var, tk.DoubleVar):
                    if "chance" in key:
                        var.set(val / 10.0)
                    else:
                        var.set(float(val))
                elif isinstance(var, tk.IntVar):
                    var.set(int(val))
                elif isinstance(var, tk.StringVar):
                    var.set(str(val))

    def push_bulk(self):
        if not self.connected:
            messagebox.showerror("Error", "Not connected to Firebase")
            return
        settings = {}
        for key, var in self.bulk_vars.items():
            val = var.get()
            if isinstance(val, bool):
                settings[key] = val
            elif isinstance(val, float):
                if "chance" in key:
                    settings[key] = int(val * 10)
                else:
                    settings[key] = int(val)
            else:
                settings[key] = val
        threading.Thread(target=self._push_bulk, args=(settings,), daemon=True).start()

    def _push_bulk(self, settings):
        try:
            devices = self.firebase.get("devices")
            if devices:
                for device_id in devices:
                    self.firebase.patch(f"devices/{device_id}/settings", settings)
            self.root.after(0, lambda: messagebox.showinfo("Success", f"Pushed to {len(devices or [])} devices"))
        except Exception as e:
            self.root.after(0, lambda: messagebox.showerror("Error", str(e)))

    def pull_bulk(self):
        if not self.connected:
            return
        threading.Thread(target=self.refresh_devices, daemon=True).start()

    def refresh_devices(self):
        if not self.connected:
            return
        try:
            devices = self.firebase.get("devices")
            self.devices = devices or {}
            self.root.after(0, self._update_devices_display)
        except:
            pass

    def _update_devices_display(self):
        self.devices_text.config(state=tk.NORMAL)
        self.devices_text.delete("1.0", tk.END)
        if not self.devices:
            self.devices_text.insert(tk.END, "No devices found")
        else:
            for device_id, device_data in self.devices.items():
                settings = device_data.get("settings", {}) if isinstance(device_data, dict) else {}
                self.devices_text.insert(tk.END, f"=== {device_id} ===\n")
                if settings:
                    for key, val in settings.items():
                        self.devices_text.insert(tk.END, f"  {key}: {val}\n")
                else:
                    self.devices_text.insert(tk.END, "  No settings\n")
                self.devices_text.insert(tk.END, "\n")
        self.devices_text.config(state=tk.DISABLED)

    def toggle_auto_refresh(self):
        if self.auto_refresh.get():
            self.auto_refresh.set(False)
        else:
            self.auto_refresh.set(True)
            threading.Thread(target=self._auto_refresh_loop, daemon=True).start()

    def _auto_refresh_loop(self):
        while self.auto_refresh.get():
            self.refresh_devices()
            for _ in range(50):
                if not self.auto_refresh.get():
                    return
                time.sleep(0.1)


def main():
    root = tk.Tk()
    app = AdminApp(root)
    root.mainloop()


if __name__ == "__main__":
    main()
