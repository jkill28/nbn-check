package com.example.nbnfiberchecker.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayInputStream
import java.security.KeyStore
import java.security.cert.CertificateException
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

class NbnRepository {
    private val client: OkHttpClient = createHttpClient()
    private val json = Json { ignoreUnknownKeys = true }

    companion object {
        // DigiCert G5 TLS RSA4096 SHA384 2021 CA1 (intermediate CA required for places.nbnco.net.au)
        // places.nbnco.net.au renewed its TLS cert on Nov 13, 2026 but omitted the intermediate CA
        // in its TLS handshake bundle. Augmenting the certificate chain resolves verification natively.
        private const val DIGICERT_G5_INTERMEDIATE_PEM =
            "-----BEGIN CERTIFICATE-----\n" +
            "MIIGuzCCBKOgAwIBAgIQDmRY51TsnMe6yDIx1flNWDANBgkqhkiG9w0BAQwFADBN\n" +
            "MQswCQYDVQQGEwJVUzEXMBUGA1UEChMORGlnaUNlcnQsIEluYy4xJTAjBgNVBAMT\n" +
            "HERpZ2lDZXJ0IFRMUyBSU0E0MDk2IFJvb3QgRzUwHhcNMjEwNDE0MDAwMDAwWhcN\n" +
            "MzEwNDEzMjM1OTU5WjBYMQswCQYDVQQGEwJVUzEXMBUGA1UEChMORGlnaUNlcnQs\n" +
            "IEluYy4xMDAuBgNVBAMTJ0RpZ2lDZXJ0IEc1IFRMUyBSU0E0MDk2IFNIQTM4NCAy\n" +
            "MDIxIENBMTCCAiIwDQYJKoZIhvcNAQEBBQADggIPADCCAgoCggIBAMnB9AAUezLy\n" +
            "ZIJWqclXdCRODlmfOnlRYNvE3OR/WaHipH5TnngNfRz4nT97RDaZx9Mc5Sdo9c/R\n" +
            "7N7juzv/5XSQIRYp488dRYQOuej2QkdfDKHDBunwqa7shUpm+2NXouQbQqNi3Tkf\n" +
            "NURyVFntX+tL014KdjNr0w5KZXAzCsHTie0ZPb9JMn4MQfzKcfHcLDtytiHxCE5M\n" +
            "OjEpm6O4YDQgEoPvBXTvjD/SQu4JM+f4jRhPWFzdssuTEcyGy9po/0h2xoCP/exh\n" +
            "e8EabVWhqSgz5UWAG1Wn1gLsFzQwR3fYy882OiRJ+uqisbi+QIsD5Dhgmxfo4Voo\n" +
            "vUcvairFFdDwQp7nTwPL1p5iZ6u2OuZS/HI0d1Yj5p9aYpi6nZR+S+iJD0hBqtSw\n" +
            "EHmmAFzGgTwDBJqHKzanwvsyiUeGP7lmd323M8ZcRKGvRBjH8Caa4vZpkcYaKGAV\n" +
            "K/gDUr5vEUAfs30r0NC8cQpPLaLfkA/+tJOvSpRPiPkHk/I7xMq1bJ4zcdlqZ6CC\n" +
            "5hw76litkmt2mFFCg0/JtApRQavIfoaEvwrqxwTxg29ZjvE2tWo8YhwPRf4mogjQ\n" +
            "XsbgXLksXThVv5oVjhzKrrydwU1KNbzmmZNRWesFGYhq/aUCEmpROkhvcHqj7233\n" +
            "6gjU8xeBTxbB1KZM3oT9R9JoH3CGYZmrAgMBAAGjggGKMIIBhjASBgNVHRMBAf8E\n" +
            "CDAGAQH/AgEAMB0GA1UdDgQWBBSuupQzuu83TQvXGO9K5KENvAe2czAfBgNVHSME\n" +
            "GDAWgBRRMxztNkCvF9MlzWlo8q9OIz6zQTAOBgNVHQ8BAf8EBAMCAYYwHQYDVR0l\n" +
            "BBYwFAYIKwYBBQUHAwEGCCsGAQUFBwMCMHoGCCsGAQUFBwEBBG4wbDAkBggrBgEF\n" +
            "BQcwAYYYaHR0cDovL29jc3AuZGlnaWNlcnQuY29tMEQGCCsGAQUFBzAChjhodHRw\n" +
            "Oi8vY2FjZXJ0cy5kaWdpY2VydC5jb20vRGlnaUNlcnRUTFNSU0E0MDk2Um9vdEc1\n" +
            "LmNydDBGBgNVHR8EPzA9MDugOaA3hjVodHRwOi8vY3JsMy5kaWdpY2VydC5jb20v\n" +
            "RGlnaUNlcnRUTFNSU0E0MDk2Um9vdEc1LmNybDA9BgNVHSAENjA0MAsGCWCGSAGG\n" +
            "/WwCATAHBgVngQwBATAIBgZngQwBAgEwCAYGZ4EMAQICMAgGBmeBDAECAzANBgkq\n" +
            "hkiG9w0BAQwFAAOCAgEAm5n6ds96TsvAgH4+P/HASmAPv4gJGTkgXjflouTbHJqx\n" +
            "FAOsExKNfs0G7BlrdqcFnIOcNR20t0hDvikyZvLT9yBAJYB3uAoYZP/7HIkdkjQB\n" +
            "1EfX2A9VLzEhAitWYnv4A1vwIVgI7nKaSTz2wGd0Be6cAu+4xxjKieCYAQduI14t\n" +
            "ebbHEapLulqRuvemZc/dAIeAVVrC01GKhPkGrb2iAXCRmZzo9IYh59l4u8K9LoHb\n" +
            "7Hf4Ff2uDUgIa1Zabg4wXjwYvoAhxPhRa/5lSn/tGCRg/JSpi3dF0Hry1EIueLL3\n" +
            "q3QfX4kjs6qTqWSHGL98sLjWDowRQWDAbgjylkGAVZBG4aqvlgEhKCLNtgzdN250\n" +
            "4XWLJbcCj1F1Bi+WoXSGlpm3x+1otDJgkSnCjXs0uRxrHsB8kWzMR+WpTROqsDVQ\n" +
            "/9+NAbtkLNFc6RdRHPBnvNrah8Z8tfKcGJrzjncmyBae1BdFhZ09keXQ+Zj5Fu/o\n" +
            "P8gHuJhmwIPsIE5tEs33q1BUXaP6vQU+v/lmvb6Vy2xj3U091m9cYSYt1xObnOLS\n" +
            "HeL48nhq1fIhJQfXWX2neiOmZxeVi+g0nZ9Ws7MpARDSTBsR8NBsWBBVcmTUKJhv\n" +
            "g/cqkTWFeprxB41VkxJc79K3VL8yo01JYIUfAiTwNecb6/mvBAV/yOzGCYSqff0=\n" +
            "-----END CERTIFICATE-----"

        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/125.0.0.0 Mobile Safari/537.36"
        private const val REFERER = "https://www.nbnco.com.au/"

        private fun isAndroidRuntime(): Boolean {
            return try {
                // On Android devices, Build.VERSION.SDK_INT returns an integer > 0.
                // In local JVM unit tests, accessing android.jar stubs throws or returns 0.
                android.os.Build.VERSION.SDK_INT > 0
            } catch (e: Throwable) {
                false
            }
        }

        private fun createHttpClient(): OkHttpClient {
            val builder = OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)

            // On real Android devices, network_security_config.xml in AndroidManifest.xml
            // defines <base-config> with @raw/digicert_g5_intermediate. Android's native
            // platform Conscrypt engine directly trusts this certificate with full
            // hostname-aware verification, without any custom TrustManager interference.
            if (isAndroidRuntime()) {
                return builder.build()
            }

            // In local JVM / unit test environments, network_security_config is not active.
            // We configure the JVM SSLContext with the DigiCert intermediate certificate.
            try {
                val cf = CertificateFactory.getInstance("X.509")
                val intermediateCert = cf.generateCertificate(
                    ByteArrayInputStream(DIGICERT_G5_INTERMEDIATE_PEM.toByteArray(Charsets.UTF_8))
                ) as X509Certificate

                val tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
                tmf.init(null as KeyStore?)
                val defaultTm = tmf.trustManagers.firstOrNull { it is X509TrustManager } as? X509TrustManager

                if (defaultTm != null) {
                    val augmentedTrustManager = object : X509TrustManager {
                        override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {
                            defaultTm.checkClientTrusted(chain, authType)
                        }

                        override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
                            val chainList = chain?.filterIsInstance<X509Certificate>().orEmpty()
                            try {
                                defaultTm.checkServerTrusted(chainList.toTypedArray(), authType)
                            } catch (e: CertificateException) {
                                val hasIntermediate = chainList.any {
                                    it.subjectX500Principal == intermediateCert.subjectX500Principal
                                }
                                val augmentedChain = if (!hasIntermediate) {
                                    (chainList + intermediateCert).toTypedArray()
                                } else {
                                    chainList.toTypedArray()
                                }
                                defaultTm.checkServerTrusted(augmentedChain, authType)
                            }
                        }

                        override fun getAcceptedIssuers(): Array<X509Certificate> {
                            return defaultTm.acceptedIssuers
                        }
                    }

                    val sslContext = SSLContext.getInstance("TLS").apply {
                        init(null, arrayOf<TrustManager>(augmentedTrustManager), null)
                    }

                    builder.sslSocketFactory(sslContext.socketFactory, augmentedTrustManager)
                }
            } catch (e: Exception) {
                // Fallback to default
            }

