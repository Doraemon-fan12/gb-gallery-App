# Backup Settings Screen - UI States

## State 1: Backup Ready (Default State)

```
┌─────────────────────────────────────────┐
│  ← Backup Settings                      │
└─────────────────────────────────────────┘

┌─────────────────────────────────────────┐
│  Automatic Backup              [ON]     │
│  Back up photos automatically to cloud  │
└─────────────────────────────────────────┘

┌─────────────────────────────────────────┐
│           🚀                            │
│        [  Backup Now  ]                 │
└─────────────────────────────────────────┘

Last backup: 2 hours ago

Folders to back up
┌─────────────────────────────────────────┐
│  ⭐ Camera                      ☑       │
│  312 photos                             │
└─────────────────────────────────────────┘
...
```

## State 2: Backup In Progress

```
┌─────────────────────────────────────────┐
│  ← Backup Settings                      │
└─────────────────────────────────────────┘

┌─────────────────────────────────────────┐
│  Automatic Backup              [ON]     │
│  Back up photos automatically to cloud  │
└─────────────────────────────────────────┘

┌─────────────────────────────────────────┐
│  Backup in progress...          ⟳      │
│  15 of 42 photos                        │
│  ▓▓▓▓▓▓▓░░░░░░░░░░░░░░░░░░░░░░░        │
│  [Progress bar: 35%]                    │
└─────────────────────────────────────────┘

Last backup: 2 hours ago

Folders to back up
┌─────────────────────────────────────────┐
│  ⭐ Camera                      ☑       │
│  312 photos                             │
└─────────────────────────────────────────┘
...
```

## State 3: Backup Disabled

```
┌─────────────────────────────────────────┐
│  ← Backup Settings                      │
└─────────────────────────────────────────┘

┌─────────────────────────────────────────┐
│  Automatic Backup              [OFF]    │
│  Back up photos automatically to cloud  │
└─────────────────────────────────────────┘

(No backup button shown)

Folders to back up
┌─────────────────────────────────────────┐
│  ⭐ Camera                      ☐       │
│  312 photos                  (disabled) │
└─────────────────────────────────────────┘
...
```

## State 4: No Permission

```
┌─────────────────────────────────────────┐
│  ← Backup Settings                      │
└─────────────────────────────────────────┘

┌─────────────────────────────────────────┐
│  Automatic Backup              [OFF]    │
│  Back up photos automatically to cloud  │
└─────────────────────────────────────────┘

Folders to back up

┌─────────────────────────────────────────┐
│              ⚠️                         │
│    Storage Permission Required          │
│                                         │
│  Please grant storage permission to     │
│  scan photo folders.                    │
│                                         │
│       [ Grant Permission ]              │
└─────────────────────────────────────────┘
```

## Component Breakdown

### Manual Backup Card (When Enabled & Ready)
- **Container:** Material3 Card with `secondaryContainer` color
- **Layout:** Column with full width
- **Button:**
  - Full width
  - Contains upload icon (Send icon) + "Backup Now" text
  - Primary button styling
  - onClick triggers `BackupWorker.triggerImmediateBackup(context)`

### Manual Backup Card (When Running)
- **Container:** Same Card styling
- **Layout:** Column with multiple rows
- **Row 1:**
  - Left: Column with "Backup in progress..." (16sp, Medium) + "X of Y photos" (13sp, secondary)
  - Right: CircularProgressIndicator (32dp)
- **Progress Bar:**
  - LinearProgressIndicator
  - Shows percentage: progress/total
  - Full width
  - 12dp spacing above

### Progress Tracking
- **isBackupRunning:** Boolean - true when WorkInfo.State == RUNNING
- **backupProgress:** Int - current photo count
- **backupTotal:** Int - total photos to backup
- Updates reactively via WorkManager LiveData observer

### Notification Integration
While backup runs, user sees:
1. **In-app progress** (this card)
2. **System notification** with same progress
   - Notification shows: "Backing up photos (X/Y)..."
   - Progress bar in notification
   - Ongoing notification (can't be dismissed)
   - Shows upload icon

### Data Flow
```
User taps "Backup Now"
    ↓
BackupWorker.triggerImmediateBackup(context)
    ↓
WorkManager enqueues OneTimeWorkRequest with WORK_TAG
    ↓
BackupWorker.doWork() starts executing
    ↓
Worker calls setProgress(workDataOf("progress" to X, "total" to Y))
    ↓
WorkManager LiveData observer detects state change
    ↓
UI recomposes with updated progress values
    ↓
User sees progress bar and counter update
    ↓
Worker completes
    ↓
WorkInfo.State changes to SUCCEEDED
    ↓
UI recomposes back to default "Backup Now" button state
    ↓
User sees completion notification
```

## Material3 Design Tokens Used

### Colors
- `primaryContainer` - Main backup toggle card
- `secondaryContainer` - Manual backup card
- `surfaceVariant` - Info card at bottom
- `primary` - Camera badge
- `onPrimary` - Camera badge text
- `onSurfaceVariant` - Secondary text

### Typography
- 18sp Bold - Card titles
- 16sp Medium - Backup progress text
- 14sp - Body text
- 13sp - Photo counts, secondary info

### Spacing
- 16dp - Standard padding
- 8dp - Small spacing
- 12dp - Medium spacing
- 32dp - Loading indicator size

### Components
- Card - Container for settings groups
- Switch - Enable/disable backup
- Button - Manual backup trigger
- Checkbox - Folder selection
- CircularProgressIndicator - Loading state
- LinearProgressIndicator - Progress bar
- Icon - Visual indicators
