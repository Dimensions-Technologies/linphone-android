package org.linphone.interfaces

import ReportResult
import okhttp3.MultipartBody
import okhttp3.RequestBody
import okhttp3.ResponseBody
import org.linphone.models.CustomerLicence
import org.linphone.models.DeviceSummary
import org.linphone.models.PbxFeatureCode
import org.linphone.models.TenantBrandingDefinition
import org.linphone.models.UserDevice
import org.linphone.models.UserDeviceSettings
import org.linphone.models.UserInfo
import org.linphone.models.UserSession
import org.linphone.models.callhistory.CallRecordingInfo
import org.linphone.models.callhistory.ReportRequest
import org.linphone.models.callhistory.UserCallHistorySummary
import org.linphone.models.callsession.CallSessionResponse
import org.linphone.models.callsession.ConversationSummary
import org.linphone.models.callsession.ConversationTranscription
import org.linphone.models.callsession.InteractionTag
import org.linphone.models.contact.ContactDirectoryModel
import org.linphone.models.contact.ContactDirectoryRules
import org.linphone.models.contact.ContactGroupItem
import org.linphone.models.contact.ContactItemModel
import org.linphone.models.realtime.PresenceProfile
import org.linphone.models.realtime.SetPresenceModel
import org.linphone.models.usergroup.UserGroupModel
import org.linphone.models.voicemail.VoicemailBox
import org.linphone.models.voicemail.VoicemailMessagePage
import org.linphone.models.voicemail.VoicemailTranscription
import retrofit2.Call
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.HTTP
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Streaming

interface CTGatewayService {
    @GET("api/v1.0/users/{userID}/devices?manufacturer=Softphones&model=UCM&model=KZSM")
    fun doGetUserDevices(
        @Path("userID") userID: String?
    ): Call<List<UserDevice>>

    // Every device the user has, PBX handsets included
    @GET("api/v1.0/users/me/devices?includePbxDevices=true")
    suspend fun getAllUserDevices(): Response<List<DeviceSummary>>

    // No device id, as on the web client. The gateway applies it to all the user's softphone
    // devices: on QA, saving it from the app changed the web (UCB) device as well.
    @PUT("api/v1.0/usersettings/device")
    suspend fun putUserDeviceSettings(@Body settings: UserDeviceSettings): Response<Void>

    @GET("api/v1.0/users/me")
    suspend fun getUserInfo(): Response<UserInfo>

    @GET("api/v1.0/users")
    fun doGetAllUsers(): Call<List<UserInfo>>

    @GET("api/v1.0/users/me/branding")
    fun doGetUserBranding(): Call<TenantBrandingDefinition>

    @GET("api/v1.0/users/me/branding")
    suspend fun getUserBranding(): Response<TenantBrandingDefinition>

    @POST("api/v1.0/clientdiagnostics/{fileName}")
    suspend fun postClientDiagnostics(
        @Path("fileName") fileName: String,
        @Body body: RequestBody
    ): Response<Void>

    @GET("api/v1.0/contactdirectories/users/me")
    fun doGetContactDirectories(): Call<List<ContactDirectoryModel>>

    @GET("api/v1.0/contactdirectories/{directoryId}/items")
    fun searchDirectory(
        @Path("directoryId") directoryId: String,
        @Query("filter") filter: String,
        // maxrecords, not maxItems: the gateway ignores maxItems on a filtered search and returns 10
        @Query("maxrecords") maxRecords: Int = ContactDirectoryRules.FETCHED_CONTACTS_LIMIT
    ): Call<List<ContactItemModel>>

    // maxRecords: ContactDirectoryRules.fetchedContactsLimit for the directory
    @GET("api/v1.0/contactdirectories/{directoryId}/items")
    suspend fun getDirectoryContacts(
        @Path("directoryId") directoryId: String,
        @Query("maxrecords") maxRecords: Int
    ): Response<List<ContactItemModel>>

    @GET("api/v1.0/contactdirectories/{directoryId}/items/{contactId}")
    suspend fun getDirectoryContact(
        @Path("directoryId") directoryId: String,
        @Path("contactId") contactId: String
    ): Response<ContactItemModel>

    // contactItem is a ContactItemRequest as JSON; file is an optional avatar image.
    @Multipart
    @POST("api/v1.0/contactdirectories/{directoryId}/items")
    suspend fun createDirectoryContact(
        @Path("directoryId") directoryId: String,
        @Part("contactItem") contactItem: RequestBody,
        @Part file: MultipartBody.Part?
    ): Response<ContactItemModel>

    @Multipart
    @PUT("api/v1.0/contactdirectories/{directoryId}/items/{contactId}")
    suspend fun updateDirectoryContact(
        @Path("directoryId") directoryId: String,
        @Path("contactId") contactId: String,
        @Part("contactItem") contactItem: RequestBody,
        @Part file: MultipartBody.Part?,
        @Query("removeAvatar") removeAvatar: Boolean? = null
    ): Response<ContactItemModel>

    @DELETE("api/v1.0/contactdirectories/{directoryId}/items/{contactId}")
    suspend fun deleteDirectoryContact(
        @Path("directoryId") directoryId: String,
        @Path("contactId") contactId: String
    ): Response<Void>

    @GET("api/v1.0/personalusergroups?includeContacts=true")
    fun doGetPersonalUserGroups(): Call<List<UserGroupModel>>

