/** @type {import('@bacons/apple-targets').Config} */
module.exports = {
  type: "watch",
  name: "ArtZikrWatch",
  displayName: "Art Zikr",
  bundleIdentifier: ".watchkitapp",
  deploymentTarget: "10.0",
  icon: "../../assets/images/icon.png",
  frameworks: ["WatchKit", "WatchConnectivity", "CoreMotion", "UserNotifications", "WidgetKit"],
  entitlements: {
    "com.apple.security.application-groups": ["group.com.prayerwatch.app"],
    "com.apple.developer.usernotifications.time-sensitive": true,
  },
};
