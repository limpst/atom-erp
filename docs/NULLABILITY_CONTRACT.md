# 모듈 사이 API nullability 계약 (2026-12-03)

## 배경
- ERP 서버는 모듈 13개로 나뉜다. 모듈은 서로의 `api` 패키지만 부른다(Spring Modulith 규칙).
- Kotlin 전환 때 merge 에서 가장 많이 고친 것이 모듈 사이 nullability 차이였다(KOTLIN_MIGRATION 규칙 10).
  한 모듈이 `UUID?` 로 받던 인자를 다른 작업자가 `UUID` 로 바꾸면, 부르는 쪽이 컴파일되지 않거나 실행 중 NPE 가 난다.
- 그래서 `api` 패키지의 인자 · 필드가 null 을 받는지를 표로 적고, 시험으로 고정한다.

## 현황
- 표는 아래 "근거" 절의 생성 구간이다. 손으로 쓰지 않는다. 시험 `ApiNullabilityContractTest` 가 kotlin-reflect 로 뽑는다.
- 시험 위치: `apps/erp-server/src/test/kotlin/com/atomeng/erp/architecture/ApiNullabilityContractTest.kt`.
- 2026-12-03 기준: 모듈 13개 · 형 278개 · 멤버 542개. 인자 · 필드 947개 중 724개(76 %)가 null 허용이다.
  비율이 높은 이유는 규칙 10이다. Java 판에서 null 이 올 수 있던 자리를 Kotlin 전환 때 모두 nullable 로 두었다.
- 시험은 코드에서 뽑은 표와 이 문서의 표를 줄 단위로 비교한다. 한 줄이라도 다르면 실패한다.
- 다시 만들기: `tools/gen_nullability_contract.sh` (= `:apps:erp-server:test --tests '*ApiNullabilityContractTest*' -PupdateNullabilityContract`).

## 용어 정리
| 용어 | 쉬운 뜻 | 어떻게 읽나 |
|---|---|---|
| nullability | 값 자리에 null 이 올 수 있는지 | 형 뒤 `?` 가 있으면 null 허용, 없으면 null 금지 |
| `api` 패키지 | `com.atomeng.erp.<모듈>.api` — 다른 모듈이 부를 수 있는 공개 형 | 여기 형이 바뀌면 부르는 모듈이 영향을 받는다 |
| port | 다른 모듈이 부르는 interface (예: `FacQueryApi`) | 표의 `fun` 줄 |
| 이벤트 record | 모듈 사이에 오가는 `@JvmRecord data class` (예: `FacEvents.*`) | 표의 `constructor` 줄이 필드 목록이다 |
| kotlin-reflect | 실행 중에 Kotlin 형 정보(`?` 포함)를 읽는 라이브러리 | Java 리플렉션은 `?` 를 모른다. 그래서 이것을 쓴다 |

## 결론
- 아래 표가 계약이다. 표에 `?` 가 있는 자리는 null 이 올 수 있다. 받는 쪽은 null 을 처리해야 한다.
- 표에 `?` 가 없는 자리에 null 을 넘기면 Kotlin 이 호출 지점에서 막는다(NPE).
- nullability 를 바꾸는 merge 는 시험이 깨진다. 의도한 변경이면 이렇게 한다.
  1. 부르는 모듈을 모두 확인한다(`?` 를 없애면 부르는 쪽이 null 을 넘기지 않는지).
  2. `tools/gen_nullability_contract.sh` 로 표를 다시 만든다.
  3. 코드와 문서를 같은 commit 에 넣는다. 리뷰어는 문서 diff 로 계약 변경을 본다.

## 근거 — 생성 표
"종류" 는 `constructor`(이벤트 · record 필드) · `fun`(port 함수) · `val`/`var`(생성자 밖 속성)이다.
"반환 · 형" 은 함수의 반환 형 또는 속성의 형이다. 형 이름에서 패키지는 뺐다.

<!-- nullability-contract:begin (ApiNullabilityContractTest 가 만든다 · 손으로 고치지 않는다) -->
형 309개 · 멤버 588개 · 인자 · 필드 1068개 중 null 허용 788개
그중 common 공개 port · SPI: 라이브러리 5개 · 형 15개 · 멤버 28개

### aip

| 형 | 종류 | 멤버 | 인자 · 필드 (`?` = null 허용) | 반환 · 형 |
|---|---|---|---|---|
| `AipEvents.DatasetCommitted` | constructor | `<init>` | `datasetVersionId: UUID?`, `name: String?`, `tag: String?`, `counts: Int` | — |
| `AipEvents.DatasetCommitted` | fun | `aggregateId` | — | `UUID?` |
| `AipEvents.DatasetCommitted` | fun | `aggregateType` | — | `String` |
| `AipEvents.DatasetCommitted` | fun | `eventType` | — | `String` |
| `AipEvents.DatasetCommitted.Companion` | val | `TYPE` | — | `String` |
| `AipEvents.InferenceCompleted` | constructor | `<init>` | `jobId: UUID?`, `serviceCode: String?`, `resultRef: String?`, `suggestionIds: List<UUID>` | — |
| `AipEvents.InferenceCompleted` | fun | `aggregateId` | — | `UUID?` |
| `AipEvents.InferenceCompleted` | fun | `aggregateType` | — | `String` |
| `AipEvents.InferenceCompleted` | fun | `eventType` | — | `String` |
| `AipEvents.InferenceCompleted.Companion` | val | `TYPE` | — | `String` |
| `AipEvents.JobFailed` | constructor | `<init>` | `jobId: UUID?`, `serviceCode: String?`, `priority: Int`, `status: String?`, `reason: String?` | — |
| `AipEvents.JobFailed` | fun | `aggregateId` | — | `UUID?` |
| `AipEvents.JobFailed` | fun | `aggregateType` | — | `String` |
| `AipEvents.JobFailed` | fun | `eventType` | — | `String` |
| `AipEvents.JobFailed.Companion` | val | `TYPE` | — | `String` |
| `AipEvents.JobQueued` | constructor | `<init>` | `jobId: UUID?`, `serviceCode: String?`, `priority: Int` | — |
| `AipEvents.JobQueued` | fun | `aggregateId` | — | `UUID?` |
| `AipEvents.JobQueued` | fun | `aggregateType` | — | `String` |
| `AipEvents.JobQueued` | fun | `eventType` | — | `String` |
| `AipEvents.JobQueued.Companion` | val | `TYPE` | — | `String` |
| `AipEvents.JobStarted` | constructor | `<init>` | `jobId: UUID?`, `serviceCode: String?`, `priority: Int` | — |
| `AipEvents.JobStarted` | fun | `aggregateId` | — | `UUID?` |
| `AipEvents.JobStarted` | fun | `aggregateType` | — | `String` |
| `AipEvents.JobStarted` | fun | `eventType` | — | `String` |
| `AipEvents.JobStarted.Companion` | val | `TYPE` | — | `String` |
| `AipEvents.ModelPromoted` | constructor | `<init>` | `modelVersionId: UUID?`, `modelVersion: String?`, `alias: String?`, `trafficPct: Int` | — |
| `AipEvents.ModelPromoted` | fun | `aggregateId` | — | `UUID?` |
| `AipEvents.ModelPromoted` | fun | `aggregateType` | — | `String` |
| `AipEvents.ModelPromoted` | fun | `eventType` | — | `String` |
| `AipEvents.ModelPromoted.Companion` | val | `TYPE` | — | `String` |
| `AipEvents.SuggestionDecided` | constructor | `<init>` | `suggestionId: UUID?`, `decision: String?`, `reasonCode: String?` | — |
| `AipEvents.SuggestionDecided` | fun | `aggregateId` | — | `UUID?` |
| `AipEvents.SuggestionDecided` | fun | `aggregateType` | — | `String` |
| `AipEvents.SuggestionDecided` | fun | `eventType` | — | `String` |
| `AipEvents.SuggestionDecided.Companion` | val | `TYPE` | — | `String` |
| `AipJobApi` | fun | `enabled` | — | `Boolean` |
| `AipJobApi` | fun | `runSync` | `request: AipJobApi.SyncRequest` | `AipJobApi.SyncResult` |
| `AipJobApi.AipDisabledException` | constructor | `<init>` | `message: String` | — |
| `AipJobApi.AipTimeoutException` | constructor | `<init>` | `message: String?`, `cause: Throwable?` | — |
| `AipJobApi.AipUnavailableException` | constructor | `<init>` | `message: String?`, `cause: Throwable?` | — |
| `AipJobApi.SyncRequest` | constructor | `<init>` | `serviceCode: AipServiceCode?`, `requesterModule: String?`, `projectId: UUID?`, `idempotencyKey: String?`, `payload: JsonNode?`, `timeout: Duration?` | — |
| `AipJobApi.SyncResult` | constructor | `<init>` | `jobId: UUID?`, `status: String?`, `model: String?`, `modelVersion: String?`, `output: JsonNode?`, `latencyMs: Long`, `replayed: Boolean` | — |
| `AipServiceCode` | fun | `defaultPriority` | — | `Int` |
| `AipServiceCode` | fun | `supported` | — | `Boolean` |
| `AipServiceCode` | fun | `vramBudgetMb` | — | `Int` |
| `AipSubscriptionContracts.EqpFlightPlanCompleted` | constructor | `<init>` | `planId: UUID?`, `flightLogId: UUID?`, `projectId: UUID?`, `equipmentId: UUID?`, `pilotId: UUID?`, `siteName: String?`, `facilityName: String?`, `startedAt: Instant?`, `endedAt: Instant?`, `maxAltM: BigDecimal?`, `track: List<DoubleArray>?` | — |
| `AipSubscriptionContracts.EqpFlightPlanCompleted.Companion` | val | `TYPE` | — | `String` |

### core

