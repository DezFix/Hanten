package hanten.wre.app.core.network

import android.content.Context
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import hanten.wre.app.BuildConfig
import hanten.wre.app.core.network.cookies.AndroidCookieJar
import hanten.wre.app.core.network.cookies.MutableCookieJar
import hanten.wre.app.core.network.cookies.PreferencesCookieJar
import hanten.wre.app.core.network.imageproxy.ImageProxyInterceptor
import hanten.wre.app.core.network.imageproxy.RealImageProxyInterceptor
import hanten.wre.app.core.network.proxy.ProxyProvider
import hanten.wre.app.core.prefs.AppSettings
import hanten.wre.app.core.util.ext.assertNotInMainThread
import hanten.wre.app.core.util.ext.printStackTraceDebug
import hanten.wre.app.local.data.LocalStorageManager
import kotlinx.serialization.json.Json
import okhttp3.Cache
import okhttp3.CookieJar
import okhttp3.OkHttpClient
import okhttp3.brotli.BrotliInterceptor
import java.util.concurrent.TimeUnit
import javax.inject.Provider
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
interface NetworkModule {

    @Binds
    fun bindCookieJar(androidCookieJar: MutableCookieJar): CookieJar

    @Binds
    fun bindImageProxyInterceptor(impl: RealImageProxyInterceptor): ImageProxyInterceptor

    companion object {

        @Provides
        @Singleton
        fun provideCookieJar(
            @ApplicationContext context: Context
        ): MutableCookieJar = runCatching {
            AndroidCookieJar()
        }.getOrElse { e ->
            e.printStackTraceDebug("NetworkModule::provideCookieJar")
            // WebView is not available
            PreferencesCookieJar(context)
        }

        @Provides
        @Singleton
        fun provideHttpCache(
            localStorageManager: LocalStorageManager,
        ): Cache = localStorageManager.createHttpCache()

        @Provides
        @Singleton
        @BaseHttpClient
        fun provideBaseHttpClient(
            @ApplicationContext contextProvider: Provider<Context>,
            cache: Cache,
            cookieJar: CookieJar,
            settings: AppSettings,
            proxyProvider: ProxyProvider,
        ): OkHttpClient = OkHttpClient.Builder().apply {
            assertNotInMainThread()
            fastFallback(true)
            connectTimeout(20, TimeUnit.SECONDS)
            readTimeout(60, TimeUnit.SECONDS)
            writeTimeout(20, TimeUnit.SECONDS)
            cookieJar(cookieJar)
            proxySelector(proxyProvider.selector)
            proxyAuthenticator(proxyProvider.authenticator)
            dns(DoHManager(cache, settings))
            // The shared client is always strict: OAuth, sync and update
            // traffic must never inherit the parser SSL bypass.
            installExtraCertificates(contextProvider.get())
            cache(cache)
            //addInterceptor(GZipInterceptor())
            addProtectionDetector()
            addInterceptor(RateLimitInterceptor())
            if (BuildConfig.DEBUG) {
                addInterceptor(CurlLoggingInterceptor())
            }
        }.build()

        @Provides
        @Singleton
        @MangaHttpClient
        fun provideMangaHttpClient(
            @BaseHttpClient baseClient: OkHttpClient,
            commonHeadersInterceptor: CommonHeadersInterceptor,
            settings: AppSettings,
        ): OkHttpClient = baseClient.newBuilder().apply {
            // Limit the bypass to the client used by manga/novel sources.
            if (settings.isSSLBypassEnabled) {
                disableCertificateVerification()
            }
            addNetworkInterceptor(CacheLimitInterceptor())
            addInterceptor(commonHeadersInterceptor)
        }.build()

        @Provides
        @Singleton
        fun provideJson(): Json = Json {
            ignoreUnknownKeys = true
            explicitNulls = false
        }

    }
}

/**
 * The detector looks for the check page in the response text, so it must wrap the decompressor and not vice versa:
 * inside of it, a gzip/br body is still packed, and a check page looked like a plain 404.
 */
internal fun OkHttpClient.Builder.addProtectionDetector() = apply {
    addInterceptor(CloudFlareInterceptor())
    addInterceptor(BrotliInterceptor)
}
