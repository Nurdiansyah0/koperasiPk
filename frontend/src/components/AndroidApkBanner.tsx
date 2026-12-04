import { useEffect, useState } from 'react'

const DISMISS_KEY = 'koperasi_apk_banner_dismissed_at'
const DISMISS_TTL_MS = 24 * 60 * 60 * 1000 // 24 jam
const RELEASES_LATEST_URL =
  'https://github.com/Nurdiansyah0/Koperasi_PK_Batam-V1.1.0/releases/latest'
const RELEASES_API_URL =
  'https://api.github.com/repos/Nurdiansyah0/Koperasi_PK_Batam-V1.1.0/releases/latest'

export function AndroidApkBanner() {
  const [visible, setVisible] = useState(false)
  const [downloadUrl, setDownloadUrl] = useState<string>(
    import.meta.env.VITE_ANDROID_APK_URL || RELEASES_LATEST_URL,
  )

  useEffect(() => {
    const isAndroid = /\bAndroid\b/i.test(navigator.userAgent)
    if (!isAndroid) return

    const dismissedAt = Number(localStorage.getItem(DISMISS_KEY) || '0')
    if (dismissedAt && Date.now() - dismissedAt < DISMISS_TTL_MS) return

    setVisible(true)

    if (import.meta.env.VITE_ANDROID_APK_URL) return

    fetch(RELEASES_API_URL)
      .then((res) => (res.ok ? res.json() : null))
      .then((data) => {
        const apkAssets = (data?.assets || []).filter(
          (a: { name?: string; browser_download_url?: string }) =>
            typeof a.name === 'string' && a.name.endsWith('.apk'),
        )
        const apkAsset =
          apkAssets.find(
            (a: { name?: string }) =>
              a.name?.includes('release') && !a.name?.includes('debug'),
          ) ||
          apkAssets.find((a: { name?: string }) => !a.name?.includes('debug')) ||
          apkAssets[0]
        if (apkAsset?.browser_download_url) {
          setDownloadUrl(apkAsset.browser_download_url)
        }
      })
      .catch(() => {
        // Fallback tetap ke RELEASES_LATEST_URL
      })
  }, [])

  if (!visible) return null

  const handleDismiss = () => {
    localStorage.setItem(DISMISS_KEY, String(Date.now()))
    setVisible(false)
  }

  return (
    <div className="fixed bottom-4 left-4 right-4 z-50 mx-auto max-w-md rounded-2xl border border-emerald-500/30 bg-slate-900/95 p-3.5 text-white shadow-xl backdrop-blur">
      <div className="flex items-start justify-between gap-3">
        <div className="space-y-1">
          <p className="text-sm font-semibold text-emerald-300">
            Aplikasi Android (APK) Tersedia
          </p>
          <p className="text-xs leading-relaxed text-slate-300">
            Unduh APK resmi untuk performa lebih cepat &amp; stabil, lalu hapus
            PWA ini dan login di aplikasi baru.
          </p>
        </div>
        <button
          type="button"
          onClick={handleDismiss}
          aria-label="Tutup notifikasi"
          className="rounded-lg px-2 py-1 text-xs text-slate-400 hover:bg-slate-800 hover:text-white"
        >
          ✕
        </button>
      </div>
      <div className="mt-3 flex items-center justify-end gap-2">
        <button
          type="button"
          onClick={handleDismiss}
          className="rounded-xl px-3 py-1.5 text-xs font-medium text-slate-300 hover:bg-slate-800"
        >
          Nanti
        </button>
        <a
          href={downloadUrl}
          download
          className="rounded-xl bg-emerald-500 px-3.5 py-1.5 text-xs font-bold text-slate-950 hover:bg-emerald-400"
        >
          Unduh APK
        </a>
      </div>
    </div>
  )
}
