package com.foleyit.itflow.data.api

import com.google.gson.JsonObject
import okhttp3.MultipartBody
import okhttp3.RequestBody
import okhttp3.ResponseBody
import retrofit2.http.*

interface ApiService {

    // Auth — password
    @POST("auth")
    suspend fun login(@Body req: LoginRequest): LoginResponse

    @DELETE("auth")
    suspend fun logout()

    // Auth — passkey
    @GET("auth")
    suspend fun passkeyBegin(): PasskeyBeginResponse

    @POST("auth")
    suspend fun passkeyComplete(@Body req: PasskeyCompleteRequest): LoginResponse

    // Dashboard
    @GET("dashboard")
    suspend fun getDashboard(): DashboardResponse

    // Create ticket
    @POST("tickets")
    suspend fun createTicket(@Body req: CreateTicketRequest): Map<String, Int>

    // Search
    @GET("search")
    suspend fun search(@Query("q") q: String): SearchResult

    // Time report
    @GET("reports/time")
    suspend fun getTimeReport(
        @Query("period") period: String = "week",
        @Query("mine") mine: Int = 0
    ): TimeReportResponse

    // Reports (extended) — operational reports are cacheable; financial ones are not.
    @GET("reports/tickets")
    suspend fun getTicketVolumeReport(@Query("year") year: Int? = null): TicketVolumeResponse

    @GET("reports/tickets-by-client")
    suspend fun getTicketsByClientReport(
        @Query("year") year: Int? = null,
        @Query("month") month: Int? = null
    ): TicketsByClientResponse

    @GET("reports/time-by-tech")
    suspend fun getTimeByTechReport(@Query("year") year: Int? = null): TimeByTechResponse

    @GET("reports/tech-performance")
    suspend fun getTechPerformanceReport(@Query("year") year: Int? = null): TechPerformanceResponse

    @GET("reports/expiring")
    suspend fun getExpiringReport(
        @Query("type") type: String = "domains",
        @Query("days") days: Int = 30
    ): ExpiringResponse

    @GET("reports/overview")
    suspend fun getOverviewReport(@Query("year") year: Int? = null): OverviewResponse

    @GET("reports/csat")
    suspend fun getCsatReport(
        @Query("from") from: String? = null,
        @Query("to") to: String? = null
    ): CsatReportResponse

    @GET("reports/rmm-health")
    suspend fun getRmmHealthReport(
        @Query("from") from: String? = null,
        @Query("to") to: String? = null
    ): RmmHealthReportResponse

    @GET("reports/service-desk")
    suspend fun getServiceDeskReport(
        @Query("from") from: String? = null,
        @Query("to") to: String? = null
    ): ServiceDeskReportResponse

    @GET("reports/technician-performance")
    suspend fun getTechUtilizationReport(
        @Query("from") from: String? = null,
        @Query("to") to: String? = null
    ): TechUtilizationReportResponse

    // Semi-public: server accepts this even without a valid token (see
    // api/v1/crash_reports.php) - the interceptor still attaches one when present,
    // but a missing/expired token must never block a crash report from going out.
    @POST("crash-reports")
    suspend fun reportCrash(@Body body: CrashReportRequest): Map<String, Boolean>

    // Reply with files in one request: the reply and its attachments are confirmed together.
    @Multipart
    @POST("tickets/{id}/reply")
    suspend fun addReplyWithFiles(
        @Path("id") id: Int,
        @PartMap fields: Map<String, @JvmSuppressWildcards okhttp3.RequestBody>,
        @Part files: List<MultipartBody.Part>
    ): ReplyWithFilesResult

    // Ticket attachment upload
    @Multipart
    @POST("tickets/{id}/attachments")
    suspend fun uploadAttachment(
        @Path("id") id: Int,
        @Part file: MultipartBody.Part
    ): Map<String, String>

    // Tickets
    @GET("tickets")
    suspend fun getTickets(
        @Query("status") status: String = "open",
        @Query("mine") mine: Int = 0,
        @Query("search") search: String = "",
        @Query("page") page: Int = 1,
        @Query("priority") priority: String? = null,
        @Query("onsite") onsite: Int? = null,
        @Query("category_id") categoryId: Int? = null,
        @Query("overdue") overdue: Int? = null,
        @Query("due_today") dueToday: Int? = null,
        @Query("assigned") assigned: String? = null,
        @Query("limit") limit: Int? = null
    ): TicketsResponse

    // Ticket live chat
    // Polled every 1.5 s: a cached copy would hide new messages (and our own just-sent one) for minutes.
    @Headers("Cache-Control: no-store")
    @GET("tickets/{id}/chat")
    suspend fun getChatMessages(@Path("id") id: Int, @Query("since_id") sinceId: Int = 0): ChatMessagesResponse