| 형 | 종류 | 멤버 | 인자 · 필드 (`?` = null 허용) | 반환 · 형 |
|---|---|---|---|---|
| `AttachmentIngestApi` | fun | `checkChain` | `chainScope: UUID` | `AttachmentIngestApi.ChainCheck` |
| `AttachmentIngestApi` | fun | `ingest` | `cmd: AttachmentIngestApi.IngestCommand`, `content: Supplier<InputStream>` | `AttachmentIngestApi.Ingested` |
| `AttachmentIngestApi` | fun | `verifyObject` | `attachmentId: UUID` | `Optional<AttachmentIngestApi.ObjectCheck>` |
| `AttachmentIngestApi.ChainCheck` | constructor | `<init>` | `chainScope: UUID`, `valid: Boolean`, `length: Int`, `brokenAt: UUID?`, `reason: String?` | — |
| `AttachmentIngestApi.IngestCommand` | constructor | `<init>` | `fileName: String?`, `mimeType: String?`, `sizeBytes: Long`, `sha256: String?`, `capturedAt: Instant?`, `ownerModule: String?`, `ownerType: String?`, `ownerId: UUID?`, `chainScope: UUID?` | — |
| `AttachmentIngestApi.Ingested` | constructor | `<init>` | `attachmentId: UUID`, `bucket: String`, `objectKey: String`, `sha256: String`, `prevHash: String?`, `chainHash: String`, `chainScope: UUID` | — |
| `AttachmentIngestApi.ObjectCheck` | constructor | `<init>` | `attachmentId: UUID`, `recordedSha256: String`, `actualSha256: String?`, `match: Boolean` | — |
| `AttachmentOwnerResolver` | fun | `mayAttach` | `employeeId: UUID`, `ownerType: String?`, `ownerId: UUID?`, `chainScope: UUID?` | `Boolean` |
| `AttachmentOwnerResolver` | fun | `ownerModule` | — | `String` |
| `AttachmentOwnerResolver` | fun | `projectOf` | `ownerType: String?`, `ownerId: UUID?`, `chainScope: UUID?` | `Optional<UUID>` |
| `AttachmentReadApi` | fun | `find` | `attachmentId: UUID` | `Optional<AttachmentReadApi.AttachmentInfo>` |
| `AttachmentReadApi` | fun | `readOriginal` | `attachmentId: UUID`, `maxBytes: Long` | `ByteArray` |
| `AttachmentReadApi.AttachmentInfo` | constructor | `<init>` | `id: UUID`, `projectId: UUID?`, `ownerModule: String`, `ownerType: String`, `ownerId: UUID`, `chainScope: UUID`, `sha256: String`, `mimeType: String`, `sizeBytes: Long`, `createdBy: UUID` | — |
| `AttachmentStoredEvent` | constructor | `<init>` | `attachmentId: UUID`, `bucket: String`, `objectKey: String`, `mimeType: String?`, `chainScope: UUID`, `sha256: String` | — |
| `AttachmentStoredEvent` | fun | `aggregateId` | — | `UUID` |
| `AttachmentStoredEvent` | fun | `aggregateType` | — | `String` |
| `AttachmentStoredEvent` | fun | `eventType` | — | `String` |
| `AttachmentStoredEvent.Companion` | val | `TYPE` | — | `String` |
| `EmployeeDirectoryApi` | fun | `ensureEmployee` | `e: EmployeeDirectoryApi.EmployeeRecord` | `Boolean` |
| `EmployeeDirectoryApi` | fun | `isActiveEmployee` | `id: UUID?` | `Boolean` |
| `EmployeeDirectoryApi.EmployeeRecord` | constructor | `<init>` | `id: UUID?`, `empNo: String?`, `name: String?`, `hireDate: LocalDate?` | — |
| `ProjectCommandApi` | fun | `createFromContract` | `cmd: ProjectCommandApi.CreateFromContract` | `ProjectCommandApi.CreatedProject` |
| `ProjectCommandApi.CreateFromContract` | constructor | `<init>` | `contractId: UUID?`, `name: String?`, `serviceType: String?`, `clientId: UUID?`, `startDate: LocalDate?`, `endDate: LocalDate?`, `amountKrw: BigDecimal?`, `currency: String?`, `numberingYear: Int` | — |
| `ProjectCommandApi.CreatedProject` | constructor | `<init>` | `projectId: UUID`, `projectNo: String?` | — |
| `ProjectCreatedEvent` | constructor | `<init>` | `projectId: UUID`, `projectNo: String?`, `serviceType: String?`, `clientId: UUID?` | — |
| `ProjectCreatedEvent` | fun | `aggregateId` | — | `UUID` |
| `ProjectCreatedEvent` | fun | `aggregateType` | — | `String` |
| `ProjectCreatedEvent` | fun | `eventType` | — | `String` |
| `ProjectCreatedEvent.Companion` | val | `TYPE` | — | `String` |
| `ProjectRoleQuery` | fun | `hasRole` | `employeeId: UUID?`, `projectId: UUID?`, `roleInProject: String?`, `asOf: LocalDate?` | `Boolean` |
| `ProjectRoleQuery` | fun | `projectsWithRole` | `employeeId: UUID?`, `roleInProject: String?`, `asOf: LocalDate?` | `Set<UUID>` |
| `ProjectRoleQuery.Companion` | val | `RESP` | — | `String` |

### cst

| 형 | 종류 | 멤버 | 인자 · 필드 (`?` = null 허용) | 반환 · 형 |
|---|---|---|---|---|
| `CstEvents.InvoiceIssued` | constructor | `<init>` | `invoiceId: UUID?`, `invoiceNo: String?`, `projectId: UUID?`, `clientId: UUID?`, `issueDate: LocalDate?`, `supplyKrw: BigDecimal?`, `vatKrw: BigDecimal?`, `totalKrw: BigDecimal?` | — |
| `CstEvents.InvoiceIssued` | fun | `aggregateId` | — | `UUID?` |
| `CstEvents.InvoiceIssued` | fun | `aggregateType` | — | `String` |
| `CstEvents.InvoiceIssued` | fun | `eventType` | — | `String` |
| `CstEvents.InvoiceIssued.Companion` | val | `TYPE` | — | `String` |
| `CstEvents.InvoiceReopened` | constructor | `<init>` | `invoiceId: UUID?`, `invoiceNo: String?`, `openKrw: BigDecimal?`, `allocationId: UUID?` | — |
| `CstEvents.InvoiceReopened` | fun | `aggregateId` | — | `UUID?` |
| `CstEvents.InvoiceReopened` | fun | `aggregateType` | — | `String` |
| `CstEvents.InvoiceReopened` | fun | `eventType` | — | `String` |
| `CstEvents.InvoiceReopened.Companion` | val | `TYPE` | — | `String` |
| `CstEvents.InvoiceSettled` | constructor | `<init>` | `invoiceId: UUID?`, `invoiceNo: String?`, `projectId: UUID?`, `clientId: UUID?`, `totalKrw: BigDecimal?`, `settledOn: LocalDate?`, `allocationId: UUID?` | — |
| `CstEvents.InvoiceSettled` | fun | `aggregateId` | — | `UUID?` |
| `CstEvents.InvoiceSettled` | fun | `aggregateType` | — | `String` |
| `CstEvents.InvoiceSettled` | fun | `eventType` | — | `String` |
| `CstEvents.InvoiceSettled.Companion` | val | `TYPE` | — | `String` |
| `CstEvents.InvoiceVoided` | constructor | `<init>` | `invoiceId: UUID?`, `invoiceNo: String?`, `reason: String?` | — |
| `CstEvents.InvoiceVoided` | fun | `aggregateId` | — | `UUID?` |
| `CstEvents.InvoiceVoided` | fun | `aggregateType` | — | `String` |
| `CstEvents.InvoiceVoided` | fun | `eventType` | — | `String` |
| `CstEvents.InvoiceVoided.Companion` | val | `TYPE` | — | `String` |
| `CstEvents.LedgerCorrected` | constructor | `<init>` | `projectId: UUID?`, `timesheetKey: UUID?`, `newRevision: Int`, `periodYm: String?`, `reversalEntryId: UUID?`, `repostEntryId: UUID?` | — |
| `CstEvents.LedgerCorrected` | fun | `aggregateId` | — | `UUID?` |
| `CstEvents.LedgerCorrected` | fun | `aggregateType` | — | `String` |
| `CstEvents.LedgerCorrected` | fun | `eventType` | — | `String` |
| `CstEvents.LedgerCorrected.Companion` | val | `TYPE` | — | `String` |
| `CstEvents.PeriodClosed` | constructor | `<init>` | `periodYm: String?` | — |
| `CstEvents.PeriodClosed` | fun | `aggregateId` | — | `UUID` |
| `CstEvents.PeriodClosed` | fun | `aggregateType` | — | `String` |
| `CstEvents.PeriodClosed` | fun | `eventType` | — | `String` |
| `CstEvents.PeriodClosed.Companion` | val | `TYPE` | — | `String` |
| `CstEvents.ReceiptAllocated` | constructor | `<init>` | `allocationId: UUID?`, `invoiceId: UUID?`, `receiptId: UUID?`, `amountKrw: BigDecimal?`, `reversalOf: UUID?`, `confirmedBy: UUID?` | — |
| `CstEvents.ReceiptAllocated` | fun | `aggregateId` | — | `UUID?` |
| `CstEvents.ReceiptAllocated` | fun | `aggregateType` | — | `String` |
| `CstEvents.ReceiptAllocated` | fun | `eventType` | — | `String` |
| `CstEvents.ReceiptAllocated.Companion` | val | `TYPE` | — | `String` |
| `CstEvents.VoucherSynced` | constructor | `<init>` | `expenseReportId: UUID?`, `lineIds: List<UUID>?`, `douzoneDocNo: String?`, `periodYm: String?`, `status: String?`, `kind: String?` | — |
| `CstEvents.VoucherSynced` | fun | `aggregateId` | — | `UUID?` |
| `CstEvents.VoucherSynced` | fun | `aggregateType` | — | `String` |
| `CstEvents.VoucherSynced` | fun | `eventType` | — | `String` |
| `CstEvents.VoucherSynced.Companion` | val | `TYPE` | — | `String` |
| `CstSubscriptionContracts.EqpEquipmentReturned` | constructor | `<init>` | `rentalId: UUID?`, `equipmentId: UUID?`, `equipmentCode: String?`, `projectId: UUID?`, `days: Int`, `returnedOn: LocalDate?` | — |
| `CstSubscriptionContracts.EqpEquipmentReturned.Companion` | val | `TYPE` | — | `String` |
| `CstSubscriptionContracts.FcdExpensePosted` | constructor | `<init>` | `expenseReportId: UUID?`, `lineId: UUID?`, `projectId: UUID?`, `wbsCode: String?`, `costElement: String?`, `amountKrw: BigDecimal?`, `vatKrw: BigDecimal?`, `txnDate: LocalDate?`, `cardTxnKey: String?`, `employeeId: UUID?` | — |
| `CstSubscriptionContracts.FcdExpensePosted.Companion` | val | `TYPE` | — | `String` |
| `CstSubscriptionContracts.FcdExpenseReversed` | constructor | `<init>` | `expenseReportId: UUID?`, `lineId: UUID?`, `reason: String?`, `reversedOn: LocalDate?` | — |
| `CstSubscriptionContracts.FcdExpenseReversed.Companion` | val | `TYPE` | — | `String` |
| `CstSubscriptionContracts.FldSurveyCompleted` | constructor | `<init>` | `roundId: UUID?`, `projectId: UUID?`, `buildingId: UUID?`, `roundNo: Int`, `surveyType: String?`, `zoneCount: Int`, `defectCount: Int`, `lastSeq: Long`, `completedOn: LocalDate?` | — |
| `CstSubscriptionContracts.FldSurveyCompleted.Companion` | val | `TYPE` | — | `String` |
| `CstSubscriptionContracts.SalContractSigned` | constructor | `<init>` | `contractId: UUID?`, `projectId: UUID?`, `projectNo: String?`, `clientId: UUID?`, `facilityIds: List<UUID>?`, `estimateId: UUID?`, `amount: BigDecimal?`, `currency: String?`, `jointShare: BigDecimal?`, `signedDate: LocalDate?`, `startDate: LocalDate?`, `endDate: LocalDate?`, `estimateLines: List<CstSubscriptionContracts.SalContractSigned.EstimateLine>?` | — |
| `CstSubscriptionContracts.SalContractSigned.Companion` | val | `TYPE` | — | `String` |
| `CstSubscriptionContracts.SalContractSigned.EstimateLine` | constructor | `<init>` | `lineType: String?`, `workItem: String?`, `grade: String?`, `manDays: BigDecimal?`, `unitPrice: BigDecimal?`, `quantity: BigDecimal?`, `amount: BigDecimal?` | — |

### dem

