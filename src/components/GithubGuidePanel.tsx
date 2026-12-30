import { useState } from 'react';
import { Check, Download } from 'lucide-react';

const HERO_IMG_SRC = '/src/assets/images/infinity_hero_banner_1798486437295.jpg';

interface GithubGuidePanelProps {
  appName: string;
  packageId: string;
  accentColor: string;
  siteCount: number;
  onDownloadZip: () => void;
  isExporting: boolean;
}

const BUILD_STEPS = [
  {
    id: 'step-1',
    title: '01. APK प्रोजेक्ट ZIP डाउनलोड करें',
    detail:
      'ऊपर "Download APK ZIP" बटन दबाएँ। इसमें आपका कस्टम Kotlin Multi-WebView कोड, Quick Sites, रंग और GitHub Actions फ़ाइल तैयार मिलती है।',
  },
  {
    id: 'step-2',
    title: '02. GitHub पर नई Repository बनाकर फ़ाइलें डालें',
    detail:
      'GitHub पर जाएँ → New Repository बनाएँ → ZIP अनज़िप करके सभी फ़ाइलें (.github/workflows/build-apk.yml और android-project/ सहित) अपलोड या push करें।',
  },
  {
    id: 'step-3',
    title: '03. GitHub Actions में APK अपने आप बनेगी',
    detail:
      'GitHub के Actions टैब पर क्लिक करें। "Build OmniX APK" push करते ही अपने आप शुरू हो जाएगा और 3–5 मिनट में Gradle से असली APK तैयार कर देगा। PC पर Android Studio की ज़रूरत नहीं।',
  },
  {
    id: 'step-4',
    title: '04. Artifacts से डाउनलोड करके मोबाइल में इंस्टॉल करें',
    detail:
      'हरे निशान वाले बिल्ड को खोलें → नीचे Artifacts से debug-apk डाउनलोड करें → अनज़िप करके Android फ़ोन में app-debug.apk इंस्टॉल करें।',
  },
];

const COMPARISON_ROWS = [
  { feature: 'वेबसाइट बिना iframe सीधे खुलती है', webOnly: 'नहीं (ब्लॉक होती है)', apk: 'हाँ (असली WebView)' },
  { feature: 'नए टैब ऐप के अंदर खुलें (Chrome नहीं)', webOnly: 'नहीं (बाहर Chrome में)', apk: 'हाँ (onCreateWindow)' },
  { feature: 'Google, YouTube, Instagram लॉगिन', webOnly: 'सीमित / संभव नहीं', apk: 'पूरी तरह काम करता है' },
  { feature: 'अपना नाम, लोगो और launcher icon', webOnly: 'केवल शॉर्टकट', apk: 'पूरा नेटिव Android ऐप' },
  { feature: 'मोबाइल पर चलाना', webOnly: 'URL खोलकर', apk: 'APK इंस्टॉल करके' },
];