    @POST("tickets/{id}/chat")
    suspend fun sendChatMessage(@Path("id") id: Int, @Body req: SendChatMessageRequest): Map<String, Int>

    // Knowledge base
    @GET("kb/categories")
    suspend fun getKbCategories(): List<KbCategory>

    @GET("kb/articles")
    suspend fun getKbArticles(
        @Query("category_id") categoryId: Int? = null,
        @Query("client_id") clientId: Int? = null,
        @Query("search") search: String = "",
        @Query("page") page: Int = 1
    ): KbArticlesResponse

    @GET("kb/articles/{id}")
    suspend fun getKbArticle(@Path("id") id: Int): KbArticleDetail

    // Ticket categories & saved views
    @GET("ticket-categories")
    suspend fun getTicketCategories(): List<TicketCategory>

    @GET("ticket-views")
    suspend fun getSavedTicketViews(): List<SavedTicketView>

    @GET("tickets/{id}")
    @Headers("Cache-Control: no-store")
    suspend fun getTicket(@Path("id") id: Int): TicketDetail

    @POST("tickets/{id}/reply")
    suspend fun addReply(@Path("id") id: Int, @Body req: AddReplyRequest)

    @DELETE("tickets/{id}/reply/{replyId}")
    suspend fun deleteReply(@Path("id") id: Int, @Path("replyId") replyId: Int)

    
    @POST("tickets/{id}/status")
    suspend fun updateTicketStatus(@Path("id") id: Int, @Body body: Map<String, Int>)

    @GET("statuses")
    suspend fun getTicketStatuses(): List<TicketStatus>

    @POST("tickets/{id}/time")
    suspend fun logTime(@Path("id") id: Int, @Body req: LogTimeRequest)

    // Contacts (searchable, optionally limited to one department)
    @GET("contacts")
    suspend fun getContacts(
        @Query("client_id") clientId: Int? = null,
        @Query("search") search: String = "",
        @Query("limit") limit: Int = 50,
        @Query("page") page: Int = 1
    ): ContactsResponse

    // Clients
    @GET("clients")
    suspend fun getClients(
        @Query("search") search: String = "",
        @Query("page") page: Int = 1
    ): ClientsResponse

    @Headers("Cache-Control: no-store")
    @GET("clients/{id}")
    suspend fun getClient(@Path("id") id: Int): ClientDetail

    // Assets
    @GET("assets")
    suspend fun getAssets(
        @Query("search") search: String = "",
        @Query("page") page: Int = 1,
        @Query("type") type: String = "",
        @Query("client_id") clientId: Int? = null
    ): AssetsResponse

    @GET("assets/types")
    suspend fun getAssetTypes(): List<String>

    @Headers("Cache-Control: no-store")
    @GET("assets/{id}")
    suspend fun getAsset(@Path("id") id: Int): AssetDetail

    // Projects
    @GET("projects")
    suspend fun getProjects(
        @Query("search") search: String = "",
        @Query("page") page: Int = 1,
        @Query("status") status: String = "open",
        @Query("archived") archived: Int = 0,
        @Query("mine") mine: Int = 0
    ): ProjectsResponse

    @Headers("Cache-Control: no-store")
    @GET("projects/{id}")
    suspend fun getProject(@Path("id") id: Int): ProjectDetail

    @POST("tasks/{id}/toggle")
    suspend fun toggleTask(@Path("id") id: Int): ProjectTask

    @Headers("Cache-Control: no-store")
    @GET("tasks/{id}")
    suspend fun getTask(@Path("id") id: Int): ProjectTask

    /** Only the fields sent change (RivetIT 26.10.80); status is one of To Do / In Progress / Blocked / Done. */
    @PATCH("tasks/{id}")
    suspend fun updateTask(@Path("id") id: Int, @Body body: Map<String, @JvmSuppressWildcards Any>): ProjectTask

    @Headers("Cache-Control: no-store")
    @GET("tasks/{id}/checklist")
    suspend fun getTaskChecklist(@Path("id") id: Int): TaskChecklistResponse

    @POST("tasks/{id}/checklist")
    suspend fun addTaskChecklistItem(@Path("id") id: Int, @Body body: Map<String, String>): TaskChecklistItem

    @PATCH("tasks/{id}/checklist/{itemId}")
    suspend fun updateTaskChecklistItem(
        @Path("id") id: Int, @Path("itemId") itemId: Int,
        @Body body: Map<String, @JvmSuppressWildcards Any>
    ): TaskChecklistItem

    @Headers("Cache-Control: no-store")
    @GET("tasks/{id}/subtasks")
    suspend fun getTaskSubtasks(@Path("id") id: Int): TaskSubtasksResponse

