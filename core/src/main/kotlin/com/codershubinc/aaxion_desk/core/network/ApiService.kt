package com.codershubinc.aaxion_desk.core.network

import com.codershubinc.aaxion_desk.core.model.AccessibleDirsResponse
import com.codershubinc.aaxion_desk.core.model.AddTrackResponse
import com.codershubinc.aaxion_desk.core.model.AudioQueueGetResponse
import com.codershubinc.aaxion_desk.core.model.AudioQueueSaveRequest
import com.codershubinc.aaxion_desk.core.model.AudioQueueSaveResponse
import com.codershubinc.aaxion_desk.core.model.FileItem
import com.codershubinc.aaxion_desk.core.model.IMDbCacheResponseDto
import com.codershubinc.aaxion_desk.core.model.IMDbCustomCacheRequestDto
import com.codershubinc.aaxion_desk.core.model.ImportReport
import com.codershubinc.aaxion_desk.core.model.LoginResponse
import com.codershubinc.aaxion_desk.core.model.MusicPlayEventView
import com.codershubinc.aaxion_desk.core.model.MusicStatsLiveResponse
import com.codershubinc.aaxion_desk.core.model.MusicStatsPullResponse
import com.codershubinc.aaxion_desk.core.model.MusicStatsSyncRequest
import com.codershubinc.aaxion_desk.core.model.MusicStatsSyncResponse
import com.codershubinc.aaxion_desk.core.model.MusicSubsResponse
import com.codershubinc.aaxion_desk.core.model.MusicTrack
import com.codershubinc.aaxion_desk.core.model.PingResponse
import com.codershubinc.aaxion_desk.core.model.PlaybackStateResponse
import com.codershubinc.aaxion_desk.core.model.PlaybackSyncRequest
import com.codershubinc.aaxion_desk.core.model.PlaybackSyncResponse
import com.codershubinc.aaxion_desk.core.model.RemoteDailySummaryDto
import com.codershubinc.aaxion_desk.core.model.RootPathResponse
import com.codershubinc.aaxion_desk.core.model.ServerInfoResponse
import com.codershubinc.aaxion_desk.core.model.ServerMusicStatsSummary
import com.codershubinc.aaxion_desk.core.model.ServerSongStat
import com.codershubinc.aaxion_desk.core.model.StorageInfoResponse
import com.codershubinc.aaxion_desk.core.model.TempShareResponse
import com.codershubinc.aaxion_desk.core.model.TokenGenerateResponse
import com.codershubinc.aaxion_desk.core.model.UpdateTrackRequest
import okhttp3.MultipartBody
import okhttp3.RequestBody
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Multipart
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Streaming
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

    @GET(ApiEndpoints.AUTH.ME)
    suspend fun getMe(
        @Header("Authorization") token: String
    ): Response<com.codershubinc.aaxion_desk.core.model.AuthMeResponse>

    @PATCH(ApiEndpoints.AUTH.ME)
    suspend fun updateMe(
        @Body body: com.codershubinc.aaxion_desk.core.model.UpdateMeRequest,
        @Header("Authorization") token: String
    ): Response<com.codershubinc.aaxion_desk.core.model.UpdateMeResponse>

    @GET("${ApiEndpoints.USERS.BASE}/{id}")
    suspend fun getUserDetail(
        @Path("id") userId: Long,
        @Header("Authorization") token: String
    ): Response<com.codershubinc.aaxion_desk.core.model.AdminUserDetailResponse>

    @Multipart
    @POST("${ApiEndpoints.USERS.BASE}/{id}/{kind}")
    suspend fun uploadUserMediaMultipart(
        @Path("id") userId: Long,
        @Path("kind") kind: String,
        @Part file: MultipartBody.Part,
        @Header("Authorization") token: String
    ): Response<com.codershubinc.aaxion_desk.core.model.UserMediaUploadResponse>

    @POST("${ApiEndpoints.USERS.BASE}/{id}/{kind}")
    suspend fun uploadUserMediaUrl(
        @Path("id") userId: Long,
        @Path("kind") kind: String,
        @Body body: Map<String, String>,
        @Header("Authorization") token: String
    ): Response<com.codershubinc.aaxion_desk.core.model.UserMediaUploadResponse>

    @DELETE("${ApiEndpoints.USERS.BASE}/{id}/{kind}")
    suspend fun deleteUserMedia(
        @Path("id") userId: Long,
        @Path("kind") kind: String,
        @Header("Authorization") token: String
    ): Response<ResponseBody>

    @GET(ApiEndpoints.AUTH.SESSIONS)
    suspend fun getSessions(
        @Header("Authorization") token: String
    ): Response<com.codershubinc.aaxion_desk.core.model.SessionsListResponse>

    @DELETE("${ApiEndpoints.AUTH.SESSIONS}/{id}")
    suspend fun revokeSession(
        @Path("id") sessionId: String,
        @Header("Authorization") token: String
    ): Response<ResponseBody>

    @POST(ApiEndpoints.AUTH.SESSIONS_REVOKE_OTHERS)
    suspend fun revokeOtherSessions(
        @Header("Authorization") token: String
    ): Response<ResponseBody>

    @GET(ApiEndpoints.AUTH.DEVICES)
    suspend fun getDevices(
        @Header("Authorization") token: String
    ): Response<com.codershubinc.aaxion_desk.core.model.UserDevicesListResponse>

    @PATCH("${ApiEndpoints.AUTH.DEVICES}/{deviceId}")
    suspend fun renameDevice(
        @Path("deviceId") deviceId: String,
        @Body body: com.codershubinc.aaxion_desk.core.model.RenameDeviceRequest,
        @Header("Authorization") token: String
    ): Response<com.codershubinc.aaxion_desk.core.model.DeviceMutationResponse>

    @DELETE("${ApiEndpoints.AUTH.DEVICES}/{deviceId}")
    suspend fun revokeDevice(
        @Path("deviceId") deviceId: String,
        @Header("Authorization") token: String
    ): Response<ResponseBody>

    @GET(ApiEndpoints.PERMISSIONS.CATALOG)
    suspend fun getPermissionsCatalog(
        @Header("Authorization") token: String
    ): Response<com.codershubinc.aaxion_desk.core.model.PermissionsCatalogResponse>

    @GET(ApiEndpoints.PERMISSIONS.REQUESTS)
    suspend fun getMyPermissionRequests(
        @Header("Authorization") token: String
    ): Response<com.codershubinc.aaxion_desk.core.model.PermissionRequestsListResponse>

    @POST(ApiEndpoints.PERMISSIONS.REQUESTS)
    suspend fun requestPermission(
        @Body body: com.codershubinc.aaxion_desk.core.model.PermissionRequestBody,
        @Header("Authorization") token: String
    ): Response<ResponseBody>

    @DELETE("${ApiEndpoints.PERMISSIONS.REQUESTS}/{id}")
    suspend fun cancelPermissionRequest(
        @Path("id") id: Long,
        @Header("Authorization") token: String
    ): Response<ResponseBody>

    @GET(ApiEndpoints.NOTIFICATIONS.LIST)
    suspend fun getNotifications(
        @Header("Authorization") token: String
    ): Response<com.codershubinc.aaxion_desk.core.model.NotificationsResponse>

    @POST("${ApiEndpoints.NOTIFICATIONS.LIST}/{id}/read")
    suspend fun markNotificationRead(
        @Path("id") id: Long,
        @Header("Authorization") token: String
    ): Response<ResponseBody>

    @POST(ApiEndpoints.NOTIFICATIONS.READ_ALL)
    suspend fun markAllNotificationsRead(
        @Header("Authorization") token: String
    ): Response<ResponseBody>

    @GET(ApiEndpoints.ADMIN.USERS)
    suspend fun getAdminUsers(
        @Header("Authorization") token: String
    ): Response<com.codershubinc.aaxion_desk.core.model.AdminUsersListResponse>

    @POST(ApiEndpoints.ADMIN.USERS)
    suspend fun createAdminUser(
        @Body body: com.codershubinc.aaxion_desk.core.model.AdminCreateUserRequest,
        @Header("Authorization") token: String
    ): Response<com.codershubinc.aaxion_desk.core.model.UpdateMeResponse>

    @GET("${ApiEndpoints.ADMIN.USERS}/{id}")
    suspend fun getAdminUserDetail(
        @Path("id") userId: Long,
        @Header("Authorization") token: String
    ): Response<com.codershubinc.aaxion_desk.core.model.AdminUserDetailResponse>

    @PATCH("${ApiEndpoints.ADMIN.USERS}/{id}")
    suspend fun updateAdminUser(
        @Path("id") userId: Long,
        @Body body: com.codershubinc.aaxion_desk.core.model.AdminUpdateUserRequest,
        @Header("Authorization") token: String
    ): Response<com.codershubinc.aaxion_desk.core.model.UpdateMeResponse>

    @DELETE("${ApiEndpoints.ADMIN.USERS}/{id}")
    suspend fun deleteAdminUser(
        @Path("id") userId: Long,
        @Header("Authorization") token: String
    ): Response<ResponseBody>

    @DELETE("${ApiEndpoints.ADMIN.USERS}/{id}/devices/{deviceId}")
    suspend fun revokeAdminUserDevice(
        @Path("id") userId: Long,
        @Path("deviceId") deviceId: String,
        @Header("Authorization") token: String
    ): Response<ResponseBody>

    @GET(ApiEndpoints.ADMIN.SESSIONS)
    suspend fun getAdminSessions(
        @Header("Authorization") token: String
    ): Response<com.codershubinc.aaxion_desk.core.model.SessionsListResponse>

    @DELETE("${ApiEndpoints.ADMIN.SESSIONS}/{id}")
    suspend fun revokeAdminSession(
        @Path("id") sessionId: String,
        @Header("Authorization") token: String
    ): Response<ResponseBody>

    @GET(ApiEndpoints.ADMIN.PERMISSION_REQUESTS)
    suspend fun getAdminPermissionRequests(
        @Query("status") status: String? = null,
        @Header("Authorization") token: String
    ): Response<com.codershubinc.aaxion_desk.core.model.PermissionRequestsListResponse>

    @POST("${ApiEndpoints.ADMIN.PERMISSION_REQUESTS}/{id}/{decision}")
    suspend fun reviewAdminPermissionRequest(
        @Path("id") id: Long,
        @Path("decision") decision: String,
        @Body body: com.codershubinc.aaxion_desk.core.model.AdminReviewRequestBody,
        @Header("Authorization") token: String
    ): Response<ResponseBody>

    @POST(ApiEndpoints.AUTH.LOGOUT)
    suspend fun logout(
        @Header("Authorization") bearerToken: String
    ): Response<Void>

    @GET(ApiEndpoints.FILES.ACCESSIBLE_DIRS)
    suspend fun getAccessibleDirs(
        @Header("Authorization") token: String
    ): Response<AccessibleDirsResponse>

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

    @POST(ApiEndpoints.MUSIC_STATS.SYNC)
    suspend fun syncMusicStats(
        @Body request: MusicStatsSyncRequest,
        @Header("Authorization") token: String
    ): Response<MusicStatsSyncResponse>

    @GET(ApiEndpoints.MUSIC_STATS.PULL)
    suspend fun pullMusicStats(
        @Query("sinceMs") sinceMs: Long,
        @Query("afterEventId") afterEventId: String? = null,
        @Query("limit") limit: Int = 200,
        @Query("scope") scope: String = "user",
        @Header("Authorization") token: String
    ): Response<MusicStatsPullResponse>

    @GET(ApiEndpoints.MUSIC_STATS.SUMMARY)
    suspend fun getMusicStatsSummary(
        @Query("date") date: String,
        @Query("deviceId") deviceId: String? = null,
        @Header("Authorization") token: String
    ): Response<ServerMusicStatsSummary>

    @GET(ApiEndpoints.MUSIC_STATS.TRACKS)
    suspend fun getMusicStatsTracks(
        @Query("limit") limit: Int = 50,
        @Query("offset") offset: Int = 0,
        @Query("sort") sort: String = "play_count",
        @Query("deviceId") deviceId: String? = null,
        @Query("q") q: String? = null,
        @Header("Authorization") token: String
    ): Response<List<ServerSongStat>>

    @GET(ApiEndpoints.MUSIC_STATS.PLAYS)
    suspend fun getMusicStatsPlays(
        @Query("limit") limit: Int = 50,
        @Query("offset") offset: Int = 0,
        @Query("fromMs") fromMs: Long? = null,
        @Query("toMs") toMs: Long? = null,
        @Query("deviceId") deviceId: String? = null,
        @Query("songId") songId: String? = null,
        @Header("Authorization") token: String
    ): Response<List<MusicPlayEventView>>

    @GET(ApiEndpoints.MUSIC_STATS.DAILY)
    suspend fun getMusicStatsDaily(
        @Query("from") from: String,
        @Query("to") to: String,
        @Query("deviceId") deviceId: String? = null,
        @Header("Authorization") token: String
    ): Response<List<RemoteDailySummaryDto>>

    @GET(ApiEndpoints.MUSIC_STATS.LIVE)
    suspend fun getMusicStatsLive(
        @Header("Authorization") token: String
    ): Response<MusicStatsLiveResponse>

    @POST("${ApiEndpoints.MUSIC_STATS.ARTWORK}/{songId}")
    suspend fun uploadMusicStatArtwork(
        @Path("songId") songId: String,
        @Body jpegBytes: RequestBody,
        @Header("Authorization") token: String
    ): Response<ResponseBody>

    @Streaming
    @GET(ApiEndpoints.MUSIC_STATS.BACKUP)
    suspend fun downloadMusicStatsBackup(
        @Header("Authorization") token: String
    ): Response<ResponseBody>

    @Multipart
    @POST(ApiEndpoints.MUSIC_STATS.RESTORE)
    suspend fun restoreMusicStatsBackup(
        @Part file: MultipartBody.Part,
        @Query("dryRun") dryRun: Boolean = true,
        @Query("tzOffsetMin") tzOffsetMin: Int = 0,
        @Header("Authorization") token: String
    ): Response<ImportReport>

    @Multipart
    @POST(ApiEndpoints.MUSIC_STATS.IMPORT_SYNKER)
    suspend fun importSynkerBackup(
        @Part file: MultipartBody.Part,
        @Query("dryRun") dryRun: Boolean = true,
        @Query("tzOffsetMin") tzOffsetMin: Int = 0,
        @Header("Authorization") token: String
    ): Response<ImportReport>

    @POST(ApiEndpoints.PLAYBACK.SYNC)
    suspend fun syncPlaybackState(
        @Body request: PlaybackSyncRequest,
        @Header("Authorization") token: String
    ): Response<PlaybackSyncResponse>

    @GET(ApiEndpoints.PLAYBACK.STATE)
    suspend fun getPlaybackState(
        @Query("sinceMs") sinceMs: Long = 0L,
        @Query("limit") limit: Int = 50,
        @Header("Authorization") token: String
    ): Response<PlaybackStateResponse>

    @DELETE(ApiEndpoints.PLAYBACK.STATE)
    suspend fun deletePlaybackState(
        @Query("rawPath") rawPath: String,
        @Header("Authorization") token: String
    ): Response<ResponseBody>

    @GET(ApiEndpoints.PLAYBACK.QUEUE)
    suspend fun getSyncedAudioQueue(
        @Query("sinceRevision") sinceRevision: Long = 0L,
        @Header("Authorization") token: String
    ): Response<AudioQueueGetResponse>

    @POST(ApiEndpoints.PLAYBACK.QUEUE)
    suspend fun saveSyncedAudioQueue(
        @Body request: AudioQueueSaveRequest,
        @Header("Authorization") token: String
    ): Response<AudioQueueSaveResponse>

    @DELETE(ApiEndpoints.PLAYBACK.QUEUE)
    suspend fun deleteSyncedAudioQueue(
        @Header("Authorization") token: String
    ): Response<ResponseBody>

    // ==========================================
    // IMDb / OMDb Server Metadata Cache
    // ==========================================
    @GET(ApiEndpoints.IMDB.CACHE)
    suspend fun getImdbCache(
        @Query("title") title: String,
        @Query("filename") filename: String,
        @Query("year") year: String? = null,
        @Query("type") type: String? = null,
        @Query("refresh") refresh: Boolean? = null,
        @Header("Authorization") token: String
    ): Response<IMDbCacheResponseDto>

    @POST(ApiEndpoints.IMDB.CACHE_CUSTOM)
    suspend fun saveCustomImdbCache(
        @Body body: IMDbCustomCacheRequestDto,
        @Header("Authorization") token: String
    ): Response<IMDbCacheResponseDto>
}
