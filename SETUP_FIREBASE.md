# Firebase Setup Guide

## 1. Create Firebase Project
1. Go to https://console.firebase.google.com
2. Click "Add project"
3. Name it (e.g., "rickware-admin")
4. Disable Google Analytics (not needed)
5. Click "Create project"

## 2. Create Database
1. In your project, click "Realtime Database"
2. Click "Create Database"
3. Select "Start in test mode"
4. Choose a region close to you
5. Click "Enable"

## 3. Get Database URL
1. In Realtime Database, copy the URL (e.g., `https://rickware-admin-default-rtdb.firebaseio.com`)

## 4. Get API Key (optional but recommended)
1. Click the gear icon → "Project settings"
2. Scroll to "Your apps" → click the web icon `</>`
3. Register app name
4. Copy the `apiKey` value

## 5. Set Database Rules (for security)
In Realtime Database → Rules, paste:
```json
{
  "rules": {
    ".read": true,
    ".write": true
  }
}
```
For production, add authentication.

## 6. Configure Android App
1. Open the app → tap "Cloud" button in bottom bar
2. Paste your Database URL
3. Paste your API Key
4. Enter a Device ID (e.g., "viewboard-01")
5. Tap "Save"

## 7. Configure Windows Admin App
1. Run `python admin.py`
2. Paste the same Database URL
3. Paste the same API Key
4. Enter the same Device ID
5. Click "Connect"

## How It Works
- Android app pushes its current settings to Firebase on config save
- Android app pulls settings from Firebase every 30 seconds
- Windows app can read/write settings instantly
- Changes propagate over the internet, no local network needed
- Works even when the Android app is in background

## Database Structure
```
/devices/
  /device-id-1/
    /settings/
      rickroll_enabled: true
      text_replace_enabled: false
      audio_chance: 250
      block_ir_enabled: true
      ...
  /device-id-2/
    /settings/
      ...
```