    @POST("tasks/{id}/subtasks")
    suspend fun addTaskSubtask(@Path("id") id: Int, @Body body: Map<String, String>): ProjectTask

    @Headers("Cache-Control: no-store")
    @GET("tasks/{id}/comments")
    suspend fun getTaskComments(@Path("id") id: Int): TaskCommentsResponse

    @POST("tasks/{id}/comments")
    suspend fun addTaskComment(@Path("id") id: Int, @Body body: Map<String, String>): Map<String, Int>

    @POST("milestones/{id}/toggle")
    suspend fun toggleMilestone(@Path("id") id: Int): ProjectMilestone

    // Contracts
    @GET("contracts")
    suspend fun getContracts(
        @Query("search") search: String = "",
        @Query("page") page: Int = 1,
        @Query("status") status: String = "",
        @Query("client_id") clientId: Int? = null,
        @Query("expiring") expiring: Int = 0
    ): ContractsResponse

    @Headers("Cache-Control: no-store")
    @GET("contracts/{id}")
    suspend fun getContract(@Path("id") id: Int): ContractDetail

    // Credentials — never cache: responses contain decrypted passwords
    @Headers("Cache-Control: no-store")
    @GET("credentials")
    suspend fun getCredentials(
        @Query("search") search: String = "",
        @Query("page") page: Int = 1
    ): CredentialsResponse

    @Headers("Cache-Control: no-store")
    @GET("credentials/{id}")
    suspend fun getCredential(
        @Path("id") id: Int,
        @Header("X-Biometric-Challenge-Token") challengeToken: String,
        @Header("X-Biometric-Signature") signature: String
    ): CredentialDetail

    // Notifications
    @Headers("Cache-Control: no-store")
    @GET("notifications")
    suspend fun getNotifications(@Query("page") page: Int = 1): NotificationsResponse

    // no-store: these mutate frequently (add/delete/sign) and must never be served from the
    // 5-minute disk cache, or the ticket detail screen shows stale state after an edit.
    @Headers("Cache-Control: no-store")
    @GET("tickets/{id}/charges")
    suspend fun getTicketCharges(@Path("id") id: Int): ChargesResponse

    @Headers("Cache-Control: no-store")
    @GET("tickets/{id}/worksheets")
    suspend fun getTicketWorksheets(@Path("id") id: Int): List<WorksheetSummary>

    @Headers("Cache-Control: no-store")
    @GET("tickets/{id}/outtakes")
    suspend fun getTicketOuttakes(@Path("id") id: Int): List<OuttakeSummary>

    @Headers("Cache-Control: no-store")
    @GET("outtakes/{id}")
    suspend fun getOuttake(@Path("id") id: Int): OuttakeDetail

    @POST("outtakes/{id}/sign")
    suspend fun signOuttake(@Path("id") id: Int, @Body body: SignRequest)

    @DELETE("outtakes/{id}")
    suspend fun deleteOuttake(@Path("id") id: Int)

    @DELETE("worksheets/{id}")
    suspend fun deleteWorksheet(@Path("id") id: Int)

    @Headers("Cache-Control: no-store")
    @GET("worksheets/{id}")
    suspend fun getWorksheet(@Path("id") id: Int): WorksheetDetail

    @POST("worksheets/{id}/complete")
    suspend fun completeWorksheet(@Path("id") id: Int, @Body body: CompleteWorksheetRequest)

    @GET("worksheet-templates")
    suspend fun getWorksheetTemplates(): List<WorksheetTemplate>


    @POST("tickets/{id}/outtake")
    suspend fun createOuttake(@Path("id") id: Int, @Body body: CreateWorksheetRequest): Map<String, Int>


    @GET("me")
    suspend fun getProfile(): UserProfile

    // A wrong current password answers 401; that must show an error, not sign the user out.
    @Headers("${ApiClient.KEEP_SESSION_ON_401}: 1")
    @PUT("me")
    suspend fun updateProfile(@Body body: UpdateProfileRequest)

    @PUT("me")
    suspend fun registerFcmToken(@Body body: FcmTokenRequest)

    @Headers("${ApiClient.KEEP_SESSION_ON_401}: 1")
    @PUT("me")
    suspend fun registerBiometricKey(@Body body: BiometricKeyRequest)

    @POST("tickets/{id}/charges")
    suspend fun addCharge(@Path("id") id: Int, @Body body: AddChargeRequest)

    @POST("tickets/{id}/worksheets")
    suspend fun createWorksheet(@Path("id") id: Int, @Body body: CreateWorksheetRequest): Map<String, Int>

