package com.example.data.solvex

import android.util.Log
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * Consumer of the Full-Build enterprise product delivery contract.
 *
 * Authoritative surfaces live in Full-Build:
 *   GET  /api/enterprise/marketplace/catalog
 *   POST /api/enterprise/purchase-entitlements/verified  (server/verifier only)
 *
 * This APK client must NOT:
 * - process payments
 * - create marketplace listings
 * - re-run the 21-stage pipeline
 * - treat catalog visibility as guest-execution authority
 */

@JsonClass(generateAdapter = true)
data class EnterpriseCatalogProduct(
    val id: String,
    val slug: String? = null,
    val name: String,
    val category: String? = null,
    val shortDescription: String? = null,
    val description: String? = null,
    val priceCents: Long = 0,
    val currency: String = "USD",
    val artifactSha256: String,
    val evidenceBundleSha256: String? = null,
    val availability: String? = null,
    val approvedForCommercialRelease: Boolean = false,
    val solutionJobId: String? = null,
    val publishedAt: String? = null,
)

@JsonClass(generateAdapter = true)
data class EnterpriseCatalogResponse(
    val state: String,
    val products: List<EnterpriseCatalogProduct> = emptyList(),
    @Json(name = "execution_authorized") val executionAuthorized: Boolean = false,
)

interface FullBuildEnterpriseApi {
    @GET("api/enterprise/marketplace/catalog")
    suspend fun publishedCatalog(): EnterpriseCatalogResponse
}

object FullBuildEnterpriseClient {
    private const val TAG = "FullBuildEnterprise"

    /**
     * Override via BuildConfig or runtime setting. Default is empty so the APK
     * fails closed until a real Full-Build origin is configured.
     */
    @Volatile
    var baseUrl: String = ""

    private val moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private fun apiOrNull(): FullBuildEnterpriseApi? {
        val origin = baseUrl.trim().trimEnd('/') + "/"
        if (origin.length < 12 || !origin.startsWith("https://")) {
            Log.w(TAG, "Full-Build origin not configured; catalog unavailable")
            return null
        }
        val client = OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
        return Retrofit.Builder()
            .baseUrl(origin)
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(FullBuildEnterpriseApi::class.java)
    }

    /**
     * Fetch published products from Full-Build. Catalog visibility is not execution authority.
     */
    suspend fun fetchPublishedCatalog(): Result<EnterpriseCatalogResponse> {
        val api = apiOrNull() ?: return Result.failure(
            IllegalStateException("FULL_BUILD_ORIGIN_NOT_CONFIGURED")
        )
        return try {
            val response = api.publishedCatalog()
            if (response.state != "AUTHORITATIVE_PUBLISHED_CATALOG") {
                Result.failure(IllegalStateException("CATALOG_STATE_" + response.state))
            } else {
                // Catalog never authorizes guest execution
                Result.success(response.copy(executionAuthorized = false))
            }
        } catch (e: Exception) {
            Log.e(TAG, "catalog fetch failed", e)
            Result.failure(e)
        }
    }

    /**
     * Accept product bytes only when SHA-256 matches the authoritative catalog digest
     * and the product is approved for commercial release.
     */
    fun acceptArtifactBytes(product: EnterpriseCatalogProduct, bytes: ByteArray): Boolean {
        if (!product.approvedForCommercialRelease) {
            Log.w(TAG, "reject product ${product.id}: not approved for commercial release")
            return false
        }
        val expected = product.artifactSha256.trim().lowercase()
        if (!expected.matches(Regex("^[0-9a-f]{64}$"))) {
            Log.w(TAG, "reject product ${product.id}: invalid artifactSha256")
            return false
        }
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        val actual = digest.joinToString("") { "%02x".format(it) }
        if (actual != expected) {
            Log.w(TAG, "reject product ${product.id}: digest mismatch")
            return false
        }
        return true
    }
}
