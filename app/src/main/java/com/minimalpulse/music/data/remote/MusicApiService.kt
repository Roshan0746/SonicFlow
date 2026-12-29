package com.minimalpulse.music.data.remote

import com.minimalpulse.music.data.remote.dto.SearchResponseDto
import retrofit2.http.GET
import retrofit2.http.Query

/**
 * Connected to live SonicFlow FastAPI backend on AWS EC2.
 */
interface MusicApiService {

    @GET("api/search")
    suspend fun getTrendingTracks(
        @Query("q") query: String = "hindi hits",
        @Query("limit") limit: Int = 25,
        @Query("include_youtube_fallback") includeYoutubeFallback: Boolean = true
    ): SearchResponseDto

    @GET("api/search")
    suspend fun searchTracks(
        @Query("q") query: String,
        @Query("limit") limit: Int = 30,
        @Query("include_youtube_fallback") includeYoutubeFallback: Boolean = true
    ): SearchResponseDto
}
