package org.linphone.services

import android.content.Context
import com.google.gson.Gson
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import org.linphone.authentication.AuthStateManager
import org.linphone.authentication.AuthorizationServiceManager
import org.linphone.environment.DimensionsEnvironmentService
import org.linphone.interfaces.CTGatewayService
import org.linphone.middleware.AuthAuthenticator
import org.linphone.utils.GsonUtils
import org.linphone.utils.LogRedaction
import retrofit2.Retrofit
import retrofit2.adapter.rxjava3.RxJava3CallAdapterFactory
import retrofit2.converter.gson.GsonConverterFactory

/** Logs API calls in full except for credentials, such as the SIP password in the devices response (ADO 38254). */
internal fun credentialSafeHttpLogging(
    logger: HttpLoggingInterceptor.Logger = HttpLoggingInterceptor.Logger.DEFAULT
) = HttpLoggingInterceptor { message -> logger.log(LogRedaction.redact(message)) }.apply {
    level = HttpLoggingInterceptor.Level.BODY
    redactHeader("Authorization")
}

class APIClientService(val context: Context) {

    private lateinit var ctGatewayService: CTGatewayService
    private lateinit var baseUrl: String

    fun getUCGatewayService(): CTGatewayService {
        val dimensionsEnvironment = DimensionsEnvironmentService.getInstance(context).getCurrentEnvironment()
        val asm = AuthStateManager.getInstance(context)

        if (!::ctGatewayService.isInitialized || dimensionsEnvironment!!.gatewayApiUri != this.baseUrl) {
            baseUrl = dimensionsEnvironment!!.gatewayApiUri

            ctGatewayService = getRetrofit(dimensionsEnvironment!!.gatewayApiUri, asm).create(
                CTGatewayService::class.java
            )
        }

        return ctGatewayService
    }

    private fun getRetrofit(
        baseUrl: String,
        asm: AuthStateManager
    ): Retrofit {
        val gson: Gson = GsonUtils.create()

        return Retrofit.Builder()
            .baseUrl(baseUrl)
            .addCallAdapterFactory(RxJava3CallAdapterFactory.create())
            .addConverterFactory(GsonConverterFactory.create(gson))
            .client(getOkHttpClient(asm))
            .build()
    }

    private fun getOkHttpClient(asm: AuthStateManager): OkHttpClient {
        return OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .addInterceptor(credentialSafeHttpLogging())
            .authenticator(
                AuthAuthenticator(
                    { AuthorizationServiceManager.getInstance(context).authorizationServiceInstance },
                    asm
                )
            )
            .build()
    }
}
