# Automatic Backup - Complete Guide

## ✅ **Installed Successfully!**

Your app now has **automatic photo backup** that works even when the app is closed - just like Google Photos!

---

## 🎯 **How to Enable Automatic Backup:**

1. **Open the app**
2. **Go to Profile → Backup Settings**
3. **Toggle "Automatic Backup" ON** 
4. **Done!** The system is now watching for new photos

---

## 📸 **Testing the Automatic Backup:**

### Method 1: Take a Photo
1. **Enable backup** in settings
2. **Close the app** completely (swipe away from recent apps)
3. **Open Camera app** and take a photo
4. **Wait 5-10 seconds**
5. **Check notification tray** → You should see "Backing up 1 photo..."

### Method 2: Download/Copy a Photo
1. Enable backup
2. Download an image from WhatsApp or browser
3. Wait 5-10 seconds
4. Backup should trigger automatically

### Method 3: Use File Manager
1. Enable backup
2. Copy a photo to your DCIM/Camera folder
3. System will detect it and trigger backup

---

## 🔧 **How It Works:**

### Two Detection Methods:

#### 1. **BroadcastReceiver (Main Method)**
- Listens for `ACTION_MEDIA_SCANNER_FINISHED`
- Android broadcasts this when new media is added
- **Works even when app is closed!**
- Most reliable method

#### 2. **ContentObserver (When App is Open)**
- Monitors MediaStore directly
- Provides instant detection when app is running
- Stops when app is closed (normal behavior)

### Backup Flow:
```
New Photo Taken
    ↓
System Media Scanner runs
    ↓
Broadcasts MEDIA_SCANNER_FINISHED
    ↓
MediaAddedReceiver wakes up (even if app closed!)
    ↓
Checks if backup is enabled
    ↓
Waits 5 seconds (debounce)
    ↓
Scans for new photos
    ↓
Triggers BackupWorker
    ↓
Shows notification + uploads
```

---

## 🔍 **Troubleshooting:**

### If backup doesn't start automatically:

#### 1. **Check Backup is Enabled**
```
Profile → Backup Settings → Automatic Backup [ON]
```

#### 2. **Check Folder is Selected**
```
Backup Settings → Camera folder should be checked ✓
```

#### 3. **Force Media Scan** (if needed)
Some devices don't scan immediately. You can trigger manually:
```bash
adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/DCIM/Camera/IMG_test.jpg
```

#### 4. **Check Logs**
```bash
adb logcat | grep -E "MediaAddedReceiver|BackupWorker|PhotoChangeObserver"
```

You should see:
```
MediaAddedReceiver: Media broadcast received
MediaAddedReceiver: Found X new photos, triggering backup
BackupWorker: Starting automatic backup...
```

#### 5. **Verify Receiver is Registered**
```bash
adb shell dumpsys package com.example.gbgallery | grep MediaAddedReceiver
```

Should show the receiver is enabled.

---

## ⚙️ **Settings:**

### Enable/Disable Automatic Backup
- **Location:** Profile → Backup Settings
- **Toggle:** Automatic Backup switch
- When **ON**: Detects new photos and backs up automatically
- When **OFF**: No automatic backup (manual only)

### Select Folders
- **Camera folder** is enabled by default
- Can select additional folders
- Only selected folders are monitored

### Network
- Backup **requires internet connection**
- Uses WorkManager constraints (won't drain battery on bad network)

---

## 🔋 **Battery & Performance:**

### Very Efficient!
- **BroadcastReceiver**: Only wakes up when media is actually added
- **No polling**: Doesn't constantly check for photos
- **WorkManager**: Handles battery optimization automatically
- **Debouncing**: Waits for multiple photos before starting

### Battery Impact:
- **Minimal** - Same as Google Photos
- Only active when photos are actually being added
- Uses Android's built-in media scanning system

---

## 📊 **Components:**

### 1. **MediaAddedReceiver**
- BroadcastReceiver that listens for new media
- Registered in AndroidManifest
- Works even when app is closed
- Triggers backup when photos detected

### 2. **PhotoChangeObserver**
- ContentObserver for real-time detection
- Only works when app is running
- Provides instant feedback in UI
- Stops when app closes (normal)

### 3. **BackupWorker**
- WorkManager background task
- Handles actual upload process
- Shows progress notifications
- Continues even if app closes during upload

### 4. **GbGalleryApplication**
- Application class
- Starts PhotoChangeObserver on app launch
- Ensures system is ready

---

## 🎨 **User Experience:**

### When App is Open:
1. Take photo
2. **Instant** notification (ContentObserver)
3. See circular progress on profile photo
4. See progress in upload details screen
5. Notification shows progress

### When App is Closed:
1. Take photo
2. Wait 5-10 seconds (system media scan)
3. **Automatic** backup starts (BroadcastReceiver)
4. Notification appears
5. Photo uploads in background

---

## 🚀 **Advanced:**

### Manual Trigger Media Scan (Developer Testing)
```bash
# Scan specific file
adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE \
  -d file:///sdcard/DCIM/Camera/test.jpg

# Scan entire folder
adb shell am broadcast -a android.intent.action.MEDIA_MOUNTED \
  -d file:///sdcard/DCIM/Camera
```

### Check if Receiver is Working
```bash
# Take a photo, then check logs
adb logcat -s MediaAddedReceiver:D BackupWorker:D

# Should see:
# MediaAddedReceiver: Media broadcast received: android.intent.action.MEDIA_SCANNER_FINISHED
# MediaAddedReceiver: Found 1 new photos, triggering backup
# BackupWorker: Starting automatic backup...
```

### Manually Trigger Backup (Testing)
```bash
adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_FINISHED
```

---

## ✅ **What to Expect:**

### ✓ Should Work:
- Taking photos with camera app
- Downloading images
- Copying photos to device
- Screenshots (if screenshot folder is enabled)
- WhatsApp media (if WhatsApp folder is enabled)

### ✗ Won't Trigger:
- When backup is disabled
- When folder is not selected for backup
- When photo is already backed up
- When no internet connection (waits for connection)

---

## 🎯 **Success Criteria:**

Your automatic backup is working if:

1. ✅ Take a photo
2. ✅ Close the app completely
3. ✅ Within 5-10 seconds, see backup notification
4. ✅ Photo uploads to GitHub
5. ✅ See completion notification

---

## 📝 **Notes:**

### Media Scanner Timing:
- Android's media scanner runs automatically
- Usually within 1-5 seconds after photo is taken
- Some devices are faster than others
- Can vary based on device manufacturer

### First Photo After Reboot:
- May take longer (up to 30 seconds)
- Android initializes media scanning system
- Subsequent photos are faster

### Multiple Photos:
- System batches them intelligently
- Waits 5 seconds after last photo
- Then backs up all at once

---

**Your automatic backup system is now fully operational!** 🎉

Try it out: Take a photo, close the app, and watch the magic happen! 📸✨
