# Firebase Console - SHA Certificate Fingerprints

## ✅ Release APK Built Successfully!

**Location:** `app/build/outputs/apk/release/app-release.apk`

---

## 🔐 Release Keystore Details

### Keystore Information:
- **Keystore File:** `app/release-keystore.jks`
- **Keystore Password:** `gbgallery2024`
- **Key Alias:** `gbgallery-release`
- **Key Password:** `gbgallery2024`
- **Validity:** 10,000 days (~27 years)

### Organization Details:
- **CN (Common Name):** GB Gallery
- **OU (Organizational Unit):** Development
- **O (Organization):** GB Gallery
- **L (Locality):** Unknown
- **ST (State):** Unknown
- **C (Country):** IN

---

## 📋 SHA Fingerprints for Firebase Console

### ⭐ Add These to Firebase Console:

**SHA-1:**
```
0E:A4:06:00:A5:28:18:2C:83:7A:88:F0:96:84:2F:1F:E3:21:0E:AB
```

**SHA-256:**
```
0C:CA:8F:9F:7B:F6:B3:7E:BE:F2:BE:AC:D5:AD:B9:44:72:67:39:FF:0D:23:0F:95:55:22:72:08:F8:0A:AE:E4
```

---

## 📖 How to Add to Firebase Console

1. Go to [Firebase Console](https://console.firebase.google.com/)
2. Select your project: **GB Gallery**
3. Click on **Project Settings** (gear icon)
4. Scroll down to **Your apps** section
5. Find your Android app: `com.example.gbgallery`
6. Click **Add fingerprint**
7. Paste the **SHA-1** fingerprint and save
8. Click **Add fingerprint** again
9. Paste the **SHA-256** fingerprint and save

### Alternative - Using Firebase CLI:
```bash
firebase apps:sdkconfig android com.example.gbgallery
```

---

## 🔑 How to Regenerate SHA Fingerprints (If Needed)

```powershell
keytool -list -v -keystore "app\release-keystore.jks" -alias gbgallery-release -storepass gbgallery2024
```

---

## 📦 Build Commands

### Build Release APK:
```powershell
.\gradlew assembleRelease
```

### Build Release App Bundle (for Play Store):
```powershell
.\gradlew bundleRelease
```

### Install Release APK:
```powershell
adb install app\build\outputs\apk\release\app-release.apk
```

---

## ⚠️ Important Notes

1. **Keep the keystore file safe!** - Without it, you cannot update your app in the Play Store
2. **Backup the keystore** - Store it securely (cloud storage, external drive, etc.)
3. **Never commit keystore to Git** - Add `*.jks` and `keystore.properties` to `.gitignore`
4. **SHA fingerprints are unique** to this keystore - changing the keystore will require new SHA fingerprints

---

## 🔄 For Google Sign-In to Work:

After adding the SHA fingerprints to Firebase:

1. Download the updated `google-services.json` from Firebase Console
2. Replace the old `google-services.json` in `app/` directory
3. Rebuild the app
4. Google Sign-In will now work with the release build

---

## 📱 Testing Release Build

```powershell
# Uninstall debug version first
adb uninstall com.example.gbgallery

# Install release version
adb install app\build\outputs\apk\release\app-release.apk
```

---

## 🎯 Next Steps

1. ✅ Add SHA-1 to Firebase Console
2. ✅ Add SHA-256 to Firebase Console  
3. ✅ Download updated `google-services.json`
4. ✅ Replace old `google-services.json`
5. ✅ Rebuild release APK
6. ✅ Test Google Sign-In

---

**Release APK Ready to Deploy! 🚀**
