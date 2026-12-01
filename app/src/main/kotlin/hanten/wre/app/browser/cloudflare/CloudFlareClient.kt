package hanten.wre.app.browser.cloudflare

import android.graphics.Bitmap
import android.webkit.WebView
import androidx.core.net.toUri
import hanten.wre.app.browser.BrowserClient
import hanten.wre.app.core.network.cookies.MutableCookieJar
import hanten.wre.app.core.network.webview.adblock.AdBlock
import hanten.wre.app.parsers.network.CloudFlareHelper

private const val LOOP_COUNTER = 3
private const val GUARD_PATH = "/_c"

open class CloudFlareClient(
	private val cookieJar: MutableCookieJar,
	private val callback: CloudFlareCallback,
	adBlock: AdBlock,
	private val targetUrl: String,
	// AdBlock is intentionally disabled during Cloudflare clearance:
	// challenge scripts must load untouched or verification never passes.
) : BrowserClient(callback, null) {

	private val oldClearance = getClearance()
	private var counter = 0

	// Self-hosted JS guard (/_c challenge page) sets its own cookie, not cf_clearance:
	// leaving the challenge page for a regular one means the check has passed.
	private var isGuardSeen = false
	private var isPassed = false

	override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
		super.onPageStarted(view, url, favicon)
		checkClearance()
	}

	override fun onPageCommitVisible(view: WebView, url: String) {
		super.onPageCommitVisible(view, url)
		callback.onPageLoaded()
	}

	override fun onPageFinished(webView: WebView, url: String) {
		super.onPageFinished(webView, url)
		callback.onPageLoaded()
		if (isGuardPage(url)) {
			isGuardSeen = true
		} else if (isGuardSeen) {
			onPassed()
		}
	}

	fun reset() {
		counter = 0
		isGuardSeen = false
	}

	private fun checkClearance() {
		val clearance = getClearance()
		if (clearance != null && clearance != oldClearance) {
			onPassed()
		} else if (isGuardSeen) {
			// The guard page navigates back to the target by itself: not a loop
		} else {
			counter++
			if (counter >= LOOP_COUNTER) {
				reset()
				callback.onLoopDetected()
			}
		}
	}

	private fun onPassed() {
		if (!isPassed) {
			isPassed = true
			callback.onCheckPassed()
		}
	}

	private fun isGuardPage(url: String?): Boolean = url?.toUri()?.path == GUARD_PATH

	private fun getClearance() = CloudFlareHelper.getClearanceCookie(cookieJar, targetUrl)
}
