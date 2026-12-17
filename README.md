# Art Zikr — Application Prière, Zikiri Meter & Montre Connectée

Application mobile compagnon (iOS / Android) et montre connectée (Wear OS / watchOS) pour le suivi des heures de prière, le Zikiri Meter par détection de tap du doigt, le réveil intelligent, le jeûne et le Coran.

---

## 🏷️ Historique des Versions (Changelog)

### **v1.0.0** *(Version Actuelle)*

**📢 Description pour les utilisateurs (Store - Nouveautés de la mise à jour) :**
> *Lancement initial de Art Zikr sur smartphone et montre connectée : horaires de prière synchronisés, compteur Zikiri Meter mains libres par tap du doigt, réveil intelligent et widgets de cadran.*
* 🕌 **Heures de prière & Synchro montre :** Calcul automatique via GPS ou ville avec compte à rebours en direct et synchronisation bidirectionnelle téléphone ↔ montre.
* 📿 **Zikiri Meter par tap du doigt :** Comptage mains libres grâce aux capteurs de mouvement avec filtre anti-gestes du poignet, slider de sensibilité (1–100 %), cycles personnalisables (33/33/33 par défaut), gestes double/triple tap et remontée des sessions vers le téléphone.
* ⏰ **Réveil intelligent après la prière :** Détection de sommeil sur la montre et sonnerie configurable (par défaut +20 min après la prière sélectionnée).
* 📖 **Coran & Jeûne (Android / Wear OS) :** Lecture audio en boucle et alertes de jeûne synchronisées.
* ⌚ **Widgets & Complications :** Tuiles/complications Wear OS et widgets WatchKit (`accessoryCircular`, `accessoryRectangular`, `accessoryInline`, `accessoryCorner`).

**Détails techniques :**
* **Application Smartphone (`app/`, `src/`) :** Expo SDK 58 / React Native / TypeScript avec interface glassmorphisme, calendrier Aladhan hors-ligne (`src/services/aladhanApi.ts`, `src/services/storage.ts`), pont montre (`src/services/watchBridge.ts`), lecteur Coran (`src/hooks/useQuranPlayer.ts`) et suivi du jeûne (`src/hooks/useFastingPlan.ts`).
* **Pont Natif Montre (`modules/wear-sync/`) :**
  * Android : `WearSyncModule.kt` & `PhoneWearListenerService.kt` via Wearable Data Layer (`NodeClient` / `DataClient`).
  * iOS : `WearSyncModule.swift` via `WatchConnectivity` (`WCSession`, `updateApplicationContext`, `transferUserInfo`).
* **Application Wear OS (`wear-app/`) :** Module natif Kotlin + Jetpack Compose (`FingerTapDetector.kt`, `ZikrSessionManager.kt`, `SleepWakeService.kt`, `PrayerTileService.kt`, `PrayerComplicationService.kt`).
* **Application Apple Watch (`targets/watch/`, `targets/widget/`, `swift-core/`) :** App watchOS SwiftUI + WidgetKit via `@bacons/apple-targets` (`FingerTapDetector.swift`, `ZikrSessionManager.swift`, `SleepWakeService.swift`, `PrayerNotificationScheduler.swift`, `ArtZikrWidgets.swift`) avec modes de simulation `#if targetEnvironment(simulator)`.
* **Versioning & Build :** Version `1.0.0` (`versionCode: 2` pour Android téléphone, `versionCode: 100002` pour Wear OS, `buildNumber: "2"` pour iOS dans `app.json`, `package.json`, `android/app/build.gradle` et `wear-app/build.gradle`).

---

## 📦 Builds, Versioning & Tests

### Incrémenter et builder les 2 AAB Android en local (keystore géré par EAS)
```bash
npm run build:aabs
```
* Met à jour `app.json`, `package.json`, `android/app/build.gradle` (`versionCode: N`) et `wear-app/build.gradle` (`versionCode: 100000 + N` afin d'éviter toute collision sur la même fiche Google Play Store).
* Génère :
  * Téléphone : `android/app/build/outputs/bundle/release/app-release.aab`
  * Montre Wear OS : `wear-app/build/outputs/bundle/release/wear-release.aab`
* Pour rebuilder sans incrémenter la version : `npm run build:aabs:no-update`.
* Pour passer en `minor` ou `major` : `node ./scripts/bump-version.js minor` (ou `major`) puis `npm run build:aabs:no-update`.

### Build iOS + Apple Watch (App Store)
```bash
npm run build:ios:eas
```
*(L'app watchOS `ArtZikrWatch` et ses widgets `ArtZikrWidgets` sont embarqués dans le même `.ipa` iOS pour une publication unique sur App Store Connect.)*

### Vérifications & Tests
```bash
npm run check                               # TypeScript + Jest (17 tests)
cd swift-core && swift test                 # Tests cœur watchOS Swift (18 tests)
cd android && ./gradlew :wear:testDebugUnitTest
```
