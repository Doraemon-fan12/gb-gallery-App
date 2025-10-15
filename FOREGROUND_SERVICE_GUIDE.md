# Foreground Service Implementation for Backup

## Problem
When the app is closed or swiped away from recent apps, the Android system kills background processes, causing the backup to stop. This is especially problematic when:
- User closes the app while backup is in progress
- System aggressively kills background tasks to save battery
- Long-running backups get interrupted

## Solution: Foreground Service

We've converted the `BackupWorker` to run as a **foreground service** with a persistent notification. This ensures:
- ✅ Backup continues even when app is closed
- ✅ System gives higher priority to the backup process
- ✅ User sees ongoing backup notification
- ✅ Backup won't be killed unexpectedly

## Implementation Details

### 1. Added Required Permissions
**File:** `AndroidManifest.xml`

```xml
<!-- Foreground service permission for Android 9+ -->
<uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
<uses-permission android:name="android.permission.FOREGROUND_SERVICE_DATA_SYNC" />
```

- `FOREGROUND_SERVICE` - Base permission for foreground services (Android 9+)
- `FOREGROUND_SERVICE_DATA_SYNC` - Specific permission for data sync operations (Android 14+)

### 2. Updated BackupWorker
**File:** `app/src/main/java/com/example/gbgallery/Backup/BackupWorker.kt`

#### Key Changes:

**a) Set as Foreground Service on Start:**
```kotlin
setForegroundAsync(createForegroundInfo("Preparing backup...", 0, 0, true))
```

**b) Update Foreground Notification During Progress:**
```kotlin
setForegroundAsync(createForegroundInfo(
    "Backing up photos ($progress/$totalPhotos)...",
    progress,
    totalPhotos,
    false
))
```

**c) Created ForegroundInfo Method:**
```kotlin
private fun createForegroundInfo(
    title: String,
    progress: Int,
    total: Int,
    isIndeterminate: Boolean = false
): ForegroundInfo {
    // Creates notification with progress bar
    // Specifies FOREGROUND_SERVICE_TYPE_DATA_SYNC for Android 10+
}
```

### 3. Foreground Service Type
For Android 10 (API 29) and above, we specify the service type:
```kotlin
ForegroundInfo(
    NOTIFICATION_ID,
    notification.build(),
    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
)
```

This tells the system that we're performing data synchronization, which is appropriate for photo backup.

## User Experience

### Before Foreground Service:
1. User starts backup
2. Backup notification appears
3. User closes app
4. ❌ Backup stops immediately
5. ❌ Photos remain unsynced

### After Foreground Service:
1. User starts backup
2. **Persistent notification appears** (cannot be dismissed)
3. User closes app
4. ✅ **Backup continues running**
5. ✅ Notification shows real-time progress
6. ✅ Notification automatically dismisses when backup completes

## Testing

### Test 1: Backup with App Closed
```bash
# Clear logcat
adb logcat -c

# Monitor backup logs
adb logcat | grep -E "BackupWorker|MediaBroadcast"

# Steps:
1. Open app and enable automatic backup
2. Take a photo
3. Verify backup starts
4. CLOSE the app (swipe away from recents)
5. Check logs - backup should continue
6. Check notification tray - should show progress
```

### Test 2: Verify Foreground Service
```bash
# Check running services
adb shell dumpsys activity services | grep -A 20 BackupWorker

# Should show:
# - Service is running
# - Has foreground service type
# - Is in foreground state
```

### Test 3: Monitor Notification
```bash
# Check active notifications
adb shell dumpsys notification | grep com.example.gbgallery

# Should show:
# - Active notification for backup
# - Notification is ongoing (cannot be dismissed)
# - Shows progress information
```

## Important Notes

### Battery Optimization
Some devices have aggressive battery optimization. If backup still stops:

1. **Disable Battery Optimization:**
   ```
   Settings → Apps → GbGallery → Battery → Unrestricted
   ```

2. **Allow Background Activity:**
   ```
   Settings → Apps → GbGallery → Battery → Background restriction → Unrestricted
   ```

3. **Manufacturer-Specific Settings:**
   - **Xiaomi/MIUI:** Settings → Battery & Performance → App Battery Saver → GbGallery → No restrictions
   - **Huawei/EMUI:** Settings → Battery → App Launch → GbGallery → Manual → Enable all
   - **OnePlus/OxygenOS:** Settings → Battery → Battery Optimization → GbGallery → Don't optimize
   - **Samsung/One UI:** Settings → Apps → GbGallery → Battery → Optimize battery usage → Turn off
   - **Oppo/ColorOS:** Settings → Battery → Battery Saver → GbGallery → Don't optimize

### Foreground Service Limitations

1. **Persistent Notification Required:**
   - The notification MUST be shown while backup is running
   - User cannot dismiss it until backup completes
   - This is a system requirement, not a bug

2. **Service Type Restrictions (Android 14+):**
   - Must declare `FOREGROUND_SERVICE_DATA_SYNC` permission
   - Service type must match the actual operation
   - System validates the service type

3. **User Initiated Only:**
   - Foreground services should be user-initiated
   - In our case, backup is triggered by:
     - User enabling automatic backup
     - User taking a photo (which triggers backup)
     - Scheduled periodic backup (user-configured)

## Troubleshooting

### Issue: Backup Still Stops When App is Closed

**Solution:**
1. Check battery optimization settings (see above)
2. Verify notification permission is granted
3. Ensure "Do Not Disturb" doesn't block notifications
4. Check device-specific power management settings

### Issue: Notification Not Showing

**Solution:**
1. Grant notification permission
2. Verify channel is created:
   ```bash
   adb shell dumpsys notification | grep backup_channel
   ```
3. Check notification importance level
4. Restart app after granting permission

### Issue: Service Crashes on Android 14+

**Solution:**
1. Verify `FOREGROUND_SERVICE_DATA_SYNC` permission in manifest
2. Check if service type is properly specified in `createForegroundInfo()`
3. Review crash logs:
   ```bash
   adb logcat | grep -E "AndroidRuntime|BackupWorker"
   ```

## Performance Considerations

### Battery Impact
- Foreground services have higher battery usage
- The backup worker is designed to:
  - Upload photos sequentially (not all at once)
  - Use small delays between uploads (500ms)
  - Complete and stop when no photos remain
  - Only run when new photos are detected

### Network Usage
- Backup only runs when network is connected (constraint)
- Uses Firebase Storage efficient upload
- Compresses images before upload
- Skips already backed-up photos

### System Resources
- Worker uses coroutines for efficient async operations
- Progress updates use `setForegroundAsync()` (non-blocking)
- Notification updates are throttled
- Service stops immediately when work is done

## Related Files
- `AndroidManifest.xml` - Permissions
- `BackupWorker.kt` - Foreground service implementation
- `BackupPreferencesManager.kt` - Backup state persistence
- `MediaAddedReceiver.kt` - Trigger for new photos
- `GbGalleryApplication.kt` - Photo observer initialization

## References
- [Foreground Services](https://developer.android.com/develop/background-work/services/foreground-services)
- [WorkManager and Foreground Services](https://developer.android.com/topic/libraries/architecture/workmanager/advanced/long-running)
- [Foreground Service Types](https://developer.android.com/about/versions/14/changes/fgs-types-required)
- [Battery Optimization](https://developer.android.com/training/monitoring-device-state/doze-standby)

## Version History

### v1.0 (Current)
- Added foreground service support
- Implemented persistent notification
- Added progress updates during backup
- Specified DATA_SYNC service type
- Supports Android 9+ through Android 14+