export function GithubGuidePanel({
  appName,
  packageId,
  accentColor,
  siteCount,
  onDownloadZip,
  isExporting,
}: GithubGuidePanelProps) {
  const [checkedSteps, setCheckedSteps] = useState<string[]>([]);
  const [heroFailed, setHeroFailed] = useState(false);

  const toggleStep = (id: string) => {
    setCheckedSteps((prev) =>
      prev.includes(id) ? prev.filter((s) => s !== id) : [...prev, id]
    );
  };

  const progressPct = Math.round((checkedSteps.length / BUILD_STEPS.length) * 100);

  return (
    <div className="tb-animate-in space-y-8">
      {/* Flagship Hero Banner */}
      <div className="overflow-hidden rounded-3xl border border-zinc-200 bg-[#06070A] shadow-sm dark:border-white/[0.08]">
        <div className="relative h-56 w-full overflow-hidden sm:h-64">
          {!heroFailed ? (
            <img
              src={HERO_IMG_SRC}
              alt={`${appName} native multi-tab Android hardware preview`}
              referrerPolicy="no-referrer"
              onError={() => setHeroFailed(true)}
              className="h-full w-full object-cover object-center"
            />
          ) : (
            <div className="h-full w-full bg-gradient-to-br from-[#06070A] via-[#0F131E] to-[#1E3A8A]/40" />
          )}
          <div className="absolute inset-0 bg-gradient-to-t from-[#06070A] via-[#06070A]/45 to-transparent" />
          <div className="absolute bottom-0 left-0 right-0 flex flex-wrap items-end justify-between gap-4 p-6">
            <div>
              <p className="text-xs font-medium text-zinc-300 tabular-nums">
                {packageId} · {siteCount} bundled sites · Gradle Cloud Build
              </p>
              <h2 className="mt-1 font-display text-[clamp(1.6rem,2.8vw,2.2rem)] font-bold leading-[1.08] tracking-[-0.03em] text-white [text-wrap:balance]">
                GitHub Actions → {appName || 'OmniX'} APK
              </h2>
            </div>
            <button
              type="button"
              onClick={onDownloadZip}
              disabled={isExporting}
              style={{ backgroundColor: accentColor }}
              className="inline-flex h-10 shrink-0 items-center gap-2 rounded-full px-5 text-xs font-semibold text-white transition-all duration-150 hover:brightness-110 active:scale-[0.97] disabled:opacity-60 whitespace-nowrap"
            >
              <Download className="h-3.5 w-3.5" aria-hidden="true" />
              <span>{isExporting ? 'Preparing...' : 'Download Ready ZIP'}</span>
            </button>
          </div>
        </div>
      </div>

      {/* Comparison Matrix */}
      <div>
        <h3 className="font-display text-lg font-bold tracking-tight text-zinc-950 dark:text-white">
          URL (वेब ऐप) बनाम Android APK
        </h3>
        <div className="mt-3 overflow-x-auto border-y border-zinc-200 dark:border-white/[0.08]">
          <table className="w-full min-w-[480px] text-left text-xs">
            <thead>
              <tr className="border-b border-zinc-200 text-zinc-500 dark:border-white/[0.08] dark:text-zinc-400">
                <th className="py-3.5 pr-4 font-semibold">फ़ीचर</th>
                <th className="px-4 py-3.5 font-semibold">सिर्फ़ URL (Web)</th>
                <th className="py-3.5 pl-4 font-semibold text-zinc-950 dark:text-white">Android APK</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-zinc-200/80 dark:divide-white/[0.06]">
              {COMPARISON_ROWS.map((row) => (
                <tr key={row.feature} className="transition-colors hover:bg-zinc-100/60 dark:hover:bg-white/[0.02]">
                  <td className="py-3.5 pr-4 font-medium text-zinc-900 dark:text-zinc-100">
                    {row.feature}
                  </td>
                  <td className="px-4 py-3.5 text-zinc-500 dark:text-zinc-400">
                    {row.webOnly}
                  </td>
                  <td className="py-3.5 pl-4 font-semibold" style={{ color: accentColor }}>
                    {row.apk}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>

      {/* Interactive 4-Step Launch Checklist */}
      <div className="space-y-4">
        <div className="flex items-end justify-between gap-4">
          <div>
            <h3 className="font-display text-lg font-bold tracking-tight text-zinc-950 dark:text-white">
              मोबाइल APK बनाने के 4 आसान चरण
            </h3>
            <p className="mt-0.5 text-xs text-zinc-500 dark:text-zinc-400 tabular-nums">
              {checkedSteps.length} of {BUILD_STEPS.length} completed · {progressPct}% ready
            </p>
          </div>
        </div>

        <div className="h-1 w-full overflow-hidden rounded-full bg-zinc-200 dark:bg-white/[0.08]">
          <div
            className="h-full rounded-full transition-all duration-300"
            style={{ width: `${progressPct}%`, backgroundColor: accentColor }}
          />
        </div>

        <div className="divide-y divide-zinc-200 border-y border-zinc-200 dark:divide-white/[0.07] dark:border-white/[0.07]">
          {BUILD_STEPS.map((step) => {
            const done = checkedSteps.includes(step.id);
            return (
              <button
                key={step.id}
                type="button"
                onClick={() => toggleStep(step.id)}
                className="flex w-full items-start gap-4 px-2 py-4 text-left transition-colors duration-150 hover:bg-zinc-100/60 dark:hover:bg-white/[0.03]"
              >
                <span
                  className={`mt-0.5 flex h-5 w-5 shrink-0 items-center justify-center rounded-md border transition-all duration-150 ${
                    done
                      ? 'border-transparent text-white scale-105'
                      : 'border-zinc-300 dark:border-white/25'
                  }`}
                  style={done ? { backgroundColor: accentColor } : undefined}
                >
                  {done && <Check className="h-3.5 w-3.5" strokeWidth={2.5} />}
                </span>
                <div className="min-w-0">
                  <div
                    className={`font-display text-[15px] font-semibold tracking-tight transition-colors ${
                      done
                        ? 'text-zinc-400 line-through dark:text-zinc-500'
                        : 'text-zinc-950 dark:text-white'
                    }`}
                  >
                    {step.title}
                  </div>
                  <p className="mt-1 text-[12.5px] leading-relaxed text-zinc-600 dark:text-zinc-400">
                    {step.detail}
                  </p>
                </div>
              </button>
            );
          })}
        </div>
      </div>
    </div>
  );
}
