const { withProjectBuildGradle, withSettingsGradle } = require('expo/config-plugins');

/**
 * Expo Config Plugin that:
 * 1. Includes `:wear` pointing to `../wear-app` (outside `android/`, safe from prebuild --clean).
 * 2. Adds Kotlin Compose Compiler Gradle plugin to root `android/build.gradle` for `:wear`.
 */
function withWearApp(config) {
  config = withSettingsGradle(config, (mod) => {
    const snippet = [
      "include ':wear'",
      "project(':wear').projectDir = new File(rootProject.projectDir, '../wear-app')",
    ].join('\n');

    if (!mod.modResults.contents.includes("project(':wear').projectDir")) {
      mod.modResults.contents = `${mod.modResults.contents.trimEnd()}\n${snippet}\n`;
    }
    return mod;
  });

  config = withProjectBuildGradle(config, (mod) => {
    const composeClasspath =
      "classpath('org.jetbrains.kotlin:compose-compiler-gradle-plugin:2.2.10')";
    if (!mod.modResults.contents.includes('compose-compiler-gradle-plugin')) {
      mod.modResults.contents = mod.modResults.contents.replace(
        "classpath('com.facebook.react:react-native-gradle-plugin')",
        `classpath('com.facebook.react:react-native-gradle-plugin')\n    ${composeClasspath}`
      );
    }
    return mod;
  });

  return config;
}

module.exports = withWearApp;
