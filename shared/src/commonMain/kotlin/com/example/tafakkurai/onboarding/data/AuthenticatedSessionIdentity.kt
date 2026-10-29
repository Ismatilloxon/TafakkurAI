package com.example.tafakkurai.onboarding.data

import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * Compares locally cached ownership with credentials from the secure store before capture or
 * background upload starts. This is an isolation check; the backend still verifies signature,
 * issuer, expiry and revocation. Expired access tokens retain their owner for offline work.
 */
fun cachedAccountMatchesSession(cachedUserId: String?, accessToken: String?): Boolean =
    !cachedUserId.isNullOrBlank() && cachedUserId == authenticatedSessionOwnerId(accessToken)

@OptIn(ExperimentalEncodingApi::class)
fun authenticatedSessionOwnerId(accessToken: String?): String? = runCatching {
    if (accessToken.isNullOrBlank() || accessToken.length > MAX_TOKEN_LENGTH) return null
    val parts = accessToken.split('.')
    if (parts.size != 3 || parts.any { it.isBlank() }) return null
    val payload = parts[1]
    val padded = payload.padEnd((payload.length + 3) / 4 * 4, '=')
    val claims = Json.parseToJsonElement(Base64.UrlSafe.decode(padded).decodeToString()) as? JsonObject ?: return null
    val type = claims["typ"] as? JsonPrimitive ?: return null
    if (!type.isString || type.content != "access") return null
    val subject = claims["sub"] as? JsonPrimitive ?: return null
    subject.content.takeIf { subject.isString && ACCOUNT_ID.matches(it) }
}.getOrNull()

private const val MAX_TOKEN_LENGTH = 16 * 1024
private val ACCOUNT_ID = Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")