| 형 | 종류 | 멤버 | 인자 · 필드 (`?` = null 허용) | 반환 · 형 |
|---|---|---|---|---|
| `DemEvents.CommentClosed` | constructor | `<init>` | `commentId: UUID?`, `revisionId: UUID?`, `previousStatus: String?` | — |
| `DemEvents.CommentClosed` | fun | `aggregateId` | — | `UUID?` |
| `DemEvents.CommentClosed` | fun | `aggregateType` | — | `String` |
| `DemEvents.CommentClosed` | fun | `eventType` | — | `String` |
| `DemEvents.CommentClosed.Companion` | val | `TYPE` | — | `String` |
| `DemEvents.CorrectiveOrderIssued` | constructor | `<init>` | `orderId: UUID?`, `orderNo: String?`, `workPackageId: UUID?`, `severity: String?`, `dueAt: Instant?`, `stopWorkRequested: Boolean` | — |
| `DemEvents.CorrectiveOrderIssued` | fun | `aggregateId` | — | `UUID?` |
| `DemEvents.CorrectiveOrderIssued` | fun | `aggregateType` | — | `String` |
| `DemEvents.CorrectiveOrderIssued` | fun | `eventType` | — | `String` |
| `DemEvents.CorrectiveOrderIssued.Companion` | val | `TYPE` | — | `String` |
| `DemEvents.DailyLogLocked` | constructor | `<init>` | `logId: UUID?`, `workPackageId: UUID?`, `date: LocalDate?`, `contentSha256: String?`, `wasSubmitted: Boolean` | — |
| `DemEvents.DailyLogLocked` | fun | `aggregateId` | — | `UUID?` |
| `DemEvents.DailyLogLocked` | fun | `aggregateType` | — | `String` |
| `DemEvents.DailyLogLocked` | fun | `eventType` | — | `String` |
| `DemEvents.DailyLogLocked.Companion` | val | `TYPE` | — | `String` |
| `DemEvents.DailyLogSubmitted` | constructor | `<init>` | `logId: UUID?`, `workPackageId: UUID?`, `date: LocalDate?`, `failCount: Int`, `lateSync: Boolean` | — |
| `DemEvents.DailyLogSubmitted` | fun | `aggregateId` | — | `UUID?` |
| `DemEvents.DailyLogSubmitted` | fun | `aggregateType` | — | `String` |
| `DemEvents.DailyLogSubmitted` | fun | `eventType` | — | `String` |
| `DemEvents.DailyLogSubmitted.Companion` | val | `TYPE` | — | `String` |
| `DemEvents.DemolitionCompleted` | constructor | `<init>` | `projectId: UUID?`, `workPackageId: UUID?`, `buildingId: UUID?`, `completedOn: LocalDate?`, `submissionId: UUID?` | — |
| `DemEvents.DemolitionCompleted` | fun | `aggregateId` | — | `UUID?` |
| `DemEvents.DemolitionCompleted` | fun | `aggregateType` | — | `String` |
| `DemEvents.DemolitionCompleted` | fun | `eventType` | — | `String` |
| `DemEvents.DemolitionCompleted.Companion` | val | `TYPE` | — | `String` |
| `DemEvents.EvidencePhotoRegistered` | constructor | `<init>` | `photoId: UUID?`, `attachmentId: UUID?`, `sha256: String?`, `workPackageId: UUID?`, `checklistResultId: UUID?` | — |
| `DemEvents.EvidencePhotoRegistered` | fun | `aggregateId` | — | `UUID?` |
| `DemEvents.EvidencePhotoRegistered` | fun | `aggregateType` | — | `String` |
| `DemEvents.EvidencePhotoRegistered` | fun | `eventType` | — | `String` |
| `DemEvents.EvidencePhotoRegistered.Companion` | val | `TYPE` | — | `String` |
| `DemEvents.IssuedRevision` | constructor | `<init>` | `revisionId: UUID?`, `docNo: String?`, `revCode: String?`, `issuedRev: String?` | — |
| `DemEvents.ProjectClosed` | constructor | `<init>` | `projectId: UUID?`, `buildingId: UUID?`, `closedOn: LocalDate?` | — |
| `DemEvents.ProjectClosed` | fun | `aggregateId` | — | `UUID?` |
| `DemEvents.ProjectClosed` | fun | `aggregateType` | — | `String` |
| `DemEvents.ProjectClosed` | fun | `eventType` | — | `String` |
| `DemEvents.ProjectClosed.Companion` | val | `TYPE` | — | `String` |
| `DemEvents.RevisionIssued` | constructor | `<init>` | `transmittalId: UUID?`, `transmittalNo: String?`, `workPackageId: UUID?`, `purpose: String?`, `revisions: List<DemEvents.IssuedRevision>?` | — |
| `DemEvents.RevisionIssued` | fun | `aggregateId` | — | `UUID?` |
| `DemEvents.RevisionIssued` | fun | `aggregateType` | — | `String` |
| `DemEvents.RevisionIssued` | fun | `eventType` | — | `String` |
| `DemEvents.RevisionIssued.Companion` | val | `TYPE` | — | `String` |
| `DemEvents.SupervisorAssigned` | constructor | `<init>` | `assignmentId: UUID?`, `workPackageId: UUID?`, `projectId: UUID?`, `employeeId: UUID?`, `role: String?`, `validFrom: LocalDate?`, `validTo: LocalDate?` | — |
| `DemEvents.SupervisorAssigned` | fun | `aggregateId` | — | `UUID?` |
| `DemEvents.SupervisorAssigned` | fun | `aggregateType` | — | `String` |
| `DemEvents.SupervisorAssigned` | fun | `eventType` | — | `String` |
| `DemEvents.SupervisorAssigned.Companion` | val | `TYPE` | — | `String` |
| `DemEvents.SupervisorGapDetected` | constructor | `<init>` | `workPackageId: UUID?`, `projectId: UUID?`, `employeeId: UUID?`, `kind: String?`, `effectiveOn: LocalDate?` | — |
| `DemEvents.SupervisorGapDetected` | fun | `aggregateId` | — | `UUID?` |
| `DemEvents.SupervisorGapDetected` | fun | `aggregateType` | — | `String` |
| `DemEvents.SupervisorGapDetected` | fun | `eventType` | — | `String` |
| `DemEvents.SupervisorGapDetected.Companion` | val | `TYPE` | — | `String` |
| `DemEvents.SupervisorReleased` | constructor | `<init>` | `assignmentId: UUID?`, `workPackageId: UUID?`, `employeeId: UUID?`, `releasedOn: LocalDate?`, `reason: String?` | — |
| `DemEvents.SupervisorReleased` | fun | `aggregateId` | — | `UUID?` |
| `DemEvents.SupervisorReleased` | fun | `aggregateType` | — | `String` |
| `DemEvents.SupervisorReleased` | fun | `eventType` | — | `String` |
| `DemEvents.SupervisorReleased.Companion` | val | `TYPE` | — | `String` |
| `DemEvents.WorkPackageCreated` | constructor | `<init>` | `workPackageId: UUID?`, `projectId: UUID?`, `packageType: String?`, `facilityId: UUID?` | — |
| `DemEvents.WorkPackageCreated` | fun | `aggregateId` | — | `UUID?` |
| `DemEvents.WorkPackageCreated` | fun | `aggregateType` | — | `String` |
| `DemEvents.WorkPackageCreated` | fun | `eventType` | — | `String` |
| `DemEvents.WorkPackageCreated.Companion` | val | `TYPE` | — | `String` |

### eqp

