# Automatic Backup - Testing & Debug Guide

## ✅ **Latest Improvements Installed:**

1. ✅ **Fixed duplicate detection** - Properly tracks backed up files
2. ✅ **Enhanced logging** - Detailed logs for troubleshooting
3. ✅ **Notification channel** - Created on app startup
4. ✅ **PendingResult** - Keeps BroadcastReceiver alive longer
5. ✅ **Better error handling** - Won't crash on edge cases

---

## 📋 **Step-by-Step Testing:**

### 1. **Enable Backup**
```
1. Open app
2. Go to Profile → Backup Settings
3. Enable "Automatic Backup"
4. Verify Camera folder is checked ✓
```

### 2. **Clear Old State (First Time)**
```bash
# Clear app data to start fresh
adb shell pm clear com.example.gbgallery

# Then re-enable backup in the app
```

### 3. **Monitor Logs in Real-Time**
```bash
# Open this in a terminal and keep it running
adb logcat -c
adb logcat | grep -E "MediaAddedReceiver|BackupWorker|BackupPrefs"
```

### 4. **Take a Photo**
```
1. Keep the log terminal visible
2. Open Camera app
3. Take a photo
4. Watch the logs!
```

---

## 🔍 **What You Should See in Logs:**

### When Working Correctly:
```
MediaAddedReceiver: ========================================
MediaAddedReceiver: Media broadcast received: android.intent.action.MEDIA_SCANNER_SCAN_FILE
MediaAddedReceiver: Data: file:///storage/emulated/0/DCIM/Camera/IMG_20250114.jpg
MediaAddedReceiver: ========================================
MediaAddedReceiver: Backup enabled: true
MediaAddedReceiver: Enabled folders: [/storage/emulated/0/DCIM/Camera]
MediaAddedReceiver: Processing media scan: file:///...
MediaAddedReceiver: Waiting 5 seconds for changes to settle...
MediaAddedReceiver: Scanning for new photos...
BackupPrefs: File /path/to/photo.jpg backed up: false (total: 0)
MediaAddedReceiver: ✅ Found 1 new photos!
MediaAddedReceiver:   - /storage/emulated/0/DCIM/Camera/IMG_20250114.jpg
MediaAddedReceiver: Triggering BackupWorker...
BackupWorker: Starting automatic backup...
BackupWorker: Found 1 photos to backup
```

### If Backup is Disabled:
```
MediaAddedReceiver: Backup enabled: false
MediaAddedReceiver: Backup disabled, ignoring broadcast
```

### If No New Photos:
```
MediaAddedReceiver: Scanning for new photos...
MediaAddedReceiver: No new photos to backup
```

---

## 🐛 **Troubleshooting:**

### Problem: No logs from MediaAddedReceiver

**Cause:** Broadcast not being sent by system

**Solutions:**
1. **Manually trigger it:**
   ```bash
   adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE \
     -d file:///sdcard/DCIM/Camera/test.jpg
   ```

2. **Check receiver is registered:**
   ```bash
   adb shell dumpsys package com.example.gbgallery | grep MediaAddedReceiver
   ```
   Should show: `com.example.gbgallery/.Backup.MediaAddedReceiver`

3. **Force media rescan:**
   ```bash
   # Rescan entire DCIM folder
   adb shell am broadcast -a android.intent.action.MEDIA_MOUNTED \
     -d file:///sdcard/DCIM
   ```

### Problem: "Backup enabled: false"

**Solution:**
1. Open app
2. Go to Profile → Backup Settings
3. Toggle "Automatic Backup" OFF then ON again
4. Verify it says "Backup scheduled + photo observer started"

### Problem: "No new photos to backup"

**Possible causes:**
1. **Photo already backed up**
   - Check logs: `BackupPrefs: File X backed up: true`
   - Solution: Take a new photo or clear app data

2. **Folder not enabled**
   - Check logs: `MediaAddedReceiver: Enabled folders: []`
   - Solution: Enable Camera folder in Backup Settings

3. **Photo in wrong folder**
   - Only folders selected in settings are scanned
   - Solution: Enable the folder containing the photo

### Problem: No notification appears

