package com.example.data.api

import com.example.data.api.model.*
import retrofit2.Response
import retrofit2.http.*

interface InventoryApiService {
    
    // --- Authentication ---
    
    @POST("auth/saml/sso")
    suspend fun loginWithSaml(@Body request: SamlLoginRequest): Response<AuthResponse>

    @POST("auth/oidc/login")
    suspend fun loginWithOidc(@Body request: OidcLoginRequest): Response<AuthResponse>
    
    // --- Organizations ---
    
    @GET("organizations/{id}")
    suspend fun getOrganization(@Path("id") id: String): Response<Organization>
    
    @GET("organizations")
    suspend fun listOrganizations(): Response<List<Organization>>
    
    // --- Users & Roles ---
    
    @GET("users/me")
    suspend fun getCurrentUser(): Response<User>
    
    @GET("organizations/{orgId}/roles")
    suspend fun getRoles(@Path("orgId") orgId: String): Response<List<Role>>
    
    // --- Invitations (Cross-Organization & Same-Organization) ---
    
    @POST("invitations")
    suspend fun sendInvitation(@Body request: InvitationRequest): Response<InvitationResponse>
    
    // --- Inventory (Multi-tenant) ---
    
    @GET("organizations/{orgId}/inventory")
    suspend fun getInventory(@Path("orgId") orgId: String): Response<List<InventoryItemApi>>
    
    @POST("organizations/{orgId}/inventory")
    suspend fun addInventoryItem(@Path("orgId") orgId: String, @Body item: InventoryItemApi): Response<InventoryItemApi>
}