| 형 | 종류 | 멤버 | 인자 · 필드 (`?` = null 허용) | 반환 · 형 |
|---|---|---|---|---|
| `CalibrationValidityPort` | fun | `validate` | `equipmentId: UUID?`, `on: LocalDate?`, `projectId: UUID?` | `CalibrationValidityPort.ValidityResult` |
| `CalibrationValidityPort.ValidityResult` | constructor | `<init>` | `valid: Boolean`, `basis: String?`, `reason: String?`, `calibrationId: UUID?`, `overrideId: UUID?`, `certNo: String?`, `calibratedOn: LocalDate?`, `validUntil: LocalDate?`, `detail: String?` | — |
| `CalibrationValidityPort.ValidityResult.Companion` | fun | `invalid` | `reason: String?`, `detail: String?` | `CalibrationValidityPort.ValidityResult` |
| `CalibrationValidityPort.ValidityResult.Companion` | fun | `notRequired` | — | `CalibrationValidityPort.ValidityResult` |
| `EqpEvents.CalibrationDueSoon` | constructor | `<init>` | `equipmentId: UUID?`, `equipmentCode: String?`, `nextDueOn: LocalDate?`, `daysLeft: Int`, `thresholdDays: Int` | — |
| `EqpEvents.CalibrationDueSoon` | fun | `aggregateId` | — | `UUID?` |
| `EqpEvents.CalibrationDueSoon` | fun | `aggregateType` | — | `String` |
| `EqpEvents.CalibrationDueSoon` | fun | `eventType` | — | `String` |
| `EqpEvents.CalibrationDueSoon.Companion` | val | `TYPE` | — | `String` |
| `EqpEvents.CalibrationExpired` | constructor | `<init>` | `equipmentId: UUID?`, `equipmentCode: String?`, `expiredOn: LocalDate?`, `activeCheckoutIds: List<UUID>?`, `activeReservationIds: List<UUID>?` | — |
| `EqpEvents.CalibrationExpired` | fun | `aggregateId` | — | `UUID?` |
| `EqpEvents.CalibrationExpired` | fun | `aggregateType` | — | `String` |
| `EqpEvents.CalibrationExpired` | fun | `eventType` | — | `String` |
| `EqpEvents.CalibrationExpired.Companion` | val | `TYPE` | — | `String` |
| `EqpEvents.CalibrationRecorded` | constructor | `<init>` | `equipmentId: UUID?`, `calibrationId: UUID?`, `result: String?`, `calibratedOn: LocalDate?`, `nextDueOn: LocalDate?`, `nextDueEstimated: Boolean` | — |
| `EqpEvents.CalibrationRecorded` | fun | `aggregateId` | — | `UUID?` |
| `EqpEvents.CalibrationRecorded` | fun | `aggregateType` | — | `String` |
| `EqpEvents.CalibrationRecorded` | fun | `eventType` | — | `String` |
| `EqpEvents.CalibrationRecorded.Companion` | val | `TYPE` | — | `String` |
| `EqpEvents.CheckoutConflicted` | constructor | `<init>` | `checkoutId: UUID?`, `equipmentId: UUID?`, `projectId: UUID?`, `activeCheckoutId: UUID?` | — |
| `EqpEvents.CheckoutConflicted` | fun | `aggregateId` | — | `UUID?` |
| `EqpEvents.CheckoutConflicted` | fun | `aggregateType` | — | `String` |
| `EqpEvents.CheckoutConflicted` | fun | `eventType` | — | `String` |
| `EqpEvents.CheckoutConflicted.Companion` | val | `TYPE` | — | `String` |
| `EqpEvents.EquipmentCheckedOut` | constructor | `<init>` | `checkoutId: UUID?`, `equipmentId: UUID?`, `projectId: UUID?`, `engineerId: UUID?`, `outAt: Instant?` | — |
| `EqpEvents.EquipmentCheckedOut` | fun | `aggregateId` | — | `UUID?` |
| `EqpEvents.EquipmentCheckedOut` | fun | `aggregateType` | — | `String` |
| `EqpEvents.EquipmentCheckedOut` | fun | `eventType` | — | `String` |
| `EqpEvents.EquipmentCheckedOut.Companion` | val | `TYPE` | — | `String` |
| `EqpEvents.EquipmentRegistered` | constructor | `<init>` | `equipmentId: UUID?`, `code: String?`, `typeCode: String?`, `acquisitionCost: BigDecimal?` | — |
| `EqpEvents.EquipmentRegistered` | fun | `aggregateId` | — | `UUID?` |
| `EqpEvents.EquipmentRegistered` | fun | `aggregateType` | — | `String` |
| `EqpEvents.EquipmentRegistered` | fun | `eventType` | — | `String` |
| `EqpEvents.EquipmentRegistered.Companion` | val | `TYPE` | — | `String` |
| `EqpEvents.EquipmentReturned` | constructor | `<init>` | `rentalId: UUID?`, `equipmentId: UUID?`, `equipmentCode: String?`, `projectId: UUID?`, `days: Int`, `returnedOn: LocalDate?` | — |
| `EqpEvents.EquipmentReturned` | fun | `aggregateId` | — | `UUID?` |
| `EqpEvents.EquipmentReturned` | fun | `aggregateType` | — | `String` |
| `EqpEvents.EquipmentReturned` | fun | `eventType` | — | `String` |
| `EqpEvents.EquipmentReturned.Companion` | val | `TYPE` | — | `String` |
| `EqpEvents.FaultReported` | constructor | `<init>` | `faultId: UUID?`, `equipmentId: UUID?`, `checkoutId: UUID?` | — |
| `EqpEvents.FaultReported` | fun | `aggregateId` | — | `UUID?` |
| `EqpEvents.FaultReported` | fun | `aggregateType` | — | `String` |
| `EqpEvents.FaultReported` | fun | `eventType` | — | `String` |
| `EqpEvents.FaultReported.Companion` | val | `TYPE` | — | `String` |
| `EqpEvents.FlightLogged` | constructor | `<init>` | `flightLogId: UUID?`, `equipmentId: UUID?`, `projectId: UUID?`, `pilotId: UUID?`, `outOfArea: Boolean`, `outsideApprovalPeriod: Boolean` | — |
| `EqpEvents.FlightLogged` | fun | `aggregateId` | — | `UUID?` |
| `EqpEvents.FlightLogged` | fun | `aggregateType` | — | `String` |
| `EqpEvents.FlightLogged` | fun | `eventType` | — | `String` |
| `EqpEvents.FlightLogged.Companion` | val | `TYPE` | — | `String` |
| `FlightPlanEvents.FlightPlanCompleted` | constructor | `<init>` | `planId: UUID?`, `flightLogId: UUID?`, `projectId: UUID?`, `equipmentId: UUID?`, `pilotId: UUID?`, `siteName: String?`, `facilityName: String?`, `startedAt: Instant?`, `endedAt: Instant?`, `maxAltM: BigDecimal?`, `track: List<DoubleArray>?` | — |
| `FlightPlanEvents.FlightPlanCompleted` | fun | `aggregateId` | — | `UUID?` |
| `FlightPlanEvents.FlightPlanCompleted` | fun | `aggregateType` | — | `String` |
| `FlightPlanEvents.FlightPlanCompleted` | fun | `eventType` | — | `String` |
| `FlightPlanEvents.FlightPlanCompleted.Companion` | val | `TYPE` | — | `String` |
| `MeasurementTracePort` | fun | `recordTrace` | `cmd: MeasurementTracePort.TraceCommand` | `MeasurementTracePort.Trace` |
| `MeasurementTracePort.Trace` | constructor | `<init>` | `traceId: UUID?`, `basis: String?`, `calibrationId: UUID?`, `overrideId: UUID?`, `certNo: String?`, `validUntil: LocalDate?`, `replayed: Boolean` | — |
| `MeasurementTracePort.TraceCommand` | constructor | `<init>` | `equipmentId: UUID?`, `projectId: UUID?`, `measuredOn: LocalDate?`, `sourceModule: String?`, `sourceType: String?`, `sourceId: UUID?`, `item: String?`, `value: BigDecimal?`, `unit: String?` | — |
| `MeasurementTracePort.TraceRejectedException` | constructor | `<init>` | `reason: String?`, `message: String?` | — |
| `MeasurementTracePort.TraceRejectedException` | fun | `reason` | — | `String?` |

### fac

| 형 | 종류 | 멤버 | 인자 · 필드 (`?` = null 허용) | 반환 · 형 |
|---|---|---|---|---|
| `DemolitionCompletedContract` | constructor | `<init>` | `projectId: UUID?`, `workPackageId: UUID?`, `buildingId: UUID?`, `completedOn: LocalDate?`, `submissionId: UUID?` | — |
| `DemolitionCompletedContract.Companion` | val | `TYPE` | — | `String` |
| `DrawingVersionPublished` | constructor | `<init>` | `drawingId: UUID`, `buildingId: UUID`, `versionId: UUID`, `versionNo: Int`, `sha256: String`, `widthPx: Int`, `heightPx: Int`, `mimeType: String` | — |
| `DrawingVersionPublished` | fun | `aggregateId` | — | `UUID` |
| `DrawingVersionPublished` | fun | `aggregateType` | — | `String` |
| `DrawingVersionPublished` | fun | `eventType` | — | `String` |
| `DrawingVersionPublished.Companion` | val | `TYPE` | — | `String` |
| `FacDrawingQuery` | fun | `sheet` | `sheetId: UUID?` | `Optional<FacDrawingQuery.DrawingSheet>` |
| `FacDrawingQuery.DrawingSheet` | constructor | `<init>` | `sheetId: UUID`, `buildingId: UUID`, `floorNodeId: UUID?`, `drawingKind: String`, `title: String`, `versionId: UUID?`, `versionNo: Int?`, `widthPx: Int?`, `heightPx: Int?`, `mimeType: String?`, `sha256: String?`, `sizeBytes: Long?`, `tiled: Boolean` | — |
| `FacDueOutlookApi` | fun | `dueOutlookOf` | `buildingId: UUID?` | `List<FacDueOutlookApi.DueOutlook>` |
| `FacDueOutlookApi` | fun | `duesBetween` | `from: LocalDate?`, `to: LocalDate?` | `List<FacDueOutlookApi.DueOutlook>` |
| `FacDueOutlookApi.DueOutlook` | constructor | `<init>` | `dueId: UUID?`, `buildingId: UUID?`, `buildingName: String?`, `dongName: String?`, `roadAddress: String?`, `ownerClientId: UUID?`, `inspectionType: String?`, `dueDate: LocalDate?`, `dueStatus: String?`, `baseDate: LocalDate?`, `basisFrom: String?`, `dueBasis: String?`, `lawCode: String?`, `facilityClass: String?`, `ruleCode: String?`, `cycleMonths: Int?`, `legalReference: String?`, `latestGrade: String?`, `gradePerformedOn: LocalDate?`, `lastPerformedOn: LocalDate?`, `lastPerformedType: String?`, `atomPerformedCount: Int`, `lastAtomPerformedOn: LocalDate?`, `ruleVerified: Boolean`, `ruleSourceUrl: String?` | — |
| `FacEvents.BuildingDemolished` | constructor | `<init>` | `buildingId: UUID?`, `previousStatus: String?`, `demolishedOn: LocalDate?`, `projectId: UUID?`, `cancelledDues: Int` | — |
| `FacEvents.BuildingDemolished` | fun | `aggregateId` | — | `UUID?` |
| `FacEvents.BuildingDemolished` | fun | `aggregateType` | — | `String` |
| `FacEvents.BuildingDemolished` | fun | `eventType` | — | `String` |
| `FacEvents.BuildingDemolished.Companion` | val | `TYPE` | — | `String` |
| `FacEvents.BuildingMerged` | constructor | `<init>` | `sourceId: UUID?`, `targetId: UUID?`, `movedNodes: Int`, `copiedGrades: Int` | — |
| `FacEvents.BuildingMerged` | fun | `aggregateId` | — | `UUID?` |
| `FacEvents.BuildingMerged` | fun | `aggregateType` | — | `String` |
| `FacEvents.BuildingMerged` | fun | `eventType` | — | `String` |
| `FacEvents.BuildingMerged.Companion` | val | `TYPE` | — | `String` |
| `FacEvents.BuildingRegistered` | constructor | `<init>` | `buildingId: UUID?`, `siteId: UUID?`, `pnu: String?`, `name: String?`, `ownerClientId: UUID?` | — |
| `FacEvents.BuildingRegistered` | fun | `aggregateId` | — | `UUID?` |
| `FacEvents.BuildingRegistered` | fun | `aggregateType` | — | `String` |
| `FacEvents.BuildingRegistered` | fun | `eventType` | — | `String` |
| `FacEvents.BuildingRegistered.Companion` | val | `TYPE` | — | `String` |
| `FacEvents.GradeCriticalDetected` | constructor | `<init>` | `buildingId: UUID?`, `grade: String?` | — |
| `FacEvents.GradeCriticalDetected` | fun | `aggregateId` | — | `UUID?` |
| `FacEvents.GradeCriticalDetected` | fun | `aggregateType` | — | `String` |
| `FacEvents.GradeCriticalDetected` | fun | `eventType` | — | `String` |
| `FacEvents.GradeCriticalDetected.Companion` | val | `TYPE` | — | `String` |
| `FacEvents.GradeRecorded` | constructor | `<init>` | `buildingId: UUID?`, `grade: String?`, `previousGrade: String?`, `inspectionType: String?`, `performedOn: LocalDate?`, `reportId: UUID?` | — |
| `FacEvents.GradeRecorded` | fun | `aggregateId` | — | `UUID?` |
| `FacEvents.GradeRecorded` | fun | `aggregateType` | — | `String` |
| `FacEvents.GradeRecorded` | fun | `eventType` | — | `String` |
| `FacEvents.GradeRecorded.Companion` | val | `TYPE` | — | `String` |
| `FacEvents.InspectionDueApproaching` | constructor | `<init>` | `buildingId: UUID?`, `inspectionType: String?`, `dueDate: LocalDate?`, `threshold: Int`, `idempotencyKey: String?` | — |
| `FacEvents.InspectionDueApproaching` | fun | `aggregateId` | — | `UUID?` |
| `FacEvents.InspectionDueApproaching` | fun | `aggregateType` | — | `String` |
| `FacEvents.InspectionDueApproaching` | fun | `eventType` | — | `String` |
| `FacEvents.InspectionDueApproaching.Companion` | val | `TYPE` | — | `String` |
| `FacEvents.InspectionOverdue` | constructor | `<init>` | `buildingId: UUID?`, `inspectionType: String?`, `dueDate: LocalDate?` | — |
| `FacEvents.InspectionOverdue` | fun | `aggregateId` | — | `UUID?` |
| `FacEvents.InspectionOverdue` | fun | `aggregateType` | — | `String` |
| `FacEvents.InspectionOverdue` | fun | `eventType` | — | `String` |
| `FacEvents.InspectionOverdue.Companion` | val | `TYPE` | — | `String` |
| `FacQueryApi` | fun | `building` | `buildingId: UUID?` | `Optional<FacQueryApi.BuildingSummary>` |
| `FacQueryApi` | fun | `buildingsOwnedBy` | `clientId: UUID?` | `List<FacQueryApi.BuildingSummary>` |
| `FacQueryApi` | fun | `gradeHistory` | `buildingId: UUID?` | `List<FacQueryApi.GradeEntry>` |
| `FacQueryApi` | fun | `locationNode` | `nodeId: UUID?` | `Optional<FacQueryApi.LocationNode>` |
| `FacQueryApi` | fun | `openDues` | `buildingId: UUID?` | `List<FacQueryApi.InspectionDue>` |
| `FacQueryApi.BuildingSummary` | constructor | `<init>` | `buildingId: UUID?`, `ownerClientId: UUID?`, `name: String?`, `dongName: String?`, `roadAddress: String?`, `structureNm: String?`, `grossFloorArea: BigDecimal?`, `floorsAbove: Int?`, `floorsBelow: Int?`, `approvalDate: LocalDate?`, `status: String?`, `mergedIntoId: UUID?`, `currentGrade: String?`, `gradePerformedOn: LocalDate?` | — |
| `FacQueryApi.GradeEntry` | constructor | `<init>` | `grade: String?`, `inspectionType: String?`, `performedOn: LocalDate?`, `reportId: UUID?`, `correction: Boolean` | — |
| `FacQueryApi.InspectionDue` | constructor | `<init>` | `buildingId: UUID?`, `inspectionType: String?`, `dueDate: LocalDate?`, `status: String?` | — |
| `FacQueryApi.LocationNode` | constructor | `<init>` | `nodeId: UUID?`, `buildingId: UUID?`, `parentId: UUID?`, `nodeType: String?`, `memberType: String?`, `code: String?`, `name: String?`, `floorLevel: Int?`, `floorCode: String?`, `deleted: Boolean`, `replacedById: UUID?` | — |
| `ReportPublishedContract` | constructor | `<init>` | `reportId: UUID?`, `revisionId: UUID?`, `revNo: Int`, `projectId: UUID?`, `reportType: String?`, `buildingIds: List<UUID>?`, `grade: String?`, `inspectionType: String?`, `performedOn: LocalDate?`, `approvedBy: UUID?`, `pdfSha256: String?` | — |
| `ReportPublishedContract.Companion` | val | `TYPE` | — | `String` |

