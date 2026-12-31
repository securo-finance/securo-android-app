package com.usesecuro.feature.onboarding.repositoryapi

/**
 * Whether [input] is a valid Securo address on the local network.
 *
 * Android 17 blocks TCP to these hosts until `ACCESS_LOCAL_NETWORK` is granted. Invalid addresses
 * return false so the form can show its own error. Local means `10.0.0.0/8`, `172.16.0.0/12`,
 * `192.168.0.0/16`, `169.254.0.0/16`, `100.64.0.0/10`, and `.local` names.
 */
fun requiresLocalNetworkPermission(input: String): Boolean {
    val url = (ServerUrl.parse(input) as? ServerUrlParseResult.Valid)?.url ?: return false
    return isLocalNetworkHost(url.host)
}

internal fun isLocalNetworkHost(host: String): Boolean {
    val normalized = host.removeSuffix(".")
    if (normalized.endsWith(LOCAL_DNS_SUFFIX)) return true
    val parts = normalized.split('.')
    if (parts.size != IPV4_OCTETS) return false
    val octets = parts.map { part -> part.toIntOrNull() ?: return false }
    if (octets.any { it !in 0..OCTET_MAX }) return false
    val first = octets[0]
    val second = octets[1]
    return when {
        first == CLASS_A -> true
        first == CLASS_B && second in CLASS_B_LOW..CLASS_B_HIGH -> true
        first == CLASS_C_FIRST && second == CLASS_C_SECOND -> true
        first == LINK_LOCAL_FIRST && second == LINK_LOCAL_SECOND -> true
        first == CGNAT_FIRST && second in CGNAT_LOW..CGNAT_HIGH -> true
        else -> false
    }
}

private const val LOCAL_DNS_SUFFIX = ".local"
private const val IPV4_OCTETS = 4
private const val OCTET_MAX = 255
private const val CLASS_A = 10
private const val CLASS_B = 172
private const val CLASS_B_LOW = 16
private const val CLASS_B_HIGH = 31
private const val CLASS_C_FIRST = 192
private const val CLASS_C_SECOND = 168
private const val LINK_LOCAL_FIRST = 169
private const val LINK_LOCAL_SECOND = 254
private const val CGNAT_FIRST = 100
private const val CGNAT_LOW = 64
private const val CGNAT_HIGH = 127
