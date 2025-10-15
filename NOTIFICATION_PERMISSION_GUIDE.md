# Notification Permission Implementation Guide

## Overview
This document explains the notification permission implementation added to the GbGallery app to ensure backup progress notifications are visible to users.

## Problem
The backup system was working correctly, but notifications were being blocked at the system level because:
- The app's notification importance was set to "NONE"
- Android 13+ requires explicit notification permission

## Solution
Added comprehensive notification permission support with multiple touchpoints:

### 1. Added POST_NOTIFICATIONS Permission
**File:** `AndroidManifest.xml`
- Added `<uses-permission android:name="android.permission.POST_NOTIFICATIONS" />` for Android 13+
- This permission is required to show notifications on Android 13 and higher

### 2. Created NotificationPermissionHelper
**File:** `app/src/main/java/com/example/gbgallery/Utils/NotificationPermissionHelper.kt`

A utility class that provides:
- `hasNotificationPermission()` - Check if notification permission is granted
- `requestNotificationPermission()` - Request notification permission from user
- `shouldShowRationale()` - Check if we should show permission rationale
- `openNotificationSettings()` - Open app notification settings
- `openAppSettings()` - Open app details settings

### 3. MainActivity Permission Request
**File:** `app/src/main/java/com/example/gbgallery/MainActivity.kt`

Added automatic permission request on app launch:
- Checks notification permission when MainActivity is created
- Requests permission if not granted (Android 13+)
- Shows toast messages based on user response
- Handles `onRequestPermissionsResult` to respond to user's choice

### 4. BackupSettingsScreen Warning
**File:** `app/src/main/java/com/example/gbgallery/Screens/BackupSettingsScreen.kt`

Added visual warning when automatic backup is enabled but notifications are disabled:
- Shows a prominent card with notification icon
- Displays message: "Enable Notifications - Tap to allow notifications and see backup progress"
- Tapping the card opens system notification settings
- Only shows when backup is enabled but notification permission is denied

## User Experience

### First Launch
1. User opens app for the first time
2. System shows notification permission dialog
3. User grants or denies permission
4. Toast message confirms the choice

### Backup Settings Screen
If notifications are disabled while backup is enabled:
1. User sees a prominent warning card
2. Tapping the card opens system notification settings
3. User can enable notifications directly

### Enabling Backup Without Notifications
If user enables backup but denied notification permission:
- Warning card appears immediately
- User is guided to enable notifications
- Backup works but no progress notifications visible

## Testing

### Test Notification Permission
```bash
# Check current notification state
adb shell dumpsys notification | grep com.example.gbgallery

# Check if permissions are granted
adb shell dumpsys package com.example.gbgallery | grep POST_NOTIFICATIONS
```

### Manually Trigger Permission Request
1. Uninstall and reinstall app
2. Open app - permission dialog should appear
3. Grant permission and check logs:
```bash
adb logcat | grep -E "MainActivity|NotificationPermission"
```

### Test Backup with Notifications
1. Grant notification permission
2. Enable automatic backup
3. Take a photo with camera
4. Verify backup notification appears

## Developer Notes

### Permission Check Logic
```kotlin
// Check notification permission (works on all Android versions)
val hasPermission = NotificationPermissionHelper.hasNotificationPermission(context)

// Request permission (only prompts on Android 13+)
NotificationPermissionHelper.requestNotificationPermission(activity)
```

### Opening Settings
```kotlin
// Open notification settings
NotificationPermissionHelper.openNotificationSettings(context)

// Open app settings
NotificationPermissionHelper.openAppSettings(context)
```

## Backwards Compatibility
- Android 12 and below: Notifications are always allowed, no permission needed
- Android 13+: Explicit permission required
- The helper class handles all version-specific logic automatically

## Troubleshooting

### Notifications Still Not Showing
1. Check app notification settings in system settings
2. Verify notification channel is created:
```bash
adb shell dumpsys notification | grep backup_channel
```
3. Check notification importance level (should be at least 2)
4. Restart the app after granting permission

### Permission Dialog Not Appearing
- The dialog only appears once per install
- To reset: Uninstall and reinstall the app
- Or manually revoke permission in system settings and relaunch app

## Related Files
- `AndroidManifest.xml` - Permission declaration
- `NotificationPermissionHelper.kt` - Permission utility
- `MainActivity.kt` - Launch-time permission request
- `BackupSettingsScreen.kt` - Warning UI
- `BackupWorker.kt` - Backup notification creation

## References
- [Android Notification Permission](https://developer.android.com/develop/ui/views/notifications/notification-permission)
- [Request Runtime Permissions](https://developer.android.com/training/permissions/requesting)
- [POST_NOTIFICATIONS Permission](https://developer.android.com/reference/android/Manifest.permission#POST_NOTIFICATIONS)