### fcd

| 형 | 종류 | 멤버 | 인자 · 필드 (`?` = null 허용) | 반환 · 형 |
|---|---|---|---|---|
| `FcdEvents.CardDeactivationFlagged` | constructor | `<init>` | `cardId: UUID?`, `holderEmployeeId: UUID?`, `resignedOn: LocalDate?`, `reason: String?` | — |
| `FcdEvents.CardDeactivationFlagged` | fun | `aggregateId` | — | `UUID?` |
| `FcdEvents.CardDeactivationFlagged` | fun | `aggregateType` | — | `String` |
| `FcdEvents.CardDeactivationFlagged` | fun | `eventType` | — | `String` |
| `FcdEvents.CardDeactivationFlagged.Companion` | val | `TYPE` | — | `String` |
| `FcdEvents.CaseOpened` | constructor | `<init>` | `caseId: UUID?`, `caseNo: String?`, `txnIds: List<UUID>?`, `grade: String?`, `score: Int`, `subjectEmployeeId: UUID?`, `auditSample: Boolean` | — |
| `FcdEvents.CaseOpened` | fun | `aggregateId` | — | `UUID?` |
| `FcdEvents.CaseOpened` | fun | `aggregateType` | — | `String` |
| `FcdEvents.CaseOpened` | fun | `eventType` | — | `String` |
| `FcdEvents.CaseOpened.Companion` | val | `TYPE` | — | `String` |
| `FcdEvents.CaseResolved` | constructor | `<init>` | `caseId: UUID?`, `caseNo: String?`, `label: String?`, `txnIds: List<UUID>?` | — |
| `FcdEvents.CaseResolved` | fun | `aggregateId` | — | `UUID?` |
| `FcdEvents.CaseResolved` | fun | `aggregateType` | — | `String` |
| `FcdEvents.CaseResolved` | fun | `eventType` | — | `String` |
| `FcdEvents.CaseResolved.Companion` | val | `TYPE` | — | `String` |
| `FcdEvents.ExpensePosted` | constructor | `<init>` | `expenseReportId: UUID?`, `lineId: UUID?`, `projectId: UUID?`, `wbsCode: String?`, `costElement: String?`, `amountKrw: BigDecimal?`, `vatKrw: BigDecimal?`, `txnDate: LocalDate?`, `cardTxnKey: String?`, `employeeId: UUID?` | — |
| `FcdEvents.ExpensePosted` | fun | `aggregateId` | — | `UUID?` |
| `FcdEvents.ExpensePosted` | fun | `aggregateType` | — | `String` |
| `FcdEvents.ExpensePosted` | fun | `eventType` | — | `String` |
| `FcdEvents.ExpensePosted.Companion` | val | `TYPE` | — | `String` |
| `FcdEvents.ExpenseReversed` | constructor | `<init>` | `expenseReportId: UUID?`, `lineId: UUID?`, `reason: String?`, `reversedOn: LocalDate?` | — |
| `FcdEvents.ExpenseReversed` | fun | `aggregateId` | — | `UUID?` |
| `FcdEvents.ExpenseReversed` | fun | `aggregateType` | — | `String` |
| `FcdEvents.ExpenseReversed` | fun | `eventType` | — | `String` |
| `FcdEvents.ExpenseReversed.Companion` | val | `TYPE` | — | `String` |
| `FcdEvents.ImportCommitted` | constructor | `<init>` | `batchId: UUID?`, `channel: String?`, `counts: Map<String, Int>?`, `txnTouched: Int` | — |
| `FcdEvents.ImportCommitted` | fun | `aggregateId` | — | `UUID?` |
| `FcdEvents.ImportCommitted` | fun | `aggregateType` | — | `String` |
| `FcdEvents.ImportCommitted` | fun | `eventType` | — | `String` |
| `FcdEvents.ImportCommitted.Companion` | val | `TYPE` | — | `String` |
| `FcdEvents.ImportRolledBack` | constructor | `<init>` | `batchId: UUID?`, `removedTxnIds: List<UUID>?`, `keptTxnIds: List<UUID>?`, `reason: String?` | — |
| `FcdEvents.ImportRolledBack` | fun | `aggregateId` | — | `UUID?` |
| `FcdEvents.ImportRolledBack` | fun | `aggregateType` | — | `String` |
| `FcdEvents.ImportRolledBack` | fun | `eventType` | — | `String` |
| `FcdEvents.ImportRolledBack.Companion` | val | `TYPE` | — | `String` |
| `FcdEvents.RiskScored` | constructor | `<init>` | `txnId: UUID?`, `score: Int`, `grade: String?`, `prevGrade: String?`, `topReasons: List<String>?`, `rulesetVersion: String?` | — |
| `FcdEvents.RiskScored` | fun | `aggregateId` | — | `UUID?` |
| `FcdEvents.RiskScored` | fun | `aggregateType` | — | `String` |
| `FcdEvents.RiskScored` | fun | `eventType` | — | `String` |
| `FcdEvents.RiskScored.Companion` | val | `TYPE` | — | `String` |
| `FcdSubscriptionContracts.CstVoucherSynced` | constructor | `<init>` | `expenseReportId: UUID?`, `lineIds: List<UUID>?`, `douzoneDocNo: String?`, `periodYm: String?`, `status: String?`, `kind: String?` | — |
| `FcdSubscriptionContracts.CstVoucherSynced.Companion` | val | `TYPE` | — | `String` |

### fld

| 형 | 종류 | 멤버 | 인자 · 필드 (`?` = null 허용) | 반환 · 형 |
|---|---|---|---|---|
| `FldEvents.AiSuggestionDecided` | constructor | `<init>` | `suggestionId: UUID?`, `defectId: UUID?`, `decision: String?`, `aiWidthMm: BigDecimal?`, `decidedWidthMm: BigDecimal?` | — |
| `FldEvents.AiSuggestionDecided` | fun | `aggregateId` | — | `UUID?` |
| `FldEvents.AiSuggestionDecided` | fun | `aggregateType` | — | `String` |
| `FldEvents.AiSuggestionDecided` | fun | `eventType` | — | `String` |
| `FldEvents.AiSuggestionDecided.Companion` | val | `TYPE` | — | `String` |
| `FldEvents.AiSuggestionDiscrepancy` | constructor | `<init>` | `suggestionId: UUID?`, `defectId: UUID?`, `roundId: UUID?`, `projectId: UUID?`, `defectCode: String?`, `humanWidthMm: BigDecimal?`, `aiWidthMm: BigDecimal?`, `ratio: BigDecimal?` | — |
| `FldEvents.AiSuggestionDiscrepancy` | fun | `aggregateId` | — | `UUID?` |
| `FldEvents.AiSuggestionDiscrepancy` | fun | `aggregateType` | — | `String` |
| `FldEvents.AiSuggestionDiscrepancy` | fun | `eventType` | — | `String` |
| `FldEvents.AiSuggestionDiscrepancy.Companion` | val | `TYPE` | — | `String` |
| `FldEvents.DefectChanged` | constructor | `<init>` | `roundId: UUID?`, `projectId: UUID?`, `defectIds: List<UUID>?`, `fromSeq: Long`, `toSeq: Long`, `eventCount: Int` | — |
| `FldEvents.DefectChanged` | fun | `aggregateId` | — | `UUID?` |
| `FldEvents.DefectChanged` | fun | `aggregateType` | — | `String` |
| `FldEvents.DefectChanged` | fun | `eventType` | — | `String` |
| `FldEvents.DefectChanged.Companion` | val | `TYPE` | — | `String` |
| `FldEvents.DefectRecorded` | constructor | `<init>` | `defectId: UUID?`, `roundId: UUID?`, `projectId: UUID?`, `buildingId: UUID?`, `locationNodeId: UUID?`, `code: String?`, `typeCode: String?` | — |
| `FldEvents.DefectRecorded` | fun | `aggregateId` | — | `UUID?` |
| `FldEvents.DefectRecorded` | fun | `aggregateType` | — | `String` |
| `FldEvents.DefectRecorded` | fun | `eventType` | — | `String` |
| `FldEvents.DefectRecorded.Companion` | val | `TYPE` | — | `String` |
| `FldEvents.PhotoVerified` | constructor | `<init>` | `photoId: UUID?`, `roundId: UUID?`, `projectId: UUID?`, `defectId: UUID?`, `attachmentId: UUID?`, `sha256: String?`, `chainHash: String?` | — |
| `FldEvents.PhotoVerified` | fun | `aggregateId` | — | `UUID?` |
| `FldEvents.PhotoVerified` | fun | `aggregateType` | — | `String` |
| `FldEvents.PhotoVerified` | fun | `eventType` | — | `String` |
| `FldEvents.PhotoVerified.Companion` | val | `TYPE` | — | `String` |
| `FldEvents.SurveyCompleted` | constructor | `<init>` | `roundId: UUID?`, `projectId: UUID?`, `buildingId: UUID?`, `roundNo: Int`, `surveyType: String?`, `zoneCount: Int`, `defectCount: Int`, `lastSeq: Long`, `completedOn: LocalDate?` | — |
| `FldEvents.SurveyCompleted` | fun | `aggregateId` | — | `UUID?` |
| `FldEvents.SurveyCompleted` | fun | `aggregateType` | — | `String` |
| `FldEvents.SurveyCompleted` | fun | `eventType` | — | `String` |
| `FldEvents.SurveyCompleted.Companion` | val | `TYPE` | — | `String` |
| `FldEvents.ZoneLocked` | constructor | `<init>` | `zoneId: UUID?`, `roundId: UUID?`, `projectId: UUID?`, `zoneName: String?`, `defectCount: Int` | — |
| `FldEvents.ZoneLocked` | fun | `aggregateId` | — | `UUID?` |
| `FldEvents.ZoneLocked` | fun | `aggregateType` | — | `String` |
| `FldEvents.ZoneLocked` | fun | `eventType` | — | `String` |
| `FldEvents.ZoneLocked.Companion` | val | `TYPE` | — | `String` |
| `FldSurveyQuery` | fun | `export` | `roundId: UUID` | `FldSurveyQuery.SurveyExport` |
| `FldSurveyQuery` | fun | `latestRound` | `projectId: UUID`, `buildingId: UUID?` | `Optional<FldSurveyQuery.RoundSummary>` |
| `FldSurveyQuery` | fun | `round` | `roundId: UUID` | `Optional<FldSurveyQuery.RoundSummary>` |
| `FldSurveyQuery` | fun | `verifiedPhotos` | `roundId: UUID` | `List<FldSurveyQuery.PhotoExport>` |
| `FldSurveyQuery.DefectExport` | constructor | `<init>` | `defectId: UUID?`, `code: String?`, `buildingId: UUID?`, `locationNodeId: UUID?`, `floorCode: String?`, `memberType: String?`, `memberCode: String?`, `typeCode: String?`, `subtypeCode: String?`, `status: String?`, `widthMm: BigDecimal?`, `widthMethod: String?`, `widthEquipmentId: UUID?`, `widthMeasuredOn: LocalDate?`, `lengthM: BigDecimal?`, `areaM2: BigDecimal?`, `memo: String?` | — |
| `FldSurveyQuery.PhotoExport` | constructor | `<init>` | `photoId: UUID?`, `defectId: UUID?`, `defectCode: String?`, `takenOn: LocalDate?`, `sha256: String?` | — |
| `FldSurveyQuery.RoundSummary` | constructor | `<init>` | `roundId: UUID?`, `projectId: UUID?`, `buildingId: UUID?`, `roundNo: Int`, `surveyType: String?`, `status: String?`, `completedAt: Instant?`, `lastSeq: Long` | — |
| `FldSurveyQuery.SurveyExport` | constructor | `<init>` | `round: FldSurveyQuery.RoundSummary?`, `defects: List<FldSurveyQuery.DefectExport>?`, `asOfSeq: Long` | — |