    @POST("worksheets/{id}/responses")
    suspend fun saveResponses(@Path("id") id: Int, @Body body: SaveResponsesRequest)


    @POST("appointments")
    suspend fun createAppointment(@Body body: CreateAppointmentRequest): Map<String, Int>

    @Headers("Cache-Control: no-store")
    @GET("appointments")
    suspend fun getAppointments(
        @Query("when") when_: String = "future",
        @Query("mine") mine: Int = 0
    ): List<Appointment>

    @Headers("Cache-Control: no-store")
    @GET("clients/{id}/tickets")
    suspend fun getClientTickets(@Path("id") id: Int): List<TicketSummary>

    @Headers("Cache-Control: no-store")
    @GET("clients/{id}/assets")
    suspend fun getClientAssets(@Path("id") id: Int): List<AssetSummary>

    @Headers("Cache-Control: no-store")
    @GET("clients/{id}/locations")
    suspend fun getClientLocations(@Path("id") id: Int): List<ClientLocation>

    @Headers("Cache-Control: no-store")
    @GET("clients/{id}/credentials")
    suspend fun getClientCredentials(@Path("id") id: Int): List<CredentialSummary>

    @Headers("Cache-Control: no-store")
    @GET("clients/{id}/contracts")
    suspend fun getClientContracts(@Path("id") id: Int): List<ClientContract>

    @Headers("Cache-Control: no-store")
    @GET("clients/{id}/files")
    suspend fun getClientFiles(@Path("id") id: Int): List<ClientFile>


    @POST("notifications/{id}/read")
    suspend fun markRead(@Path("id") id: Int)

    @POST("notifications/read-all")
    suspend fun markAllRead()

    @Headers("Cache-Control: no-store")
    @GET("alerts")
    suspend fun getAlerts(
        @Query("status") status: String = "new",
        @Query("severity") severity: String? = null,
        @Query("source") source: String? = null,
        @Query("client_id") clientId: Int? = null
    ): AlertsResponse

    @POST("alerts")
    suspend fun actOnAlert(@Body body: AlertActionRequest)

    // ── Approvals, service requests, workflow tasks ──────────────────────────────
    // Responses are read as raw JSON and mapped by FeatureParsers, which tolerates nulls and unknown keys.
    // Personal or per-user data is requested with no-store so it is never written to the disk cache.

    @GET("approvals")
    @Headers("Cache-Control: no-store")
    suspend fun getApprovals(): JsonObject

    @POST("approvals")
    suspend fun decideApproval(@Body body: JsonObject): JsonObject

    @GET("service_catalog")
    suspend fun getServiceCatalog(): JsonObject

    @POST("service_catalog")
    suspend fun submitCatalogRequest(@Body body: JsonObject): JsonObject

    @GET("workflow_tasks")
    @Headers("Cache-Control: no-store")
    suspend fun getWorkflowTasks(@Query("scope") scope: String = "mine"): JsonObject

    @POST("workflow_tasks")
    suspend fun actOnWorkflowTask(@Body body: JsonObject): JsonObject
}

// Extension helpers
suspend fun ApiService.addReply(id: Int, reply: String, type: String = "reply", timeWorked: String? = null, onsite: Boolean = false, statusId: Int? = null) =
    addReply(id, AddReplyRequest(reply, type, timeWorked, if (onsite) 1 else 0, statusId))


// ── Appointments ─────────────────────────────────────────────────────────────
data class Appointment(
    val id: Int,
    @com.google.gson.annotations.SerializedName("ticket_id") val ticketId: Int,
    val number: Int, val subject: String,
    val schedule: String?, @com.google.gson.annotations.SerializedName("schedule_end") val scheduleEnd: String?,
    val onsite: Boolean, val notes: String?,
    val priority: String?, val status: String?,
    @com.google.gson.annotations.SerializedName("status_color") val statusColor: String?,
    val client: String?, @com.google.gson.annotations.SerializedName("assigned_to") val assignedTo: String?,
    // On-site contact + the client's primary location — may all be null (no contact/location
    // on file), which is why the "Drive"/"Call" appointment actions must be conditional.
    @com.google.gson.annotations.SerializedName("contact_name") val contactName: String? = null,
    @com.google.gson.annotations.SerializedName("contact_phone") val contactPhone: String? = null,
    val address: String? = null, val city: String? = null, val state: String? = null,
)

data class CreateAppointmentRequest(
    @com.google.gson.annotations.SerializedName("ticket_id") val ticketId: Int,
    @com.google.gson.annotations.SerializedName("schedule_start") val scheduleStart: String,
    @com.google.gson.annotations.SerializedName("schedule_end") val scheduleEnd: String? = null,
    val onsite: Boolean = false,
    val notes: String = ""
)
