import JSZip from 'jszip';
import type { AccountGroup, BrowserConfig, GeneratedFile, QuickSite } from '../types/browser';
import { DEFAULT_ACCOUNT_GROUPS, sanitizePackageId, SEARCH_ENGINES } from './browserUtils';

import workflowRaw from '../../.github/workflows/build-apk.yml?raw';
import layoutXmlRaw from '../../android-project/app/src/main/res/layout/activity_main.xml?raw';
import manifestXmlRaw from '../../android-project/app/src/main/AndroidManifest.xml?raw';
import appGradleRaw from '../../android-project/app/build.gradle.kts?raw';
import stringsXmlRaw from '../../android-project/app/src/main/res/values/strings.xml?raw';
import colorsXmlRaw from '../../android-project/app/src/main/res/values/colors.xml?raw';
import themesXmlRaw from '../../android-project/app/src/main/res/values/themes.xml?raw';
import settingsGradleRaw from '../../android-project/settings.gradle.kts?raw';
import rootGradleRaw from '../../android-project/build.gradle.kts?raw';
import gradlePropertiesRaw from '../../android-project/gradle.properties?raw';
import proguardRaw from '../../android-project/app/proguard-rules.pro?raw';

// Dynamically bundle EVERY Kotlin source file, drawable XML, and wallpaper image from android-project/
const kotlinModules = import.meta.glob<string>(
  '../../android-project/app/src/main/java/com/omnix/browser/*.kt',
  { query: '?raw', import: 'default', eager: true }
);

const drawableXmlModules = import.meta.glob<string>(
  '../../android-project/app/src/main/res/drawable/*.xml',
  { query: '?raw', import: 'default', eager: true }
);

const wallpaperUrlModules = import.meta.glob<string>(
  '../../android-project/app/src/main/res/drawable-nodpi/*.{jpg,jpeg,png,webp}',
  { query: '?url', import: 'default', eager: true }
);

const assetHtmlModules = import.meta.glob<string>(
  '../../android-project/app/src/main/assets/*.html',
  { query: '?raw', import: 'default', eager: true }
);

const KOTLIN_SUMMARIES: Record<string, string> = {
  'MainActivity.kt': 'Core browser with Simple/Clean Grid/Accounts templates, Dark/Light mode, 10 wallpapers, and built-in app overlays.',
  'BrowserStore.kt': 'Persistent store with homeTemplate (default simple), darkMode, 10 wallpaper IDs, tabs, likes, and downloads.',
  'YouTubeMusicEngine.kt': 'YouTube Music InnerTube feed & search engine with infinite pagination and artwork cache.',
  'YouTubeMusicPlayerController.kt': 'Spotify-style ad-free music player with RecyclerView auto-loading and mini-player.',
  'TurboSaverEngine.kt': 'Universal video & audio downloader engine (yt-dlp + FFmpeg + native resolvers).',
  'TurboSaverController.kt': 'Turbo Saver UI with grouped Video / Audio / Thumbnail download options and share intent.',
  'ExamStudioEngine.kt': 'Govt exam Photo, Signature, KB/MB compressor, and format converter engine.',
  'ExamStudioController.kt': 'Exam Studio UI with background enhancement and enlarged signature pad.',
  'SignaturePadView.kt': 'Smooth native touch signature canvas.',
  'AdBlockEngine.kt': '70+ ad/tracker host filter, URL heuristic blocking, and cosmetic CSS hiding.',
  'BackgroundPlayService.kt': 'Foreground mediaPlayback service with WakeLock and ongoing notification.',
  'BackgroundWebView.kt': 'Custom WebView keeping media playback active in background.',
  'TabManager.kt': 'Multi-tab manager with live WebViews, snapshots, and isolated cookie profiles.',
  'FaviconLoader.kt': 'Async real website favicon loader with LruCache.',
  'PatternLockView.kt': 'Native 3x3 pattern lock view with haptics and error shake.',
  'AppLockPermissions.kt': 'Checks and opens Android Usage Access, Overlay, and Battery Settings.',
  'AppLockService.kt': 'Foreground app lock watcher for external apps.',
  'AppLockManagerDialog.kt': 'Installed apps lock picker with permission checklist.',
};

function escapeXml(value: string): string {
  return value
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;');
}