### hrq

| 형 | 종류 | 멤버 | 인자 · 필드 (`?` = null 허용) | 반환 · 형 |
|---|---|---|---|---|
| `AssignmentFeasibilityQuery` | fun | `candidates` | `on: LocalDate` | `List<AssignmentFeasibilityQuery.Candidate>` |
| `AssignmentFeasibilityQuery` | fun | `check` | `request: AssignmentFeasibilityQuery.Request` | `AssignmentFeasibilityQuery.Feasibility` |
| `AssignmentFeasibilityQuery.Candidate` | constructor | `<init>` | `employeeId: UUID`, `empNo: String`, `name: String`, `field: String`, `grade: String`, `lastDay: LocalDate?` | — |
| `AssignmentFeasibilityQuery.Conflict` | constructor | `<init>` | `code: String`, `severity: String`, `employeeId: UUID?`, `grade: String?`, `reason: String` | — |
| `AssignmentFeasibilityQuery.Feasibility` | constructor | `<init>` | `ok: Boolean`, `conflicts: List<AssignmentFeasibilityQuery.Conflict>`, `warnings: List<AssignmentFeasibilityQuery.Conflict>` | — |
| `AssignmentFeasibilityQuery.GradeDemand` | constructor | `<init>` | `grade: String?`, `manDays: BigDecimal?` | — |
| `AssignmentFeasibilityQuery.PlannedEngineer` | constructor | `<init>` | `employeeId: UUID?`, `role: String?`, `ratio: BigDecimal?`, `grade: String?`, `from: LocalDate?`, `to: LocalDate?` | — |
| `AssignmentFeasibilityQuery.Request` | constructor | `<init>` | `from: LocalDate?`, `to: LocalDate?`, `plannedEngineers: List<AssignmentFeasibilityQuery.PlannedEngineer>`, `gradeDemands: List<AssignmentFeasibilityQuery.GradeDemand>`, `excludeProjectId: UUID?` | — |
| `HrqEvents.CredentialExpired` | constructor | `<init>` | `employeeId: UUID`, `credentialId: UUID`, `credentialType: String`, `expiredOn: LocalDate` | — |
| `HrqEvents.CredentialExpired` | fun | `aggregateId` | — | `UUID` |
| `HrqEvents.CredentialExpired` | fun | `aggregateType` | — | `String` |
| `HrqEvents.CredentialExpired` | fun | `eventType` | — | `String` |
| `HrqEvents.CredentialExpired.Companion` | val | `TYPE` | — | `String` |
| `HrqEvents.EmployeeTerminated` | constructor | `<init>` | `employeeId: UUID`, `empNo: String`, `resignedOn: LocalDate`, `activeAllocationIds: List<UUID>`, `source: String` | — |
| `HrqEvents.EmployeeTerminated` | fun | `aggregateId` | — | `UUID` |
| `HrqEvents.EmployeeTerminated` | fun | `aggregateType` | — | `String` |
| `HrqEvents.EmployeeTerminated` | fun | `eventType` | — | `String` |
| `HrqEvents.EmployeeTerminated.Companion` | val | `TYPE` | — | `String` |
| `HrqEvents.GradeChanged` | constructor | `<init>` | `employeeId: UUID`, `newGrade: String`, `previousGrade: String?`, `effectiveDate: LocalDate` | — |
| `HrqEvents.GradeChanged` | fun | `aggregateId` | — | `UUID` |
| `HrqEvents.GradeChanged` | fun | `aggregateType` | — | `String` |
| `HrqEvents.GradeChanged` | fun | `eventType` | — | `String` |
| `HrqEvents.GradeChanged.Companion` | val | `TYPE` | — | `String` |
| `HrqEvents.MandayClosed` | constructor | `<init>` | `yearMonth: String`, `totalMandays: BigDecimal`, `rows: List<HrqEvents.MandayRow>` | — |
| `HrqEvents.MandayClosed` | fun | `aggregateId` | — | `UUID` |
| `HrqEvents.MandayClosed` | fun | `aggregateType` | — | `String` |
| `HrqEvents.MandayClosed` | fun | `eventType` | — | `String` |
| `HrqEvents.MandayClosed.Companion` | val | `TYPE` | — | `String` |
| `HrqEvents.MandayRow` | constructor | `<init>` | `projectId: UUID`, `employeeId: UUID`, `grade: String`, `workType: String`, `mandays: BigDecimal` | — |
| `HrqEvents.TimesheetConfirmed` | constructor | `<init>` | `employeeId: UUID`, `date: LocalDate`, `postingPeriod: String?`, `lines: List<HrqEvents.TimesheetLine>` | — |
| `HrqEvents.TimesheetConfirmed` | fun | `aggregateId` | — | `UUID` |
| `HrqEvents.TimesheetConfirmed` | fun | `aggregateType` | — | `String` |
| `HrqEvents.TimesheetConfirmed` | fun | `eventType` | — | `String` |
| `HrqEvents.TimesheetConfirmed.Companion` | val | `TYPE` | — | `String` |
| `HrqEvents.TimesheetCorrected` | constructor | `<init>` | `timesheetKey: UUID`, `previousEntryId: UUID`, `newEntryId: UUID`, `previousRevision: Int`, `newRevision: Int`, `employeeId: UUID`, `workDate: LocalDate`, `postingPeriod: String?`, `projectId: UUID`, `wbsCode: String?`, `workType: String`, `previousHours: BigDecimal`, `newHours: BigDecimal`, `deltaHours: BigDecimal`, `reason: String?`, `correctedBy: UUID?`, `adjustment: Boolean`, `idempotencyKey: String` | — |
| `HrqEvents.TimesheetCorrected` | fun | `aggregateId` | — | `UUID` |
| `HrqEvents.TimesheetCorrected` | fun | `aggregateType` | — | `String` |
| `HrqEvents.TimesheetCorrected` | fun | `eventType` | — | `String` |
| `HrqEvents.TimesheetCorrected.Companion` | val | `TYPE` | — | `String` |
| `HrqEvents.TimesheetLine` | constructor | `<init>` | `entryId: UUID`, `timesheetKey: UUID`, `revision: Int`, `projectId: UUID`, `wbsCode: String?`, `workType: String`, `hours: BigDecimal` | — |
| `HrqQueryApi` | fun | `credentialsOf` | `employeeId: UUID?` | `List<HrqQueryApi.CredentialView>` |
| `HrqQueryApi` | fun | `gradeOf` | `employeeId: UUID?`, `date: LocalDate?` | `Optional<String>` |
| `HrqQueryApi.CredentialView` | constructor | `<init>` | `credentialId: UUID`, `typeCode: String`, `status: String`, `acquiredOn: LocalDate`, `expiresOn: LocalDate?` | — |
| `HrqQueryApi.CredentialView` | fun | `validOn` | `date: LocalDate` | `Boolean` |
| `PilotQualificationQuery` | fun | `check` | `pilotId: UUID?`, `mtowKg: BigDecimal?`, `on: LocalDate?` | `PilotQualificationQuery.PilotCheck` |
| `PilotQualificationQuery.PilotCheck` | constructor | `<init>` | `valid: Boolean`, `reason: String`, `requiredType: String?`, `credentialId: UUID?`, `ruleVerified: Boolean`, `detail: String` | — |

### ptl

| 형 | 종류 | 멤버 | 인자 · 필드 (`?` = null 허용) | 반환 · 형 |
|---|---|---|---|---|
| `PtlEvents.ServiceRequestSubmitted` | constructor | `<init>` | `serviceRequestId: UUID`, `clientId: UUID?`, `facilityId: UUID?`, `requestType: String?`, `message: String?` | — |
| `PtlEvents.ServiceRequestSubmitted` | fun | `aggregateId` | — | `UUID` |
| `PtlEvents.ServiceRequestSubmitted` | fun | `aggregateType` | — | `String` |
| `PtlEvents.ServiceRequestSubmitted` | fun | `eventType` | — | `String` |
| `PtlEvents.ServiceRequestSubmitted.Companion` | val | `TYPE` | — | `String` |

### qar

