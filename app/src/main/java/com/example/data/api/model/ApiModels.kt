package com.example.data.api.model

import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class Organization(
    val id: String,
    val name: String,
    val domain: String? = null
)

@JsonClass(generateAdapter = true)
data class User(
    val id: String,
    val email: String,
    val firstName: String,
    val lastName: String,
    val organizationId: String,
    val roleId: String
)

@JsonClass(generateAdapter = true)
data class Role(
    val id: String,
    val name: String,
    val permissions: List<String>
)

@JsonClass(generateAdapter = true)
data class InvitationRequest(
    val email: String,
    val targetOrganizationId: String,
    val targetRoleId: String
)

@JsonClass(generateAdapter = true)
data class InvitationResponse(
    val id: String,
    val status: String,
    val email: String,
    val organizationId: String
)

@JsonClass(generateAdapter = true)
data class SamlLoginRequest(
    val samlResponse: String,
    val relayState: String? = null
)

@JsonClass(generateAdapter = true)
data class OidcLoginRequest(
    val idToken: String
)

@JsonClass(generateAdapter = true)
data class AuthResponse(
    val accessToken: String,
    val refreshToken: String,
    val user: User
)

@JsonClass(generateAdapter = true)
data class InventoryItemApi(
    val id: String,
    val organizationId: String,
    val name: String,
    val serialNumber: String?,
    val status: String
)