function escapeKotlinString(value: string): string {
  return value.replace(/\\/g, '\\\\').replace(/"/g, '\\"');
}

function applyPackage(source: string, pkg: string): string {
  return source
    .replaceAll('com.omnix.browser', pkg)
    .replaceAll('com.veltrix.superapp', pkg)
    .replaceAll('com.turbobrowser.app', pkg)
    .replaceAll('com.turbobrowser.v3', pkg)
    .replaceAll('com.ryft.browser', pkg);
}

function fileNameOf(globPath: string): string {
  return globPath.split('/').pop() || globPath;
}

export function generateAndroidProjectFiles(
  config: BrowserConfig,
  sites: QuickSite[],
  groups: AccountGroup[] = DEFAULT_ACCOUNT_GROUPS
): GeneratedFile[] {
  const appName = config.appName.trim() || 'OmniX';
  const safeSlug = appName.replace(/[^a-zA-Z0-9_-]/g, '') || 'OmniX';
  const pkg = sanitizePackageId(config.packageId);
  const pkgPath = pkg.replace(/\./g, '/');
  const accent = /^#[0-9A-Fa-f]{6}$/.test(config.accentColor) ? config.accentColor : '#FF4D2A';
  const searchEngineBase = SEARCH_ENGINES[config.searchEngine].baseUrl;

  const groupsKotlinBlock = groups
    .map(
      (g) =>
        `                AccountGroup("${escapeKotlinString(g.id)}", "${escapeKotlinString(g.name)}", "${escapeKotlinString(g.color)}", "${escapeKotlinString(g.profileId)}", ${Boolean(g.isOther)})`
    )
    .join(',\n');

  const sitesKotlinBlock = sites
    .map((s, i) => {
      const grpId = s.groupId || groups.find((g) => g.isOther)?.id || 'grp-other';
      const profId = s.profileId || 'default';
      const profLabel = s.profileLabel || '';
      return `                QuickSite("${i + 1}", "${escapeKotlinString(s.name)}", "${escapeKotlinString(s.url)}", "${escapeKotlinString(profId)}", "${escapeKotlinString(profLabel)}", "${escapeKotlinString(grpId)}")`;
    })
    .join(',\n');

  const workflowYaml = workflowRaw
    .replaceAll('com/omnix/browser', pkgPath)
    .replaceAll('com/veltrix/superapp', pkgPath)
    .replaceAll('Build OmniX APK', `Build ${appName} APK`)
    .replaceAll('Upload OmniX v1.0 APK', `Upload ${appName} v1.0 APK`)
    .replaceAll('OmniX-v1.0-apk', `${safeSlug}-v1.0-apk`)
    .replaceAll('OmniX-v1.0-NEW.apk', `${safeSlug}-v1.0-NEW.apk`)
    .replaceAll('Build Veltrix APK', `Build ${appName} APK`)
    .replaceAll('Upload Veltrix v1.0 APK', `Upload ${appName} v1.0 APK`)
    .replaceAll('Veltrix-v1.0-apk', `${safeSlug}-v1.0-apk`)
    .replaceAll('Veltrix-v1.0-NEW.apk', `${safeSlug}-v1.0-NEW.apk`)
    .replaceAll('Build Ryft APK', `Build ${appName} APK`)
    .replaceAll('Upload Ryft v4.7 APK', `Upload ${appName} v1.0 APK`)
    .replaceAll('Ryft-v4.7-apk', `${safeSlug}-v1.0-apk`)
    .replaceAll('Ryft-v4.7-NEW.apk', `${safeSlug}-v1.0-NEW.apk`)
    .replaceAll('Build TurboBrowser APK', `Build ${appName} APK`)
    .replaceAll('Upload TurboBrowser APK', `Upload ${appName} APK`);

  const kotlinFiles: GeneratedFile[] = Object.entries(kotlinModules)
    .sort(([a], [b]) => {
      const na = fileNameOf(a);
      const nb = fileNameOf(b);
      if (na === 'MainActivity.kt') return -1;
      if (nb === 'MainActivity.kt') return 1;
      return na.localeCompare(nb);
    })
    .map(([globPath, raw]) => {
      const name = fileNameOf(globPath);
      let content = applyPackage(raw, pkg);

      if (name === 'BrowserStore.kt') {
        content = content
          .replace('https://www.google.com/search?q=', escapeKotlinString(searchEngineBase))
          .replace('https://www.google.com/search?q=', escapeKotlinString(searchEngineBase))
          .replace(
            'prefs.getBoolean("ad_block", true)',
            `prefs.getBoolean("ad_block", ${config.adBlockEnabled})`
          )
          .replace(
            'prefs.getBoolean("popup_block", true)',
            `prefs.getBoolean("popup_block", ${config.popupBlockEnabled})`
          )
          .replace(
            'prefs.getBoolean("background_play", true)',
            `prefs.getBoolean("background_play", ${config.backgroundPlayEnabled})`
          )
          .replace(
            'prefs.getBoolean("desktop_mode", false)',
            `prefs.getBoolean("desktop_mode", ${config.desktopModeDefault})`
          )
          .replace(
            /val defaultGroups = mutableListOf\([\s\S]*?\n            \)/,
            `val defaultGroups = mutableListOf(\n${groupsKotlinBlock || '                AccountGroup("grp-other", "Other", "#F59E0B", "default", true)'}\n            )`
          )
          .replace(
            /val defaults = mutableListOf\([\s\S]*?\n            \)/,
            `val defaults = mutableListOf(\n${sitesKotlinBlock || '                QuickSite("1", "Google", "https://www.google.com", "default", "", "grp-other")'}\n            )`
          );
      }

      return {
        path: `android-project/app/src/main/java/${pkgPath}/${name}`,
        language: 'kotlin',
        label: name,
        summary: KOTLIN_SUMMARIES[name] || `Native Kotlin module (${name}).`,
        content,
      };
    });

  const drawableFiles: GeneratedFile[] = Object.entries(drawableXmlModules)
    .sort(([a], [b]) => fileNameOf(a).localeCompare(fileNameOf(b)))
    .map(([globPath, raw]) => {
      const name = fileNameOf(globPath);
      const content = name === 'ic_launcher_turbo.xml' ? raw.replace('#3B82F6', accent) : raw;
      return {
        path: `android-project/app/src/main/res/drawable/${name}`,
        language: 'xml',
        label: name,
        summary: `Vector drawable resource (${name}).`,
        content,
      };
    });

  const wallpaperCount = Object.keys(wallpaperUrlModules).length;

  const readmeMd = `# ${appName} — Android APK Project

Package ID: \`${pkg}\`

## Build APK automatically with GitHub Actions
1. Push all files from this ZIP into a GitHub repository.
2. Open the **Actions** tab on GitHub.
3. Wait for **Build ${appName} APK** to finish with a green check mark.
4. Download **${safeSlug}-debug-apk** from **Artifacts**.
5. Unzip and install \`app-debug.apk\` on your Android phone.

## Included Native Features
- **Clean First-Time Home Screen (No Accounts by Default)**: Shows only built-in apps (\`YT Music\`, \`Turbo Saver\`, \`Exam Studio\`), real \`YouTube\`, and \`Google\`.
- **Home Screen Templates in Settings**: Switch anytime between **Simple (Apps Only)**, **Clean Grid**, and **Accounts / Groups**.
- **Dark / Light Theme Toggle** right inside Settings.
- **${wallpaperCount} Built-in HD Wallpapers** bundled in \`res/drawable-nodpi/\` + Gallery Photo upload.
- Real \`android.webkit.WebView\` engine, YouTube Music infinite feed, Turbo Saver (\`yt-dlp\` + FFmpeg), Exam Studio, AdBlock, Background Play, and 3x3 Pattern App Lock.
`;

  return [
    {
      path: '.github/workflows/build-apk.yml',
      language: 'yaml',
      label: 'build-apk.yml',
      summary: 'GitHub Actions cloud workflow that compiles the real APK automatically on push.',
      content: workflowYaml,
    },
    ...kotlinFiles,
    {
      path: 'android-project/app/src/main/res/layout/activity_main.xml',
      language: 'xml',
      label: 'activity_main.xml',
      summary: 'Main layout with dynamic Light/Dark IDs, wallpaper scrim, dock, and app overlays.',
      content: layoutXmlRaw,
    },
    {
      path: 'android-project/app/src/main/AndroidManifest.xml',
      language: 'xml',
      label: 'AndroidManifest.xml',
      summary: 'Permissions, share intent filter, foreground services, and native library extraction.',
      content: applyPackage(manifestXmlRaw, pkg),
    },
    {
      path: 'android-project/app/build.gradle.kts',
      language: 'gradle',
      label: 'app/build.gradle.kts',
      summary: `Android SDK 34 app build file configured with unique applicationId "${pkg}".`,
      content: appGradleRaw
        .replace(/namespace\s*=\s*"[^"]+"/, `namespace = "${pkg}"`)
        .replace(/applicationId\s*=\s*"[^"]+"/, `applicationId = "${pkg}"`),
    },
    {
      path: 'android-project/app/src/main/res/values/strings.xml',
      language: 'xml',
      label: 'strings.xml',
      summary: `Sets the installed Android app name to "${appName}".`,
      content: stringsXmlRaw.replace(
        /<string name="app_name">[^<]*<\/string>/,
        `<string name="app_name">${escapeXml(appName)}</string>`
      ),
    },
    {
      path: 'android-project/app/src/main/res/values/colors.xml',
      language: 'xml',
      label: 'colors.xml',
      summary: `Applies custom accent color (${accent}) and base theme tokens.`,
      content: colorsXmlRaw
        .replace('#FF4D2A', accent)
        .replace('#3B82F6', accent),
    },
    {
      path: 'android-project/app/src/main/res/values/themes.xml',
      language: 'xml',
      label: 'themes.xml',
      summary: 'Material 3 browser theme configuration.',
      content: themesXmlRaw,
    },
    ...drawableFiles,
    {
      path: 'android-project/settings.gradle.kts',
      language: 'gradle',
      label: 'settings.gradle.kts',
      summary: 'Gradle project name and repository configuration.',
      content: settingsGradleRaw.replace(
        /rootProject\.name\s*=\s*"[^"]+"/,
        `rootProject.name = "${escapeKotlinString(appName)}"`
      ),
    },
    {
      path: 'android-project/build.gradle.kts',
      language: 'gradle',
      label: 'build.gradle.kts',
      summary: 'Root Android Gradle Plugin & Kotlin plugin versions.',
      content: rootGradleRaw,
    },
    {
      path: 'android-project/gradle.properties',
      language: 'properties',
      label: 'gradle.properties',
      summary: 'AndroidX, Kotlin style, and JVM build memory flags.',
      content: gradlePropertiesRaw,
    },
    {
      path: 'android-project/app/proguard-rules.pro',
      language: 'properties',
      label: 'proguard-rules.pro',
      summary: 'Release optimization & yt-dlp/FFmpeg keep rules.',
      content: proguardRaw,
    },
    {
      path: 'README.md',
      language: 'markdown',
      label: 'README.md',
      summary: 'Quick-start instructions for building the APK on GitHub Actions.',
      content: readmeMd,
    },
  ];
}