| 형 | 종류 | 멤버 | 인자 · 필드 (`?` = null 허용) | 반환 · 형 |
|---|---|---|---|---|
| `QarEvents.AiFindingDecided` | constructor | `<init>` | `findingId: UUID?`, `roundId: UUID?`, `decision: String?`, `reason: String?`, `category: String?`, `model: String?`, `promptHash: String?` | — |
| `QarEvents.AiFindingDecided` | fun | `aggregateId` | — | `UUID` |
| `QarEvents.AiFindingDecided` | fun | `aggregateType` | — | `String` |
| `QarEvents.AiFindingDecided` | fun | `eventType` | — | `String` |
| `QarEvents.AiFindingDecided.Companion` | val | `TYPE` | — | `String` |
| `QarEvents.ReviewApproved` | constructor | `<init>` | `reviewId: UUID?`, `revisionId: UUID?`, `decidedBy: UUID?`, `comment: String?`, `roundNo: Int`, `approverId: UUID?`, `waivers: List<UUID>?`, `pdfSha256: String?` | — |
| `QarEvents.ReviewApproved` | fun | `aggregateId` | — | `UUID` |
| `QarEvents.ReviewApproved` | fun | `aggregateType` | — | `String` |
| `QarEvents.ReviewApproved` | fun | `eventType` | — | `String` |
| `QarEvents.ReviewApproved.Companion` | val | `TYPE` | — | `String` |
| `QarEvents.ReviewAssigned` | constructor | `<init>` | `reviewId: UUID?`, `roundId: UUID?`, `step: String?`, `assigneeId: UUID?`, `assignedBy: String?`, `dueAt: Instant?` | — |
| `QarEvents.ReviewAssigned` | fun | `aggregateId` | — | `UUID` |
| `QarEvents.ReviewAssigned` | fun | `aggregateType` | — | `String` |
| `QarEvents.ReviewAssigned` | fun | `eventType` | — | `String` |
| `QarEvents.ReviewAssigned.Companion` | val | `TYPE` | — | `String` |
| `QarEvents.ReviewEscalated` | constructor | `<init>` | `reviewId: UUID?`, `reason: String?`, `roundNo: Int` | — |
| `QarEvents.ReviewEscalated` | fun | `aggregateId` | — | `UUID` |
| `QarEvents.ReviewEscalated` | fun | `aggregateType` | — | `String` |
| `QarEvents.ReviewEscalated` | fun | `eventType` | — | `String` |
| `QarEvents.ReviewEscalated.Companion` | val | `TYPE` | — | `String` |
| `QarEvents.ReviewRejected` | constructor | `<init>` | `reviewId: UUID?`, `revisionId: UUID?`, `decidedBy: UUID?`, `comment: String?`, `roundNo: Int`, `step: String?`, `rejectSummary: String?`, `openCounts: Map<String, Int>?` | — |
| `QarEvents.ReviewRejected` | fun | `aggregateId` | — | `UUID` |
| `QarEvents.ReviewRejected` | fun | `aggregateType` | — | `String` |
| `QarEvents.ReviewRejected` | fun | `eventType` | — | `String` |
| `QarEvents.ReviewRejected.Companion` | val | `TYPE` | — | `String` |
| `QarEvents.ReviewSubmitted` | constructor | `<init>` | `reviewId: UUID?`, `reportId: UUID?`, `roundNo: Int`, `revisionId: UUID?`, `pdfSha256: String?`, `ruleVersions: Map<String, String>?` | — |
| `QarEvents.ReviewSubmitted` | fun | `aggregateId` | — | `UUID` |
| `QarEvents.ReviewSubmitted` | fun | `aggregateType` | — | `String` |
| `QarEvents.ReviewSubmitted` | fun | `eventType` | — | `String` |
| `QarEvents.ReviewSubmitted.Companion` | val | `TYPE` | — | `String` |
| `QarSubscriptionContracts.FldAiDiscrepancy` | constructor | `<init>` | `suggestionId: UUID?`, `defectId: UUID?`, `roundId: UUID?`, `projectId: UUID?`, `defectCode: String?`, `humanWidthMm: BigDecimal?`, `aiWidthMm: BigDecimal?`, `ratio: BigDecimal?` | — |
| `QarSubscriptionContracts.FldAiDiscrepancy.Companion` | val | `TYPE` | — | `String` |

### rpt

| 형 | 종류 | 멤버 | 인자 · 필드 (`?` = null 허용) | 반환 · 형 |
|---|---|---|---|---|
| `RptEvents.ReportDelivered` | constructor | `<init>` | `reportId: UUID`, `revisionId: UUID`, `revNo: Int`, `projectId: UUID?`, `deliveredAt: Instant?`, `packageId: UUID?`, `receiptAttachmentId: UUID?` | — |
| `RptEvents.ReportDelivered` | fun | `aggregateId` | — | `UUID` |
| `RptEvents.ReportDelivered` | fun | `aggregateType` | — | `String` |
| `RptEvents.ReportDelivered` | fun | `eventType` | — | `String` |
| `RptEvents.ReportDelivered.Companion` | val | `TYPE` | — | `String` |
| `RptEvents.ReportDrafted` | constructor | `<init>` | `reportId: UUID`, `revisionId: UUID`, `projectId: UUID?`, `revNo: Int`, `composedAt: Instant?` | — |
| `RptEvents.ReportDrafted` | fun | `aggregateId` | — | `UUID` |
| `RptEvents.ReportDrafted` | fun | `aggregateType` | — | `String` |
| `RptEvents.ReportDrafted` | fun | `eventType` | — | `String` |
| `RptEvents.ReportDrafted.Companion` | val | `TYPE` | — | `String` |
| `RptEvents.ReportPublished` | constructor | `<init>` | `reportId: UUID`, `revisionId: UUID`, `revNo: Int`, `projectId: UUID?`, `reportType: String?`, `buildingIds: List<UUID>?`, `grade: String?`, `inspectionType: String?`, `performedOn: LocalDate?`, `approvedBy: UUID?`, `pdfSha256: String?` | — |
| `RptEvents.ReportPublished` | fun | `aggregateId` | — | `UUID` |
| `RptEvents.ReportPublished` | fun | `aggregateType` | — | `String` |
| `RptEvents.ReportPublished` | fun | `eventType` | — | `String` |
| `RptEvents.ReportPublished.Companion` | val | `TYPE` | — | `String` |
| `RptEvents.ReportSuperseded` | constructor | `<init>` | `reportId: UUID`, `oldRevId: UUID`, `newRevId: UUID`, `oldRevNo: Int`, `newRevNo: Int`, `reason: String?` | — |
| `RptEvents.ReportSuperseded` | fun | `aggregateId` | — | `UUID` |
| `RptEvents.ReportSuperseded` | fun | `aggregateType` | — | `String` |
| `RptEvents.ReportSuperseded` | fun | `eventType` | — | `String` |
| `RptEvents.ReportSuperseded.Companion` | val | `TYPE` | — | `String` |
| `RptEvents.SnapshotFrozen` | constructor | `<init>` | `reportId: UUID`, `revisionId: UUID`, `snapshotVer: Int`, `sha256: String?`, `blockingCount: Int` | — |
| `RptEvents.SnapshotFrozen` | fun | `aggregateId` | — | `UUID` |
| `RptEvents.SnapshotFrozen` | fun | `aggregateType` | — | `String` |
| `RptEvents.SnapshotFrozen` | fun | `eventType` | — | `String` |
| `RptEvents.SnapshotFrozen.Companion` | val | `TYPE` | — | `String` |
| `RptPublishedDocumentQuery` | fun | `publishedDocument` | `revisionId: UUID` | `Optional<RptPublishedDocumentQuery.PublishedDocument>` |
| `RptPublishedDocumentQuery` | fun | `publishedPdf` | `revisionId: UUID` | `ByteArray` |
| `RptPublishedDocumentQuery.PublishedDocument` | constructor | `<init>` | `revisionId: UUID?`, `reportId: UUID?`, `revNo: Int`, `projectId: UUID?`, `facilityId: UUID?`, `reportType: String?`, `title: String?`, `inspectionDate: LocalDate?`, `status: String?`, `finalGrade: String?`, `pdfSha256: String?`, `pageCount: Int?`, `publishedAt: Instant?`, `deliveredAt: Instant?`, `supersededBy: UUID?`, `changeNote: String?` | — |
| `RptRevisionQuery` | fun | `anchors` | `revisionId: UUID` | `Optional<RptRevisionQuery.AnchorSet>` |
| `RptRevisionQuery` | fun | `authorship` | `revisionId: UUID` | `Optional<RptRevisionQuery.Authorship>` |
| `RptRevisionQuery` | fun | `content` | `revisionId: UUID` | `Optional<RptRevisionQuery.RevisionContent>` |
| `RptRevisionQuery` | fun | `currentRevision` | `reportId: UUID` | `Optional<RptRevisionQuery.RevisionInfo>` |
| `RptRevisionQuery` | fun | `revision` | `revisionId: UUID` | `Optional<RptRevisionQuery.RevisionInfo>` |
| `RptRevisionQuery` | fun | `sectionEditors` | `revisionId: UUID` | `List<RptRevisionQuery.SectionEditors>` |
| `RptRevisionQuery.Anchor` | constructor | `<init>` | `blockId: UUID?`, `sectionKey: String?`, `kind: String?`, `page: Int`, `rects: List<RptRevisionQuery.Rect>`, `textHash: String?` | — |
| `RptRevisionQuery.AnchorSet` | constructor | `<init>` | `revisionId: UUID?`, `source: String?`, `unit: String?`, `pageCount: Int`, `sha256: String?`, `anchors: List<RptRevisionQuery.Anchor>` | — |
| `RptRevisionQuery.Authorship` | constructor | `<init>` | `reportCreatedBy: UUID?`, `revisionCreatedBy: UUID?`, `gradeDecidedBy: UUID?` | — |
| `RptRevisionQuery.Block` | constructor | `<init>` | `blockId: UUID?`, `sectionKey: String?`, `orderNo: Int`, `kind: String?`, `text: String?`, `locked: Boolean`, `source: String?`, `columns: List<String?>`, `rows: List<List<String?>>`, `bound: List<String?>`, `rowCodes: List<List<String?>>`, `boundValues: List<RptRevisionQuery.BoundValue>` | — |
| `RptRevisionQuery.BoundValue` | constructor | `<init>` | `path: String?`, `value: String?`, `start: Int`, `end: Int` | — |
| `RptRevisionQuery.Defect` | constructor | `<init>` | `id: String?`, `buildingCode: String?`, `floorCode: String?`, `memberType: String?`, `memberId: String?`, `defectType: String?`, `widthMm: BigDecimal?`, `lengthM: BigDecimal?`, `areaM2: BigDecimal?`, `equipmentId: UUID?`, `measuredOn: LocalDate?`, `calibrationValid: Boolean?`, `calibrationReason: String?` | — |
| `RptRevisionQuery.DrawingSheet` | constructor | `<init>` | `buildingCode: String?`, `floorCode: String?`, `entityCount: Int` | — |
| `RptRevisionQuery.Editor` | constructor | `<init>` | `editorId: UUID?`, `sources: List<String?>`, `editCount: Int`, `firstEditedAt: Instant?`, `lastEditedAt: Instant?` | — |
| `RptRevisionQuery.Grade` | constructor | `<init>` | `computedGrade: String?`, `finalGrade: String?`, `overrideReason: String?`, `overrideEvidence: List<String?>`, `weightedScore: BigDecimal?`, `members: List<RptRevisionQuery.MemberRating>` | — |
| `RptRevisionQuery.MemberGroup` | constructor | `<init>` | `buildingCode: String?`, `floorCode: String?`, `memberType: String?`, `memberCount: Int` | — |
| `RptRevisionQuery.MemberRating` | constructor | `<init>` | `buildingCode: String?`, `floorCode: String?`, `memberType: String?`, `memberCount: Int`, `rating: String?`, `evidenceCount: Int`, `evidenceDefectIds: List<String?>` | — |
| `RptRevisionQuery.Rect` | constructor | `<init>` | `page: Int`, `x: BigDecimal?`, `y: BigDecimal?`, `w: BigDecimal?`, `h: BigDecimal?` | — |
| `RptRevisionQuery.RevisionContent` | constructor | `<init>` | `revision: RptRevisionQuery.RevisionInfo?`, `facilityName: String?`, `sections: List<RptRevisionQuery.Section>`, `grade: RptRevisionQuery.Grade?`, `memberGroups: List<RptRevisionQuery.MemberGroup>`, `defects: List<RptRevisionQuery.Defect>`, `drawings: List<RptRevisionQuery.DrawingSheet>`, `language: String?` | — |
| `RptRevisionQuery.RevisionInfo` | constructor | `<init>` | `revisionId: UUID?`, `reportId: UUID?`, `projectId: UUID?`, `facilityId: UUID?`, `reportType: String?`, `revNo: Int`, `status: String?`, `snapshotVer: Int?`, `contentHash: String?`, `renderedPdfSha256: String?`, `renderFresh: Boolean`, `inspectionDate: LocalDate?` | — |
| `RptRevisionQuery.Section` | constructor | `<init>` | `sectionKey: String?`, `title: String?`, `orderNo: Int`, `source: String?`, `blocks: List<RptRevisionQuery.Block>` | — |
| `RptRevisionQuery.SectionEditors` | constructor | `<init>` | `sectionKey: String?`, `editors: List<RptRevisionQuery.Editor>` | — |
| `RptSubscriptionContracts.FldSurveyCompleted` | constructor | `<init>` | `roundId: UUID?`, `projectId: UUID?`, `buildingId: UUID?`, `roundNo: Int`, `surveyType: String?`, `zoneCount: Int`, `defectCount: Int`, `lastSeq: Long`, `completedOn: LocalDate?` | — |
| `RptSubscriptionContracts.FldSurveyCompleted.Companion` | val | `TYPE` | — | `String` |
| `RptSubscriptionContracts.QarReviewDecided` | constructor | `<init>` | `reviewId: UUID?`, `revisionId: UUID?`, `decidedBy: UUID?`, `comment: String?` | — |
| `RptSubscriptionContracts.QarReviewDecided.Companion` | val | `APPROVED` | — | `String` |
| `RptSubscriptionContracts.QarReviewDecided.Companion` | val | `REJECTED` | — | `String` |

