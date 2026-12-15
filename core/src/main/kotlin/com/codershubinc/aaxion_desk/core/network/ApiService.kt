package com.codershubinc.aaxion_desk.core.network

import com.codershubinc.aaxion_desk.core.model.AddTrackResponse
import com.codershubinc.aaxion_desk.core.model.FileItem
import com.codershubinc.aaxion_desk.core.model.LoginResponse
import com.codershubinc.aaxion_desk.core.model.MusicSubsResponse
import com.codershubinc.aaxion_desk.core.model.MusicTrack
import com.codershubinc.aaxion_desk.core.model.PingResponse
import com.codershubinc.aaxion_desk.core.model.RootPathResponse
import com.codershubinc.aaxion_desk.core.model.ServerInfoResponse
import com.codershubinc.aaxion_desk.core.model.StorageInfoResponse
import com.codershubinc.aaxion_desk.core.model.TempShareResponse
import com.codershubinc.aaxion_desk.core.model.TokenGenerateResponse
import com.codershubinc.aaxion_desk.core.model.UpdateTrackRequest
import okhttp3.MultipartBody
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Part
import retrofit2.http.Query
import retrofit2.http.Url

interface ApiService {

    @GET(ApiEndpoints.PING)
    suspend fun ping(): Response<PingResponse>

    @POST(ApiEndpoints.AUTH.LOGIN)
    suspend fun login(@Body body: Map<String, String>): Response<LoginResponse>

    @POST(ApiEndpoints.AUTH.TOKEN_GENERATE)
    suspend fun generateAccessToken(
        @Header("Authorization") masterBearerToken: String
    ): Response<TokenGenerateResponse>

    @POST(ApiEndpoints.AUTH.LOGOUT)
    suspend fun logout(
        @Header("Authorization") bearerToken: String
    ): Response<Void>

    @GET(ApiEndpoints.FILES.VIEW)
    suspend fun listFiles(
        @Query("dir") path: String,
        @Header("Authorization") token: String
    ): Response<List<FileItem>>

    @POST(ApiEndpoints.FILES.CREATE_DIR)
    suspend fun createDirectory(
        @Query("path") path: String,
        @Header("Authorization") token: String
    ): Response<ResponseBody>

    @Multipart
    @POST(ApiEndpoints.FILES.UPLOAD)
    suspend fun uploadFile(
        @Query("dir") dir: String,
        @Header("Authorization") token: String,
        @Part file: MultipartBody.Part
    ): Response<ResponseBody>

    @GET(ApiEndpoints.SYSTEM.GET_ROOT_PATH)
    suspend fun getRootPath(
        @Header("Authorization") token: String
    ): Response<RootPathResponse>

    @GET(ApiEndpoints.SYSTEM.INFO)
    suspend fun getSystemInfo(): Response<ServerInfoResponse>

    @GET(ApiEndpoints.SYSTEM.STORAGE)
    suspend fun getStorageInfo(
        @Header("Authorization") token: String
    ): Response<StorageInfoResponse>

    @GET(ApiEndpoints.MUSIC.LIST)
    suspend fun getMusicTracks(
        @Header("Authorization") token: String
    ): Response<List<MusicTrack>>

    @GET(ApiEndpoints.MUSIC.GET)
    suspend fun getMusicTrackById(
        @Query("id") id: Long,
        @Header("Authorization") token: String
    ): Response<MusicTrack>

    @GET(ApiEndpoints.MUSIC.SEARCH)
    suspend fun searchMusicTracks(
        @Query("title") title: String,
        @Header("Authorization") token: String
    ): Response<List<MusicTrack>>

    @POST(ApiEndpoints.MUSIC.ADD)
    suspend fun addMusicTrack(
        @Query("uri") uri: String,
        @Header("Authorization") token: String
    ): Response<AddTrackResponse>

    @PUT(ApiEndpoints.MUSIC.UPDATE)
    suspend fun updateMusicTrack(
        @Body track: UpdateTrackRequest,
        @Header("Authorization") token: String
    ): Response<MusicTrack>

    @GET(ApiEndpoints.FILES.SHARE_REQUEST)
    suspend fun requestTempShare(
        @Query("file_path") filePath: String,
        @Header("Authorization") token: String
    ): Response<TempShareResponse>

    @POST(ApiEndpoints.MUSIC.SUBS)
    suspend fun fetchMusicSubtitles(
        @Query("id") id: String? = null,
        @Query("trackId") trackId: Long? = null,
        @Query("videoId") videoId: String? = null,
        @Query("uri") uri: String? = null,
        @Query("lang") lang: String? = null,
        @Query("format") format: String = "vtt",
        @Query("auto") auto: Boolean = false,
        @Query("force") force: Boolean = false,
        @Header("Authorization") token: String
    ): Response<MusicSubsResponse>

    @GET(ApiEndpoints.MUSIC.SUBS_STREAM)
    suspend fun streamMusicSubtitlesById(
        @Query("id") id: Long,
        @Header("Authorization") token: String
    ): Response<ResponseBody>

    @GET(ApiEndpoints.MUSIC.SUBS_STREAM)
    suspend fun streamMusicSubtitlesByVideoId(
        @Query("videoId") videoId: String,
        @Header("Authorization") token: String
    ): Response<ResponseBody>

    @GET
    suspend fun streamMusicSubtitlesUrl(
        @Url url: String,
        @Header("Authorization") token: String
    ): Response<ResponseBody>
}