**Check:**
1. **Notification channel exists:**
   ```bash
   adb shell dumpsys notification_listener | grep backup_channel
   ```

2. **Notifications not blocked:**
   - Android Settings → Apps → GB Gallery → Notifications
   - Ensure "Photo Backup" channel is enabled

3. **Check notification logs:**
   ```bash
   adb logcat | grep "BackupWorker.*notification"
   ```

---

## 🧪 **Manual Testing Commands:**

### Test 1: Simulate Media Scan
```bash
# This should trigger the receiver
adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE \
  -d file:///sdcard/DCIM/Camera/IMG_test.jpg
```

### Test 2: Check Backed Up Files List
```bash
# View SharedPreferences
adb shell run-as com.example.gbgallery \
  cat /data/data/com.example.gbgallery/shared_prefs/backup_preferences.xml
```

### Test 3: Clear Backed Up Files (Reset)
```bash
# Clear just the backed up files list
adb shell pm clear com.example.gbgallery
# Then re-enable backup in the app
```

### Test 4: Trigger Backup Directly
```bash
# Start BackupWorker immediately (bypass detection)
adb shell am start-foreground-service \
  -n com.example.gbgallery/.Backup.BackupWorker
```

---

## 📊 **Debug Checklist:**

- [ ] Backup is enabled in settings
- [ ] Camera folder is checked
- [ ] MediaAddedReceiver shows in dumpsys
- [ ] Logs show "Media broadcast received"
- [ ] Logs show "Backup enabled: true"
- [ ] Logs show enabled folders list
- [ ] Logs show "Found X new photos"
- [ ] BackupWorker starts
- [ ] Notification appears
- [ ] Photo uploads to GitHub

---

## 🔧 **Common Issues & Fixes:**

### Issue: Duplicates Being Uploaded

**Logs show:**
```
BackupPrefs: File X backed up: false (total: 0)
# Even though it was uploaded before
```

**Solution:**
- The backed-up files list is being cleared
- Check if app data is being cleared between tests
- Verify SharedPreferences is persisting

**Verify:**
```bash
adb logcat | grep "Marked file as backed up"
# Should see this after each successful upload
```

### Issue: Backup Starts but No Notification

**Check BackupWorker logs:**
```bash
adb logcat | grep "BackupWorker"
```

**Should see:**
```
BackupWorker: Creating notification channel
BackupWorker: Showing notification: Backing up X photos...
```

**If missing:**
- Notification channel not created
- Check GbGalleryApp logs for "Notification channel created"

### Issue: App Closed = No Detection

**This is expected** if:
- Android kills your app process completely
- Broadcast receiver needs app to be "alive" (even in background)

**Solutions:**
1. Keep app in recent apps (don't swipe away)
2. Or: Use periodic WorkManager (every 6 hours) as fallback
3. Or: User must open app once a day

**Current behavior:**
- Periodic backup runs every 6 hours (even if app closed)
- Instant detection only works if app process is alive

---

## 📱 **Real-World Testing:**

### Day 1: Initial Setup
1. Install app
2. Enable backup
3. Take 5 photos throughout the day
4. Verify all 5 are backed up

### Day 2: Background Test
1. Don't open the app all day
2. Take photos
3. Check if periodic backup (6 hours) catches them

### Day 3: Mixed Use
1. Open app in morning
2. Take photos (should auto-backup)
3. Close app
4. Take more photos (6-hour backup should catch them)

---

## 🎯 **Success Criteria:**

Your backup is working if:

1. ✅ Take photo → See logs within 5-10 seconds
2. ✅ Notification appears
3. ✅ Photo appears in GitHub repo
4. ✅ Taking same photo again = skipped (not duplicate)
5. ✅ Multiple photos = batch upload

---

## 📞 **Need Help?**

Check these logs in order:

1. **GbGalleryApp** - App startup, channel creation
2. **MediaAddedReceiver** - Broadcast detection
3. **BackupPrefs** - File tracking, duplicate detection  
4. **BackupWorker** - Actual upload process

Full debug command:
```bash
adb logcat -c
adb logcat *:S \
  GbGalleryApp:D \
  MediaAddedReceiver:D \
  BackupPrefs:D \
  BackupWorker:D
```

This shows ONLY backup-related logs!