### sal

| 형 | 종류 | 멤버 | 인자 · 필드 (`?` = null 허용) | 반환 · 형 |
|---|---|---|---|---|
| `SalEvents.BidNoticeCollected` | constructor | `<init>` | `bidNoticeId: UUID?`, `bidNo: String?`, `bidSeq: String?`, `fitScore: Int?`, `isNew: Boolean` | — |
| `SalEvents.BidNoticeCollected` | fun | `aggregateId` | — | `UUID?` |
| `SalEvents.BidNoticeCollected` | fun | `aggregateType` | — | `String` |
| `SalEvents.BidNoticeCollected` | fun | `eventType` | — | `String` |
| `SalEvents.BidNoticeCollected.Companion` | val | `TYPE` | — | `String` |
| `SalEvents.ContractReadyToSign` | constructor | `<init>` | `contractId: UUID?`, `clientId: UUID?`, `contractDocId: UUID?`, `amountKrw: BigDecimal?`, `signDeadline: LocalDate?`, `signers: List<String>?` | — |
| `SalEvents.ContractReadyToSign` | fun | `aggregateId` | — | `UUID?` |
| `SalEvents.ContractReadyToSign` | fun | `aggregateType` | — | `String` |
| `SalEvents.ContractReadyToSign` | fun | `eventType` | — | `String` |
| `SalEvents.ContractReadyToSign.Companion` | val | `TYPE` | — | `String` |
| `SalEvents.ContractSigned` | constructor | `<init>` | `contractId: UUID?`, `projectId: UUID?`, `projectNo: String?`, `clientId: UUID?`, `facilityIds: List<UUID>?`, `estimateId: UUID?`, `amount: BigDecimal?`, `currency: String?`, `jointShare: BigDecimal?`, `signedDate: LocalDate?`, `startDate: LocalDate?`, `endDate: LocalDate?`, `estimateLines: List<SalEvents.EstimateLine>?` | — |
| `SalEvents.ContractSigned` | fun | `aggregateId` | — | `UUID?` |
| `SalEvents.ContractSigned` | fun | `aggregateType` | — | `String` |
| `SalEvents.ContractSigned` | fun | `eventType` | — | `String` |
| `SalEvents.ContractSigned.Companion` | val | `TYPE` | — | `String` |
| `SalEvents.EstimateIssued` | constructor | `<init>` | `estimateId: UUID?`, `opportunityId: UUID?`, `estimateNo: String?`, `version: Int`, `offerAmount: BigDecimal?`, `vat: BigDecimal?`, `documentId: UUID?` | — |
| `SalEvents.EstimateIssued` | fun | `aggregateId` | — | `UUID?` |
| `SalEvents.EstimateIssued` | fun | `aggregateType` | — | `String` |
| `SalEvents.EstimateIssued` | fun | `eventType` | — | `String` |
| `SalEvents.EstimateIssued.Companion` | val | `TYPE` | — | `String` |
| `SalEvents.EstimateLine` | constructor | `<init>` | `lineType: String?`, `workItem: String?`, `grade: String?`, `manDays: BigDecimal?`, `unitPrice: BigDecimal?`, `quantity: BigDecimal?`, `amount: BigDecimal?` | — |
| `SalEvents.OpportunityStageChanged` | constructor | `<init>` | `opportunityId: UUID?`, `from: String?`, `to: String?` | — |
| `SalEvents.OpportunityStageChanged` | fun | `aggregateId` | — | `UUID?` |
| `SalEvents.OpportunityStageChanged` | fun | `aggregateType` | — | `String` |
| `SalEvents.OpportunityStageChanged` | fun | `eventType` | — | `String` |
| `SalEvents.OpportunityStageChanged.Companion` | val | `TYPE` | — | `String` |
| `SalQueryApi` | fun | `clientOfOpportunity` | `opportunityId: UUID?` | `Optional<UUID>` |
| `SalSubscriptionContracts.PtlServiceRequestSubmitted` | constructor | `<init>` | `serviceRequestId: UUID?`, `clientId: UUID?`, `facilityId: UUID?`, `requestType: String?`, `message: String?` | — |
| `SalSubscriptionContracts.PtlServiceRequestSubmitted.Companion` | val | `TYPE` | — | `String` |

### common-core

| 형 | 종류 | 멤버 | 인자 · 필드 (`?` = null 허용) | 반환 · 형 |
|---|---|---|---|---|
| `CurrentActor` | fun | `actorIdOrSystem` | — | `UUID` |
| `CurrentActor` | fun | `current` | — | `Optional<CurrentActor.Actor>` |
| `CurrentActor.Actor` | constructor | `<init>` | `actorId: UUID`, `clientId: String?` | — |
| `CurrentActor.Companion` | val | `SYSTEM` | — | `UUID` |

### common-events

| 형 | 종류 | 멤버 | 인자 · 필드 (`?` = null 허용) | 반환 · 형 |
|---|---|---|---|---|
| `DomainEvent` | fun | `aggregateId` | — | `UUID?` |
| `DomainEvent` | fun | `aggregateType` | — | `String` |
| `DomainEvent` | fun | `eventType` | — | `String` |
| `DomainEvent` | fun | `eventVersion` | — | `Int` |
| `EventEnvelope` | constructor | `<init>` | `eventId: UUID`, `eventType: String`, `eventVersion: Int`, `occurredAt: OffsetDateTime`, `aggregateType: String`, `aggregateId: UUID`, `actorId: UUID?`, `traceId: String?`, `payload: JsonNode` | — |

### common-evidence

| 형 | 종류 | 멤버 | 인자 · 필드 (`?` = null 허용) | 반환 · 형 |
|---|---|---|---|---|
| `ObjectStorage` | fun | `delete` | `bucket: String`, `key: String` | `Unit` |
| `ObjectStorage` | fun | `exists` | `bucket: String`, `key: String` | `Boolean` |
| `ObjectStorage` | fun | `get` | `bucket: String`, `key: String` | `InputStream` |
| `ObjectStorage` | fun | `presignPut` | `bucket: String`, `key: String`, `ttl: Duration` | `ObjectStorage.PresignedUpload` |
| `ObjectStorage` | fun | `put` | `bucket: String`, `key: String`, `content: InputStream`, `contentType: String?` | `Unit` |
| `ObjectStorage` | fun | `size` | `bucket: String`, `key: String` | `Long` |
| `ObjectStorage.PresignedUpload` | constructor | `<init>` | `url: URI`, `expiresAt: Instant` | — |

### common-identity

| 형 | 종류 | 멤버 | 인자 · 필드 (`?` = null 허용) | 반환 · 형 |
|---|---|---|---|---|
| `AtomPrincipal` | constructor | `<init>` | `subject: String?`, `employeeId: UUID?`, `clientOrgId: UUID?`, `roles: Set<Role>`, `realm: Role.Realm`, `clientId: String?` | — |
| `AtomPrincipal` | fun | `actorId` | — | `UUID` |
| `AtomPrincipal` | fun | `has` | `role: Role` | `Boolean` |
| `ProjectScopeResolver` | fun | `clientOf` | `projectId: UUID?` | `Optional<UUID>` |
| `ProjectScopeResolver` | fun | `isMember` | `employeeId: UUID?`, `projectId: UUID?`, `asOf: LocalDate?` | `Boolean` |
| `ScopeResolver` | fun | `resolve` | `resourceKey: Any?` | `Optional<ScopeResolver.ScopeTarget>` |
| `ScopeResolver.None` | fun | `resolve` | `resourceKey: Any?` | `Optional<ScopeResolver.ScopeTarget>` |
| `ScopeResolver.ScopeTarget` | constructor | `<init>` | `projectId: UUID?`, `ownerEmployeeId: UUID?`, `clientOrgId: UUID?` | — |
| `ScopeResolver.ScopeTarget.Companion` | fun | `owner` | `ownerEmployeeId: UUID?` | `ScopeResolver.ScopeTarget` |
| `ScopeResolver.ScopeTarget.Companion` | fun | `project` | `projectId: UUID?` | `ScopeResolver.ScopeTarget` |

### common-web

| 형 | 종류 | 멤버 | 인자 · 필드 (`?` = null 허용) | 반환 · 형 |
|---|---|---|---|---|
| `PageResponse` | constructor | `<init>` | `content: List<T>`, `page: Int`, `size: Int`, `totalElements: Long`, `totalPages: Int` | — |
| `PageResponse.Companion` | fun | `<T> of` | `p: Page<T>` | `PageResponse<T>` |
<!-- nullability-contract:end -->

## 한 줄 요약
모듈 사이 `api` 의 null 허용 자리를 표로 고정했고, 바뀌면 `ApiNullabilityContractTest` 가 깨진다.
