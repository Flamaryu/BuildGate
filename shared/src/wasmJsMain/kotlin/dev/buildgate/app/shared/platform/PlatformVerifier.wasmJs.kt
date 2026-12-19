@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)

package dev.buildgate.app.shared.platform

import dev.buildgate.app.shared.time.BuildGateClock

@JsFun("(url) => { window.open(url, '_blank', 'noopener,noreferrer'); }")
private external fun wasmOpenExternalUrl(url: String)

@JsFun("(text) => { if (navigator.clipboard) { navigator.clipboard.writeText(text); } }")
private external fun wasmCopyText(text: String)

@JsFun("() => window.innerWidth || 1920")
private external fun wasmInnerWidth(): Int

@JsFun("() => window.innerHeight || 1080")
private external fun wasmInnerHeight(): Int

@JsFun(
    """(filename, mimeType, content) => {
        try {
            const blob = new Blob([content], { type: mimeType + ';charset=utf-8' });
            const url = URL.createObjectURL(blob);
            const a = document.createElement('a');
            a.href = url;
            a.download = filename;
            document.body.appendChild(a);
            a.click();
            document.body.removeChild(a);
            setTimeout(() => URL.revokeObjectURL(url), 1500);
            return true;
        } catch (e) {
            return false;
        }
    }"""
)
private external fun wasmDownloadTextFile(filename: String, mimeType: String, content: String): Boolean

@JsFun(
    """(url, isVideo, title) => {
        try {
            const existing = document.getElementById('bg-media-lightbox');
            if (existing) existing.remove();
            const backdrop = document.createElement('div');
            backdrop.id = 'bg-media-lightbox';
            backdrop.style.cssText = 'position:fixed;inset:0;z-index:99999;background:rgba(2,6,23,0.88);backdrop-filter:blur(6px);display:flex;flex-direction:column;align-items:center;justify-content:center;padding:24px;box-sizing:border-box;font-family:-apple-system,BlinkMacSystemFont,Inter,Segoe UI,sans-serif;';

            const card = document.createElement('div');
            card.style.cssText = 'background:#0f172a;border:1px solid rgba(148,163,184,0.28);border-radius:18px;max-width:920px;width:100%;max-height:90vh;display:flex;flex-direction:column;overflow:hidden;box-shadow:0 24px 60px rgba(0,0,0,0.65);';

            const header = document.createElement('div');
            header.style.cssText = 'display:flex;align-items:center;justify-content:space-between;gap:12px;padding:14px 18px;border-bottom:1px solid rgba(148,163,184,0.18);color:#f8fafc;';

            const titleEl = document.createElement('div');
            titleEl.textContent = (isVideo ? '🎥 ' : '📸 ') + title;
            titleEl.style.cssText = 'font-weight:700;font-size:15px;overflow:hidden;text-overflow:ellipsis;white-space:nowrap;';

            const actions = document.createElement('div');
            actions.style.cssText = 'display:flex;align-items:center;gap:10px;flex-shrink:0;';

            const rawLink = document.createElement('a');
            rawLink.href = url;
            rawLink.target = '_blank';
            rawLink.rel = 'noopener noreferrer';
            rawLink.textContent = 'Open Raw ↗';
            rawLink.style.cssText = 'color:#818cf8;text-decoration:none;font-size:13px;font-weight:600;padding:6px 10px;border-radius:8px;border:1px solid rgba(129,140,248,0.35);';

            const closeBtn = document.createElement('button');
            closeBtn.textContent = 'Close ✕';
            closeBtn.style.cssText = 'background:#1e293b;color:#f8fafc;border:1px solid rgba(148,163,184,0.3);border-radius:8px;padding:6px 12px;font-size:13px;font-weight:600;cursor:pointer;';

            const close = () => {
                document.removeEventListener('keydown', onKey);
                backdrop.remove();
            };
            const onKey = (ev) => { if (ev.key === 'Escape') close(); };
            document.addEventListener('keydown', onKey);
            closeBtn.onclick = close;
            backdrop.onclick = (ev) => { if (ev.target === backdrop) close(); };

            actions.appendChild(rawLink);
            actions.appendChild(closeBtn);
            header.appendChild(titleEl);
            header.appendChild(actions);

            const body = document.createElement('div');
            body.style.cssText = 'padding:16px;display:flex;align-items:center;justify-content:center;background:#020617;overflow:auto;flex:1;';

            if (isVideo) {
                const video = document.createElement('video');
                video.src = url;
                video.controls = true;
                video.autoplay = true;
                video.playsInline = true;
                video.style.cssText = 'max-width:100%;max-height:72vh;border-radius:12px;background:#000;';
                body.appendChild(video);
            } else {
                const img = document.createElement('img');
                img.src = url;
                img.alt = title;
                img.style.cssText = 'max-width:100%;max-height:72vh;border-radius:12px;object-fit:contain;';
                body.appendChild(img);
            }

            card.appendChild(header);
            card.appendChild(body);
            backdrop.appendChild(card);
            document.body.appendChild(backdrop);
            return true;
        } catch (e) {
            return false;
        }
    }"""
)
private external fun wasmShowInlineMediaLightbox(url: String, isVideo: Boolean, title: String): Boolean

@OptIn(kotlin.js.ExperimentalWasmJsInterop::class)
@JsFun("() => -(new Date().getTimezoneOffset())")
private external fun wasmLocalTimezoneOffsetMinutes(): Int

class WasmJsPlatformVerifier : PlatformVerifier {
    override val supportsDeviceVerification: Boolean = false
    override val supportsFloatingOverlay: Boolean = false

    override fun getLocalTimezoneOffsetMinutes(): Int =
        runCatching { wasmLocalTimezoneOffsetMinutes() }.getOrDefault(0)

    override fun inspectInstalledApp(packageName: String): InstalledPackageInfo =
        InstalledPackageInfo(isInstalled = false)

    override fun launchTargetApp(
        packageName: String,
        sessionToken: String,
        deepLinkScheme: String?,
        testerToken: String?
    ): Boolean = false

    override fun openExternalUrl(url: String) {
        if (url.isNotBlank()) {
            wasmOpenExternalUrl(url)
        }
    }

    override fun copyToClipboard(label: String, text: String) {
        wasmCopyText(text)
    }

    override fun downloadTextFile(filename: String, mimeType: String, content: String): Boolean =
        wasmDownloadTextFile(filename, mimeType, content)

    override fun showInlineMediaLightbox(url: String, isVideo: Boolean, title: String): Boolean {
        if (url.isBlank()) return false
        return wasmShowInlineMediaLightbox(url, isVideo, title)
    }

    override fun monotonicElapsedMs(): Long = BuildGateClock.nowEpochMs()

    override fun captureDeviceMetadata(): DeviceMetadata {
        val w = wasmInnerWidth()
        val h = wasmInnerHeight()
        return DeviceMetadata(
            model = "Web Browser (WasmJS Companion)",
            osVersion = "WebAssembly Runtime",
            screenResolution = "${w}x${h}",
            aspectRatio = "Desktop/Web",
            platformName = "BuildGate Web Command Center"
        )
    }
}

actual fun getPlatformVerifier(): PlatformVerifier = WasmJsPlatformVerifier()
