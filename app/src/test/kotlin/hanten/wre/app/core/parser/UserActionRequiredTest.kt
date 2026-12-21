package hanten.wre.app.core.parser

import hanten.wre.app.core.exceptions.CloudFlareProtectedException
import okhttp3.Headers
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class UserActionRequiredTest {

	private val check = CloudFlareProtectedException("https://example.org/", null, Headers.headersOf())

	@Test
	fun checkPageThrownAsIsKeepsTheDomain() = assertTrue(check.isUserActionRequired())

	@Test
	fun wrappedCheckPageKeepsTheDomain() = assertTrue(IOException(check).isUserActionRequired())

	@Test
	fun networkErrorAllowsMirrors() = assertFalse(IOException("timeout").isUserActionRequired())
}
