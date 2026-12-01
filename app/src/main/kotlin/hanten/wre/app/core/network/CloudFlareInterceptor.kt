package hanten.wre.app.core.network

import android.os.Build
import hanten.wre.app.core.exceptions.CloudFlareBlockedException
import hanten.wre.app.core.exceptions.CloudFlareProtectedException
import hanten.wre.app.core.util.ext.printStackTraceDebug
import okhttp3.Interceptor
import okhttp3.Response
import okio.IOException
import hanten.wre.app.parsers.model.MangaSource
import hanten.wre.app.parsers.network.CloudFlareHelper

class CloudFlareInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val response = chain.proceed(request)

        // Android 6 (SDK 23) has a bug in the implementation of the
        // "International Components for Unicode (ICU)" charset decoder used by "java.nio".
        // The error occurs when reading a stream into a String if the byte sequence
        // is interpreted in a way that causes the ICU decoder to flush its buffer incorrectly,
        // resulting in a negative position in the underlying "ByteBuffer".
        //
        // As a workaround, we need to manually decode the bytes to avoid the ICU "Bad position" bug
        // when running on Android 6.
        val protectionType = if (Build.VERSION.SDK_INT == 23) {
            try {
                // Peek up to 512 bytes safely.
                val bodyBytes = response.peekBody(512).bytes()
                val bodyString = String(bodyBytes, Charsets.UTF_8)

                when {
                    // Check for common Cloudflare challenge indicators
                    bodyString.contains("cf-challenge") ||
                        bodyString.contains("ray_id") ||
                        bodyString.contains("jschl_vc") -> {
                        CloudFlareHelper.PROTECTION_CAPTCHA
                    }
                    // Check for access denied/blocked
                    bodyString.contains("cf-error-details") -> {
                        CloudFlareHelper.PROTECTION_BLOCKED
                    }

                    else -> CloudFlareHelper.PROTECTION_NOT_DETECTED
                }
            } catch (e: Exception) {
                e.printStackTraceDebug("CloudFlareInterceptor")
                CloudFlareHelper.PROTECTION_NOT_DETECTED
            }
        } else {
            // Standard path for Android 7.0+
            val detected = try {
                CloudFlareHelper.checkResponseForProtection(response)
            } catch (e: IllegalArgumentException) {
                if (e.message?.contains("Bad position") == true) {
                    CloudFlareHelper.PROTECTION_NOT_DETECTED
                } else {
                    e.printStackTraceDebug("CloudFlareInterceptor")
                    CloudFlareHelper.PROTECTION_NOT_DETECTED
                }
            }
            if (detected != CloudFlareHelper.PROTECTION_NOT_DETECTED) {
                detected
            } else if (isJsGuardPage(response)) {
                CloudFlareHelper.PROTECTION_CAPTCHA
            } else if (response.code == 403 || response.code == 503) {
                val cfMitigated = response.header("cf-mitigated")
                val server = response.header("server")
                val isCf = response.header("cf-ray") != null ||
                    server?.contains("cloudflare", ignoreCase = true) == true
                if (isCf && cfMitigated?.contains("challenge", ignoreCase = true) == true) {
                    CloudFlareHelper.PROTECTION_CAPTCHA
                } else {
                    CloudFlareHelper.PROTECTION_NOT_DETECTED
                }
            } else {
                CloudFlareHelper.PROTECTION_NOT_DETECTED
            }
        }

        return when (protectionType) {
            CloudFlareHelper.PROTECTION_BLOCKED -> response.closeThrowing(
                CloudFlareBlockedException(
                    url = request.url.toString(),
                    source = request.tag(MangaSource::class.java),
                ),
            )

            CloudFlareHelper.PROTECTION_CAPTCHA -> response.closeThrowing(
                CloudFlareProtectedException(
                    url = request.url.toString(),
                    source = request.tag(MangaSource::class.java),
                    headers = request.headers,
                ),
            )

            else -> response
        }
    }

    /**
     * Self-hosted JS proof-of-work guard (Com-X and other DLE sites): the page is
     * redirected to `/_c`, which answers 404 with a challenge script. Parsers try to
     * solve it themselves; if the challenge page still comes back (new checks,
     * Turnstile), let the user pass it in the WebView like a CloudFlare captcha.
     */
    private fun isJsGuardPage(response: Response): Boolean {
        if (response.request.url.encodedPath != GUARD_PATH) {
            return false
        }
        val body = try {
            response.peekBody(GUARD_PEEK_BYTES).string()
        } catch (e: Exception) {
            e.printStackTraceDebug("CloudFlareInterceptor")
            return false
        }
        return "pow_nonce" in body && "/_v" in body
    }

    private fun Response.closeThrowing(error: IOException): Nothing {
        try {
            close()
        } catch (e: Exception) {
            error.addSuppressed(e)
        }
        throw error
    }
}

private const val GUARD_PATH = "/_c"
private const val GUARD_PEEK_BYTES = 64L * 1024L
