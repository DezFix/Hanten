package hanten.wre.app.core.network

import hanten.wre.app.core.exceptions.CloudFlareProtectedException
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.asResponseBody
import okio.Buffer
import okio.GzipSink
import okio.buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ProtectionDetectorTest {

	@Test
	fun compressedGuardPageAsksForTheCheck() {
		val client = clientAnswering("https://example.org/_c?t=1", "<script>pow_nonce; open('POST', '/_v')</script>")
		assertThrows(CloudFlareProtectedException::class.java) { client.load() }
	}

	@Test
	fun ordinaryCompressed404IsLeftAsIs() {
		val client = clientAnswering("https://example.org/catalog", "<h1>Not found</h1>")
		client.load().use {
			assertEquals(404, it.code)
			assertEquals("<h1>Not found</h1>", it.body.string())
		}
	}

	private fun OkHttpClient.load() = newCall(Request.Builder().url("https://example.org/catalog").build()).execute()

	/** Same interceptors as in the app; the last one stands for the server (after redirects) */
	private fun clientAnswering(finalUrl: String, html: String) = OkHttpClient.Builder()
		.addProtectionDetector()
		.addInterceptor { chain ->
			val packed = Buffer()
			GzipSink(packed).buffer().use { it.writeUtf8(html) }
			Response.Builder()
				.request(chain.request().newBuilder().url(finalUrl).build())
				.protocol(Protocol.HTTP_1_1)
				.code(404)
				.message("Not Found")
				.header("Content-Encoding", "gzip")
				.body(packed.asResponseBody(null, packed.size))
				.build()
		}
		.build()
}