            return builder.build()
        }
    }

    suspend fun fetchNbnDetails(locationId: String): Result<AddressDetail> = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("https://places.nbnco.net.au/places/v2/details/$locationId")
            .header("Referer", REFERER)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json, text/plain, */*")
            .build()

        try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext Result.failure(Exception("HTTP error ${response.code}"))

                val body = response.body?.string() ?: return@withContext Result.failure(Exception("Empty body"))
                val nbnResponse = json.decodeFromString<NbnResponse>(body)
                val detail = nbnResponse.addressDetail ?: return@withContext Result.failure(Exception("No address detail"))
                detail.id = locationId // Set the ID
                Result.success(detail)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun searchAddress(query: String): Result<List<AddressSuggestion>> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext Result.success(emptyList())

        // Direct LOC ID search support: e.g. LOC000029214177
        if (trimmed.matches(Regex("(?i)^LOC\\d+$"))) {
            val detailResult = fetchNbnDetails(trimmed.uppercase())
            if (detailResult.isSuccess) {
                val detail = detailResult.getOrThrow()
                val suggestion = AddressSuggestion(
                    id = detail.id ?: trimmed.uppercase(),
                    formattedAddress = detail.formattedAddress ?: trimmed.uppercase()
                )
                return@withContext Result.success(listOf(suggestion))
            }
        }

        val encodedQuery = java.net.URLEncoder.encode(trimmed, "UTF-8")
        val request = Request.Builder()
            .url("https://places.nbnco.net.au/places/v1/autocomplete?query=$encodedQuery")
            .header("Referer", REFERER)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json, text/plain, */*")
            .build()

        try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext Result.failure(Exception("HTTP error ${response.code}"))

                val body = response.body?.string() ?: return@withContext Result.failure(Exception("Empty body"))
                val suggestionResponse = json.decodeFromString<AddressSuggestionResponse>(body)
                Result.success(suggestionResponse.suggestions)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