    @GET("api/v1.0/tenantusergroups")
    fun doGetTenantUserGroups(): Call<List<UserGroupModel>>

    @PUT("api/v1.0/personalusergroups/{directoryId}/users")
    fun doAddUserToUserDirectory(
        @Path("directoryId") directoryId: String,
        @Body userIds: Array<String>
    ): Call<Void>

    @DELETE("api/v1.0/personalusergroups/{directoryId}/users/{userId}")
    fun doRemoveUserFromDirectory(
        @Path("directoryId") directoryId: String,
        @Path("userId") userId: String
    ): Call<Void>

    @PUT("api/v1.0/personalusergroups/{directoryId}/contacts")
    fun doAddContactToDirectory(
        @Path("directoryId") directoryId: String,
        @Body contactGroupItem: ContactGroupItem
    ): Call<Void>

    @DELETE("api/v1.0/personalusergroups/{id}/contacts/{contactId}")
    fun doRemoveContactFromDirectory(
        @Path("id") directoryId: String,
        @Path("contactId") contactId: String
    ): Call<Void>

    // 204 (no body) when the user has no feature codes
    @GET("api/v1.0/userfeaturecodes")
    suspend fun getUserFeatureCodes(): Response<List<PbxFeatureCode>>

    @GET("api/v1.0/users/{userId}/presenceprofiles")
    fun doGetPresenceProfiles(
        @Path("userId") userId: String
    ): Call<List<PresenceProfile>>

    @PUT("api/v1.0/users/{userId}/currentpresence")
    fun doSetPresence(
        @Path("userId") userId: String,
        @Body setPresenceModel: SetPresenceModel
    ): Call<Void>

    @GET("api/v1.0/usercallhistory/summary")
    suspend fun getMissedCallDate(): Response<UserCallHistorySummary>

    @PUT("api/v1.0/usercallhistory/summary")
    fun doSetMissedCallDate(@Query("dateTime") dateTime: String): Call<Void>

    @POST("api/v1.0/usercallhistory/report")
    suspend fun postReportRequest(@Body request: Map<String, String?>): ReportRequest

    @GET("api/v1.0/usercallhistory/report")
    suspend fun getReportResult(@Query("requestId") requestId: String): Response<ReportResult>

    @POST("api/v1.0/usersession")
    suspend fun postUserSession(@Body request: UserSession): Response<Void>

    @HTTP(method = "DELETE", path = "api/v1.0/usersession/{deviceId}", hasBody = true)
    suspend fun deleteUserSession(
        @Path("deviceId") deviceId: String,
        @Body request: UserSession
    ): Response<Void>

    @GET("api/v1.0/callsessions/{sessionId}/recordings")
    suspend fun getRecordingInfoList(@Path("sessionId") sessionId: String): Response<List<CallRecordingInfo>>

    @POST("api/v1.0/callsessions/{sessionId}/recordings/audio")
    suspend fun getRecordingAudio(@Path("sessionId") sessionId: String, @Body recordingId: String): ResponseBody

    @GET("api/v1.0/licence")
    suspend fun getLicence(): Response<CustomerLicence>

    // Null (an empty body) when the user has no voicemail box
    @GET("api/v1.0/voicemailbox")
    suspend fun getVoicemailBoxes(): Response<List<VoicemailBox>?>

    @GET("api/v1.0/voicemailbox/{boxId}/messages")
    suspend fun getVoicemailMessages(
        @Path("boxId") boxId: String,
        @Query("pageSize") pageSize: Int = 50,
        @Query("includeDeleted") includeDeleted: Boolean = false,
        @Query("startKey") startKey: String? = null
    ): Response<VoicemailMessagePage>

    @Streaming
    @GET("api/v1.0/voicemailbox/{boxId}/messages/{mediaId}/audio")
    suspend fun getVoicemailAudio(
        @Path("boxId") boxId: String,
        @Path("mediaId") mediaId: String
    ): Response<ResponseBody>

    @GET("api/v1.0/voicemailbox/{boxId}/messages/{mediaId}/transcription")
    suspend fun getVoicemailTranscription(
        @Path("boxId") boxId: String,
        @Path("mediaId") mediaId: String
    ): Response<VoicemailTranscription>

    // Moves the message to the saved folder
    @PUT("api/v1.0/voicemailbox/{boxId}/messages/{mediaId}/save")
    suspend fun saveVoicemailMessage(
        @Path("boxId") boxId: String,
        @Path("mediaId") mediaId: String
    ): Response<Void>

    @DELETE("api/v1.0/voicemailbox/{boxId}/messages/{mediaId}")
    suspend fun deleteVoicemailMessage(
        @Path("boxId") boxId: String,
        @Path("mediaId") mediaId: String
    ): Response<Void>

    // The call detail page

    @GET("api/v1.0/session/{documentId}")
    suspend fun getCallSession(@Path("documentId") documentId: String): Response<CallSessionResponse>

    @GET("api/v1.0/calltranscriptionsummaries")
    suspend fun getConversationSummary(@Query("recordingId") recordingId: String): Response<ConversationSummary>

    @GET("api/v1.0/calltranscriptions/{transcriptionId}")
    suspend fun getConversationTranscription(
        @Path("transcriptionId") transcriptionId: String
    ): Response<ConversationTranscription>

    // Tag definitions, naming the tags set on a session
    @GET("api/v1.0/interactiontags")
    suspend fun getInteractionTags(): Response<List<InteractionTag>>
}
