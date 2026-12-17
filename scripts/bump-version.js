const fs = require('fs');
const path = require('path');

// 1. Update app.json
const appJsonPath = path.resolve(__dirname, '../app.json');
const content = fs.readFileSync(appJsonPath, 'utf8');
const cleanContent = content.replace(/\/\/.*$/gm, '');
const appJson = JSON.parse(cleanContent);

let nextVersionCode = 1;
if (appJson.expo.android && typeof appJson.expo.android.versionCode === 'number') {
  appJson.expo.android.versionCode += 1;
  nextVersionCode = appJson.expo.android.versionCode;
  console.log(`Android versionCode incremented to: ${nextVersionCode}`);
} else {
  if (!appJson.expo.android) {
    appJson.expo.android = {};
  }
  appJson.expo.android.versionCode = 2;
  nextVersionCode = 2;
  console.log('Android versionCode set to: 2');
}

const versionArg = process.argv[2];
if (versionArg) {
  if (versionArg === 'patch') {
    const parts = (appJson.expo.version || '1.0.0').split('.').map(Number);
    parts[2] = (parts[2] || 0) + 1;
    appJson.expo.version = parts.join('.');
  } else if (versionArg === 'minor') {
    const parts = (appJson.expo.version || '1.0.0').split('.').map(Number);
    parts[1] = (parts[1] || 0) + 1;
    parts[2] = 0;
    appJson.expo.version = parts.join('.');
  } else if (versionArg === 'major') {
    const parts = (appJson.expo.version || '1.0.0').split('.').map(Number);
    parts[0] = (parts[0] || 0) + 1;
    parts[1] = 0;
    parts[2] = 0;
    appJson.expo.version = parts.join('.');
  } else if (/^\d+\.\d+\.\d+/.test(versionArg)) {
    appJson.expo.version = versionArg;
  }
  console.log(`Version updated to: ${appJson.expo.version}`);
}

const currentVersionName = appJson.expo.version || '1.0.0';

if (appJson.expo.ios && appJson.expo.ios.buildNumber) {
  const currentBuildNumber = parseInt(appJson.expo.ios.buildNumber, 10);
  if (!isNaN(currentBuildNumber)) {
    appJson.expo.ios.buildNumber = (currentBuildNumber + 1).toString();
    console.log(`iOS buildNumber incremented to: ${appJson.expo.ios.buildNumber}`);
  }
}

fs.writeFileSync(appJsonPath, JSON.stringify(appJson, null, 2) + '\n');
console.log('app.json updated successfully.');

// 2. Keep android/app/build.gradle and wear-app/build.gradle in sync
const gradleFiles = [
  path.resolve(__dirname, '../android/app/build.gradle'),
  path.resolve(__dirname, '../wear-app/build.gradle'),
];

for (const gradlePath of gradleFiles) {
  if (!fs.existsSync(gradlePath)) continue;
  const isWear = gradlePath.includes('wear-app');
  // Google Play requires distinct versionCodes for Phone and Wear OS AABs on the same listing.
  const targetVersionCode = isWear ? 100000 + nextVersionCode : nextVersionCode;
  let gradleContent = fs.readFileSync(gradlePath, 'utf8');
  gradleContent = gradleContent.replace(/versionCode\s+\d+/, `versionCode ${targetVersionCode}`);
  gradleContent = gradleContent.replace(/versionName\s+["'][^"']+["']/, `versionName "${currentVersionName}"`);
  fs.writeFileSync(gradlePath, gradleContent);
  console.log(`${path.relative(path.resolve(__dirname, '..'), gradlePath)} updated successfully (versionCode ${targetVersionCode}).`);
}

// 3. Update package.json version if needed
const pkgJsonPath = path.resolve(__dirname, '../package.json');
if (fs.existsSync(pkgJsonPath)) {
  const pkg = JSON.parse(fs.readFileSync(pkgJsonPath, 'utf8'));
  if (pkg.version !== currentVersionName) {
    pkg.version = currentVersionName;
    fs.writeFileSync(pkgJsonPath, JSON.stringify(pkg, null, 2) + '\n');
    console.log('package.json version updated successfully.');
  }
}