export function getBundledWallpaperCount(): number {
  return Object.keys(wallpaperUrlModules).length;
}

export async function downloadAndroidProjectZip(
  config: BrowserConfig,
  sites: QuickSite[],
  groups: AccountGroup[] = DEFAULT_ACCOUNT_GROUPS
): Promise<string> {
  const files = generateAndroidProjectFiles(config, sites, groups);
  const zip = new JSZip();

  for (const file of files) {
    zip.file(file.path, file.content);
  }

  // Also include EVERY binary wallpaper JPG in android-project/app/src/main/res/drawable-nodpi/
  const wallpaperEntries = Object.entries(wallpaperUrlModules).sort(([a], [b]) =>
    fileNameOf(a).localeCompare(fileNameOf(b))
  );
  await Promise.all(
    wallpaperEntries.map(async ([globPath, assetUrl]) => {
      const fileName = fileNameOf(globPath);
      const res = await fetch(assetUrl);
      if (!res.ok) return;
      const buf = await res.arrayBuffer();
      zip.file(`android-project/app/src/main/res/drawable-nodpi/${fileName}`, buf);
    })
  );

  // Include offline SuperApp Hub and any HTML assets in android-project/app/src/main/assets/
  Object.entries(assetHtmlModules)
    .sort(([a], [b]) => fileNameOf(a).localeCompare(fileNameOf(b)))
    .forEach(([globPath, rawHtml]) => {
      zip.file(`android-project/app/src/main/assets/${fileNameOf(globPath)}`, rawHtml);
    });

  const blob = await zip.generateAsync({ type: 'blob' });
  const safeName = (config.appName.trim() || 'OmniX').replace(/[^a-zA-Z0-9_-]/g, '');
  const filename = `${safeName || 'OmniX'}-android-apk-project.zip`;

  const url = URL.createObjectURL(blob);
  const anchor = document.createElement('a');
  anchor.href = url;
  anchor.download = filename;
  document.body.appendChild(anchor);
  anchor.click();
  document.body.removeChild(anchor);
  setTimeout(() => URL.revokeObjectURL(url), 1000);
  return filename;
}
