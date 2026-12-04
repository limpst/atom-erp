// ignore_for_file: deprecated_member_use

// ignore: unused_import
import 'package:intl/intl.dart' as intl;

import 'app_localizations.dart';

// ignore_for_file: type=lint

/// The translations for Vietnamese (`vi`).
class AppLocalizationsVi extends AppLocalizations {
  AppLocalizationsVi([String locale = 'vi']) : super(locale);

  @override
  String get appTitle => 'Atom ERP';

  @override
  String pageTitleWithMenu(String menu) {
    return '$menu — Atom ERP';
  }

  @override
  String get authChecking => 'Đang kiểm tra đăng nhập…';

  @override
  String get loginOidcRequired => 'Cần đăng nhập Keycloak (OIDC).';

  @override
  String get loginPickDevUser => 'Chọn người dùng (xác thực bằng header dev).';

  @override
  String get loginButton => 'Đăng nhập';

  @override
  String get logoutButton => 'Đăng xuất';

  @override
  String get portalCustomerOnly =>
      'Cổng khách hàng chỉ dành cho tài khoản CUSTOMER';

  @override
  String get pageNotFound => 'Không tìm thấy trang';

  @override
  String get devAuthBadge => 'Xác thực header DEV';

  @override
  String get devAuthTooltip =>
      'Chế độ phát triển: xác thực bằng header X-Actor-Id · X-Roles (· X-Client-Org-Id) (local-noauth)';

  @override
  String get userPickerHint => 'Chọn người dùng';

  @override
  String clientOrgNotFound(String clientName) {
    return 'Không tìm thấy khách hàng \"$clientName\" (kiểm tra dữ liệu seed dev)';
  }

  @override
  String get themeToggle => 'Đổi giao diện sáng/tối';

  @override
  String get languageMenu => 'Ngôn ngữ';

  @override
  String get languageKo => '한국어';

  @override
  String get languageEn => 'English';

  @override
  String get languageVi => 'Tiếng Việt';

  @override
  String get skipToContent => 'Chuyển đến nội dung chính';

  @override
  String get commonError => 'Lỗi';

  @override
  String get commonRetry => 'Thử lại';

  @override
  String get commonDone => 'Hoàn tất';

  @override
  String get commonSave => 'Lưu';

  @override
  String get commonCancel => 'Hủy';

  @override
  String get commonOk => 'Xác nhận';

  @override
  String get commonClose => 'Đóng';

  @override
  String formRequired(String label) {
    return 'Hãy nhập $label';
  }

  @override
  String formNumber(String label) {
    return '$label phải là số';
  }

  @override
  String get tableEmpty => 'Không có dữ liệu';

  @override
  String get tableSearchHint => 'Tìm kiếm (mọi cột)';

  @override
  String tableCount(int shown, int total) {
    return '$shown / $total dòng';
  }

  @override
  String get tableSelectColumn => 'Chọn';

  @override
  String get tableActionsColumn => 'Thao tác';

  @override
  String tableColumnSemantics(String label) {
    return 'Cột $label';
  }

  @override
  String get tableSortNone => 'Chưa sắp xếp';

  @override
  String get tableSortAsc => 'Đã sắp xếp tăng dần';

  @override
  String get tableSortDesc => 'Đã sắp xếp giảm dần';

  @override
  String get tableSortHint => 'Nhấn: tăng dần → giảm dần → thứ tự ban đầu';

  @override
  String csvSaved(String filename, int rows) {
    return 'Đã lưu $filename ($rows dòng)';
  }

  @override
  String get fileSaveUnsupported =>
      'Thiết bị này không hỗ trợ lưu tệp — hãy tải trên web';

  @override
  String downloadSaved(String name, int bytes) {
    return 'Đã lưu $name ($bytes bytes)';
  }

  @override
  String downloadNotSaved(String name, int bytes) {
    return '$name $bytes bytes (thiết bị này không hỗ trợ lưu — hãy tải trên web)';
  }

  @override
  String get projectPickerLabel => 'Dự án';

  @override
  String get roleGateThisScreen => 'Màn hình này';

  @override
  String roleGateDenied(String what, String roles) {
    return '$what chỉ dành cho vai trò $roles';
  }

  @override
  String get chartLine => 'Biểu đồ đường';

  @override
  String chartXAxis(String first, String last, int count) {
    return 'Trục ngang $first đến $last ($count điểm).';
  }

  @override
  String chartSeriesEmpty(String label) {
    return '$label: không có giá trị.';
  }

  @override
  String chartSeries(
    String label,
    int count,
    String first,
    String last,
    String min,
    String max,
  ) {
    return '$label: $count điểm, đầu $first, cuối $last, nhỏ nhất $min, lớn nhất $max.';
  }

  @override
  String get errNetworkTitle => 'Không thể kết nối máy chủ';

  @override
  String get errNetworkDetail =>
      'Không kết nối được backend. Hãy kiểm tra máy chủ có đang chạy và mạng có hoạt động không.';

  @override
  String get errStatus400 => 'Yêu cầu không hợp lệ';

  @override
  String get errStatus401 => 'Cần đăng nhập (phiên đã hết hạn)';

  @override
  String get errStatus403 => 'Bạn không có quyền thực hiện thao tác này';

  @override
  String get errStatus404 => 'Không tìm thấy đối tượng';

  @override
  String get errStatus409 =>
      'Trạng thái không khớp hoặc người khác đã thay đổi trước. Hãy tải lại rồi thử lại';

  @override
  String get errStatus412 =>
      'Phiên bản (ETag) không khớp. Hãy tải lại rồi thử lại';

  @override
  String get errStatus422 => 'Vi phạm quy tắc nghiệp vụ';

  @override
  String get errStatus428 => 'Cần phiên bản (If-Match)';

  @override
  String get errStatus429 => 'Quá nhiều yêu cầu. Hãy thử lại sau ít phút';

  @override
  String get errStatus5xx => 'Lỗi máy chủ. Hãy thử lại sau ít phút';

  @override
  String get errServerTextNote => 'Chi tiết là thông báo gốc từ máy chủ';

  @override
  String get navGroupCommon => 'Chung';

  @override
  String get navGroupG1 => 'G1 Hiện trường · AI thị giác';

  @override
  String get navGroupG2 => 'G2 Báo cáo chẩn đoán · tiêu chuẩn';

  @override
  String get navGroupG3 => 'G3 Tài chính · kế toán · kiểm toán';

  @override
  String get navGroupG4 => 'G4 Kinh doanh · báo giá · khách hàng';

  @override
  String get navGroupG5 => 'G5 Nhân lực · tài nguyên';

  @override
  String get navGroupG6 => 'G6 Giám sát · phá dỡ';

  @override
  String get navHome => 'Bảng điều khiển';

  @override
  String get navInbox => 'Việc của tôi';

  @override
  String get navProjects => 'Dự án';

  @override
  String get navAdminSalesGroup => 'Quản trị › Nhóm trưởng kinh doanh';

  @override
  String get navAdminQaReviewers => 'Quản trị › Người rà soát QA';

  @override
  String get navAdminLaborRates => 'Quản trị › Đơn giá nhân công chuẩn';

  @override
  String get navFld => 'Khảo sát hiện trường (quản lý)';

  @override
  String get navFldField => 'Ghi nhận khảo sát hiện trường (ngoại tuyến)';

  @override
  String get navFldSetup => 'Thiết lập đợt khảo sát · khu vực';

  @override
  String get navAip => 'AI Job · mô hình · đề xuất';

  @override
  String get navAipCrackReview => 'Rà soát vết nứt bằng AI';

  @override
  String get navDefectTrend => 'Theo dõi diễn biến khuyết tật';

  @override
  String get navAipLabeling => 'Công việc gán nhãn vết nứt';

  @override
  String get navAipLabelReview => 'Kiểm duyệt nhãn · phân công';

  @override
  String get navDrone => 'Kiểm tra bằng drone · kế hoạch bay';

  @override
  String get navFacBuildings => 'Công trình';

  @override
  String get navFacDues => 'Kiểm định đến hạn';

  @override
  String get navReports => 'Báo cáo · rà soát QAR';

  @override
  String get navQarAiReview => 'Kết quả rà soát AI (QA)';

  @override
  String get navRptGlossary => 'Thuật ngữ báo cáo (đa ngôn ngữ)';

  @override
  String get navFcdCases => 'Hàng đợi rà soát thẻ công ty';

  @override
  String get navFcdImports => 'Nhập dữ liệu thẻ công ty · trùng lặp';

  @override
  String get navFcdRulesets => 'Bộ quy tắc phát hiện (4-eyes)';

  @override
  String get navFcdCards => 'Danh sách thẻ công ty';

  @override
  String get navCstPeriods => 'Kỳ kế toán chi phí · đối chiếu';

  @override
  String get navCstLedger => 'Sổ cái chi phí · EVM';

  @override
  String get navCstFxRates => 'Chi phí đa tiền tệ · tỷ giá';

  @override
  String get navSalPipeline => 'Pipeline kinh doanh · gói thầu';

  @override
  String get navSalEstimates => 'Cơ hội kinh doanh · báo giá';

  @override
  String get navSalDueLeads => 'Lead tự động từ kiểm định đến hạn';

  @override
  String get navPortal => 'Cổng khách hàng (chỉ dành cho khách hàng, /portal)';

  @override
  String get navHrqTimesheets => 'Bảng chấm công';

  @override
  String get navHrqPeople => 'Nhân sự · chứng chỉ';

  @override
  String get navHrqCompliance => 'Điều kiện đăng ký · dự báo';

  @override
  String get navHrqMonthClose => 'Khóa sổ tháng HRQ';

  @override
  String get navHrqStandardWorkplace =>
      'Chỉ số việc làm tại nơi làm việc tiêu chuẩn';

  @override
  String get navEqpEquipment => 'Thiết bị · hiệu chuẩn';

  @override
  String get navEqpReservations => 'Đặt trước · xuất thiết bị';

  @override
  String get navDem => 'Phá dỡ · giám sát';

  @override
  String get navDemLogs => 'Nhật ký giám sát · đính chính';

  @override
  String get ptlTitle => 'Cổng khách hàng';

  @override
  String ptlTitleWithName(String name) {
    return 'Cổng khách hàng · $name';
  }

  @override
  String get ptlNavBuildings => 'Công trình của tôi';

  @override
  String get ptlNavReports => 'Báo cáo đã bàn giao';

  @override
  String get ptlNavRequests => 'Yêu cầu dịch vụ';

  @override
  String get ptlNavNotifications => 'Thông báo';

  @override
  String get ptlSectionBuildings => 'Công trình';

  @override
  String get ptlColBuilding => 'Tòa nhà';

  @override
  String get ptlColAddress => 'Địa chỉ';

  @override
  String get ptlColSafetyGrade => 'Cấp an toàn';

  @override
  String get ptlColNextInspection => 'Lần kiểm tra tới';

  @override
  String get ptlColStatus => 'Trạng thái';

  @override
  String get ptlSectionSchedule => 'Lịch kiểm tra';

  @override
  String get ptlColInspectionType => 'Loại kiểm tra';

  @override
  String get ptlColDueDate => 'Ngày đến hạn';

  @override
  String get ptlReportsWatermark =>
      'Mỗi lần tải xuống, PDF được đóng dấu mã khách hàng, thời điểm và số lượt tải (watermark).';

  @override
  String get ptlSectionReports => 'Báo cáo';

  @override
  String get ptlColTitle => 'Tiêu đề';

  @override
  String get ptlColType => 'Loại';

  @override
  String get ptlColInspectionDate => 'Ngày kiểm tra';

  @override
  String get ptlColDelivered => 'Bàn giao';

  @override
  String get ptlDownloadPdf => 'Tải PDF';

  @override
  String get ptlNewRequest => 'Yêu cầu mới';

  @override
  String get ptlFieldKind => 'Loại yêu cầu';

  @override
  String get ptlFieldFacility => 'Công trình';

  @override
  String get ptlFacilityNone => '(Không chọn)';

  @override
  String get ptlFieldReason => 'Lý do (kiểm tra khẩn cấp)';

  @override
  String get ptlFieldDescription => 'Nội dung';

  @override
  String get ptlFieldContact => 'Người liên hệ';

  @override
  String get ptlSubmitRequest => 'Gửi yêu cầu';

  @override
  String ptlRequestAccepted(String kind, String status) {
    return 'Đã tiếp nhận $kind — $status';
  }

  @override
  String get ptlSectionRequestHistory => 'Lịch sử yêu cầu';

  @override
  String get ptlColReceived => 'Tiếp nhận';

  @override
  String get ptlColTime => 'Thời gian';

  @override
  String get ptlColCategory => 'Phân loại';

  @override
  String get ptlColRead => 'Đã đọc';

  @override
  String get ptlUnread => 'Chưa đọc';

  @override
  String get ptlMarkRead => 'Đánh dấu đã đọc';

  @override
  String get ptlMarkedRead => 'Đã đánh dấu là đã đọc';

  @override
  String get lblAdminSalesGroupSalesLead =>
      'Trưởng nhóm kinh doanh (hạn mức chiết khấu 10%)';

  @override
  String get lblAdminRateStatusDraft => 'Chờ phê duyệt';

  @override
  String get lblAdminRateStatusApproved => 'Đã phê duyệt';

  @override
  String get lblAdminRateStatusRejected => 'Bị trả lại';

  @override
  String get lblAdminGradeJunior => 'Sơ cấp';

  @override
  String get lblAdminGradeInter => 'Trung cấp';

  @override
  String get lblAdminGradeSenior => 'Cao cấp';

  @override
  String get lblAdminGradeMaster => 'Đặc cấp';

  @override
  String get lblAipJobStatusQueued => 'Đang chờ';

  @override
  String get lblAipJobStatusRunning => 'Đang chạy';

  @override
  String get lblAipJobStatusSucceeded => 'Thành công';

  @override
  String get lblAipJobStatusFailed => 'Thất bại (sẽ thử lại)';

  @override
  String get lblAipJobStatusDead => 'Đã dừng (DEAD)';

  @override
  String get lblAipJobStatusPreempted => 'Bị chiếm quyền';

  @override
  String get lblAipJobStatusCancelled => 'Đã hủy';

  @override
  String get lblAipServiceCrackDetect => 'Phát hiện vết nứt';

  @override
  String get lblAipServiceCrackMeasure => 'Đo vết nứt';

  @override
  String get lblAipServiceReportDraft => 'Bản nháp báo cáo';

  @override
  String get lblAipServiceReportReview => 'Rà soát QAR';

  @override
  String get lblAipServiceKbSearch => 'Tìm kiếm tri thức';

  @override
  String get lblAipStageTrained => 'Đã huấn luyện';

  @override
  String get lblAipStageEvaluated => 'Đã đánh giá';

  @override
  String get lblAipStageRejected => 'Không qua cổng kiểm định';

  @override
  String get lblAipStageShadow => 'Shadow';

  @override
  String get lblAipStageCanary => 'Canary';

  @override
  String get lblAipStageProduction => 'Production';

  @override
  String get lblAipStageRolledBack => 'Đã rollback';

  @override
  String get lblAipStageArchived => 'Đã lưu trữ';

  @override
  String get lblAipSuggStatusSuggested => 'Chờ quyết định';

  @override
  String get lblAipSuggStatusAccepted => 'Đã chấp nhận';

  @override
  String get lblAipSuggStatusModified => 'Chấp nhận có sửa đổi';

  @override
  String get lblAipSuggStatusRejected => 'Đã từ chối';

  @override
  String get lblAipSuggStatusExpired => 'Đã hết hạn';

  @override
  String get lblAipRejectReasonsFalsePositive =>
      'Phát hiện sai (không phải vết nứt)';

  @override
  String get lblAipRejectReasonsWrongType => 'Sai loại khuyết tật';

  @override
  String get lblAipRejectReasonsWidthOff => 'Sai giá trị bề rộng';

  @override
  String get lblAipRejectReasonsGeometryOff => 'Sai vị trí · hình dạng';

  @override
  String get lblCoreProjectStatusPlanned => 'Kế hoạch';

  @override
  String get lblCoreProjectStatusInProgress => 'Đang thực hiện';

  @override
  String get lblCoreProjectStatusFieldDone => 'Xong hiện trường';

  @override
  String get lblCoreProjectStatusReporting => 'Đang lập báo cáo';

  @override
  String get lblCoreProjectStatusInReview => 'Đang rà soát';

  @override
  String get lblCoreProjectStatusDelivered => 'Đã bàn giao';

  @override
  String get lblCoreProjectStatusClosed => 'Đã kết thúc';

  @override
  String get lblCoreProjectStatusCancelled => 'Đã hủy';

  @override
  String get lblCoreRoleInProjectResp => 'Chịu trách nhiệm';

  @override
  String get lblCoreRoleInProjectPart => 'Tham gia';

  @override
  String get lblCoreRoleInProjectQa => 'Chất lượng';

  @override
  String get lblCoreRoleInProjectSupport => 'Hỗ trợ';

  @override
  String get lblCorePeriodStatusOpen => 'Đang mở';

  @override
  String get lblCorePeriodStatusClosing => 'Đang khóa sổ';

  @override
  String get lblCorePeriodStatusClosed => 'Đã khóa sổ';

  @override
  String get lblCorePeriodStatusReopened => 'Đã mở lại';

  @override
  String get lblCoreCloseBlockerHrqMonthNotClosed =>
      'HRQ chưa khóa tháng (cần xác nhận ngày công timesheet)';

  @override
  String get lblCoreCloseBlockerMandayNotReconciled =>
      'Chưa có kết quả đối chiếu ngày công HRQ↔CST';

  @override
  String get lblCoreCloseBlockerMandayReconciliationMismatch =>
      'Đối chiếu ngày công HRQ↔CST không khớp (MISMATCH)';

  @override
  String get lblCoreCorrectionRoleOriginal => 'Trước điều chỉnh';

  @override
  String get lblCoreCorrectionRoleReversal => 'Bút toán đảo';

  @override
  String get lblCoreCorrectionRoleReplacement => 'Sau điều chỉnh';

  @override
  String get lblDemPackageTypeDemPlan => 'Kế hoạch phá dỡ';

  @override
  String get lblDemPackageTypeDemSafety => 'An toàn phá dỡ';

  @override
  String get lblDemPackageTypeDemTemp => 'Công trình tạm';

  @override
  String get lblDemPackageTypeDemSupervision => 'Giám sát phá dỡ';

  @override
  String get lblDemPackageTypeStrDesign => 'Thiết kế kết cấu';

  @override
  String get lblDemPackageTypeStrReview => 'Thẩm tra kết cấu';

  @override
  String get lblDemPackageTypeStrSupervision => 'Giám sát kết cấu';

  @override
  String get lblDemPackageTypeVe => 'VE';

  @override
  String get lblDemProjectStatusDraft => 'Bản nháp';

  @override
  String get lblDemProjectStatusPlanning => 'Lập kế hoạch';

  @override
  String get lblDemProjectStatusReviewing => 'Đang rà soát';

  @override
  String get lblDemProjectStatusPermitPending => 'Chờ giấy phép';

  @override
  String get lblDemProjectStatusInProgress => 'Đang thi công';

  @override
  String get lblDemProjectStatusSuspended => 'Tạm dừng';

  @override
  String get lblDemProjectStatusCompleting => 'Báo cáo hoàn thành';

  @override
  String get lblDemProjectStatusClosed => 'Đã kết thúc';

  @override
  String get lblDemPhaseTemporary => 'Công trình tạm';

  @override
  String get lblDemPhaseAsbestosCheck => 'Kiểm tra amiăng';

  @override
  String get lblDemPhaseUpperDemolition => 'Phá dỡ phần trên';

  @override
  String get lblDemPhaseLowerDemolition => 'Phá dỡ phần dưới';

  @override
  String get lblDemPhaseDebrisOut => 'Vận chuyển phế thải';

  @override
  String get lblDemRevisionStatusWip => 'Đang soạn';

  @override
  String get lblDemRevisionStatusInternalReview => 'Rà soát nội bộ';

  @override
  String get lblDemRevisionStatusApproved => 'Đã phê duyệt';

  @override
  String get lblDemRevisionStatusIssued => 'Đã phát hành';

  @override
  String get lblDemRevisionStatusSuperseded => 'Đã bị thay thế';

  @override
  String get lblDemPurposeForReview => 'Để rà soát';

  @override
  String get lblDemPurposeForApproval => 'Để phê duyệt';

  @override
  String get lblDemPurposeForConstruction => 'Để thi công';

  @override
  String get lblDemCommentStatusOpen => 'Chưa xử lý';

  @override
  String get lblDemCommentStatusResponded => 'Đã phản hồi';

  @override
  String get lblDemCommentStatusAccepted => 'Đã chấp nhận';

  @override
  String get lblDemCommentStatusRejected => 'Yêu cầu xem xét lại';

  @override
  String get lblDemCommentStatusClosed => 'Đã đóng';

  @override
  String get lblDemAmendableFieldsRemarks => 'Ghi chú đặc biệt';

  @override
  String get lblDemAmendableFieldsProgressPct => 'Tiến độ (%)';

  @override
  String get lblDemAmendableFieldsWorkersCount => 'Số công nhân';

  @override
  String get lblDemAmendableFieldsPhaseCode => 'Công đoạn';

  @override
  String get lblDemAmendableFieldsWeather => 'Thời tiết';

  @override
  String get lblDemAmendableFieldsEquipment => 'Thiết bị';

  @override
  String get lblDemAmendableFieldsChecklist => 'Bảng kiểm tra';

  @override
  String get lblDemAmendmentStatusApplied => 'Đã áp dụng';

  @override
  String get lblDemAmendmentStatusPending => 'Chờ phê duyệt';

  @override
  String get lblDemAmendmentStatusRejected => 'Bị trả lại';

  @override
  String get lblDemAmendmentStatusApproved => 'Đã phê duyệt · áp dụng';

  @override
  String get lblEqpEquipmentStatusRegistered => 'Đã đăng ký (chưa hiệu chuẩn)';

  @override
  String get lblEqpEquipmentStatusAvailable => 'Sẵn sàng';

  @override
  String get lblEqpEquipmentStatusReserved => 'Đã đặt trước';

  @override
  String get lblEqpEquipmentStatusCheckedOut => 'Đang mượn ra';

  @override
  String get lblEqpEquipmentStatusCalDue => 'Cần hiệu chuẩn';

  @override
  String get lblEqpEquipmentStatusInCalibration => 'Đang hiệu chuẩn';

  @override
  String get lblEqpEquipmentStatusBroken => 'Hỏng';

  @override
  String get lblEqpEquipmentStatusInRepair => 'Đang sửa chữa';

  @override
  String get lblEqpEquipmentStatusLost => 'Bị mất';

  @override
  String get lblEqpEquipmentStatusDisposed => 'Đã thanh lý';

  @override
  String get lblEqpCalStatusValid => 'Hiệu chuẩn còn hiệu lực';

  @override
  String get lblEqpCalStatusDueSoon => 'Sắp đến hạn hiệu chuẩn';

  @override
  String get lblEqpCalStatusExpired => 'Hiệu chuẩn hết hạn';

  @override
  String get lblEqpCalStatusFailed => 'Hiệu chuẩn không đạt';

  @override
  String get lblEqpCalStatusNone => 'Chưa có lịch sử hiệu chuẩn';

  @override
  String get lblEqpCalStatusNotRequired => 'Không cần hiệu chuẩn';

  @override
  String get lblEqpReservationStatusRequested => 'Chờ phê duyệt';

  @override
  String get lblEqpReservationStatusConfirmed => 'Đã xác nhận';

  @override
  String get lblEqpReservationStatusRejected => 'Bị trả lại';

  @override
  String get lblEqpReservationStatusInUse => 'Đang sử dụng';

  @override
  String get lblEqpReservationStatusCancelled => 'Đã hủy';

  @override
  String get lblEqpReservationStatusExpired => 'Đã hết hạn';

  @override
  String get lblEqpReservationStatusReturned => 'Đã trả';

  @override
  String get lblEqpReservationStatusOverdue => 'Trả trễ hạn';

  @override
  String get lblFacBuildingStatusDraft => 'Bản nháp (nhập tay)';

  @override
  String get lblFacBuildingStatusVerified => 'Đã đối chiếu sổ đăng ký';

  @override
  String get lblFacBuildingStatusClassified => 'Đã phân loại';

  @override
  String get lblFacBuildingStatusActive => 'Đang vận hành';

  @override
  String get lblFacBuildingStatusReclassifyRequired => 'Cần phân loại lại';

  @override
  String get lblFacBuildingStatusMerged => 'Đã gộp';

  @override
  String get lblFacBuildingStatusDemolished => 'Đã phá dỡ';

  @override
  String get lblFacBuildingStatusInactive => 'Ngừng hoạt động';

  @override
  String get lblFacDataSourceRegister => 'Sổ đăng ký công trình';

  @override
  String get lblFacDataSourceManual => 'Nhập tay';

  @override
  String get lblFacDataSourceMigration => 'Chuyển đổi dữ liệu';

  @override
  String get lblFacLookupFailureAddressNotFound => 'Không tìm thấy địa chỉ';

  @override
  String get lblFacLookupFailureNotConfigured => 'Chưa cấu hình API công';

  @override
  String get lblFacLookupFailureApiError => 'Lỗi API công';

  @override
  String get lblFacLookupFailureTimeout => 'API công hết thời gian chờ';

  @override
  String get lblFacLookupFailureHttp5xx => 'API công gặp sự cố';

  @override
  String get lblFacLookupFailureQuotaExceeded => 'Vượt hạn mức gọi API công';

  @override
  String get lblFacInspectionTypeRegular => 'Kiểm tra an toàn định kỳ';

  @override
  String get lblFacInspectionTypeDetailed => 'Kiểm tra an toàn chi tiết';

  @override
  String get lblFacInspectionTypePrecisionDiag =>
      'Chẩn đoán an toàn chuyên sâu';

  @override
  String get lblFacInspectionTypeEmergency => 'Kiểm tra an toàn khẩn cấp';

  @override
  String get lblFacInspectionTypeBmaCheck => 'Kiểm tra quản lý công trình';

  @override
  String get lblFacDueStatusScheduled => 'Đã lên lịch';

  @override
  String get lblFacDueStatusApproaching180 => 'Trước 180 ngày';

  @override
  String get lblFacDueStatusApproaching90 => 'Trước 90 ngày';

  @override
  String get lblFacDueStatusApproaching30 => 'Trước 30 ngày';

  @override
  String get lblFacDueStatusOverdue => 'Quá hạn';

  @override
  String get lblFacDueStatusContracted => 'Đã ký hợp đồng';

  @override
  String get lblFcdGradeHigh => 'Rủi ro cao';

  @override
  String get lblFcdGradeExplain => 'Cần giải trình';

  @override
  String get lblFcdGradeWatch => 'Theo dõi';

  @override
  String get lblFcdGradeNormal => 'Bình thường';

  @override
  String get lblFcdCaseStatusOpen => 'Đang mở';

  @override
  String get lblFcdCaseStatusExplanationRequested => 'Đã yêu cầu giải trình';

  @override
  String get lblFcdCaseStatusOverdue => 'Quá hạn';

  @override
  String get lblFcdCaseStatusSubmitted => 'Đã nộp giải trình';

  @override
  String get lblFcdCaseStatusSupplementRequested => 'Yêu cầu bổ sung';

  @override
  String get lblFcdCaseStatusEscalated => 'Đã chuyển cấp trên';

  @override
  String get lblFcdCaseStatusResolvedLegit => 'Kết luận: hợp lệ';

  @override
  String get lblFcdCaseStatusResolvedMisuse => 'Kết luận: sử dụng sai';

  @override
  String get lblFcdCaseStatusRecovery => 'Thu hồi';

  @override
  String get lblFcdCaseStatusClosed => 'Đã đóng';

  @override
  String get lblFcdLabelLegit => 'Sử dụng hợp lệ';

  @override
  String get lblFcdLabelFalsePositive => 'Phát hiện sai';

  @override
  String get lblFcdLabelMinorViolation => 'Vi phạm nhẹ';

  @override
  String get lblFcdLabelMisuse => 'Sử dụng sai mục đích';

  @override
  String get lblFcdBatchStatusUploaded => 'Đã tải lên';

  @override
  String get lblFcdBatchStatusParsed => 'Đã phân tích';

  @override
  String get lblFcdBatchStatusNeedsMapping => 'Cần ánh xạ';

  @override
  String get lblFcdBatchStatusValidated => 'Đã kiểm tra (chưa xác nhận)';

  @override
  String get lblFcdBatchStatusCommitted => 'Đã xác nhận';

  @override
  String get lblFcdBatchStatusDiscarded => 'Đã hủy bỏ';

  @override
  String get lblFcdBatchStatusRolledBack => 'Đã hoàn tác';

  @override
  String get lblFcdBatchStatusPartiallyRolledBack => 'Đã hoàn tác một phần';

  @override
  String get lblFcdBatchStatusFailed => 'Thất bại';

  @override
  String get lblFcdCardTypePersonalAssigned => 'Cấp cho cá nhân';

  @override
  String get lblFcdCardTypeShared => 'Dùng chung (cho mượn)';

  @override
  String get lblFldSurveyTypeRegular => 'Kiểm tra định kỳ';

  @override
  String get lblFldSurveyTypePreciseInspection => 'Kiểm tra chi tiết';

  @override
  String get lblFldSurveyTypePreciseDiagnosis => 'Chẩn đoán chuyên sâu';

  @override
  String get lblFldSurveyTypeAdjacentPre => 'Khảo sát lân cận trước thi công';

  @override
  String get lblFldSurveyTypeAdjacentPost => 'Khảo sát lân cận sau thi công';

  @override
  String get lblFldSurveyTypeDemolition => 'Phá dỡ';

  @override
  String get lblFldZoneStatusNotStarted => 'Chưa bắt đầu';

  @override
  String get lblFldZoneStatusInProgress => 'Đang khảo sát';

  @override
  String get lblFldZoneStatusLocked => 'Đã khóa';

  @override
  String get lblFldLockIssueRequiredMissing => 'Thiếu số đo bắt buộc';

  @override
  String get lblFldLockIssueOpenConflict => 'Xung đột chưa giải quyết';

  @override
  String get lblFldLockIssueAiSuggestionPending => 'Đề xuất AI chưa quyết định';

  @override
  String get lblFldLockIssuePhotoRejected => 'Xác minh ảnh thất bại';

  @override
  String get lblFldResolutionKeepServer => 'Giữ giá trị máy chủ';

  @override
  String get lblFldResolutionKeepClient => 'Dùng giá trị thiết bị';

  @override
  String get lblFldResolutionMerge => 'Nhập giá trị thủ công (gộp)';

  @override
  String get lblFldUploadStatePending => 'Chờ tải lên';

  @override
  String get lblFldUploadStateUploading => 'Đang tải lên';

  @override
  String get lblFldUploadStateVerified => 'Đã xác minh hash';

  @override
  String get lblFldUploadStateRejected => 'Xác minh thất bại (tải lại)';

  @override
  String get lblHrqWorkTypeField => 'Hiện trường';

  @override
  String get lblHrqWorkTypeOffice => 'Văn phòng';

  @override
  String get lblHrqWorkTypeReport => 'Báo cáo';

  @override
  String get lblHrqWorkTypeTravel => 'Di chuyển công tác';

  @override
  String get lblHrqWorkTypeReview => 'Rà soát';

  @override
  String get lblHrqWorkTypeLabeling => 'Gán nhãn';

  @override
  String get lblHrqTsStatusDraft => 'Lưu tạm';

  @override
  String get lblHrqTsStatusSubmitted => 'Đã nộp';

  @override
  String get lblHrqTsStatusApproved => 'Đã phê duyệt';

  @override
  String get lblHrqTsStatusLocked => 'Đã khóa sổ';

  @override
  String get lblHrqTsStatusSuperseded => 'Đã điều chỉnh';

  @override
  String get lblHrqCredStatusPending => 'Chờ phê duyệt';

  @override
  String get lblHrqCredStatusValid => 'Còn hiệu lực';

  @override
  String get lblHrqCredStatusExpiring => 'Sắp hết hạn';

  @override
  String get lblHrqCredStatusExpired => 'Đã hết hạn';

  @override
  String get lblHrqCredStatusRejected => 'Bị trả lại';

  @override
  String get lblHrqCredStatusSuperseded => 'Đã bị thay thế';

  @override
  String get lblHrqCredStatusRevoked => 'Đã thu hồi';

  @override
  String get lblHrqGradeJunior => 'Sơ cấp';

  @override
  String get lblHrqGradeInter => 'Trung cấp';

  @override
  String get lblHrqGradeSenior => 'Cao cấp';

  @override
  String get lblHrqGradeMaster => 'Đặc cấp';

  @override
  String get lblPtlKindQuote => 'Yêu cầu báo giá';

  @override
  String get lblPtlKindEmergency => 'Kiểm tra khẩn cấp';

  @override
  String get lblPtlKindReinspection => 'Kiểm tra lại';

  @override
  String get lblPtlKindVerifyRepair => 'Xác nhận sửa chữa';

  @override
  String get lblPtlReasonEarthquake => 'Động đất';

  @override
  String get lblPtlReasonFire => 'Hỏa hoạn';

  @override
  String get lblPtlReasonCrackGrowth => 'Vết nứt phát triển';

  @override
  String get lblPtlReasonLeak => 'Rò rỉ nước';

  @override
  String get lblPtlReasonOther => 'Khác';

  @override
  String get lblRptReportTypeRtReg => 'Kiểm tra an toàn định kỳ';

  @override
  String get lblRptReportTypeRtPrc => 'Kiểm tra an toàn chi tiết';

  @override
  String get lblRptReportTypeRtPsd => 'Chẩn đoán an toàn chuyên sâu';

  @override
  String get lblRptReportTypeRtEmg => 'Kiểm tra an toàn khẩn cấp';

  @override
  String get lblRptReportTypeRtBld => 'Kiểm tra công trình';

  @override
  String get lblRptReportTypeRtSei => 'Đánh giá khả năng kháng chấn';

  @override
  String get lblRptReportTypeRtAdjPre => 'Khảo sát lân cận trước thi công';

  @override
  String get lblRptReportTypeRtAdjPost => 'Khảo sát lân cận sau thi công';

  @override
  String get lblRptReportTypeRtDem => 'Giám sát phá dỡ';

  @override
  String get lblRptIndicatorCrackWidthMm => 'Bề rộng vết nứt lớn nhất';

  @override
  String get lblRptIndicatorSpallM2PerMember =>
      'Diện tích bong tróc · bong lở (mỗi cấu kiện)';

  @override
  String get lblRptIndicatorRebarExposureRatio => 'Tỷ lệ cốt thép lộ';

  @override
  String get lblSalStageLead => 'Tiềm năng';

  @override
  String get lblSalStageQualifying => 'Đánh giá';

  @override
  String get lblSalStageProposing => 'Đề xuất';

  @override
  String get lblSalStageNegotiating => 'Đàm phán';

  @override
  String get lblSalStageBidding => 'Chuẩn bị dự thầu';

  @override
  String get lblSalStageBidApproved => 'Đã duyệt dự thầu';

  @override
  String get lblSalStageSubmitted => 'Đã nộp';

  @override
  String get lblSalStageWon => 'Trúng thầu';

  @override
  String get lblSalStageLost => 'Trượt thầu';

  @override
  String get lblSalStageDropped => 'Đã dừng';

  @override
  String get lblSalStageContracted => 'Đã ký hợp đồng';

  @override
  String get lblSalEstimateStatusDraft => 'Đang soạn';

  @override
  String get lblSalEstimateStatusPendingApproval => 'Chờ duyệt chiết khấu';

  @override
  String get lblSalEstimateStatusIssued => 'Đã phát hành';

  @override
  String get lblSalEstimateStatusSent => 'Đã gửi';

  @override
  String get lblSalEstimateStatusAccepted => 'Đã chấp nhận';

  @override
  String get lblSalEstimateStatusRejected => 'Đã từ chối';

  @override
  String get lblSalEstimateStatusSuperseded => 'Đã bị thay thế';

  @override
  String get lblSalEstimateStatusExpired => 'Đã hết hạn';

  @override
  String get lblSalLostReasonPrice => 'Giá';

  @override
  String get lblSalLostReasonPerformance => 'Thành tích';

  @override
  String get lblSalLostReasonStaff => 'Nhân lực';

  @override
  String get lblSalLostReasonSchedule => 'Tiến độ';

  @override
  String get lblSalLostReasonCompetitor => 'Đối thủ';

  @override
  String get lblSalLostReasonOther => 'Khác';

  @override
  String get lblSalNoticeStatusNew => 'Mới';

  @override
  String get lblSalNoticeStatusWatching => 'Đang theo dõi';

  @override
  String get lblSalNoticeStatusIgnored => 'Đã loại';

  @override
  String get lblSalNoticeStatusConverted => 'Đã chuyển thành cơ hội';

  @override
  String get lblSalNoticeStatusSuperseded => 'Đã đính chính (lần trước)';

  @override
  String get lblSalNoticeStatusCancelled => 'Đã hủy';

  @override
  String get lblSalCapabilitySimilarPerformance =>
      'Thành tích dự án tương tự (5 năm)';

  @override
  String get lblSalCapabilityEngineers => 'Kỹ sư hiện có';

  @override
  String get lblSalCapabilityCredit => 'Xếp hạng tín dụng';

  @override
  String get lblSalCapabilityBonusDisabledStd =>
      'Điểm cộng — nơi làm việc tiêu chuẩn cho người khuyết tật';

  @override
  String get lblAuthRoleExec => 'Lãnh đạo';

  @override
  String get lblAuthRoleSales => 'Kinh doanh';

  @override
  String get lblAuthRolePm => 'Kỹ sư chịu trách nhiệm';

  @override
  String get lblAuthRoleEng => 'Kỹ sư tham gia';

  @override
  String get lblAuthRoleQa => 'Người rà soát chất lượng';

  @override
  String get lblAuthRoleAdmin => 'Hỗ trợ quản lý';

  @override
  String get lblAuthRoleLabeler => 'Người gán nhãn';

  @override
  String get lblAuthRoleCustomer => 'Khách hàng';

  @override
  String get lblAuthRoleSysadmin => 'Quản trị hệ thống';

  @override
  String get lblAuthRoleEmployee => 'Nhân viên';

  @override
  String get lblAuthRoleFin => 'Tài chính';

  @override
  String get lblAuthRoleAuditor => 'Kiểm toán viên';

  @override
  String get lblRptRevStepsDraft => 'Bản nháp';

  @override
  String get lblRptRevStepsSnapshotFrozen => 'Đã cố định snapshot';

  @override
  String get lblRptRevStepsComposing => 'Đang soạn';

  @override
  String get lblRptRevStepsInReview => 'Rà soát QAR';

  @override
  String get lblRptRevStepsApproved => 'Đã phê duyệt';

  @override
  String get lblRptRevStepsPublished => 'Đã phát hành';

  @override
  String get lblRptRevStepsDelivered => 'Đã bàn giao';

  @override
  String get lblQarReviewStepsSelfCheck => 'Tự kiểm tra';

  @override
  String get lblQarReviewStepsSubmitted => 'Đã nộp';

  @override
  String get lblQarReviewStepsAiReviewing => 'AI rà soát';

  @override
  String get lblQarReviewStepsQaReviewing => 'QA rà soát';

  @override
  String get lblQarReviewStepsPendingApproval =>
      'Kỹ sư chịu trách nhiệm phê duyệt';

  @override
  String get lblQarReviewStepsApproved => 'Đã phê duyệt';

  @override
  String get lblFldDefectTypesCrk => 'Vết nứt (width_mm · length_m)';

  @override
  String get lblFldDefectTypesSpl => 'Bong tróc (area_m2)';

  @override
  String get lblFldDefectTypesSpa => 'Bong lở (area_m2)';

  @override
  String get lblFldDefectTypesRbx => 'Cốt thép lộ (length_m)';

  @override
  String get lblFldDefectTypesCor => 'Ăn mòn (area_m2)';

  @override
  String get lblFldDefectTypesEff => 'Vệt muối trắng (area_m2)';

  @override
  String get lblFldDefectTypesLek => 'Rò rỉ nước (area_m2)';

  @override
  String get lblFldDefectTypesHcb => 'Rỗ tổ ong (area_m2)';

  @override
  String get lblFldDefectTypesDef => 'Võng (deflection_mm)';

  @override
  String get lblFldDefectTypesTlt => 'Nghiêng (tilt_permil)';

  @override
  String get lblFldDefectTypesDmg => 'Hư hỏng (area_m2 hoặc count)';

  @override
  String get lblFldDefectTypesFin => 'Vật liệu hoàn thiện (area_m2)';

  @override
  String get navCstReceivables => 'Công nợ phải thu · đối chiếu ngân hàng';

  @override
  String get navCstDunning => 'Thông báo nhắc nợ (4-eyes)';

  @override
  String get cstAgingA => 'A 0–30 ngày';

  @override
  String get cstAgingB => 'B 31–60 ngày';

  @override
  String get cstAgingC => 'C 61–90 ngày';

  @override
  String get cstAgingD => 'D 91–180 ngày';

  @override
  String get cstAgingE => 'E từ 181 ngày';

  @override
  String cstEok(String amount) {
    return '$amount × 100 triệu KRW';
  }

  @override
  String get cstAsOf => 'Ngày chốt số liệu';

  @override
  String get cstApply => 'Tải';

  @override
  String get cstCsvExport => 'Tải CSV';

  @override
  String cstConflictReloaded(String detail) {
    return 'Người khác đã xử lý trước — danh sách đã được tải lại. ($detail)';
  }

  @override
  String get cstRcvTitle => 'Công nợ phải thu · đối chiếu ngân hàng (CST)';

  @override
  String get cstRcvWhat => 'Công nợ phải thu';

  @override
  String cstRcvBanner(String asOf) {
    return 'Số liệu tính đến $asOf. Khoản thu sau ngày chốt không được tính. Nhóm: A 0–30 · B 31–60 · C 61–90 · D 91–180 · E từ 181 ngày (D · E là đối tượng nhắc nợ).';
  }

  @override
  String get cstRcvAgingTitle => 'aging công nợ (số ngày từ khi phát hành)';

  @override
  String get cstRcvKpiTotal => 'Tổng còn phải thu';

  @override
  String get cstRcvKpiOverdue => 'Quá 90 ngày (D·E) — đối tượng nhắc nợ';

  @override
  String get cstRcvKpiCount => 'Số hóa đơn';

  @override
  String get cstColBucket => 'Nhóm';

  @override
  String get cstColCount => 'Số lượng';

  @override
  String get cstColOpenKrw => 'Còn phải thu (KRW)';

  @override
  String get cstColBar => 'Thanh';

  @override
  String cstRcvOpenTitle(String count) {
    return 'Hóa đơn còn phải thu ($count)';
  }

  @override
  String get cstColClient => 'Chủ đầu tư';

  @override
  String get cstColInvoiceNo => 'Số hóa đơn';

  @override
  String get cstColIssueDate => 'Ngày phát hành';

  @override
  String get cstColTotal => 'Tổng';

  @override
  String get cstColAllocated => 'Đã thu';

  @override
  String get cstColOpen => 'Còn phải thu';

  @override
  String get cstColAge => 'Số ngày';

  @override
  String get cstRcvCandTitle =>
      'Ứng viên ghép tiền về ↔ hóa đơn (điểm = số tiền 50 + tên 30 + ngày 20)';

  @override
  String get cstRcvMinScore => 'Điểm tối thiểu';

  @override
  String get cstRcvCandEmpty =>
      'Không có ứng viên — không còn khoản tiền về chưa phân bổ hoặc điểm thấp hơn ngưỡng.';

  @override
  String get cstColScore => 'Điểm';

  @override
  String get cstColClientInvoice => 'Chủ đầu tư · hóa đơn';

  @override
  String get cstColPayer => 'Tiền về (nội dung)';

  @override
  String get cstColValueDate => 'Ngày tiền về';

  @override
  String get cstColRemaining => 'Số dư tiền về';

  @override
  String cstRcvScoreTip(String amount, String name, String date) {
    return 'số tiền $amount + tên $name + ngày $date';
  }

  @override
  String get cstRcvPropose => 'Đề xuất';

  @override
  String cstRcvProposed(String score) {
    return 'Đã đăng ký đề xuất — điểm $score. Người khác (quản trị · lãnh đạo) sẽ xác nhận.';
  }

  @override
  String cstRcvPendingTitle(String count) {
    return 'Đề xuất chờ xác nhận ($count) — đề xuất của chính bạn bị loại khỏi danh sách';
  }

  @override
  String get cstRcvPendingEmpty => 'Không có đề xuất cần xác nhận.';

  @override
  String get cstColAllocAmount => 'Số tiền phân bổ';

  @override
  String get cstRcvConfirm => 'Xác nhận';

  @override
  String get cstRcvReject => 'Từ chối';

  @override
  String get cstRcvRejectReason => 'Lý do từ chối';

  @override
  String get cstRcvConfirmed => 'Đã xác nhận phân bổ — công nợ đã giảm';

  @override
  String get cstRcvRejected => 'Đã từ chối';

  @override
  String get cstUpTitle => 'Tải lên sao kê ngân hàng (CSV · XLSX)';

  @override
  String get cstUpNote =>
      'Chỉ nhập bí danh tài khoản (không nhận số tài khoản gốc). Tải lại cùng tệp thì mỗi dòng chỉ lưu một lần. Dòng tiền vào thành ứng viên ghép; dòng tiền ra vào mục \"Xác nhận tài khoản chi\" bên dưới.';

  @override
  String get cstUpAccount => 'Bí danh tài khoản';

  @override
  String get cstUpAccountHint => 'vd: IBK-vanhanh';

  @override
  String get cstUpPick => 'Chọn tệp';

  @override
  String get cstUpPickUnsupported =>
      'Thiết bị này chưa hỗ trợ chọn tệp — hãy tải lên từ web.';

  @override
  String get cstUpAccountRequired => 'Hãy nhập bí danh tài khoản trước';

  @override
  String get cstUpTooBig => 'Không thể tải lên tệp lớn hơn 50 MB';

  @override
  String cstUpPreviewTitle(String name, String size, String account) {
    return 'Xem trước — $name · $size · tài khoản $account';
  }

  @override
  String cstUpPreviewCsv(String rows) {
    return '$rows dòng đầu của CSV. Chưa gửi lên máy chủ; bấm Xác nhận để lưu.';
  }

  @override
  String get cstUpPreviewXlsx =>
      'XLSX do máy chủ đọc — bản xem trước chỉ hiện tên và dung lượng tệp. Bấm Xác nhận để lưu.';

  @override
  String get cstUpPreviewNotUtf8 =>
      'Không đọc được bằng UTF-8 (có thể là EUC-KR). Máy chủ sẽ nhận diện bảng mã.';

  @override
  String get cstUpConfirm => 'Xác nhận — tải lên';

  @override
  String get cstUpDiscard => 'Chọn lại';

  @override
  String cstUpDone(String lines, String registered, String replayed) {
    return 'Đã lưu $lines dòng sao kê · đăng ký $registered khoản tiền về ($replayed dòng tải lại)';
  }

  @override
  String get cstUpRows => 'Dòng đã đọc';

  @override
  String get cstUpInflow => 'Dòng tiền vào · đã đăng ký';

  @override
  String get cstUpOutflow => 'Dòng tiền ra';

  @override
  String get cstUpAuto => 'Tự xác nhận (chuyển nội bộ)';

  @override
  String get cstUpNeedsReview => 'Cần người kiểm tra';

  @override
  String cstUpMeta(
    String kind,
    String encoding,
    String header,
    String replayed,
    String skipped,
  ) {
    return 'Định dạng $kind · bảng mã $encoding · dòng tiêu đề $header · tải lại $replayed · bỏ qua $skipped';
  }

  @override
  String cstUpMismatch(String count, String rows) {
    return '$count dòng lệch số dư (số dòng $rows). Sao kê có thể bị đảo thứ tự hoặc thiếu dòng. Dữ liệu vẫn đã được lưu.';
  }

  @override
  String get cstBlTitle => 'Xác nhận tài khoản chi';

  @override
  String get cstBlNote =>
      'Người dùng xác nhận tài khoản do quy tắc đề xuất. Chuyển khoản nội bộ đã tự xác nhận nên không có ở đây. Đổi dòng đã xác nhận cần lý do.';

  @override
  String get cstBlFrom => 'Từ ngày';

  @override
  String get cstBlOnlyOpen => 'Chỉ dòng chưa xác nhận';

  @override
  String cstBlSummary(String count, String amount) {
    return '$count dòng · $amount';
  }

  @override
  String get cstBlEmpty => 'Không có dòng tiền ra trong kỳ này.';

  @override
  String get cstColTxDate => 'Ngày giao dịch';

  @override
  String get cstColAccount => 'Tài khoản';

  @override
  String get cstColMemo => 'Nội dung';

  @override
  String get cstColOutflow => 'Tiền ra (KRW)';

  @override
  String get cstColSuggested => 'Tài khoản đề xuất';

  @override
  String get cstColConfirmedAcct => 'Tài khoản đã xác nhận';

  @override
  String get cstBlNoSuggestion => 'Không có đề xuất';

  @override
  String get cstBlUnconfirmed => 'Chưa xác nhận';

  @override
  String get cstBlPickAcct => 'Tài khoản';

  @override
  String cstBlConfirmed(String acct) {
    return 'Đã xác nhận là \'$acct\'';
  }

  @override
  String get cstBlChange => 'Đổi';

  @override
  String cstBlForceTitle(String memo) {
    return 'Đổi dòng đã xác nhận — $memo';
  }

  @override
  String cstBlForceNote(String acct) {
    return 'Dòng này đã được xác nhận là \'$acct\'. Để đổi, hãy nhập lý do và xác nhận lại (ghi vào nhật ký kiểm toán).';
  }

  @override
  String get cstBlForceReason => 'Lý do';

  @override
  String get cstBlForceSubmit => 'Xác nhận lại kèm lý do';

  @override
  String get cstDunTitle => 'Thông báo nhắc nợ (CST · 4-eyes)';

  @override
  String get cstDunWhat => 'Thông báo nhắc nợ';

  @override
  String get cstDunBanner =>
      'Cấp: L0 nhắc từ 31 ngày · L1 thông báo người phụ trách từ 61 ngày · L2 công văn từ 91 ngày (lãnh đạo duyệt). Tài chính tạo bản nháp; lãnh đạo hoặc quản trị khác người tạo sẽ duyệt. Không gửi tự động. Sau khi gửi, ghi nhận là \"Đã gửi\".';

  @override
  String get cstDunL0 => 'L0 nhắc (31+ ngày)';

  @override
  String get cstDunL1 => 'L1 thông báo người phụ trách (61+ ngày)';

  @override
  String get cstDunL2 => 'L2 công văn (91+ ngày, lãnh đạo duyệt)';

  @override
  String get cstDunDraft => 'Bản nháp';

  @override
  String get cstDunApproved => 'Đã duyệt';

  @override
  String get cstDunSent => 'Đã gửi';

  @override
  String get cstDunCancelled => 'Đã hủy (đã thanh toán)';

  @override
  String get cstDunKpiDraft => 'Bản nháp (chờ duyệt)';

  @override
  String get cstDunKpiApproved => 'Đã duyệt (cần gửi)';

  @override
  String cstDunKpiValue(String count, String amount) {
    return '$count · $amount KRW';
  }

  @override
  String get cstDunStatus => 'Trạng thái';

  @override
  String get cstDunLevel => 'Cấp';

  @override
  String get cstDunAll => 'Tất cả';

  @override
  String get cstDunRun => 'Tạo bản nháp (theo ngày chốt)';

  @override
  String cstDunRunDone(
    String asOf,
    String created,
    String cancelled,
    String skipped,
  ) {
    return 'Ngày chốt $asOf: tạo $created bản nháp · hủy $cancelled · bỏ qua $skipped (đang tạm hoãn)';
  }

  @override
  String get cstDunListTitle => 'Danh sách thông báo';

  @override
  String get cstDunEmpty =>
      'Không có thông báo. Khi tài chính bấm \"Tạo bản nháp\", mỗi khoản phải thu quá 31 ngày tại ngày chốt sẽ có một bản nháp.';

  @override
  String get cstDunColAge => 'Số ngày';

  @override
  String get cstDunColOpen => 'Còn phải thu (KRW)';

  @override
  String get cstDunBody => 'Nội dung';

  @override
  String get cstDunApprove => 'Duyệt';

  @override
  String get cstDunOwnDraft => 'Bản nháp của bạn';

  @override
  String get cstDunMarkSent => 'Ghi nhận đã gửi';

  @override
  String get cstDunHold => 'Tạm hoãn';

  @override
  String get cstDunApprovedMsg => 'Đã duyệt — có thể gửi';

  @override
  String get cstDunSentMsg => 'Đã ghi nhận là đã gửi';

  @override
  String cstDunHoldTitle(String client, String invoice) {
    return 'Tạm hoãn nhắc nợ — $client · $invoice';
  }

  @override
  String get cstDunHoldNote =>
      'Nhập lý do (tranh chấp, thương lượng lỗi, v.v.). Khi tạm hoãn, không tạo bản nháp mới cho hóa đơn này. Việc bỏ tạm hoãn cũng được ghi lại.';

  @override
  String get cstDunHoldReason => 'Lý do tạm hoãn';

  @override
  String get cstDunHoldSubmit => 'Xác nhận tạm hoãn';

  @override
  String get cstDunHeldMsg => 'Đã tạm hoãn nhắc nợ — sẽ không tạo bản nháp mới';

  @override
  String cstDunBodyMeta(String created, String approved, String sent) {
    return 'Tạo lúc $created · duyệt $approved · gửi lúc $sent';
  }

  @override
  String get cstDunYes => 'có';

  @override
  String get cstDunNo => 'không';

  @override
  String get rptQarAiReviewButton => 'Kết quả AI rà soát';

  @override
  String get trendSuccProgressed => 'Tiến triển';

  @override
  String get trendSuccUnchanged => 'Không đổi';

  @override
  String get trendSuccRepaired => 'Đã sửa chữa';

  @override
  String get trendSuccDisappeared => 'Không tìm thấy';

  @override
  String get trendSuccInaccessible => 'Không tiếp cận được';

  @override
  String get trendSuccRecurred =>
      'Tái phát sau sửa chữa (giá trị cũ · ngoài 5 trạng thái thiết kế)';

  @override
  String get trendCarryRepaired => 'Đã sửa chữa (không còn)';

  @override
  String get trendAssessProgressing => 'Đang tiến triển';

  @override
  String get trendAssessStable => 'Ít thay đổi';

  @override
  String get trendAssessRepaired => 'Đã sửa chữa';

  @override
  String get trendAssessInsufficient => 'Thiếu quan trắc';

  @override
  String get trendLevelStrong => 'Mạnh';

  @override
  String get trendLevelCandidate => 'Ứng viên';

  @override
  String get trendLevelWeak => 'Yếu';

  @override
  String get trendUnitMmPerYear => 'mm/năm';

  @override
  String get trendEvidenceInsufficient =>
      'Không có quan trắc nào liên kết với đợt trước nên chưa đủ căn cứ để đánh giá tiến triển.';

  @override
  String get trendNotMeasured => 'chưa đo';

  @override
  String trendEvidenceSentence(
    String from,
    String to,
    int count,
    String widthFrom,
    String widthTo,
    String widthRate,
    String lengthFrom,
    String lengthTo,
    String lengthRate,
    String assessment,
  ) {
    return '$from ~ $to ($count lần quan trắc) bề rộng vết nứt $widthFrom → $widthTo ($widthRate), chiều dài $lengthFrom → $lengthTo ($lengthRate) — đánh giá: $assessment.';
  }

  @override
  String get trendTitle => 'Theo dõi tiến triển khuyết tật';

  @override
  String get trendIntro =>
      'Nối cùng một vết nứt qua các đợt kiểm tra (lineage) để xem thay đổi bề rộng · chiều dài và tốc độ tiến triển (mm/năm). Chỉ lưu các liên kết do kỹ sư xác nhận (ghép tự động chỉ đề xuất ứng viên). 5 trạng thái kế thừa · ngưỡng ghép là giá trị gốc của thiết kế (05 FSD); trọng số điểm · tiêu chí tiến triển theo năm là giá trị ⚠️ chưa xác nhận.';

  @override
  String get trendBuilding => 'Công trình';

  @override
  String trendLinkedCracks(int count) {
    return 'Vết nứt đã nối ($count)';
  }

  @override
  String get trendListEmpty =>
      'Chưa có khuyết tật nào được nối qua các đợt — hãy xem ứng viên đợt trước trong chi tiết khuyết tật và nối lại';

  @override
  String get trendColLatest => 'Khuyết tật mới nhất';

  @override
  String get trendColMember => 'Cấu kiện';

  @override
  String get trendColPoints => 'Số lần quan trắc';

  @override
  String get trendColFirst => 'Đầu tiên';

  @override
  String get trendColLast => 'Cuối cùng';

  @override
  String get trendColLatestWidth => 'Bề rộng mới nhất (mm)';

  @override
  String get trendColWidthRate => 'Tốc độ bề rộng';

  @override
  String get trendColLengthRate => 'Tốc độ chiều dài';

  @override
  String get trendColAssessment => 'Đánh giá';

  @override
  String get trendLinkTitle => 'Nối với khuyết tật đợt trước';

  @override
  String get trendSuccession => 'Trạng thái kế thừa';

  @override
  String get trendLinkSubmit => 'Xác nhận nối';

  @override
  String trendLinkNote(
    String code,
    String observedOn,
    String roundNo,
    String width,
    String score,
    String level,
  ) {
    return '$code ($observedOn · đợt $roundNo · bề rộng ${width}mm) → khuyết tật này. Điểm $score ($level). Liên kết được lưu thành sự kiện và không bị ghi đè.';
  }

  @override
  String get trendLinkReplayed => 'Liên kết này đã có';

  @override
  String get trendLinkSaved => 'Đã lưu liên kết';

  @override
  String trendUnlinkTitle(String code) {
    return 'Bỏ liên kết đợt trước — $code';
  }

  @override
  String get trendReason5 => 'Lý do (từ 5 ký tự)';

  @override
  String get trendUnlinkSubmit => 'Bỏ liên kết';

  @override
  String get trendUnlinkNote =>
      'Bản ghi liên kết cũ vẫn được giữ (thêm sự kiện hủy).';

  @override
  String get trendUnlinked => 'Đã bỏ liên kết';

  @override
  String trendCarryClearTitle(String status) {
    return 'Xóa trạng thái kiểm tra — $status';
  }

  @override
  String get trendClear => 'Xóa';

  @override
  String get trendCarryClearNote =>
      'Bản ghi cũ vẫn được giữ (thêm sự kiện xóa).';

  @override
  String get trendCarryCleared => 'Đã xóa trạng thái kiểm tra';

  @override
  String trendDetailTitle(String code) {
    return 'Tiến triển khuyết tật — $code';
  }

  @override
  String get trendOpenMatching => 'Ghép đợt';

  @override
  String get trendBackToList => 'Danh sách công trình';

  @override
  String trendTimes(int count) {
    return '$count lần';
  }

  @override
  String get trendPeriod => 'Khoảng thời gian';

  @override
  String get trendWidthProgress => 'Tiến triển bề rộng vết nứt';

  @override
  String get trendLengthProgress => 'Tiến triển chiều dài';

  @override
  String get trendAssessment => 'Đánh giá tiến triển';

  @override
  String trendEvidenceDraft(String text) {
    return 'Bản nháp căn cứ báo cáo: $text';
  }

  @override
  String get trendChartTitle => 'Biểu đồ tiến triển theo đợt';

  @override
  String get trendChartOne =>
      'Chỉ có 1 lần quan trắc — nối khuyết tật đợt trước từ danh sách ứng viên bên dưới để vẽ biểu đồ.';

  @override
  String get trendYWidth => 'Bề rộng vết nứt (mm)';

  @override
  String get trendSeriesWidth => 'Bề rộng vết nứt';

  @override
  String get trendYLength => 'Chiều dài (m)';

  @override
  String get trendSeriesLength => 'Chiều dài';

  @override
  String get trendObsTitle => 'Quan trắc theo đợt';

  @override
  String get trendColObserved => 'Ngày quan trắc';

  @override
  String get trendColRound => 'Đợt';

  @override
  String get trendColDefect => 'Khuyết tật';

  @override
  String get trendColWidthMm => 'Bề rộng (mm)';

  @override
  String get trendColLengthM => 'Chiều dài (m)';

  @override
  String get trendColSuccession => 'Kế thừa';

  @override
  String get trendColSincePrevRate => 'Tốc độ bề rộng so với lần trước';

  @override
  String get trendView => 'Xem';

  @override
  String get trendUnlinkAction => 'Bỏ liên kết…';

  @override
  String get trendCarryTitle =>
      'Trạng thái kiểm tra đợt sau (không có khuyết tật kế tiếp)';

  @override
  String get trendColPrevDefect => 'Khuyết tật trước';

  @override
  String get trendColStatus => 'Trạng thái';

  @override
  String get trendColReason => 'Lý do';

  @override
  String get trendColSetAt => 'Thời điểm chỉ định';

  @override
  String get trendClearAction => 'Xóa…';

  @override
  String get trendEventsTitle => 'Lịch sử liên kết (sự kiện — không xóa)';

  @override
  String get trendColKind => 'Loại';

  @override
  String get trendColScore => 'Điểm';

  @override
  String get trendColAt => 'Thời điểm';

  @override
  String trendCandTitle(String code, String date) {
    return 'Ứng viên nối đợt trước — theo $code ($date)';
  }

  @override
  String trendCandFormula(String strong, String candidate, String note) {
    return 'Điểm = vị trí (cùng cấu kiện · tầng) 0.5 + tọa độ bản vẽ 0.3 + kích thước 0.2 (⚠️ khác công thức 4 thành phần của thiết kế). Mạnh ≥ $strong, ứng viên ≥ $candidate — $note';
  }

  @override
  String get trendCandEmpty => 'Không có ứng viên cùng loại ở các đợt trước';

  @override
  String get trendColLevel => 'Mức';

  @override
  String get trendColSuggested => 'Kế thừa đề xuất';

  @override
  String get trendLinkedMark => 'Đã nối';

  @override
  String get trendLinkAction => 'Xác nhận nối…';

  @override
  String get fldMatchTitle => 'Ghép đợt — kế thừa khuyết tật đợt trước';

  @override
  String get fldMatchIntro =>
      'Đây là đề xuất ghép 1:1 (Hungarian) giữa khuyết tật đợt này và đợt trước. Đề xuất không được lưu — hãy xác nhận từng cặp bằng \"Xác nhận nối\" và chọn trạng thái kế thừa. Mỗi khuyết tật đợt trước không có cặp phải được chỉ định đã sửa chữa · không tìm thấy · không tiếp cận được thì mới khóa được khu vực cuối của đợt (BR-FLD-005 · TC-FLD-011).';

  @override
  String get fldMatchNoPrevious =>
      'Không có đợt nào trước đợt này cho công trình — có thể khóa mà không cần chỉ định kế thừa.';

  @override
  String get fldMatchReadOnly =>
      'Chỉ PM · ENG mới được nối hoặc chỉ định trạng thái. Hiện chỉ xem.';

  @override
  String get fldMatchKpiPrevRound => 'Đợt trước';

  @override
  String get fldMatchKpiProposals => 'Cặp đề xuất';

  @override
  String get fldMatchKpiNew => 'Ứng viên mới';

  @override
  String get fldMatchKpiUnfound => 'Khuyết tật trước không tìm thấy';

  @override
  String get fldMatchKpiLockPending => 'Còn phải chỉ định trước khi khóa';

  @override
  String fldMatchRoundLabel(String roundNo, String date) {
    return 'Đợt $roundNo · $date';
  }

  @override
  String fldMatchProposalsTitle(int count) {
    return 'Cặp đề xuất ($count)';
  }

  @override
  String get fldMatchProposalsEmpty => 'Không có cặp đề xuất';

  @override
  String get fldMatchColNext => 'Khuyết tật đợt này';

  @override
  String get fldMatchColPrev => 'Khuyết tật trước';

  @override
  String get fldMatchColWidthChange => 'Bề rộng trước → nay (mm)';

  @override
  String fldMatchLinkNote(
    String prev,
    String next,
    String score,
    String level,
  ) {
    return '$prev → $next. Điểm $score ($level). Liên kết được lưu thành sự kiện và không bị ghi đè.';
  }

  @override
  String fldMatchUnfoundTitle(int count) {
    return 'Khuyết tật trước không tìm thấy ($count) — chỉ định trạng thái kế thừa';
  }

  @override
  String get fldMatchUnfoundEmpty => 'Không có khuyết tật trước chưa ghép';

  @override
  String get fldMatchPending => 'Chờ chỉ định';

  @override
  String get fldMatchBtnRepaired => 'Đã sửa';

  @override
  String get fldMatchBtnDisappeared => 'Không tìm thấy';

  @override
  String get fldMatchBtnInaccessible => 'Không tiếp cận…';

  @override
  String get fldMatchBtnInaccessibleSubmit => 'Chỉ định không tiếp cận';

  @override
  String get fldMatchBtnEdit => 'Sửa…';

  @override
  String get fldMatchTipRepaired =>
      'Đã sửa chữa, không còn khuyết tật (REPAIRED)';

  @override
  String get fldMatchTipDisappeared => 'Không tìm thấy ở đợt này (DISAPPEARED)';

  @override
  String get fldMatchTipInaccessible =>
      'Không tiếp cận được ở đợt này (INACCESSIBLE, lý do từ 5 ký tự)';

  @override
  String fldMatchInaccessibleTitle(String code) {
    return 'Chỉ định không tiếp cận — $code';
  }

  @override
  String get fldMatchInaccessibleNote =>
      'Ghi lý do không tiếp cận được (ví dụ: giàn giáo tạm · lớp hoàn thiện chưa tháo). Lý do cần từ 5 ký tự.';

  @override
  String get fldMatchReasonShort => 'Lý do cần từ 5 ký tự';

  @override
  String get fldMatchReasonOptional => 'Lý do (từ 5 ký tự nếu không tiếp cận)';

  @override
  String fldMatchCarrySaved(String code, String status) {
    return '$code — đã chỉ định $status';
  }

  @override
  String get fldMatchCarryReplayed => 'Trạng thái này đã có';

  @override
  String fldMatchEditTitle(String code) {
    return 'Sửa trạng thái kế thừa — $code';
  }

  @override
  String get fldMatchEditSubmit => 'Sửa';

  @override
  String get fldMatchEditNote =>
      'Sửa sẽ thêm sự kiện mới; bản ghi cũ vẫn được giữ.';

  @override
  String fldMatchClearTitle(String code) {
    return 'Xóa trạng thái kế thừa — $code';
  }

  @override
  String fldMatchNewTitle(int count) {
    return 'Ứng viên mới — không có khuyết tật trước ($count)';
  }

  @override
  String get fldMatchNewEmpty => 'Không có ứng viên mới';

  @override
  String fldMatchLinkedTitle(int count) {
    return 'Đã nối ($count)';
  }

  @override
  String get fldMatchBack => 'Khảo sát hiện trường (quản lý)';

  @override
  String get fldAdmTitle => 'Khảo sát hiện trường (quản lý)';

  @override
  String fldAdmResolveTitle(String field) {
    return 'Giải quyết xung đột đồng bộ — $field';
  }

  @override
  String get fldAdmResolution => 'Cách giải quyết';

  @override
  String get fldAdmMerged => 'Giá trị hợp nhất (khi MERGE)';

  @override
  String fldAdmResolveNote(String server, String local, String strategy) {
    return 'Giá trị máy chủ: $server · giá trị thiết bị: $local ($strategy)';
  }

  @override
  String get fldAdmResolve => 'Giải quyết';

  @override
  String fldAdmResolved(String resolution) {
    return 'Đã giải quyết — $resolution';
  }

  @override
  String get fldAdmNoRounds =>
      'Chưa có đợt — hãy tạo trong thiết lập đợt khảo sát · khu vực';

  @override
  String get fldAdmRounds => 'Đợt';

  @override
  String fldAdmRoundChip(String roundNo, String surveyType, String status) {
    return 'Đợt $roundNo · $surveyType · $status';
  }

  @override
  String get fldAdmOpenMatching => 'Ghép đợt';

  @override
  String get fldAdmZonesTitle => 'Trạng thái khóa khu vực';

  @override
  String get fldAdmColZone => 'Khu vực';

  @override
  String get fldAdmColAssignee => 'Người phụ trách';

  @override
  String get fldAdmColStatus => 'Trạng thái';

  @override
  String get fldAdmColDefects => 'Khuyết tật';

  @override
  String get fldAdmColDefect => 'Khuyết tật';

  @override
  String get fldAdmLockReady => 'Có thể khóa';

  @override
  String fldAdmLockIssues(int count) {
    return '$count lý do chặn khóa';
  }

  @override
  String get fldAdmIssuesTitle => 'Lý do chặn khóa';

  @override
  String get fldAdmColKind => 'Loại';

  @override
  String get fldAdmColReason => 'Lý do';

  @override
  String get fldAdmClose => 'Đóng';

  @override
  String get fldAdmLockCheck => 'Kiểm tra khóa';

  @override
  String get fldAdmLock => 'Khóa';

  @override
  String get fldAdmLocked => 'Đã khóa khu vực';

  @override
  String get fldAdmIssueCarryPending => 'Chưa chỉ định trạng thái kế thừa';

  @override
  String get fldAdmCarryBlockedTitle =>
      'Hãy chỉ định trạng thái kế thừa trước khi đóng đợt';

  @override
  String fldAdmCarryBlockedNote(int count) {
    return '$count khuyết tật của đợt trước chưa có trạng thái kế thừa. Hãy nối hoặc chỉ định đã sửa · không tìm thấy · không tiếp cận trong ghép đợt rồi khóa lại.';
  }

  @override
  String get fldAdmGoMatching => 'Đến ghép đợt';

  @override
  String fldAdmConflictsTitle(int count) {
    return 'Xung đột đồng bộ (chưa giải quyết): $count';
  }

  @override
  String get fldAdmNoConflicts => 'Không có xung đột chưa giải quyết';

  @override
  String get fldAdmColField => 'Mục';

  @override
  String get fldAdmColStrategy => 'Cách';

  @override
  String get fldAdmColServer => 'Máy chủ (áp dụng trước)';

  @override
  String get fldAdmColLocal => 'Giá trị thiết bị';

  @override
  String get fldAdmColDeviceActor => 'Thiết bị · người ghi';

  @override
  String get fldAdmPhotosTitle => 'Trạng thái xác minh ảnh';

  @override
  String get fldAdmNoPhotos => 'Không có ảnh';

  @override
  String get fldAdmColDeviceHash => 'Hash thiết bị';

  @override
  String get fldAdmColServerHash => 'Hash máy chủ';

  @override
  String get fldAdmVerify => 'Xác minh';

  @override
  String fldAdmVerified(String result) {
    return 'Xác minh: $result';
  }

  @override
  String get fldSetTitle => 'Thiết lập đợt khảo sát · khu vực';

  @override
  String get fldSetNewRound => 'Đợt khảo sát mới';

  @override
  String get fldSetBuilding => 'Công trình';

  @override
  String get fldSetSurveyType => 'Loại khảo sát';

  @override
  String get fldSetEvidence => 'Chế độ bằng chứng (bắt buộc chuỗi hash ảnh)';

  @override
  String get fldSetStartedOn => 'Ngày bắt đầu';

  @override
  String get fldSetCreateRound => 'Tạo đợt';

  @override
  String fldSetRoundCreated(String roundNo, String surveyType) {
    return 'Đã tạo đợt $roundNo $surveyType';
  }

  @override
  String get fldSetNoFloor => '(không chỉ định tầng)';

  @override
  String fldSetAddZoneTitle(String roundNo) {
    return 'Thêm khu vực cho đợt $roundNo';
  }

  @override
  String get fldSetZoneName => 'Tên khu vực';

  @override
  String get fldSetZoneNameHint => 'ví dụ: 1F-A';

  @override
  String get fldSetFloor => 'Tầng';

  @override
  String get fldSetAssignee => 'Người khảo sát phụ trách';

  @override
  String get fldSetSheet =>
      'Tờ bản vẽ (ứng dụng hiện trường ghim trên ảnh này)';

  @override
  String get fldSetNoSheet => '(không có bản vẽ — lưới)';

  @override
  String get fldSetAddZone => 'Thêm khu vực';

  @override
  String fldSetZoneAdded(String zone, String assignee) {
    return 'Đã thêm khu vực $zone — phụ trách $assignee';
  }

  @override
  String fldSetUploadTitle(String file) {
    return 'Tải lên tờ bản vẽ — $file';
  }

  @override
  String get fldSetSheetName => 'Tên bản vẽ';

  @override
  String get fldSetKind => 'Loại';

  @override
  String get fldSetUpload => 'Tải lên';

  @override
  String get fldSetUploadNote =>
      'PNG · JPEG tối đa 20 MB, mỗi cạnh tối đa 16384 px. Tọa độ ghim tính theo ảnh này (0~1).';

  @override
  String fldSetSheetUploaded(
    String title,
    String version,
    String width,
    String height,
  ) {
    return 'Đã đăng ký bản vẽ $title v$version ($width×$height px)';
  }

  @override
  String get fldSetProject => 'Dự án';

  @override
  String fldSetRoundsTitle(int count) {
    return 'Đợt khảo sát ($count)';
  }

  @override
  String fldSetRoundChip(String roundNo, String surveyType, int count) {
    return 'Đợt $roundNo · $surveyType · $count khu vực';
  }

  @override
  String fldSetZonesTitle(String roundNo, String surveyType) {
    return 'Thiết lập khu vực đợt $roundNo — $surveyType';
  }

  @override
  String get fldSetNoZones => 'Không có khu vực';

  @override
  String get fldSetColSheet => 'Bản vẽ';

  @override
  String get fldSetSheetsTitle => 'Tờ bản vẽ của tòa nhà trong đợt';

  @override
  String get fldSetUploadSheet => 'Tải bản vẽ lên';

  @override
  String fldSetSheetsLoadFailed(String error) {
    return 'Không đọc được danh sách bản vẽ: $error';
  }

  @override
  String get fldSetNoSheets => 'Chưa có bản vẽ — tải lên để gắn vào khu vực';

  @override
  String get fldSetColVersion => 'Phiên bản';

  @override
  String get fldSetColSize => 'Kích thước px';

  @override
  String get fldSetColMode => 'Cách';

  @override
  String get fldSetModeSingle => 'Ảnh đơn';

  @override
  String get fldSheetKindPlan => 'Mặt bằng';

  @override
  String get fldSheetKindElevation => 'Mặt đứng';

  @override
  String get fldSheetKindSection => 'Mặt cắt';

  @override
  String get fldSheetKindStruct => 'Bản vẽ kết cấu';

  @override
  String get fldSheetKindEtc => 'Khác';

  @override
  String get fldSheetCoordsTitle => 'Ghim theo tọa độ';

  @override
  String get fldSheetU => 'u (ngang, trái 0 ~ phải 1)';

  @override
  String get fldSheetV => 'v (dọc, trên 0 ~ dưới 1)';

  @override
  String get fldSheetCoordsSubmit => 'Ghim tại đây';

  @override
  String get fldSheetCoordsNote =>
      'Tọa độ chuẩn hóa theo ảnh bản vẽ. Không phụ thuộc mức phóng to màn hình.';

  @override
  String get fldSheetZoomIn => 'Phóng to';

  @override
  String get fldSheetZoomOut => 'Thu nhỏ';

  @override
  String get fldSheetZoomReset => 'Kích thước ban đầu';

  @override
  String get fldSheetPanLeft => 'Di chuyển sang trái';

  @override
  String get fldSheetPanUp => 'Di chuyển lên';

  @override
  String get fldSheetPanDown => 'Di chuyển xuống';

  @override
  String get fldSheetPanRight => 'Di chuyển sang phải';

  @override
  String get fldSheetPinCoords => 'Ghim theo tọa độ (bàn phím)';

  @override
  String fldSheetStatus(int percent, String mode) {
    return '$percent%  ·  $mode  ·  phóng to bằng hai ngón · con lăn · nút, di chuyển bằng kéo · nút mũi tên';
  }

  @override
  String get fldSheetGrid => 'Lưới (không có ảnh bản vẽ)';

  @override
  String get fldSheetImage => 'Ảnh bản vẽ';

  @override
  String fldSheetPinSemantics(String label, String u, String v) {
    return 'Ghim khuyết tật $label, vị trí u $u, v $v';
  }

  @override
  String get fldFieldTitle => 'Ghi nhận khảo sát hiện trường (ngoại tuyến)';

  @override
  String fldFieldPinTitle(String u, String v) {
    return 'Ghi khuyết tật — vị trí ($u, $v)';
  }

  @override
  String get fldFieldType => 'Loại khuyết tật';

  @override
  String get fldFieldWidth => 'Bề rộng vết nứt width_mm (mm)';

  @override
  String get fldFieldWidthHint => 'ví dụ 0.3';

  @override
  String get fldFieldLength => 'Chiều dài length_m (m)';

  @override
  String get fldFieldLengthHint => 'ví dụ 1.2';

  @override
  String get fldFieldArea => 'Diện tích area_m2 (m2)';

  @override
  String get fldFieldMethod => 'Phương pháp đo';

  @override
  String get fldFieldEquipment =>
      'Mã thiết bị (bắt buộc với INSTRUMENT · GAUGE)';

  @override
  String get fldFieldMemo => 'Ghi chú';

  @override
  String get fldFieldSaveDevice => 'Lưu trên thiết bị';

  @override
  String get fldFieldSaveNote =>
      'Vẫn lưu khi không có kết nối. Sẽ gửi lên máy chủ khi có mạng.';

  @override
  String fldFieldSaved(int count) {
    return 'Đã lưu trên thiết bị — $count mục chờ gửi';
  }

  @override
  String fldFieldPhotoSaved(String mime, String size, int count) {
    return 'Đã lưu ảnh trên thiết bị — $mime $size · $count ảnh chờ tải lên';
  }

  @override
  String get fldFieldStateMine => 'Đã lên máy chủ (thiết bị này)';

  @override
  String fldFieldStateOther(String device) {
    return 'Đã lên máy chủ (thiết bị khác $device)';
  }

  @override
  String fldFieldPendingBadge(int count) {
    return 'Chờ gửi $count';
  }

  @override
  String fldFieldPhotoBadge(int count) {
    return 'Ảnh chờ $count';
  }

  @override
  String get fldFieldSyncing => 'Đang gửi…';

  @override
  String get fldFieldSyncNow => 'Đồng bộ ngay';

  @override
  String get fldFieldClearDone => 'Xóa mục đã áp dụng';

  @override
  String fldFieldDeviceLine(String device, String at) {
    return 'Mã thiết bị $device · đồng bộ lần cuối $at';
  }

  @override
  String get fldFieldStep1 =>
      '1. Lưu đợt vào thiết bị (khi có mạng · gồm ảnh bản vẽ khu vực)';

  @override
  String fldFieldSaveRound(String roundNo, String surveyType) {
    return 'Lưu đợt $roundNo $surveyType';
  }

  @override
  String fldFieldRoundSaved(String roundNo, int count) {
    return 'Đã lưu đợt $roundNo trên thiết bị · $count ảnh bản vẽ';
  }

  @override
  String get fldFieldNoRounds => 'Không có đợt';

  @override
  String get fldFieldStep2 =>
      '2. Đợt · khu vực đã lưu trên thiết bị (chọn được khi ngoại tuyến)';

  @override
  String fldFieldRoundChip(String roundNo, String surveyType) {
    return 'Đợt $roundNo · $surveyType';
  }

  @override
  String get fldFieldNoSavedRounds => 'Chưa có đợt nào được lưu';

  @override
  String fldFieldPullLine(String seq, String at, int conflicts) {
    return 'Nhận (pull): đến seq máy chủ $seq · $at · xung đột mở $conflicts';
  }

  @override
  String get fldFieldNotPulled => 'chưa nhận';

  @override
  String get fldFieldPullLater => 'nhận lại sau ít phút cho thay đổi vừa đến';

  @override
  String get fldFieldStep3 =>
      '3. Chạm vào bản vẽ để ghim khuyết tật (tọa độ chuẩn hóa u, v)';

  @override
  String get fldFieldNoSheetImage =>
      'Ảnh bản vẽ của khu vực này chưa có trên thiết bị — hãy lưu lại đợt ở bước 1 khi có mạng (hiện dùng lưới).';

  @override
  String get fldFieldLegendPending => 'Chờ gửi';

  @override
  String get fldFieldLegendOther => 'Thiết bị khác';

  @override
  String get fldFieldLegendConflict => 'Xung đột';

  @override
  String get fldFieldLegendRejected => 'Bị từ chối';

  @override
  String fldFieldStep4(int count) {
    return '4. Khuyết tật trong khu vực ($count) — chụp · chọn ảnh';
  }

  @override
  String get fldFieldNoDefects =>
      'Không có khuyết tật — chạm vào bản vẽ để ghi';

  @override
  String get fldFieldColUv => 'Vị trí u,v';

  @override
  String get fldFieldColMeasures => 'Số đo';

  @override
  String get fldFieldColPhotos => 'Ảnh';

  @override
  String get fldFieldCamera => 'Chụp bằng máy ảnh';

  @override
  String get fldFieldGallery => 'Chọn từ thư viện · tệp';

  @override
  String fldFieldPhotosTitle(int count) {
    return 'Tải ảnh lên ($count) — nếu bị ngắt, lần đồng bộ sau tiếp tục từ offset của máy chủ';
  }

  @override
  String get fldFieldClearVerified => 'Xóa ảnh đã xác minh';

  @override
  String get fldFieldColPhoto => 'Ảnh';

  @override
  String get fldFieldColFormat => 'Định dạng · kích thước';

  @override
  String get fldFieldColProgress => 'Tiến độ';

  @override
  String get fldFieldColMessage => 'Thông báo';

  @override
  String get fldFieldRetry => 'Tải lên lại';

  @override
  String fldFieldQueueTitle(int count) {
    return 'Hàng đợi gửi ($count)';
  }

  @override
  String get fldFieldNoEntries => 'Không có bản ghi';

  @override
  String get fldFieldColEvent => 'Sự kiện';

  @override
  String get fldFieldColContent => 'Nội dung';

  @override
  String fldFieldPhotoContent(String photo, String size) {
    return 'Ảnh $photo $size';
  }

  @override
  String get fldFieldColServerMessage => 'Thông báo máy chủ';

  @override
  String get fldFieldDrop => 'Bỏ';

  @override
  String fldQPhotoPart(int verified, int waiting) {
    return 'ảnh đã xác minh $verified · chờ $waiting';
  }

  @override
  String fldQPhotoRejected(int count) {
    return 'bị từ chối $count';
  }

  @override
  String fldQPulled(int count) {
    return 'đã nhận $count';
  }

  @override
  String get fldQOffline => 'Ngoại tuyến — giữ trong hàng đợi gửi';

  @override
  String fldQSendFailed(String error) {
    return 'Gửi thất bại: $error';
  }

  @override
  String fldQSummary(int sent, int accepted, int conflicts, int rejected) {
    return 'đã gửi $sent · áp dụng $accepted · xung đột $conflicts · bị từ chối $rejected';
  }

  @override
  String get fldQNotPhoto =>
      'Không phải định dạng ảnh (chỉ JPEG · PNG · WebP · HEIC)';

  @override
  String fldQPhotoTooBig(String size, String max) {
    return 'Kích thước ảnh $size byte — chỉ chấp nhận tối đa $max byte';
  }

  @override
  String fldQPhotoDup(String photoId) {
    return 'Ảnh này đã có trong hàng đợi ($photoId)';
  }

  @override
  String fldQPhotoOpRejected(String message) {
    return 'op liên kết ảnh bị từ chối: $message';
  }

  @override
  String get fldQAlreadySyncing => 'Đang gửi';

  @override
  String fldQReuploadRequested(String reason) {
    return 'Máy chủ yêu cầu tải lên lại ($reason)';
  }

  @override
  String fldQPullFailed(String error) {
    return 'Nhận thất bại: $error';
  }

  @override
  String get fldQOriginalMissing =>
      'Không còn ảnh gốc trên thiết bị (bộ nhớ ứng dụng đã bị xóa) — hãy chụp lại';

  @override
  String fldQPhotoOffline(String offset, String size) {
    return 'Ngoại tuyến — đang chờ ở $offset/$size byte';
  }

  @override
  String fldQIdbOpenFailed(String error) {
    return 'Mở IndexedDB thất bại: $error';
  }

  @override
  String fldQIdbFailed(String mode, String error) {
    return 'IndexedDB $mode thất bại: $error';
  }

  @override
  String get inboxSrcCstAllocation => 'Xác nhận phân bổ tiền nhận';

  @override
  String get inboxSrcAipLabelReview => 'Duyệt nhãn';

  @override
  String get inboxSrcAipMyLabelTasks => 'Nhiệm vụ gán nhãn của tôi';

  @override
  String get inboxSrcEqpFlightPlan => 'Phê duyệt kế hoạch bay drone';

  @override
  String get inboxSrcSalDueLead =>
      'Khách hàng tiềm năng tự động (sắp đến hạn kiểm tra)';

  @override
  String get inboxSrcQarAiDecision => 'Quyết định rà soát AI';

  @override
  String get inboxSrcHrqDisabilityExpiry => 'Sắp hết hạn công nhận khuyết tật';

  @override
  String get homeCurrentUser => 'Người dùng hiện tại';

  @override
  String get homeSyntheticNotice => 'Tất cả dữ liệu là dữ liệu tổng hợp (giả).';

  @override
  String get homeCardProjects => 'Danh sách dự án · chi tiết';

  @override
  String get homeCardProjectsDesc =>
      'Nhân sự · ngân sách thực hiện · EVM · lợi nhuận (CORE · CST)';

  @override
  String get homeCardEstimates => 'Lập báo giá · phát hành · duyệt chiết khấu';

  @override
  String get homeCardEstimatesDesc =>
      'Tính phí → phiên bản báo giá → phát hành · lãnh đạo duyệt chiết khấu (SAL)';

  @override
  String get homeCardTimesheets => 'Bảng chấm công';

  @override
  String get homeCardTimesheetsDesc =>
      'Nhập theo tuần · nộp → PM duyệt → chỉnh sửa (revision) (HRQ)';

  @override
  String get homeCardFcdCases => 'Hàng đợi rà soát thẻ công ty';

  @override
  String get homeCardFcdCasesDesc =>
      'Hồ sơ → yêu cầu giải trình · giải trình → kết luận kiểm toán (FCD)';

  @override
  String get homeCardReports => 'Báo cáo · QAR';

  @override
  String get homeCardReportsDesc =>
      'Revision → trạng thái rà soát QAR → phát hành (RPT · QAR)';

  @override
  String get homeCardFldField => 'Ghi chép khảo sát hiện trường (ngoại tuyến)';

  @override
  String get homeCardFldFieldDesc =>
      'Ghim khuyết tật trên bản vẽ · bề rộng/chiều dài vết nứt → hàng đợi cục bộ → đồng bộ khi trực tuyến (FLD)';

  @override
  String get prjServicePreciseDiag => 'PRECISE_DIAG Chẩn đoán an toàn chi tiết';

  @override
  String get prjServicePreciseInsp => 'PRECISE_INSP Kiểm tra an toàn chi tiết';

  @override
  String get prjServiceSeismicEval =>
      'SEISMIC_EVAL Đánh giá khả năng kháng chấn';

  @override
  String get prjCreateTitle => 'Dự án mới (core:project:create)';

  @override
  String get prjName => 'Tên';

  @override
  String get prjClient => 'Khách hàng';

  @override
  String get prjStartDate => 'Ngày bắt đầu';

  @override
  String get prjEndDate => 'Ngày kết thúc';

  @override
  String get prjContractAmountWon => 'Giá trị hợp đồng (KRW)';

  @override
  String get prjCreateSubmit => 'Tạo';

  @override
  String prjCreated(String projectNo) {
    return 'Đã tạo dự án $projectNo';
  }

  @override
  String get prjStatus => 'Trạng thái';

  @override
  String get prjAll => 'Tất cả';

  @override
  String get prjNew => 'Dự án mới';

  @override
  String get prjList => 'Danh sách dự án';

  @override
  String get prjNo => 'Số';

  @override
  String get prjPeriod => 'Thời gian';

  @override
  String get prjContractAmount => 'Giá trị hợp đồng';

  @override
  String get prjAssign => 'Phân công nhân sự';

  @override
  String get prjEmployee => 'Nhân viên';

  @override
  String get prjRole => 'Vai trò';

  @override
  String get prjAssignSubmit => 'Phân công';

  @override
  String get prjAssignDone => 'Đã phân công';

  @override
  String prjDetailTitle(String projectNo) {
    return 'Dự án $projectNo';
  }

  @override
  String get prjTabMembers => 'Nhân sự';

  @override
  String get prjTabBudget => 'Ngân sách thực hiện';

  @override
  String get prjTabProfit => 'Lợi nhuận';

  @override
  String get prjTabLedger => 'Sổ cái chi phí';

  @override
  String get prjEmpNo => 'Mã NV';

  @override
  String get prjProfitTitle => 'Lợi nhuận (profitability)';

  @override
  String get prjMargin => 'Lợi nhuận';

  @override
  String get prjMarginPct => 'Tỷ suất lợi nhuận';

  @override
  String get prjMandays => 'Ngày công';

  @override
  String get prjCostElement => 'Yếu tố chi phí';

  @override
  String get prjAmount => 'Số tiền';

  @override
  String get prjNoAlerts => 'Không có cảnh báo';

  @override
  String get prjCode => 'Mã';

  @override
  String get prjGrade => 'Cấp';

  @override
  String get prjMessage => 'Nội dung';

  @override
  String get prjLedgerTitle => 'Sổ cái chi phí (append-only ledger)';

  @override
  String get prjPostingDate => 'Ngày ghi sổ';

  @override
  String get prjSource => 'Nguồn';

  @override
  String get prjHours => 'Giờ';

  @override
  String get prjStdAmount => 'Số tiền chuẩn';

  @override
  String get prjActualAmount => 'Số tiền thực tế';

  @override
  String get prjMasked => '(ẩn)';

  @override
  String get prjReversal => 'Bút toán đảo';

  @override
  String get prjBudgetTitle => 'Ngân sách thực hiện (CST budget revisions)';

  @override
  String get prjBudgetEmpty =>
      'Chưa có revision ngân sách (bản nháp được tạo khi ký hợp đồng)';

  @override
  String prjBudgetRevTitle(
    String revNo,
    String status,
    String bac,
    String marginPct,
  ) {
    return 'Rev.$revNo · $status · BAC $bac · tỷ suất lợi nhuận dự kiến $marginPct%';
  }

  @override
  String prjBudgetApproved(String by, String at) {
    return 'Duyệt $by $at';
  }

  @override
  String get prjSubmit => 'Nộp';

  @override
  String prjSubmitted(String status) {
    return 'Đã nộp → $status';
  }

  @override
  String get prjSelfApprovalBlocked =>
      'Người lập hoặc người trình không được duyệt (CST-01)';

  @override
  String get prjApprove => 'Duyệt';

  @override
  String prjApproved(String status) {
    return 'Đã duyệt → $status';
  }

  @override
  String get prjWeight => 'Tỷ trọng';

  @override
  String get prjMilestone => 'Mốc';

  @override
  String get prjBudget => 'Ngân sách';

  @override
  String get admSalesGroupTitle => 'Nhóm trưởng kinh doanh';

  @override
  String get admSgAdd => 'Thêm vào nhóm';

  @override
  String get admEmployee => 'Nhân viên';

  @override
  String get admGroup => 'Nhóm';

  @override
  String get admNote => 'Ghi chú';

  @override
  String get admRegistered => 'Đã đăng ký';

  @override
  String get admSgBanner =>
      'Thành viên nhóm trưởng kinh doanh có hạn mức chiết khấu báo giá 10% (kinh doanh thường 5%). Vượt mức cần lãnh đạo duyệt.';

  @override
  String get admSgMembers => 'Danh sách thành viên';

  @override
  String get admActive => 'Đang hoạt động';

  @override
  String get admInactive => 'Ngừng hoạt động';

  @override
  String get admDeactivate => 'Tắt';

  @override
  String get admActivate => 'Bật';

  @override
  String get admChanged => 'Đã thay đổi';

  @override
  String get admEditNote => 'Sửa ghi chú';

  @override
  String get admSaved => 'Đã lưu';

  @override
  String get admEdit => 'Sửa';

  @override
  String get admEdited => 'Đã cập nhật';

  @override
  String admExpertiseFormatError(String text) {
    return 'Sai định dạng chuyên môn: \"$text\" — ví dụ: RT_PSD=3';
  }

  @override
  String get admReviewerAdd => 'Thêm người rà soát';

  @override
  String admReviewerEdit(String name) {
    return 'Sửa người rà soát — $name';
  }

  @override
  String get admMaxOpen => 'Hạn mức phân công đồng thời';

  @override
  String get admExpertiseField => 'Chuyên môn (loại báo cáo=cấp)';

  @override
  String get admQualificationsField => 'Chứng chỉ (phân cách bằng dấu phẩy)';

  @override
  String get admQaReviewersTitle => 'Người rà soát QA';

  @override
  String get admReviewerList => 'Danh sách người rà soát';

  @override
  String get admStep => 'Bước';

  @override
  String get admOpenAssignments => 'Phân công đang xử lý';

  @override
  String get admExpertise => 'Chuyên môn';

  @override
  String get admQualifications => 'Chứng chỉ';

  @override
  String get admRateStdLabor => 'Đơn giá nhân công chuẩn theo ngày';

  @override
  String get admRateOverheadPct => 'Tỷ lệ chi phí chung';

  @override
  String get admRateTechfeePct => 'Tỷ lệ phí kỹ thuật';

  @override
  String get admRateEquipDaily => 'Phí hao mòn thiết bị (ngày)';

  @override
  String admRateRegisterTitle(String kind) {
    return 'Đăng ký bản nháp (ADMIN) — $kind';
  }

  @override
  String get admGrade => 'Bậc';

  @override
  String get admValuePct => 'Giá trị (tỷ lệ, ví dụ 1.1 = 110%)';

  @override
  String get admValueWon => 'Giá trị (KRW)';

  @override
  String get admValidFrom => 'Ngày hiệu lực';

  @override
  String get admValidToOptional => 'Ngày kết thúc (để trống nếu không có)';

  @override
  String get admSourceRef => 'Căn cứ';

  @override
  String get admSourceRefInitial => '⚠️ Ví dụ — ';

  @override
  String get admRegister => 'Đăng ký';

  @override
  String admRateRegistered(String keyCode) {
    return 'Đã đăng ký bản nháp $keyCode';
  }

  @override
  String get admLaborRatesTitle => 'Đơn giá nhân công chuẩn';

  @override
  String get admRateKind => 'Loại tỷ lệ';

  @override
  String get admRateRegisterButton => 'Đăng ký bản nháp';

  @override
  String get admRateBanner =>
      'Bản nháp (ADMIN) → duyệt (EXEC, người đăng ký không tự duyệt — 4-eyes). Chỉ đơn giá đã duyệt được dùng để tính chi phí.';

  @override
  String admRateList(String kind) {
    return 'Danh sách $kind';
  }

  @override
  String get admValue => 'Giá trị';

  @override
  String get admPeriod => 'Thời gian';

  @override
  String get admStatus => 'Trạng thái';

  @override
  String get admInEffect => 'Đang hiệu lực';

  @override
  String get admRegisteredBy => 'Người đăng ký';

  @override
  String get admApprovedBy => 'Người duyệt';

  @override
  String get admRejectReason => 'Lý do từ chối';

  @override
  String get admSelfApprovalBlocked =>
      'Người đăng ký không được duyệt (4-eyes)';

  @override
  String get admApprove => 'Duyệt';

  @override
  String get admApproved => 'Đã duyệt';

  @override
  String get admReject => 'Từ chối';

  @override
  String get admRejected => 'Đã từ chối';

  @override
  String get admReason => 'Lý do';

  @override
  String get admEditDraft => 'Sửa bản nháp';

  @override
  String get admRetireTitle => 'Kết thúc (retire)';

  @override
  String get admValidTo => 'Ngày kết thúc';

  @override
  String get admRetire => 'Kết thúc';

  @override
  String get admRetireDone => 'Đã đặt ngày kết thúc';

  @override
  String get salNote => 'Ghi chú';

  @override
  String get salAdd => 'Thêm';

  @override
  String get salDelete => 'Xóa';

  @override
  String get salRegister => 'Đăng ký';

  @override
  String get salReject => 'Từ chối';

  @override
  String get salCalc => 'Tính toán';

  @override
  String get salMove => 'Chuyển';

  @override
  String get salComment => 'Ý kiến';

  @override
  String get salTitle => 'Tiêu đề';

  @override
  String get salNo => 'Số';

  @override
  String get salStatus => 'Trạng thái';

  @override
  String get salStage => 'Giai đoạn';

  @override
  String get salKind => 'Loại';

  @override
  String get salAmount => 'Số tiền';

  @override
  String get salPeriod => 'Thời gian';

  @override
  String get salRange => 'Khoảng';

  @override
  String get salStartedAt => 'Bắt đầu';

  @override
  String get salResult => 'Kết quả';

  @override
  String get salResultOk => 'Thành công';

  @override
  String get salResultFail => 'Thất bại';

  @override
  String get salResultRunning => 'Đang chạy';

  @override
  String get salFetched => 'Đã nhận';

  @override
  String get salInserted => 'Mới';

  @override
  String get salError => 'Lỗi';

  @override
  String get salOn => 'Bật';

  @override
  String get salOff => 'Tắt';

  @override
  String salMonths(String months) {
    return '$months tháng';
  }

  @override
  String salDays(String days) {
    return '$days ngày';
  }

  @override
  String salCount(String count) {
    return '$count';
  }

  @override
  String get salAsOfDate => 'Ngày cơ sở';

  @override
  String get salColSeverity => 'Mức độ';

  @override
  String get salColRule => 'Quy tắc';

  @override
  String get salColEmployee => 'Nhân viên';

  @override
  String get salColGrade => 'Bậc';

  @override
  String get salColReason => 'Lý do';

  @override
  String get salRoleResponsible => 'Kỹ sư chủ trì';

  @override
  String get salRoleParticipant => 'Kỹ sư tham gia';

  @override
  String get salGradeSpecial => 'Đặc biệt';

  @override
  String get salGradeAdvanced => 'Cao cấp';

  @override
  String get salGradeIntermediate => 'Trung cấp';

  @override
  String get salGradeBeginner => 'Sơ cấp';

  @override
  String get salHrqGradeMaster => 'Đặc biệt (MASTER)';

  @override
  String get salHrqGradeSenior => 'Cao cấp (SENIOR)';

  @override
  String get salHrqGradeInter => 'Trung cấp (INTER)';

  @override
  String get salHrqGradeJunior => 'Sơ cấp (JUNIOR)';

  @override
  String get salCtStatusDraft => 'Bản nháp';

  @override
  String get salCtStatusPending => 'Chờ khách hàng ký';

  @override
  String get salCtStatusApproved => 'Đã ký';

  @override
  String get salCtStatusActive => 'Đang thực hiện';

  @override
  String get salCtStatusCompleted => 'Hoàn thành';

  @override
  String get salCtStatusTerminated => 'Đã chấm dứt';

  @override
  String get salFeasResigned => 'Đã/sắp nghỉ việc';

  @override
  String get salFeasLoad150 => 'Tỷ lệ phân bổ vượt 150%';

  @override
  String get salFeasLoad100 => 'Tỷ lệ phân bổ vượt 100%';

  @override
  String get salFeasCapacity => 'Thiếu năng lực theo bậc';

  @override
  String get salFeasGrade => 'Bậc HRQ thấp hơn bậc đề xuất';

  @override
  String get salFeasInput => 'Lỗi nhập liệu';

  @override
  String salFeasConc(String code) {
    return 'Giới hạn dự án đồng thời ($code)';
  }

  @override
  String get salSignBlockHard =>
      'Chặn ký — không thể phân bổ kỹ sư (vi phạm HARD)';

  @override
  String get salSignBlockCapacity =>
      'Chặn ký — thiếu năng lực phân bổ theo bậc';

  @override
  String get salSignBlock => 'Chặn ký';

  @override
  String get salPeContractPeriod => 'Thời hạn hợp đồng';

  @override
  String get salViolNone => 'Không có vi phạm';

  @override
  String get salViolBlockReasons => 'Lý do chặn';

  @override
  String get salViolSoftWarnings => 'Cảnh báo (SOFT — không chặn ký)';

  @override
  String get salViolHint =>
      'Hãy sửa kỹ sư đề xuất · thời gian hoặc điều chỉnh kế hoạch phân bổ HRQ rồi ký lại. Hợp đồng · dự án chưa được tạo.';

  @override
  String get salPeNoCandidates =>
      'Không có ứng viên (kỹ sư HRQ đang làm việc · có bậc)';

  @override
  String get salPeAddTitle => 'Thêm kỹ sư đề xuất';

  @override
  String get salPeEngineer => 'Kỹ sư';

  @override
  String get salPeRole => 'Vai trò';

  @override
  String get salPeProposedGrade => 'Bậc đề xuất';

  @override
  String get salPeGradeSameAsHrq => '(giống bậc HRQ)';

  @override
  String get salPeRatioPct => 'Tỷ lệ phân bổ (%)';

  @override
  String get salPeRatioHint => 'Lớn hơn 0, tối đa 150';

  @override
  String get salPeFromDate => 'Bắt đầu (để trống = thời hạn hợp đồng)';

  @override
  String get salPeToDate => 'Kết thúc';

  @override
  String get salPeAddNote =>
      'Khi ký, HRQ kiểm tra nghỉ việc · giới hạn dự án đồng thời · tỷ lệ phân bổ (100% cảnh báo · 150% chặn).';

  @override
  String salPeSaved(String count) {
    return 'Đã lưu $count kỹ sư đề xuất';
  }

  @override
  String salPeRemoved(String name) {
    return 'Đã loại $name';
  }

  @override
  String get salPeCheckTitle => 'Xem trước xung đột — thời hạn hợp đồng';

  @override
  String get salPeCheckFrom => 'Bắt đầu';

  @override
  String get salPeCheckTo => 'Kết thúc';

  @override
  String get salPeCheckSubmit => 'Kiểm tra';

  @override
  String get salPeCheckNote =>
      'Không lưu. Xem trước kết quả HRQ từ chi phí nhân công báo giá (ngày công theo bậc) và kỹ sư đề xuất.';

  @override
  String salPeWouldBlock(String code) {
    return 'Ký bây giờ sẽ bị chặn ($code)';
  }

  @override
  String get salPeSignable => 'Có thể ký';

  @override
  String get salPeSectionTitle => 'Kỹ sư đề xuất (BR-SAL-011)';

  @override
  String get salPeLocked => 'Đã khóa (đã ký · thua · dừng)';

  @override
  String get salPeCheckButton => 'Xem trước xung đột';

  @override
  String get salPeAddButton => 'Thêm kỹ sư';

  @override
  String get salPeEmpty =>
      'Chưa có kỹ sư đề xuất — khi ký chỉ kiểm tra năng lực theo bậc';

  @override
  String get salPeRatio => 'Tỷ lệ phân bổ';

  @override
  String salPePreviewBlocked(String code, String from, String to) {
    return 'Ký bây giờ sẽ bị chặn — $code ($from ~ $to)';
  }

  @override
  String salPePreviewOk(String warnings, String from, String to) {
    return 'Có thể ký — 0 HARD, $warnings cảnh báo ($from ~ $to)';
  }

  @override
  String salCtCreateTitle(String estimateNo, String versionNo) {
    return 'Đăng ký hợp đồng — báo giá $estimateNo v$versionNo';
  }

  @override
  String get salCtTitle => 'Tên hợp đồng';

  @override
  String get salCtMethod => 'Hình thức hợp đồng';

  @override
  String get salCtMethodPrivate => 'Hợp đồng tư nhân';

  @override
  String get salCtMethodCompetitive => 'Đấu thầu cạnh tranh';

  @override
  String get salCtMethodNegotiated => 'Chỉ định thầu';

  @override
  String get salCtMethodOverseas => 'Nước ngoài';

  @override
  String get salCtNegotiatedReason => 'Mã lý do chỉ định thầu';

  @override
  String get salCtAmountWon => 'Giá trị hợp đồng (KRW)';

  @override
  String get salCtSignDate => 'Ngày ký hợp đồng';

  @override
  String get salCtStartDate => 'Ngày bắt đầu';

  @override
  String get salCtEndDate => 'Ngày kết thúc';

  @override
  String salCtCreated(String contractNo) {
    return 'Đã đăng ký hợp đồng $contractNo';
  }

  @override
  String salCtSigned(String projectNo) {
    return 'Đã ghi nhận ký — dự án $projectNo';
  }

  @override
  String salCtSignedWarn(String projectNo, String count) {
    return 'Đã ghi nhận ký — dự án $projectNo · $count cảnh báo HRQ';
  }

  @override
  String get salCtSection => 'Hợp đồng';

  @override
  String get salCtCreateButton => 'Đăng ký hợp đồng';

  @override
  String get salCtEmpty => 'Chưa có hợp đồng';

  @override
  String get salCtEmptyNotWon => 'Đăng ký hợp đồng sau khi trúng thầu (WON)';

  @override
  String get salCtApproved => 'Đã phê duyệt nội bộ — chờ khách hàng ký';

  @override
  String get salCtApproveButton => 'Phê duyệt nội bộ';

  @override
  String get salCtSignButton => 'Ghi nhận ký';

  @override
  String get salCtNo => 'Số hợp đồng';

  @override
  String get salCtAmountKrw => 'Số tiền (KRW)';

  @override
  String get salCtProject => 'Dự án';

  @override
  String get salLostReason => 'Lý do thua';

  @override
  String salBoardAutoOnly(String count) {
    return 'Chỉ tự động đăng ký theo hạn kiểm tra ($count)';
  }

  @override
  String salBoardCardAmount(String amount, String probability) {
    return '$amount ₩ · $probability%';
  }

  @override
  String get salBoardCriteriaChanged => 'Đã đổi tiêu chí';

  @override
  String get salNoticeSearch => 'Tìm trên máy chủ (tiêu đề · cơ quan)';

  @override
  String salCollectDone(
    String from,
    String to,
    String fetched,
    String inserted,
  ) {
    return 'Đã thu thập $from~$to: $fetched · mới $inserted';
  }

  @override
  String salCollectFailed(String error) {
    return 'Thu thập thất bại: $error';
  }

  @override
  String get salCollectNow => 'Thu thập ngay';

  @override
  String get salNoticesTitle => 'Thông báo đã thu thập';

  @override
  String get salNoticeNo => 'Số thông báo';

  @override
  String get salNoticeOrgs => 'Cơ quan thông báo · cơ quan có nhu cầu';

  @override
  String get salEstPrice => 'Giá ước tính';

  @override
  String get salNoticeCloseAt => 'Hạn chót';

  @override
  String get salNoticeFit => 'Phù hợp';

  @override
  String salOppCreatedLead(String oppNo) {
    return 'Đã tạo cơ hội $oppNo (lead)';
  }

  @override
  String get salOppCreateButton => 'Tạo cơ hội';

  @override
  String get salCollectLogTitle => 'Lịch sử thu thập (KONEPS)';

  @override
  String get salOpp => 'Cơ hội';

  @override
  String get salSimTitle => 'Mô phỏng thẩm định năng lực';

  @override
  String get salSimNoticeDate => 'Ngày thông báo';

  @override
  String get salSimEstPrice => 'Giá ước tính (KRW, để trống = giá thông báo)';

  @override
  String get salSimBidRates => 'Danh sách tỷ lệ bỏ thầu (%, dấu phẩy)';

  @override
  String get salSimEngQualified => 'Số kỹ sư hiện có';

  @override
  String get salSimEngRequired => 'Số kỹ sư yêu cầu';

  @override
  String get salSimCreditGrade => 'Xếp hạng tín dụng';

  @override
  String get salSimDisabledWorkplace => 'Cơ sở chuẩn cho người khuyết tật';

  @override
  String salSimDone(String rate) {
    return 'Đã tính — tỷ lệ bỏ thầu đề xuất $rate';
  }

  @override
  String get salSimCriteria => 'Tiêu chí';

  @override
  String get salSimPassScore => 'Điểm đạt';

  @override
  String get salSimLowerLimit => 'Tỷ lệ giới hạn dưới';

  @override
  String get salSimCapabilityTotal => 'Tổng năng lực';

  @override
  String get salSimRecommendedRate => 'Tỷ lệ bỏ thầu đề xuất';

  @override
  String get salSimCapabilityItems => 'Hạng mục năng lực';

  @override
  String get salSimItem => 'Hạng mục';

  @override
  String get salSimInput => 'Giá trị nhập';

  @override
  String get salSimRatio => 'Tỷ lệ';

  @override
  String get salSimScoreMax => 'Điểm / tối đa';

  @override
  String get salSimScenarios => 'Kịch bản tỷ lệ bỏ thầu';

  @override
  String get salSimBidRate => 'Tỷ lệ bỏ thầu';

  @override
  String get salSimPriceScore => 'Điểm giá';

  @override
  String get salSimTotal => 'Tổng điểm';

  @override
  String get salSimVerdict => 'Kết luận';

  @override
  String get salSimBelowLower => 'Dưới giới hạn dưới';

  @override
  String get salSimPass => 'Đạt';

  @override
  String get salSimFail => 'Không đạt';

  @override
  String get salSimPerfRecords =>
      'Giấy chứng nhận thành tích (performance_record)';

  @override
  String get salSimCert => 'Giấy chứng nhận';

  @override
  String get salSimJointShare => 'Tỷ lệ góp';

  @override
  String get salSimCredited => 'Số tiền được công nhận';

  @override
  String get salPipelineTitle => 'Quy trình bán hàng · thông báo';

  @override
  String get salTabBoard => 'Bảng quy trình';

  @override
  String get salTabNotices => 'Thu thập thông báo';

  @override
  String get salFeeGrossArea => 'Tổng diện tích sàn (m2)';

  @override
  String get salFeeStructure => 'Kết cấu';

  @override
  String get salFeeFloors => 'Số tầng nổi';

  @override
  String get salFeeBasementFloors => 'Số tầng hầm';

  @override
  String get salFeeCompletionYear => 'Năm hoàn công';

  @override
  String get salFeeInUse => 'Đang sử dụng';

  @override
  String get salFeeTravelQty => 'Số chuyến công tác';

  @override
  String get salFeeDiscountPct => 'Tỷ lệ chiết khấu (%)';

  @override
  String get salFeeOverheadRate => 'Tỷ lệ chi phí chung';

  @override
  String get salFeeTechFeeRate => 'Tỷ lệ phí kỹ thuật';

  @override
  String get salFeeWork => 'Công việc';

  @override
  String get salFeeManDays => 'Ngày công';

  @override
  String get salFeeUnitPrice => 'Đơn giá';

  @override
  String get salFeeQuantity => 'Số lượng';

  @override
  String get salOppCreateTitle => 'Đăng ký cơ hội';

  @override
  String get salClient => 'Khách hàng';

  @override
  String get salUndecided => '(chưa xác định)';

  @override
  String get salExpectedAmount => 'Giá trị dự kiến';

  @override
  String salOppCreated(String oppNo) {
    return 'Đã đăng ký cơ hội $oppNo';
  }

  @override
  String get salEstCreateVersion => 'Tạo phiên bản báo giá';

  @override
  String get salFeePreview => 'Xem trước tính phí';

  @override
  String get salEstCreate => 'Tạo báo giá';

  @override
  String salEstCreated(String estimateNo, String versionNo, String status) {
    return 'Báo giá $estimateNo v$versionNo — $status';
  }

  @override
  String salFeeResult(String amount, String ruleVersion) {
    return 'Phí dịch vụ $amount ₩ ($ruleVersion)';
  }

  @override
  String get salEstPageTitle => 'Cơ hội · báo giá';

  @override
  String get salOppSection => 'Cơ hội (SAL opportunities)';

  @override
  String get salSource => 'Nguồn';

  @override
  String get salProbability => 'Xác suất';

  @override
  String get salDue => 'Đến hạn';

  @override
  String salFeeSectionTitle(String ruleVersion, String legalBasis) {
    return 'Tính phí — $ruleVersion ($legalBasis)';
  }

  @override
  String get salFeeDirectLabor => 'Chi phí nhân công trực tiếp';

  @override
  String get salFeeDirectExpense => 'Chi phí trực tiếp';

  @override
  String get salFeeOverhead => 'Chi phí chung';

  @override
  String get salFeeTechFee => 'Phí kỹ thuật';

  @override
  String get salFeeSubtotal => 'Phí dịch vụ (trước chiết khấu)';

  @override
  String get salEstVersions => 'Các phiên bản báo giá';

  @override
  String get salVersion => 'Phiên bản';

  @override
  String get salDiscountRate => 'Tỷ lệ chiết khấu';

  @override
  String get salOfferAmount => 'Giá chào';

  @override
  String salEstTitle(String estimateNo, String versionNo) {
    return 'Báo giá $estimateNo v$versionNo';
  }

  @override
  String get salFee => 'Phí dịch vụ';

  @override
  String get salAuthorDiscountLimit => 'Hạn mức chiết khấu của người lập';

  @override
  String get salValidUntil => 'Hiệu lực đến';

  @override
  String get salEstIssue => 'Phát hành';

  @override
  String salEstIssued(String status) {
    return 'Đã phát hành → $status';
  }

  @override
  String get salEstApproveDiscount => 'Phê duyệt chiết khấu';

  @override
  String salEstDiscountApproved(String status) {
    return 'Đã phê duyệt chiết khấu → $status';
  }

  @override
  String get salEstRejectDiscount => 'Từ chối chiết khấu';

  @override
  String salEstRejected(String status) {
    return 'Đã từ chối → $status';
  }

  @override
  String get salEstSend => 'Gửi khách hàng';

  @override
  String get salEstAccept => 'Ghi nhận chấp nhận';

  @override
  String get salEstDecline => 'Ghi nhận từ chối';

  @override
  String get salDueDecCreate => 'Đăng ký';

  @override
  String get salDueDecEnrich => 'Bổ sung căn cứ';

  @override
  String get salDueDecSkipType => 'Không thuộc loại mục tiêu';

  @override
  String get salDueDecSkipDuplicate => 'Đã đăng ký';

  @override
  String get salDueDecSkipContracted => 'Đang ký hợp đồng';

  @override
  String get salDueDecSkipOpen => 'Đã có cơ hội đang mở';

  @override
  String get salDueRelRepeat => 'Bán lại (đã có thành tích)';

  @override
  String get salDueRelNew => 'Mới';

  @override
  String get salDueAutoLead => 'Tự động đăng ký theo hạn kiểm tra';

  @override
  String get salDueEvidenceLoaded => 'Đã tải căn cứ';

  @override
  String get salDueEvidenceTitle => 'Căn cứ tự động đăng ký theo hạn kiểm tra';

  @override
  String get salDueInspectionType => 'Loại kiểm tra';

  @override
  String get salDueDate => 'Ngày đến hạn';

  @override
  String get salDueDaysLeftAtReg => 'Số ngày còn lại khi đăng ký';

  @override
  String get salDueLastInspectedOn => 'Ngày kiểm tra gần nhất';

  @override
  String get salDueLastInspectionType => 'Loại kiểm tra gần nhất';

  @override
  String get salDueBaseDate => 'Ngày cơ sở chu kỳ';

  @override
  String get salDueBasisFrom => 'Nguồn ngày cơ sở';

  @override
  String get salDueBasisApproval => 'Ngày phê duyệt sử dụng (kiểm tra lần đầu)';

  @override
  String get salDueSafetyGrade => 'Cấp an toàn';

  @override
  String salDueGradeOn(String grade, String date) {
    return '$grade ($date)';
  }

  @override
  String get salDueGradeUndecided => 'Chưa xác định';

  @override
  String get salDueCycle => 'Chu kỳ';

  @override
  String get salDueLegalRef => 'Căn cứ pháp lý';

  @override
  String get salDueAtomPerformed => 'Thành tích của công ty';

  @override
  String salDueAtomPerformedValue(String count, String date) {
    return '$count (gần nhất $date)';
  }

  @override
  String get salDuePastContracts => 'Hợp đồng trước đây';

  @override
  String get salDueLookahead => 'Khoảng xem trước';

  @override
  String get salDueOrigin => 'Cách đăng ký';

  @override
  String get salDueOriginEnriched => 'Bổ sung căn cứ cho lead D-180 hiện có';

  @override
  String get salDueOriginAuto => 'Tự động đăng ký';

  @override
  String get salDueIdempotencyKey => 'Khóa idempotency';

  @override
  String get salDueSettingsTitle => 'Cài đặt tự động đăng ký theo hạn kiểm tra';

  @override
  String get salDueEnable => 'Bật tự động đăng ký';

  @override
  String get salDueLookaheadMonths => 'Khoảng xem trước (tháng)';

  @override
  String salDueTarget(String type) {
    return 'Mục tiêu: $type';
  }

  @override
  String get salDueSettingsNote =>
      'Chạy hằng ngày lúc 02:30 (KST). Đăng ký làm lead các công trình có ngày đến hạn trong khoảng tính từ hôm nay.';

  @override
  String salDueSettingsSaved(String state, String months) {
    return 'Đã lưu cài đặt — $state · $months tháng';
  }

  @override
  String get salDueSettings => 'Cài đặt';

  @override
  String get salDueSettingsEdit => 'Đổi cài đặt';

  @override
  String get salDueTargetInspections => 'Loại kiểm tra mục tiêu';

  @override
  String salDuePreviewDone(String candidates, String created) {
    return 'Xem trước — $candidates ứng viên · $created sẽ đăng ký';
  }

  @override
  String get salDuePreview => 'Xem trước';

  @override
  String salDueRunDone(
    String created,
    String enriched,
    String open,
    String contracted,
    String duplicate,
  ) {
    return 'Đã chạy — đăng ký $created · bổ sung $enriched · đang mở $open · đã ký $contracted · trùng $duplicate';
  }

  @override
  String get salDueRunNow => 'Chạy ngay';

  @override
  String get salDueRunResult => 'Kết quả chạy';

  @override
  String salDueItemsTitle(String kind, String from, String to, String months) {
    return '$kind — $from ~ $to ($months tháng)';
  }

  @override
  String get salDueDisabledBanner =>
      'Tự động đăng ký đang tắt. Chỉ có thể xem trước.';

  @override
  String get salDueCandidates => 'Ứng viên';

  @override
  String get salDueOpenOpps => 'Cơ hội đang mở';

  @override
  String get salDueAlready => 'Đã đăng ký';

  @override
  String get salDueFacility => 'Công trình';

  @override
  String get salDueInspection => 'Kiểm tra';

  @override
  String get salDueDaysLeft => 'Số ngày còn lại';

  @override
  String get salDueOpp => 'Cơ hội';

  @override
  String get salDueReasonEvidence => 'Lý do · căn cứ';

  @override
  String salDueLeadsTitle(String count) {
    return 'Cơ hội tự động đăng ký ($count)';
  }

  @override
  String get salDueAllStages => 'Tất cả giai đoạn';

  @override
  String get salDueLeadsEmpty => 'Chưa có cơ hội tự động đăng ký';

  @override
  String get salDueClientOrg => 'Khách hàng';

  @override
  String get salDueUnlinked => 'Chưa liên kết';

  @override
  String get salDueEvidence => 'Căn cứ';

  @override
  String get salDueRuns => 'Lịch sử chạy';

  @override
  String get salDueRunsEmpty => 'Chưa có lịch sử chạy';

  @override
  String get salDueTrigger => 'Cách chạy';

  @override
  String get salDueTriggerSchedule => 'Định kỳ';

  @override
  String get salDueTriggerManual => 'Thủ công';

  @override
  String get salDueColEnriched => 'Bổ sung';

  @override
  String get salDueColOpen => 'Đang mở';

  @override
  String get salDueColContracted => 'Đã ký';

  @override
  String get salDueColDuplicate => 'Trùng';

  @override
  String get salDueAutoSalesTitle => 'Bán hàng tự động theo hạn kiểm tra';

  @override
  String get facClass1 => 'Loại 1';

  @override
  String get facClass2 => 'Loại 2';

  @override
  String get facClass3 => 'Loại 3';

  @override
  String get facClassNone => 'Không áp dụng';

  @override
  String get facRegister => 'Đăng ký công trình';

  @override
  String get facRegisterLookupOption =>
      'Tra cứu địa chỉ (tự điền từ sổ công trình)';

  @override
  String get facRegisterManualOption => 'Nhập thủ công';

  @override
  String get facLookupTitle => 'Tra cứu địa chỉ';

  @override
  String get facAddress => 'Địa chỉ';

  @override
  String get facRoadAddress => 'Địa chỉ đường';

  @override
  String get facLookupSubmit => 'Tra cứu';

  @override
  String get facLookupDone => 'Đã tra cứu';

  @override
  String facNoTitleSection(String reason) {
    return 'Không có phần tiêu đề sổ — $reason · hãy tiếp tục nhập thủ công';
  }

  @override
  String get facPickTitleSection => 'Chọn phần tiêu đề';

  @override
  String get facDong => 'Tòa';

  @override
  String get facRegisterSubmit => 'Đăng ký';

  @override
  String facRegisteredLookup(String name, String dong) {
    return 'Đã đăng ký $name $dong';
  }

  @override
  String get facRegisterManualTitle => 'Đăng ký công trình (nhập thủ công)';

  @override
  String get facBuildingName => 'Tên công trình';

  @override
  String get facMainPurpose => 'Công năng chính';

  @override
  String get facStructure => 'Kết cấu';

  @override
  String get facGrossFloorAreaM2 => 'Tổng diện tích sàn (m2)';

  @override
  String get facFloorsAbove => 'Số tầng nổi';

  @override
  String get facFloorsBelow => 'Số tầng hầm';

  @override
  String get facApprovalDate => 'Ngày chấp thuận sử dụng';

  @override
  String facRegisteredManual(String name, String status) {
    return 'Đã đăng ký $name ($status)';
  }

  @override
  String get facBuildingsTitle => 'Công trình';

  @override
  String get facServerSearch => 'Tìm trên máy chủ (tên · địa chỉ)';

  @override
  String get facSearch => 'Tìm';

  @override
  String get facBuildingList => 'Danh sách công trình';

  @override
  String get facColName => 'Tên';

  @override
  String get facGrossFloorArea => 'Diện tích sàn';

  @override
  String get facFloor => 'Tầng';

  @override
  String get facStatus => 'Trạng thái';

  @override
  String get facSource => 'Nguồn';

  @override
  String get facClassifyTitle =>
      'Xác nhận phân loại pháp lý (Luật an toàn công trình)';

  @override
  String get facClassKind => 'Loại';

  @override
  String get facClassifyNote => 'Ghi chú căn cứ';

  @override
  String get facClassifyHint =>
      'Khi xác nhận, hệ thống sẽ tính ngày đến hạn kiểm tra';

  @override
  String get facClassifySubmit => 'Xác nhận';

  @override
  String facClassified(String status) {
    return 'Đã xác nhận phân loại → $status';
  }

  @override
  String get facMergeTitle =>
      'Gộp công trình trùng — gộp công trình này vào đích';

  @override
  String get facMergeTarget => 'Đích (công trình giữ lại)';

  @override
  String get facReason => 'Lý do';

  @override
  String get facMergeSubmit => 'Gộp';

  @override
  String facMerged(String nodes, String drawings, String grades, String dues) {
    return 'Đã gộp — nút $nodes · bản vẽ $drawings · cấp $grades · hủy hạn $dues';
  }

  @override
  String get facClassifyButton => 'Xác nhận phân loại';

  @override
  String get facMergeButton => 'Gộp trùng…';

  @override
  String get facBasicInfo => 'Thông tin cơ bản';

  @override
  String get facFloors => 'Số tầng';

  @override
  String get facUseRestriction => 'Hạn chế sử dụng';

  @override
  String get facYes => 'Có';

  @override
  String get facNo => 'Không';

  @override
  String get facTabTree => 'Cây vị trí';

  @override
  String get facColNode => 'Nút vị trí';

  @override
  String get facColKind => 'Loại';

  @override
  String get facColLtreePath => 'Đường dẫn ltree';

  @override
  String get facTabGrades => 'Lịch sử cấp';

  @override
  String get facColGrade => 'Cấp';

  @override
  String get facColInspectionType => 'Loại kiểm tra';

  @override
  String get facColPerformedOn => 'Ngày thực hiện';

  @override
  String get facColPerformer => 'Người thực hiện';

  @override
  String get facColCorrection => 'Đính chính';

  @override
  String facCorrectionOf(String id) {
    return 'Đính chính $id';
  }

  @override
  String get facDuesTitle => 'Kiểm tra đến hạn';

  @override
  String get facColBaseDate => 'Ngày cơ sở';

  @override
  String get facColDueDate => 'Ngày đến hạn';

  @override
  String get facColRule => 'Quy tắc căn cứ';

  @override
  String facWithinDays(String days) {
    return 'Trong $days ngày';
  }

  @override
  String get facDueList => 'Danh sách kiểm tra bắt buộc đến hạn';

  @override
  String get facColBuilding => 'Công trình';

  @override
  String eqpLabelIssued(String code) {
    return 'Đã cấp nhãn QR $code';
  }

  @override
  String eqpLabelDialogTitle(String code) {
    return 'Nhãn QR — $code';
  }

  @override
  String get eqpSignedToken => 'Token đã ký (nhãn giả bị từ chối):';

  @override
  String get eqpCopy => 'Sao chép';

  @override
  String get eqpClose => 'Đóng';

  @override
  String get eqpEquipmentTitle => 'Thiết bị';

  @override
  String get eqpTabList => 'Danh sách thiết bị';

  @override
  String get eqpColEquipment => 'Thiết bị';

  @override
  String get eqpColType => 'Loại';

  @override
  String get eqpColModel => 'Mẫu';

  @override
  String get eqpColEquipmentStatus => 'Trạng thái thiết bị';

  @override
  String get eqpColCalStatus => 'Trạng thái hiệu chuẩn';

  @override
  String get eqpColNextCal => 'Hiệu chuẩn kế tiếp';

  @override
  String get eqpColDailyRate => 'Phí theo ngày';

  @override
  String get eqpQrLabel => 'Nhãn QR';

  @override
  String get eqpTabCalDue => 'Sắp hết hạn hiệu chuẩn';

  @override
  String eqpWithinDays(String days) {
    return 'Trong $days ngày';
  }

  @override
  String get eqpColDaysLeft => 'Số ngày còn lại';

  @override
  String get eqpReserve => 'Đặt thiết bị';

  @override
  String get eqpColProject => 'Dự án';

  @override
  String get eqpFrom => 'Ngày bắt đầu';

  @override
  String get eqpTo => 'Ngày kết thúc';

  @override
  String get eqpReserveSubmit => 'Đặt';

  @override
  String eqpReserved(String status) {
    return 'Đặt chỗ $status';
  }

  @override
  String eqpReservedConditional(String status) {
    return 'Đặt chỗ $status (có điều kiện)';
  }

  @override
  String get eqpNoAlternatives => 'Không có thiết bị thay thế';

  @override
  String get eqpAlternatives => 'Thiết bị thay thế:';

  @override
  String eqpAlternativeItem(String code, String validUntil, String score) {
    return '· $code (hiệu chuẩn còn hạn đến $validUntil, điểm $score)';
  }

  @override
  String get eqpReservationsTitle => 'Đặt · xuất thiết bị';

  @override
  String get eqpReservationList => 'Danh sách đặt chỗ';

  @override
  String get eqpColPeriod => 'Thời gian';

  @override
  String get eqpColStatus => 'Trạng thái';

  @override
  String eqpStatusConditional(String status) {
    return '$status · có điều kiện';
  }

  @override
  String get eqpColRequestedBy => 'Người yêu cầu';

  @override
  String get eqpConfirmed => 'Đã xác nhận';

  @override
  String get eqpApprove => 'Phê duyệt';

  @override
  String get eqpCancel => 'Hủy';

  @override
  String get eqpQrSection => 'Xuất · trả bằng QR';

  @override
  String get eqpQrInput => 'Nội dung QR (URL hoặc token)';

  @override
  String get eqpScan => 'Quét';

  @override
  String get eqpAllowedActions => 'Thao tác khả dụng';

  @override
  String get eqpCheckedOut => 'Đang xuất';

  @override
  String get eqpCheckoutTitle => 'Xuất — kiểm tra trước';

  @override
  String get eqpAnvilValue => 'Giá trị kiểm định đe';

  @override
  String get eqpCheckout => 'Xuất';

  @override
  String eqpCheckedOutMsg(String result, String status) {
    return 'Xuất $result — $status';
  }

  @override
  String get eqpReturnTitle => 'Trả — kiểm tra sau';

  @override
  String get eqpAbnormal => 'Có bất thường';

  @override
  String get eqpSymptom => 'Triệu chứng';

  @override
  String get eqpReturn => 'Trả';

  @override
  String eqpReturnedMsg(String days, String status) {
    return 'Đã trả — dùng $days ngày · $status';
  }

  @override
  String get demSupervisorGapSuffix => ' · thiếu giám sát';

  @override
  String get demNoProjects => 'Không có dự án phá dỡ · giám sát';

  @override
  String get demTitle => 'Phá dỡ · giám sát';

  @override
  String get demWorkPackage => 'Gói công việc';

  @override
  String get demTabSupervisors => 'Giám sát viên';

  @override
  String get demDailyLog => 'Nhật ký giám sát';

  @override
  String get demTabDocs => 'Hồ sơ · transmittal · ý kiến xem xét';

  @override
  String demSupervisorAlert(String kind, String name) {
    return '$kind — $name · không thể ghi nhật ký cho đến khi chỉ định giám sát thay thế';
  }

  @override
  String get demCredentialExpired => 'Hết hạn chứng chỉ';

  @override
  String get demResigned => 'Đã nghỉ việc';

  @override
  String get demSupervisor => 'Giám sát viên';

  @override
  String get demAssignTitle =>
      'Chỉ định giám sát viên (kiểm tra chứng chỉ HRQ)';

  @override
  String get demRole => 'Vai trò';

  @override
  String get demRoleAssistant => 'Phụ';

  @override
  String get demRoleChief => 'Chính';

  @override
  String get demValidFrom => 'Ngày bắt đầu';

  @override
  String get demReason => 'Lý do';

  @override
  String get demAssign => 'Chỉ định';

  @override
  String demAssigned(String name, String role) {
    return 'Đã chỉ định $name làm giám sát viên $role';
  }

  @override
  String get demPeriod => 'Thời gian';

  @override
  String get demStatus => 'Trạng thái';

  @override
  String get demQualificationAtAssign => 'Chứng chỉ (kiểm tra khi chỉ định)';

  @override
  String get demQualified => 'Đủ điều kiện';

  @override
  String get demNotQualified => 'Không đủ điều kiện';

  @override
  String get demRelease => 'Gỡ';

  @override
  String get demGoToLogs => 'Ghi · đính chính nhật ký →';

  @override
  String demLogDialogTitle(String date) {
    return 'Nhật ký giám sát $date';
  }

  @override
  String get demColDate => 'Ngày';

  @override
  String get demColPhase => 'Công đoạn';

  @override
  String get demColProgress => 'Tiến độ';

  @override
  String get demColWorkers => 'Nhân lực';

  @override
  String get demColAuthor => 'Người ghi';

  @override
  String get demLateSyncSuffix => ' · đồng bộ trễ';

  @override
  String get demColLockedAt => 'Thời điểm khóa';

  @override
  String get demColContentHash => 'Hash nội dung';

  @override
  String get demColAmendments => 'Đính chính';

  @override
  String demAmendmentCount(String total, String pending) {
    return '$total (chờ $pending)';
  }

  @override
  String get demDocsRevisions => 'Hồ sơ · phiên bản';

  @override
  String get demIssueTransmittal => 'Phát hành transmittal';

  @override
  String get demColDoc => 'Hồ sơ';

  @override
  String get demColDiscipline => 'Lĩnh vực';

  @override
  String get demColRevision => 'Phiên bản';

  @override
  String demRevIssued(String rev, String issued) {
    return '$rev (đã phát hành $issued)';
  }

  @override
  String get demColOpenComments => 'Ý kiến chưa xử lý';

  @override
  String get demColIssued => 'Phát hành';

  @override
  String get demReviewRequested => 'Đã yêu cầu xem xét nội bộ';

  @override
  String get demRequestReview => 'Yêu cầu xem xét';

  @override
  String get demApprove => 'Phê duyệt';

  @override
  String get demReject => 'Từ chối';

  @override
  String get demComments => 'Ý kiến xem xét';

  @override
  String get demTransmittalHistory => 'Lịch sử transmittal';

  @override
  String get demColTransmittalNo => 'Số phát hành';

  @override
  String get demColPurpose => 'Mục đích';

  @override
  String get demColRecipient => 'Người nhận';

  @override
  String get demNoApprovedRevisions => 'Không có phiên bản đã phê duyệt';

  @override
  String demIssueRevOption(String docNo, String rev, String open) {
    return '$docNo Rev.$rev (ý kiến chưa xử lý $open)';
  }

  @override
  String get demIssueNote =>
      'FOR_CONSTRUCTION không được phát hành nếu còn ý kiến xem xét chưa xử lý.';

  @override
  String get demIssue => 'Phát hành';

  @override
  String demIssued(String no) {
    return 'Đã phát hành $no';
  }

  @override
  String demCommentsTitle(String docNo, String rev) {
    return 'Ý kiến xem xét — $docNo Rev.$rev';
  }

  @override
  String get demNoComments => 'Không có ý kiến';

  @override
  String get demColNo => 'Số';

  @override
  String get demColSourceSeverity => 'Nguồn · mức độ';

  @override
  String get demColBody => 'Nội dung';

  @override
  String get demColReplies => 'Phản hồi';

  @override
  String demReplyTitle(String status) {
    return 'Phản hồi → $status';
  }

  @override
  String get demReply => 'Phản hồi';

  @override
  String get demAddComment => 'Thêm ý kiến';

  @override
  String get demSeverity => 'Mức độ';

  @override
  String get demRegister => 'Thêm';

  @override
  String get demClose => 'Đóng';

  @override
  String get demSendReplayedSuffix => ' (gửi lại — cùng phản hồi)';

  @override
  String demSendCorrectiveSuffix(String orders) {
    return ' · lệnh khắc phục $orders';
  }

  @override
  String get demSendAmendmentSuffix =>
      ' · nhật ký đã khóa — lưu thành đính chính chờ duyệt';

  @override
  String get demSendOffline => 'Ngoại tuyến — giữ ở trạng thái chờ gửi';

  @override
  String demSendPendingDone(String ok) {
    return 'Đã xử lý mục chờ gửi — thành công $ok';
  }

  @override
  String get demLogPageTitle => 'Ghi · đính chính nhật ký giám sát';

  @override
  String get demSendPendingNow => 'Gửi mục chờ ngay';

  @override
  String get demSupervisionWorkPackage => 'Gói công việc giám sát';

  @override
  String get demWriteLog => 'Ghi nhật ký';

  @override
  String get demProgressPct => 'Tiến độ (%)';

  @override
  String get demWorkers => 'Số nhân lực';

  @override
  String get demRemarks => 'Ghi chú';

  @override
  String demChecklistHeader(String phase, String version, String from) {
    return 'Bảng kiểm $phase v$version (hiệu lực $from)';
  }

  @override
  String get demChecklistExampleSuffix => ' — ⚠️ mục ví dụ';

  @override
  String get demColItem => 'Mục';

  @override
  String get demPhotoRequiredSuffix => ' (bắt buộc ảnh)';

  @override
  String get demColResult => 'Kết quả';

  @override
  String get demResultPass => 'Đạt';

  @override
  String get demResultFail => 'Không đạt';

  @override
  String get demResultNa => 'Không áp dụng';

  @override
  String get demColSeverity => 'Mức độ không đạt';

  @override
  String demSavedLocally(String id) {
    return 'Đã lưu tạm trên thiết bị — ID thao tác $id';
  }

  @override
  String get demSaveLocally => 'Lưu tạm trên thiết bị';

  @override
  String get demSubmitToServer => 'Nộp (gửi máy chủ)';

  @override
  String demDraftsTitle(String count) {
    return 'Bản nháp · chờ gửi trên thiết bị ($count)';
  }

  @override
  String get demNone => 'Không có';

  @override
  String get demPendingSend => 'Chờ gửi';

  @override
  String get demDraftSaved => 'Đã lưu nháp';

  @override
  String get demColClientOpId => 'ID thao tác (clientOpId)';

  @override
  String get demColAttempts => 'Số lần thử';

  @override
  String get demColLastError => 'Lỗi gần nhất';

  @override
  String get demSend => 'Gửi';

  @override
  String get demDelete => 'Xóa';

  @override
  String get demLogList => 'Danh sách nhật ký';

  @override
  String demCorrectionTitle(String date, String status) {
    return 'Đính chính — $date ($status)';
  }

  @override
  String get demRequestCorrection => 'Yêu cầu đính chính';

  @override
  String get demNewValue => 'Giá trị mới';

  @override
  String get demCorrectionNote =>
      'Nhật ký đã khóa giữ nguyên bản gốc; thay đổi ở trạng thái đính chính chờ duyệt. Người yêu cầu không thể tự phê duyệt.';

  @override
  String get demCorrectionRequested => 'Đã gửi yêu cầu đính chính';

  @override
  String get demNoCorrections => 'Không có đính chính';

  @override
  String get demColRequester => 'Người yêu cầu';

  @override
  String get demColTime => 'Thời điểm';

  @override
  String get demCorrectionApproved => 'Đã duyệt đính chính';

  @override
  String get demCorrectionRejected => 'Đã từ chối đính chính';

  @override
  String get hrqEmpNo => 'Mã NV';

  @override
  String get hrqName => 'Họ tên';

  @override
  String get hrqMaskedName => 'Họ tên (ẩn)';

  @override
  String get hrqStatus => 'Trạng thái';

  @override
  String get hrqReason => 'Lý do';

  @override
  String get hrqSource => 'Nguồn';

  @override
  String get hrqRecordedAt => 'Thời điểm ghi';

  @override
  String get hrqApprove => 'Phê duyệt';

  @override
  String get hrqReject => 'Từ chối';

  @override
  String get hrqCorrect => 'Đính chính';

  @override
  String get hrqHistory => 'Lịch sử';

  @override
  String get hrqRegister => 'Đăng ký';

  @override
  String get hrqEdit => 'Sửa';

  @override
  String get hrqEnd => 'Kết thúc';

  @override
  String get hrqOpen => 'Mở';

  @override
  String get hrqNewRegister => 'Đăng ký mới';

  @override
  String get hrqError => 'Lỗi';

  @override
  String get hrqCsvUpload => 'Tải lên CSV hàng loạt';

  @override
  String get hrqGoStandardWorkplace => 'Chỉ số nơi làm việc tiêu chuẩn';

  @override
  String get hrqDisabilityInfo => 'Thông tin khuyết tật';

  @override
  String get hrqMonthlyWage => 'Lương tháng';

  @override
  String get hrqDisabilityInput => 'Nhập thông tin khuyết tật';

  @override
  String get hrqWageInput => 'Nhập lương tháng';

  @override
  String get hrqEvidenceDoc => 'Tài liệu chứng minh';

  @override
  String get hrqHas => 'Có';

  @override
  String get hrqNone => 'Không có';

  @override
  String hrqPersons(String count) {
    return '$count người';
  }

  @override
  String hrqPersonsPct(String count, String pct) {
    return '$count người · $pct';
  }

  @override
  String get hrqSevere => 'Nặng';

  @override
  String get hrqMild => 'Nhẹ';

  @override
  String get hrqPass => 'Đạt';

  @override
  String get hrqFail => 'Không đạt';

  @override
  String get hrqYearMonth => 'Năm-tháng';

  @override
  String get hrqRecognizedFrom => 'Công nhận từ';

  @override
  String get hrqPaidAmount => 'Đã trả (KRW)';

  @override
  String get hrqPaidHours => 'Giờ làm việc';

  @override
  String get hrqHourlyWage => 'Lương giờ (KRW)';

  @override
  String get hrqEmployee => 'Nhân viên';

  @override
  String hrqRegisteredRev(String rev) {
    return 'Đã đăng ký (revision $rev)';
  }

  @override
  String hrqEditedRev(String rev) {
    return 'Đã sửa (revision $rev)';
  }

  @override
  String hrqEndedRev(String rev) {
    return 'Đã kết thúc (revision $rev)';
  }

  @override
  String hrqCorrectedRev(String rev) {
    return 'Đã đính chính (revision $rev)';
  }

  @override
  String get hrqEvtBaseline => 'Giá trị ban đầu (bắt đầu lịch sử)';

  @override
  String get hrqSrcManual => 'Nhập trên màn hình';

  @override
  String get hrqSrcCsv => 'Tải lên CSV';

  @override
  String get hrqSrcSystem => 'Hệ thống';

  @override
  String get hrqSrcBaseline => 'Giá trị ban đầu';

  @override
  String get hrqActNoChange => 'Không thay đổi';

  @override
  String get hrqWageErrAmount => 'Số tiền trả phải là số nguyên ≥ 0 (KRW)';

  @override
  String get hrqWageErrHours => 'Giờ làm việc phải > 0 và ≤ 744';

  @override
  String get hrqWageErrHoursDecimal => 'Giờ làm việc tối đa 1 chữ số thập phân';

  @override
  String get hrqWageErrExemptBasis =>
      'Nếu được miễn áp dụng lương tối thiểu, hãy nhập căn cứ phê duyệt (số · ngày)';

  @override
  String get hrqNoEndDate => 'không có ngày kết thúc';

  @override
  String get hrqEmpActive => 'Đang làm việc';

  @override
  String get hrqEmpLeave => 'Nghỉ phép';

  @override
  String get hrqEmpResignPlanned => 'Sắp nghỉ việc';

  @override
  String get hrqEmpResigned => 'Đã nghỉ việc';

  @override
  String get hrqCredExpired => 'Hết hạn';

  @override
  String get hrqCredPending => 'Chờ phê duyệt';

  @override
  String hrqCredExpiresIn(String days) {
    return 'Hết hạn D-$days';
  }

  @override
  String get hrqPeopleTitle => 'Nhân sự · chứng chỉ';

  @override
  String get hrqTabRoster => 'Sổ nhân viên';

  @override
  String get hrqCredential => 'Chứng chỉ';

  @override
  String get hrqField => 'Lĩnh vực';

  @override
  String get hrqEmployment => 'Hình thức';

  @override
  String get hrqRegisteredField => 'Lĩnh vực đăng ký';

  @override
  String get hrqYes => 'Có';

  @override
  String get hrqHiredOn => 'Ngày vào';

  @override
  String get hrqResignedOn => 'Nghỉ việc (dự kiến)';

  @override
  String get hrqAll => 'Tất cả';

  @override
  String get hrqCertNo => 'Số';

  @override
  String get hrqAcquired => 'Ngày cấp';

  @override
  String get hrqExpiresOn => 'Hết hạn';

  @override
  String get hrqRejectReason => 'Lý do từ chối';

  @override
  String get hrqCredRejectTitle => 'Từ chối chứng chỉ';

  @override
  String get hrqComplianceTitle =>
      'Yêu cầu đăng ký (tổ chức chẩn đoán an toàn)';

  @override
  String get hrqBaseDate => 'Ngày cơ sở';

  @override
  String get hrqComplianceBanner =>
      '⚠️ Tiêu chí mẫu — số người tối thiểu theo lĩnh vực · cấp. Dự báo 1 năm tới có tính nghỉ việc dự kiến · chứng chỉ hết hạn.';

  @override
  String hrqComplianceToday(String date) {
    return 'Tình trạng hôm nay (theo lĩnh vực · cấp) — $date';
  }

  @override
  String get hrqAllMet => 'Đạt tất cả';

  @override
  String hrqShortBy(String count) {
    return 'Thiếu $count người';
  }

  @override
  String get hrqMinGrade => 'Cấp tối thiểu';

  @override
  String get hrqRequired => 'Cần';

  @override
  String get hrqAssignedEmpNos => 'Mã NV được phân';

  @override
  String get hrqShortage => 'Thiếu';

  @override
  String get hrqVerdict => 'Kết quả';

  @override
  String get hrqBasis => 'Căn cứ';

  @override
  String get hrqForecastTitle =>
      'Dự báo 1 năm (điểm thay đổi: ngày nghỉ việc dự kiến · chứng chỉ hết hạn · đổi cấp · ngày quy tắc có hiệu lực)';

  @override
  String get hrqNoShortfall => 'Không thiếu trong kỳ';

  @override
  String hrqFirstShortfall(String date) {
    return 'Thiếu lần đầu $date';
  }

  @override
  String get hrqUnitPersons => 'người';

  @override
  String get hrqSeriesRequired => 'Số người cần';

  @override
  String get hrqSeriesShort => 'Số người thiếu';

  @override
  String get hrqChangePoint => 'Điểm thay đổi';

  @override
  String get hrqMonthCloseTitle => 'HRQ chốt tháng (ngày công timesheet)';

  @override
  String get hrqMonthCloseRunTitle => 'Chạy chốt tháng (ADMIN)';

  @override
  String get hrqMonthYm => 'Tháng (yyyy-MM)';

  @override
  String get hrqCloseSubmit => 'Chốt';

  @override
  String hrqMonthClosedMsg(String ym, String mandays, String locked) {
    return 'Đã chốt $ym — $mandays ngày công · khóa $locked mục';
  }

  @override
  String get hrqMonthCloseRun => 'Chạy chốt tháng';

  @override
  String get hrqMonthCloseBanner =>
      'Timesheet của tháng đã chốt bị khóa (LOCKED); sửa đổi sẽ vào tháng mở tiếp theo dưới dạng điều chỉnh. CST nhận sự kiện chốt và chỉ đối chiếu ngày công (không ghi lại vào sổ cái).';

  @override
  String get hrqMonthCloseHistory => 'Lịch sử chốt tháng';

  @override
  String get hrqMonth => 'Tháng';

  @override
  String get hrqStOpen => 'Đang mở';

  @override
  String get hrqStClosed => 'Đã chốt';

  @override
  String get hrqStReopened => 'Mở lại';

  @override
  String get hrqMandays => 'Ngày công';

  @override
  String get hrqClosedAt => 'Thời điểm chốt';

  @override
  String get hrqReopenedAt => 'Thời điểm mở lại';

  @override
  String hrqReopenTitle(String ym) {
    return 'Mở lại — $ym';
  }

  @override
  String get hrqReopen => 'Mở lại';

  @override
  String get hrqTsAddRow => 'Thêm dòng';

  @override
  String get hrqProject => 'Dự án';

  @override
  String get hrqDate => 'Ngày';

  @override
  String get hrqWork => 'Công việc';

  @override
  String get hrqHours => 'Giờ';

  @override
  String get hrqAdd => 'Thêm';

  @override
  String hrqTsTitle(String week) {
    return 'Timesheet $week';
  }

  @override
  String get hrqPrevWeek => 'Tuần trước';

  @override
  String get hrqThisWeek => 'Tuần này';

  @override
  String get hrqNextWeek => 'Tuần sau';

  @override
  String hrqTsWeekInput(String total) {
    return 'Nhập theo tuần (mục mở = lưu nháp · nộp) — tổng $total giờ';
  }

  @override
  String hrqTsDraftSaved(String count) {
    return 'Đã lưu nháp $count mục';
  }

  @override
  String get hrqTsDraft => 'Lưu nháp';

  @override
  String hrqTsSubmitted(String count) {
    return 'Đã nộp $count mục → chờ PM phê duyệt';
  }

  @override
  String get hrqTsSubmit => 'Nộp';

  @override
  String get hrqTsNoRows => 'Chưa nhập dòng nào';

  @override
  String get hrqTsDeleteRow => 'Xóa dòng';

  @override
  String hrqTsApproveSection(String count) {
    return 'Phê duyệt · đính chính (PM · ADMIN) — đã chọn $count';
  }

  @override
  String get hrqTsSelectAll => 'Chọn tất cả mục đã nộp';

  @override
  String hrqTsApproved(String count) {
    return 'Đã phê duyệt $count mục';
  }

  @override
  String get hrqTsClosedSection => 'Mục đã phê duyệt · chốt · đính chính';

  @override
  String hrqTsCorrectTitle(String date, String project) {
    return 'Đính chính — $date $project';
  }

  @override
  String get hrqTsNewHours => 'Số giờ mới';

  @override
  String get hrqTsAdjustment =>
      'Điều chỉnh tháng đã chốt (áp dụng vào tháng mở tiếp theo)';

  @override
  String hrqTsCorrected(String rev, String status) {
    return 'Đã đính chính Rev.$rev — $status';
  }

  @override
  String get hrqRevisionHistory => 'Lịch sử revision';

  @override
  String get hrqDisBanner =>
      'Thông tin khuyết tật là dữ liệu nhạy cảm. Mức độ được lưu mã hóa và không hiện trong danh sách. Mỗi lần mở danh sách · chi tiết · tài liệu chứng minh đều để lại bản ghi xem (nhật ký kiểm toán).';

  @override
  String get hrqDisRegisteredPeople => 'Người đã đăng ký';

  @override
  String get hrqDisOpenConfirm =>
      'Sẽ mở danh sách thông tin khuyết tật. Bản ghi xem sẽ được lưu. Mở?';

  @override
  String get hrqDisOpenList => 'Mở danh sách (có ghi nhật ký xem)';

  @override
  String hrqDisRegisteredCount(String count) {
    return 'Người đã đăng ký: $count';
  }

  @override
  String get hrqDisEmpty => 'Chưa có thông tin khuyết tật';

  @override
  String get hrqDisEmptySentence => 'Chưa có thông tin khuyết tật.';

  @override
  String get hrqRecognizedTo => 'Công nhận đến';

  @override
  String get hrqDisValid => 'Hiệu lực';

  @override
  String get hrqDisInactive => 'Đã kết thúc · chưa bắt đầu';

  @override
  String get hrqDetail => 'Chi tiết';

  @override
  String hrqDisDetailTitle(String empNo, String name) {
    return '$empNo $name thông tin khuyết tật (đã ghi nhật ký xem)';
  }

  @override
  String get hrqSeverity => 'Mức độ';

  @override
  String get hrqRecognizedPeriod => 'Thời gian công nhận';

  @override
  String get hrqDisHistoryTitle => 'Lịch sử (cộng dồn, không ghi đè)';

  @override
  String get hrqNoHistory => 'Không có lịch sử';

  @override
  String get hrqKind => 'Loại';

  @override
  String get hrqDisNoEvidence => 'Chưa tải lên tài liệu chứng minh';

  @override
  String get hrqFile => 'Tệp';

  @override
  String get hrqFormat => 'Định dạng';

  @override
  String get hrqSizeBytes => 'Kích thước (byte)';

  @override
  String get hrqUploadedAt => 'Thời điểm tải lên';

  @override
  String get hrqDownload => 'Tải xuống';

  @override
  String get hrqRecognizedOn => 'Ngày bắt đầu công nhận';

  @override
  String get hrqValidToField => 'Công nhận đến (để trống nếu không có)';

  @override
  String get hrqAttachEvidence =>
      'Tải lên cả tệp chứng minh (PDF · PNG · JPEG, tối đa 5 MB)';

  @override
  String get hrqEditReason => 'Lý do sửa';

  @override
  String get hrqEvidenceSaved => 'Đã lưu tài liệu chứng minh (mã hóa)';

  @override
  String get hrqDisRegisterTitle => 'Đăng ký thông tin khuyết tật';

  @override
  String get hrqDisRegisterNote =>
      'Mức độ được lưu mã hóa. Sửa sau khi đăng ký sẽ được lưu vào lịch sử.';

  @override
  String get hrqDisEditTitle => 'Sửa thông tin khuyết tật';

  @override
  String get hrqDisEditNote =>
      'Giá trị hiện tại được giữ trong lịch sử và một revision mới được tạo.';

  @override
  String get hrqDisEndTitle => 'Kết thúc công nhận khuyết tật';

  @override
  String get hrqDisEndOn =>
      'Ngày kết thúc (tính là người khuyết tật đến hết ngày này)';

  @override
  String get hrqEndReason => 'Lý do kết thúc';

  @override
  String get hrqImpGoInput => 'Đến màn hình nhập';

  @override
  String get hrqImpStep1 => '1. Loại · tệp';

  @override
  String hrqImpWageHelp(String columns) {
    return 'Cột: $columns. Tháng đã có là đính chính nên bắt buộc correction_reason. Nếu được miễn (true) thì bắt buộc exempt_basis.';
  }

  @override
  String hrqImpDisHelp(String columns) {
    return 'Cột: $columns. severity = SEVERE (nặng) · MILD (nhẹ). Người đã đăng ký là cập nhật nên bắt buộc reason. Không thể tải tài liệu chứng minh bằng CSV — hãy tải lên ở màn hình nhập thông tin khuyết tật.';
  }

  @override
  String get hrqImpTemplate => 'Tải mẫu';

  @override
  String get hrqImpPick => 'Chọn tệp';

  @override
  String get hrqImpTextLabel => 'Nội dung CSV (chọn tệp hoặc dán)';

  @override
  String hrqImpFormulaWarn(String lines) {
    return '⚠️ Dòng có ô trông như công thức: $lines — máy chủ sẽ trả các dòng này là lỗi';
  }

  @override
  String get hrqImpPreview => 'Xem trước';

  @override
  String hrqImpStep2(String kind, String rows, String ok, String errors) {
    return '2. Xem trước — $kind $rows dòng · hợp lệ $ok · lỗi $errors';
  }

  @override
  String get hrqImpConfirm => 'Xác nhận';

  @override
  String get hrqImpDiscard => 'Hủy bỏ';

  @override
  String hrqImpErrBanner(String count) {
    return '$count dòng lỗi — hãy sửa tệp rồi xem trước lại. Không thể xác nhận khi còn lỗi.';
  }

  @override
  String hrqImpRows(String count) {
    return '$count dòng';
  }

  @override
  String get hrqImpLine => 'Dòng';

  @override
  String get hrqImpAction => 'Thao tác';

  @override
  String get hrqImpSummary => 'Tóm tắt';

  @override
  String hrqImpFileRead(String file) {
    return 'Đã đọc $file — hãy bấm Xem trước';
  }

  @override
  String hrqImpPreviewMsg(String rows, String errors) {
    return 'Xem trước $rows dòng · lỗi $errors';
  }

  @override
  String hrqImpPreviewDone(String errors) {
    return 'Xem trước xong — $errors dòng lỗi';
  }

  @override
  String hrqImpConfirmAsk(String count) {
    return 'Sẽ lưu $count dòng. Lịch sử được giữ; muốn hoàn tác phải đính chính lại. Xác nhận?';
  }

  @override
  String hrqImpConfirmed(String applied) {
    return 'Đã xác nhận $applied';
  }

  @override
  String hrqImpConfirmedMsg(String applied) {
    return 'Đã xác nhận — $applied';
  }

  @override
  String get hrqImpDiscarded =>
      'Đã hủy bản xem trước (xóa cả bản sao trên máy chủ)';

  @override
  String hrqImpAppliedItem(String action, String count) {
    return '$action $count dòng';
  }

  @override
  String get hrqPrevMonth => 'Tháng trước';

  @override
  String get hrqNextMonth => 'Tháng sau';

  @override
  String hrqWageYmFor(String ym) {
    return 'Thuộc tháng $ym';
  }

  @override
  String hrqWageSection(String ym, String count, String missing) {
    return '$ym nhân viên $count · chưa có lương $missing';
  }

  @override
  String get hrqWageExempt => 'Được miễn áp dụng';

  @override
  String get hrqExemptShort => 'Miễn';

  @override
  String get hrqUpdatedAt => 'Thời điểm sửa';

  @override
  String get hrqPaidHoursField => 'Giờ làm việc (quy định + có lương, giờ)';

  @override
  String get hrqMinWageExemptField =>
      'Được miễn áp dụng lương tối thiểu (Luật Lương tối thiểu Điều 7)';

  @override
  String get hrqExemptBasisField =>
      'Căn cứ miễn (số · ngày — bắt buộc nếu được miễn)';

  @override
  String get hrqBasisNoteField => 'Căn cứ (sổ lương, v.v.)';

  @override
  String get hrqCorrectReason => 'Lý do đính chính';

  @override
  String hrqWageRegisterTitle(String empNo, String ym) {
    return '$empNo $ym đăng ký lương';
  }

  @override
  String hrqWageCorrectTitle(String empNo, String ym) {
    return '$empNo $ym đính chính lương';
  }

  @override
  String hrqWageCorrectNote(String rev) {
    return 'Giá trị hiện tại được giữ trong lịch sử và revision $rev được tạo.';
  }

  @override
  String hrqWageHistoryTitle(String empNo, String ym) {
    return '$empNo $ym lịch sử lương';
  }

  @override
  String get hrqSwChkDisabledCount => 'Số lao động khuyết tật';

  @override
  String get hrqSwChkDisabledRatio =>
      'Tỷ lệ khuyết tật (trong lao động thường xuyên)';

  @override
  String get hrqSwChkSevereShare => 'Tỷ lệ nặng (trong người khuyết tật)';

  @override
  String get hrqSwChkSevereCountRatio =>
      'Số người khuyết tật nặng (so với lao động thường xuyên)';

  @override
  String get hrqSwChkMinWage => 'Số người trả dưới lương tối thiểu';

  @override
  String get hrqSwUnknown => 'Không xác định';

  @override
  String get hrqSwExempt => 'Miễn áp dụng';

  @override
  String hrqSwValRatioReq(String actual, String required, String threshold) {
    return '$actual · cần $required người (ngưỡng $threshold, làm tròn xuống)';
  }

  @override
  String hrqSwValSevereCount(String actual, String required, String threshold) {
    return '$actual người (cần $required người · lao động thường xuyên × $threshold + cộng theo khoảng)';
  }

  @override
  String hrqSwValRatio(String actual, String threshold) {
    return '$actual (ngưỡng ≥ $threshold)';
  }

  @override
  String hrqSwValWage(String actual, String threshold) {
    return '$actual người (ngưỡng lương giờ $threshold KRW)';
  }

  @override
  String hrqSwValCount(String actual, String threshold) {
    return '$actual người (ngưỡng ≥ $threshold người)';
  }

  @override
  String hrqSwBandMin(String min) {
    return 'từ $min người';
  }

  @override
  String hrqSwBandRange(String min, String max) {
    return '$min~$max người';
  }

  @override
  String get hrqSwTitle => 'Chỉ số tuyển dụng nơi làm việc tiêu chuẩn';

  @override
  String get hrqSwNoMonths => 'Không có tháng để tính.';

  @override
  String get hrqSwUnverifiedBanner =>
      '⚠️ Cần kiểm tra — giá trị yêu cầu (số người · tỷ lệ · lương tối thiểu) chưa được đối chiếu với văn bản luật · thông báo gốc. Kết quả chỉ để tham khảo. Nhân viên được đếm theo cuối tháng (có thể khác cách tính lao động thường xuyên theo luật).';

  @override
  String hrqSwMonthStatus(String ym) {
    return 'Tình trạng $ym';
  }

  @override
  String hrqSwOverallBadge(String status) {
    return 'Tổng hợp $status';
  }

  @override
  String get hrqSwOverall => 'Tổng hợp';

  @override
  String get hrqSwHeadcount => 'Lao động thường xuyên';

  @override
  String get hrqSwDisabledWorkers => 'Lao động khuyết tật';

  @override
  String get hrqSwBelowMin => 'Dưới lương tối thiểu';

  @override
  String get hrqSwWageMissing => 'Không có dữ liệu lương';

  @override
  String get hrqSwChecksTitle => 'Kết quả theo yêu cầu';

  @override
  String hrqSwCheckSemantics(String label, String value, String status) {
    return '$label: $value, $status';
  }

  @override
  String hrqSwCheckSemanticsUnverified(
    String label,
    String value,
    String status,
  ) {
    return '$label: $value, $status, cần kiểm tra ngưỡng';
  }

  @override
  String get hrqSwNeedsCheck => '⚠️ Cần kiểm tra';

  @override
  String get hrqSwTrend => 'Xu hướng theo tháng';

  @override
  String get hrqSwRatioPct => 'Tỷ lệ (%)';

  @override
  String get hrqSwDisabledRatioPct => 'Tỷ lệ khuyết tật (%)';

  @override
  String get hrqSwSevereSharePct => 'Tỷ lệ nặng (%)';

  @override
  String get hrqSwMonthlyTable => 'Bảng theo tháng';

  @override
  String get hrqSwEmployed => 'Đang làm việc';

  @override
  String get hrqSwDisabled => 'Khuyết tật';

  @override
  String get hrqSwDisabledRatio => 'Tỷ lệ khuyết tật';

  @override
  String get hrqSwSevereShare => 'Tỷ lệ nặng';

  @override
  String get hrqSwRoster => 'Danh sách';

  @override
  String get hrqSwRulesTitle => 'Ngưỡng yêu cầu (theo ngày hiệu lực)';

  @override
  String get hrqSwItem => 'Hạng mục';

  @override
  String get hrqSwEffectiveFrom => 'Ngày hiệu lực';

  @override
  String get hrqSwBand => 'Khoảng lao động';

  @override
  String get hrqSwValue => 'Giá trị';

  @override
  String get hrqSwPlus => 'Cộng thêm';

  @override
  String hrqSwPlusPersons(String count) {
    return '+$count người';
  }

  @override
  String get hrqSwUnit => 'Đơn vị';

  @override
  String get hrqSwVerified => 'Kiểm tra';

  @override
  String hrqSwVerifiedOn(String date) {
    return 'Đã kiểm tra $date';
  }

  @override
  String get hrqSwArticle => 'Điều khoản';

  @override
  String get hrqSwSourceNote => 'Ghi chú căn cứ';

  @override
  String hrqSwRosterTitle(String ym) {
    return 'Danh sách cá nhân $ym (ẩn tên · đã ghi nhật ký xem)';
  }

  @override
  String get hrqSwDisability => 'Khuyết tật';

  @override
  String get hrqSwMinWage => 'Lương tối thiểu';

  @override
  String get hrqSwRosterConfirm =>
      'Danh sách cá nhân có thông tin khuyết tật. Mở sẽ để lại bản ghi xem (nhật ký kiểm toán). Mở?';

  @override
  String get aipPageTitle => 'AI Job · Mô hình';

  @override
  String get aipAll => 'Tất cả';

  @override
  String aipJobEvents(String id) {
    return 'Sự kiện Job $id';
  }

  @override
  String get aipColService => 'Dịch vụ';

  @override
  String get aipColStatus => 'Trạng thái';

  @override
  String get aipColAttempts => 'Lần thử';

  @override
  String get aipColProgress => 'Tiến độ';

  @override
  String get aipColQueuedAt => 'Thời điểm xếp hàng';

  @override
  String get aipColError => 'Lỗi';

  @override
  String get aipCancelRequested => 'Đã yêu cầu hủy';

  @override
  String get aipCancel => 'Hủy';

  @override
  String get aipModelRegistry => 'Danh mục mô hình';

  @override
  String get aipColModel => 'Mô hình';

  @override
  String get aipColBase => 'Mô hình gốc';

  @override
  String get aipColStage => 'Giai đoạn';

  @override
  String get aipColQaApproval => 'Phê duyệt QA';

  @override
  String get aipColExecApproval => 'Phê duyệt EXEC';

  @override
  String get aipColAliases => 'Bí danh (dịch vụ · lưu lượng)';

  @override
  String get aipColNext => 'Tiếp theo';

  @override
  String aipApprovedMsg(String approver, String to) {
    return '$approver đã phê duyệt ($to)';
  }

  @override
  String aipApproveButton(String approver) {
    return '$approver phê duyệt';
  }

  @override
  String aipPromoteTitle(String model) {
    return 'Chuyển giai đoạn — $model';
  }

  @override
  String get aipNextStage => 'Giai đoạn tiếp theo';

  @override
  String get aipCanaryTraffic => 'Lưu lượng canary (%)';

  @override
  String get aipPromoteSubmit => 'Chuyển';

  @override
  String get aipPromoteButton => 'Chuyển giai đoạn…';

  @override
  String get aipSuggestions => 'Đề xuất AI';

  @override
  String aipPendingCount(String n) {
    return 'Chờ quyết định ($n)';
  }

  @override
  String aipDecidedCount(String n) {
    return 'Đã quyết định ($n)';
  }

  @override
  String get aipSuggBanner =>
      'Kết quả AI luôn là \"đề xuất\" — chỉ được áp dụng khi kỹ sư chấp nhận hoặc từ chối. Ảnh không có điểm đánh dấu không hiển thị độ rộng: \"cần đo tại hiện trường\".';

  @override
  String get aipColType => 'Loại';

  @override
  String get aipColPattern => 'Dạng';

  @override
  String get aipColWidthMax => 'Rộng tối đa (mm)';

  @override
  String get aipColLength => 'Chiều dài (m)';

  @override
  String get aipColConfidence => 'Độ tin cậy';

  @override
  String get aipColReason => 'Lý do';

  @override
  String get aipAccept => 'Chấp nhận';

  @override
  String get aipRejectTitle => 'Từ chối đề xuất AI';

  @override
  String get aipReject => 'Từ chối';

  @override
  String get aipAuditTitle => 'Kiểm toán suy luận (chỉ băm · metadata)';

  @override
  String get aipAuditTab => 'Kiểm toán suy luận';

  @override
  String get aipColTime => 'Thời điểm';

  @override
  String get droneStatusDraft => 'Nháp';

  @override
  String get droneStatusSubmitted => 'Đã nộp (chờ phê duyệt)';

  @override
  String get droneStatusApproved => 'Đã phê duyệt';

  @override
  String get droneStatusRejected => 'Bị trả lại';

  @override
  String get droneStatusCompleted => 'Đã bay xong';

  @override
  String get droneStatusCancelled => 'Đã hủy';

  @override
  String get droneStepSubmitted => 'Đã nộp';

  @override
  String get droneCheckPilot => 'Chứng chỉ người điều khiển';

  @override
  String get droneCheckInsurance => 'Bảo hiểm thiết bị bay';

  @override
  String get droneCheckCalibration => 'Hiệu chuẩn · tình trạng thiết bị bay';

  @override
  String get droneCheckAuthority => 'Phê duyệt bay của cơ quan quản lý';

  @override
  String get droneCheckAltitude => 'Giới hạn độ cao';

  @override
  String get droneCheckReservation => 'Đặt trước thiết bị';

  @override
  String get droneCheckCheckout => 'Xuất thiết bị';

  @override
  String get droneVideoUploading => 'Chờ tải lên';

  @override
  String get droneVideoStored => 'Đã lưu (WORM)';

  @override
  String get droneVideoRejected => 'Bị từ chối';

  @override
  String get droneGeoTelemetry => 'Telemetry video';

  @override
  String get droneGeoInterpolated => 'Nội suy từ nhật ký bay';

  @override
  String get droneGeoNone => 'Không có vị trí';

  @override
  String droneCrackText(
    String status,
    String n,
    String pending,
    String linked,
  ) {
    return 'Phát hiện vết nứt $status · đề xuất $n ($pending chờ xem xét) · liên kết khuyết tật $linked';
  }

  @override
  String get droneFlowNote =>
      'Kế hoạch bay → nhập phê duyệt bay của cơ quan quản lý (số phê duyệt · thời hạn; không gọi API của cơ quan bên ngoài) → kiểm tra trước (chứng chỉ người điều khiển · bảo hiểm · hiệu chuẩn · đặt trước) → nộp → phê duyệt (PM không phải người lập hoặc người điều khiển) → nhật ký bay (thời gian thực · đường bay · tệp log) → tải video → trích xuất khung hình → xem xét vết nứt bằng AI → bản nháp khuyết tật. Tái tạo 3D là giai đoạn tiếp theo.';

  @override
  String get droneNoDrones =>
      'Không có thiết bị drone (UAV) — hãy đăng ký ở màn hình thiết bị · hiệu chuẩn';

  @override
  String get droneCreatePlan => 'Đăng ký kế hoạch bay';

  @override
  String get droneAircraft => 'Thiết bị bay';

  @override
  String get droneSite => 'Hiện trường';

  @override
  String get droneFacility => 'Công trình';

  @override
  String get dronePurpose => 'Mục đích';

  @override
  String get droneFlightDate => 'Ngày bay (KST)';

  @override
  String get droneStartHhmm => 'Bắt đầu (HH:mm)';

  @override
  String get droneEndHhmm => 'Kết thúc (HH:mm)';

  @override
  String get droneMaxAltM => 'Độ cao tối đa (m)';

  @override
  String get droneArea => 'Khu vực bay (kinh độ,vĩ độ; … ít nhất 3 điểm)';

  @override
  String get droneReservationLink => 'Liên kết đặt trước thiết bị';

  @override
  String get droneNotLinked => 'Không liên kết';

  @override
  String get droneRegister => 'Đăng ký';

  @override
  String get droneCreateNote =>
      'Người điều khiển là người đăng ký (chính bạn). Kết quả kiểm tra xem ở màn hình chi tiết sau khi đăng ký.';

  @override
  String get droneCheckFormat => 'Hãy kiểm tra định dạng ngày · giờ · khu vực';

  @override
  String get dronePlansTitle => 'Kiểm tra bằng drone · Kế hoạch bay';

  @override
  String dronePlansCount(String n) {
    return 'Kế hoạch bay ($n)';
  }

  @override
  String get droneRefresh => 'Làm mới';

  @override
  String get droneNoPlans => 'Chưa có kế hoạch bay';

  @override
  String get droneColPlannedFrom => 'Bắt đầu dự kiến (KST)';

  @override
  String get droneColAltM => 'Độ cao (m)';

  @override
  String get droneColAuthorityNo => 'Số phê duyệt của cơ quan';

  @override
  String get droneColStatus => 'Trạng thái';

  @override
  String get droneAuthorityTitle => 'Nhập phê duyệt bay của cơ quan quản lý';

  @override
  String get droneAuthorityName => 'Cơ quan quản lý';

  @override
  String get droneApprovalNo => 'Số phê duyệt';

  @override
  String get droneApprovalFrom => 'Ngày bắt đầu phê duyệt (KST)';

  @override
  String get droneApprovalTo => 'Ngày kết thúc phê duyệt (KST, hết ngày đó)';

  @override
  String get dronePhotoPermitNo => 'Số giấy phép chụp ảnh trên không';

  @override
  String get droneEnter => 'Nhập';

  @override
  String get droneAuthorityNote =>
      'Không gọi hệ thống của cơ quan bên ngoài. Ghi đúng số · thời hạn trên giấy phê duyệt đã nhận.';

  @override
  String get droneAuthorityEntered => 'Đã nhập phê duyệt của cơ quan';

  @override
  String get droneRejectTitle => 'Trả lại kế hoạch bay';

  @override
  String get droneReason => 'Lý do';

  @override
  String get droneReject => 'Trả lại';

  @override
  String get droneCancelConfirm => 'Hủy kế hoạch bay này?';

  @override
  String get droneCancelOk => 'Hủy kế hoạch';

  @override
  String get droneFlightRecord => 'Nhật ký bay';

  @override
  String get droneTakeoffHhmm => 'Cất cánh (HH:mm)';

  @override
  String get droneLandingHhmm => 'Hạ cánh (HH:mm)';

  @override
  String get droneTrack => 'Đường bay (kinh độ,vĩ độ,độ cao; …)';

  @override
  String get droneMaxAltOptional =>
      'Độ cao tối đa (m, để trống = giá trị lớn nhất của đường bay)';

  @override
  String get droneAttachLog => 'Đính kèm tệp log (PDF · ảnh · CSV · DAT)';

  @override
  String get droneRecordSubmit => 'Ghi';

  @override
  String get droneRecordNote =>
      'Chỉ người điều khiển mới được ghi. Bay ngoài khu vực · ngoài thời hạn phê duyệt được lưu thành cảnh báo.';

  @override
  String get droneCheckTrackFormat => 'Hãy kiểm tra định dạng giờ · đường bay';

  @override
  String droneRecordedWarn(String warnings) {
    return 'Nhật ký bay (cảnh báo: $warnings)';
  }

  @override
  String droneVideoStoredMsg(String file) {
    return 'Đã lưu video · đã yêu cầu trích xuất khung hình — $file';
  }

  @override
  String dronePlanTitle(String site) {
    return 'Kế hoạch bay — $site';
  }

  @override
  String get dronePlanKst => 'Kế hoạch (KST)';

  @override
  String get droneMaxAlt => 'Độ cao tối đa';

  @override
  String get dronePilot => 'Người điều khiển';

  @override
  String get droneReservation => 'Đặt trước';

  @override
  String get droneAuthority => 'Phê duyệt của cơ quan';

  @override
  String get droneNotEntered => 'Chưa nhập';

  @override
  String get droneRejectReason => 'Lý do trả lại';

  @override
  String get dronePreChecks => 'Kiểm tra trước';

  @override
  String droneBlockingItems(String items) {
    return 'Mục chặn nộp · phê duyệt: $items';
  }

  @override
  String droneCheckWarnTitle(String check) {
    return '$check (tham khảo)';
  }

  @override
  String get droneAuthorityButton => 'Nhập phê duyệt của cơ quan…';

  @override
  String get droneSubmit => 'Nộp';

  @override
  String get droneApprove => 'Phê duyệt';

  @override
  String get droneRejectButton => 'Trả lại…';

  @override
  String get droneRecordButton => 'Nhật ký bay…';

  @override
  String get droneCancelPlan => 'Hủy kế hoạch';

  @override
  String get droneFourEyes =>
      'Người lập · người điều khiển không được phê duyệt (4-eyes) — một PM khác phê duyệt.';

  @override
  String get droneTakeoffLanding => 'Cất cánh ~ hạ cánh (KST)';

  @override
  String get droneActualTime => 'Thời gian bay thực tế';

  @override
  String droneMinutes(String n) {
    return '$n phút';
  }

  @override
  String get droneOutOfArea => 'Ra ngoài khu vực';

  @override
  String get droneExists => 'Có';

  @override
  String get droneNone => 'Không';

  @override
  String get droneOutsidePeriod => 'Ngoài thời hạn phê duyệt';

  @override
  String get droneYes => 'Có';

  @override
  String get droneNo => 'Không';

  @override
  String get droneLogFile => 'Tệp log';

  @override
  String droneVideosCount(String n) {
    return 'Video drone ($n)';
  }

  @override
  String get droneUploadVideo => 'Tải video · trích xuất khung hình';

  @override
  String get droneNoVideos => 'Chưa có video nào';

  @override
  String get droneVideosAfterRecord => 'Tải video lên sau khi ghi nhật ký bay';

  @override
  String get droneColFile => 'Tệp';

  @override
  String get droneColSizeB => 'Kích thước (B)';

  @override
  String get droneColExtract => 'Trích xuất';

  @override
  String get droneFrame => 'Khung hình';

  @override
  String get droneHistory => 'Lịch sử';

  @override
  String get droneColTimeKst => 'Thời điểm (KST)';

  @override
  String get droneColAction => 'Thao tác';

  @override
  String get droneColActor => 'Người xử lý';

  @override
  String droneVideoTitle(String file) {
    return 'Video drone — $file';
  }

  @override
  String get droneSize => 'Kích thước';

  @override
  String get droneRecordedAt => 'Bắt đầu quay (KST)';

  @override
  String get droneFlight => 'Chuyến bay';

  @override
  String get droneNoFlightLink =>
      'Chưa liên kết nhật ký bay (vị trí = chỉ telemetry)';

  @override
  String get droneExtract => 'Trích xuất khung hình';

  @override
  String get droneNotRequested => 'Chưa yêu cầu';

  @override
  String droneExtractInfo(String job, String ms, String max) {
    return '$job (mỗi $ms ms · tối đa $max khung)';
  }

  @override
  String get droneRejectedReason => 'Lý do từ chối';

  @override
  String get droneExtractRequested => 'Đã yêu cầu trích xuất khung hình';

  @override
  String get droneExtracting =>
      'Đang trích xuất khung hình — nếu worker (ffmpeg) tắt, trạng thái sẽ là \"chờ\". Hãy làm mới để kiểm tra.';

  @override
  String droneFramesCount(String n) {
    return 'Khung hình ($n)';
  }

  @override
  String get droneNoFrames => 'Chưa có khung hình nào được trích xuất';

  @override
  String get droneAiReview => 'Xem xét AI →';

  @override
  String droneFrameReviewTitle(String index) {
    return 'Xem xét AI khung hình drone — #$index';
  }

  @override
  String droneMemoBanner(String memo) {
    return 'Vị trí ghi vào ghi chú bản nháp khuyết tật: $memo';
  }

  @override
  String get droneNoRounds =>
      'Dự án này chưa có đợt khảo sát hiện trường — hãy tạo đợt để đưa bản nháp khuyết tật vào trước (đợt khảo sát · thiết lập khu vực)';

  @override
  String get droneRoundLabel => 'Đợt khảo sát cho bản nháp khuyết tật';

  @override
  String droneRoundText(String no, String type, String status) {
    return 'Đợt $no · $type · $status';
  }

  @override
  String get crackStageUndecided => 'Chưa quyết định';

  @override
  String get crackStageNotQueued => 'Chưa vào hàng đợi gán nhãn';

  @override
  String get crackStageLabelQueue => 'Hàng đợi gán nhãn (chờ duyệt)';

  @override
  String get crackStageAdjudicated => 'Đã duyệt (chờ commit)';

  @override
  String get crackStageDiscarded => 'Duyệt bị trả lại';

  @override
  String get crackStageCommitted => 'Commit dataset (có thể huấn luyện)';

  @override
  String get crackBlockerNoConsent => 'Dự án chưa đồng ý cho huấn luyện';

  @override
  String get crackBlockerBlur => 'Chưa che mặt · biển số';

  @override
  String get crackBlockerSample =>
      'Chỉ mẫu (20%) của các chấp nhận vào hàng đợi gán nhãn';

  @override
  String get crackTitle => 'Xem xét vết nứt bằng AI';

  @override
  String get crackBanner =>
      'Kết quả AI là \"đề xuất\". Chỉ được đưa vào bản nháp khuyết tật · báo cáo khi kỹ sư chấp nhận, sửa hoặc từ chối. Ảnh không có điểm đánh dấu không hiển thị độ rộng: \"cần đo tại hiện trường\".';

  @override
  String get crackRound => 'Đợt khảo sát';

  @override
  String crackRoundText(String no, String type, String status) {
    return 'Đợt $no · $type · $status';
  }

  @override
  String crackVerifiedPhotos(String n) {
    return 'Ảnh hiện trường đã xác minh ($n)';
  }

  @override
  String get crackNoPhotos =>
      'Chưa có ảnh nào qua xác minh băm (VERIFIED) — hãy tải ảnh lên từ ứng dụng hiện trường rồi xem lại';

  @override
  String get crackColDefect => 'Khuyết tật';

  @override
  String get crackColKind => 'Loại ảnh';

  @override
  String get crackColTaken => 'Chụp lúc';

  @override
  String get crackColSizeB => 'Kích thước (B)';

  @override
  String get crackReviewing => 'Đang xem xét';

  @override
  String get crackReview => 'Xem xét';

  @override
  String crackDetectRequested(String status) {
    return 'Đã yêu cầu phát hiện vết nứt — $status';
  }

  @override
  String crackDetectRequestedQueue(String status, String position) {
    return 'Đã yêu cầu phát hiện vết nứt — $status (vị trí hàng đợi $position)';
  }

  @override
  String get crackJobs => 'Job phát hiện vết nứt';

  @override
  String get crackRequest => 'Yêu cầu phát hiện vết nứt';

  @override
  String get crackRefresh => 'Làm mới';

  @override
  String crackPendingJobs(String n) {
    return '$n Job đang xử lý — nếu worker AI tắt, trạng thái sẽ là \"chờ\" (các chức năng ERP khác vẫn bình thường). Hãy làm mới để xem kết quả.';
  }

  @override
  String get crackNoJobs => 'Chưa có yêu cầu phát hiện nào';

  @override
  String get crackColService => 'Dịch vụ';

  @override
  String get crackColStatus => 'Trạng thái';

  @override
  String get crackColAttempts => 'Lần thử';

  @override
  String get crackColRequested => 'Yêu cầu lúc';

  @override
  String get crackColError => 'Lỗi';

  @override
  String crackSuggestionsCount(String n) {
    return 'Đề xuất AI ($n)';
  }

  @override
  String get crackNoSuggestions =>
      'Chưa có đề xuất — khi phát hiện xong, khung · loại · độ rộng vết nứt sẽ hiện trên ảnh.';

  @override
  String get crackColType => 'Loại';

  @override
  String get crackColWidthMax => 'Rộng tối đa (mm)';

  @override
  String get crackColConfidence => 'Độ tin cậy';

  @override
  String get crackColDraft => 'Bản nháp khuyết tật';

  @override
  String get crackLinked => '✓ Đã liên kết';

  @override
  String get crackMeasureOnSite => 'Cần đo tại hiện trường';

  @override
  String get crackImageFailed =>
      'Không tải được ảnh gốc (chỉ hiển thị vị trí khung)';

  @override
  String get crackImageLoading => 'Đang tải ảnh…';

  @override
  String get crackImageSemantic =>
      'Ảnh vết nứt gốc (bên dưới khung đề xuất AI)';

  @override
  String crackBoxSemantic(String label) {
    return 'Khung đề xuất AI $label';
  }

  @override
  String get crackModifyTitle => 'Sửa rồi chấp nhận đề xuất AI';

  @override
  String get crackDefectType => 'Loại khuyết tật';

  @override
  String get crackTypeCrack => 'Vết nứt';

  @override
  String get crackTypeSpall => 'Bong tróc mảng';

  @override
  String get crackTypeScaling => 'Bong lớp mặt';

  @override
  String get crackTypeEfflorescence => 'Hiện tượng muối hóa';

  @override
  String get crackTypeRebar => 'Lộ cốt thép';

  @override
  String get crackTypeLeak => 'Rò rỉ nước';

  @override
  String get crackWidthMaxField => 'Độ rộng vết nứt tối đa (mm)';

  @override
  String get crackLengthM => 'Chiều dài (m)';

  @override
  String get crackPatternField => 'Dạng vết nứt';

  @override
  String get crackBboxField =>
      'Khung px (hàng trên,cột trái,hàng dưới,cột phải)';

  @override
  String get crackDescription => 'Mô tả';

  @override
  String get crackModifyReason => 'Lý do sửa';

  @override
  String get crackModifySubmit => 'Chấp nhận có sửa';

  @override
  String get crackModifyNote =>
      'Chỉ gửi các mục đã thay đổi lên máy chủ (trước · sau được lưu thành diff phản hồi; ảnh đã có đồng ý · đã che sẽ vào hàng đợi gán nhãn).';

  @override
  String get crackNoChange =>
      'Không có giá trị nào thay đổi — nếu giữ nguyên, hãy bấm \"Chấp nhận\"';

  @override
  String crackModifiedMsg(String fields) {
    return 'Đã chấp nhận có sửa ($fields)';
  }

  @override
  String get crackRejectTitle => 'Từ chối đề xuất AI';

  @override
  String get crackReason => 'Lý do';

  @override
  String get crackReject => 'Từ chối';

  @override
  String get crackNoZones => 'Không có khu vực mở để đưa khuyết tật vào';

  @override
  String get crackDraftTitle => 'Tạo bản nháp khuyết tật';

  @override
  String get crackZone => 'Khu vực';

  @override
  String get crackDraftSubmit => 'Tạo bản nháp';

  @override
  String get crackDraftNote =>
      'Tạo khuyết tật FLD từ giá trị đã chấp nhận (phương pháp đo AI) và liên kết với đề xuất này. Hãy chỉnh vị trí trên bản vẽ trong ứng dụng hiện trường.';

  @override
  String get crackDraftOpRejected => 'Op bản nháp khuyết tật bị từ chối';

  @override
  String crackDraftLinked(String id) {
    return 'Đã liên kết bản nháp khuyết tật — $id';
  }

  @override
  String crackSuggestionId(String id) {
    return 'Đề xuất $id';
  }

  @override
  String get crackPattern => 'Dạng';

  @override
  String get crackWidthMax => 'Rộng tối đa';

  @override
  String get crackLength => 'Chiều dài';

  @override
  String get crackScale => 'Tỉ lệ';

  @override
  String get crackAccept => 'Chấp nhận';

  @override
  String get crackModifyButton => 'Sửa…';

  @override
  String get crackRejectButton => 'Từ chối…';

  @override
  String crackDecision(String decision, String at) {
    return 'Quyết định: $decision · $at';
  }

  @override
  String crackDecisionReason(String decision, String reason, String at) {
    return 'Quyết định: $decision · $reason · $at';
  }

  @override
  String get crackDraftButton => 'Tạo bản nháp khuyết tật…';

  @override
  String get crackDraftNone => 'Bản nháp khuyết tật: chưa có';

  @override
  String crackDraftLinkedInfo(String id) {
    return 'Bản nháp khuyết tật: $id (khuyết tật FLD — chỉnh vị trí · ảnh ở màn hình khảo sát hiện trường)';
  }

  @override
  String get crackTrainingPath => 'Lộ trình dữ liệu huấn luyện';

  @override
  String crackLabelTask(String id, String status, String score) {
    return 'Tác vụ gán nhãn $id · $status · ưu tiên $score';
  }

  @override
  String get crackEligibleYes =>
      'Có thể huấn luyện (training_eligible): có — đã commit vào dataset';

  @override
  String get crackEligibleNo =>
      'Có thể huấn luyện (training_eligible): không — chỉ có sau khi duyệt và commit vào dataset';

  @override
  String get labelingCrackNone => 'Không có vết nứt';

  @override
  String get labelingCrackHorizontal => 'Vết nứt ngang';

  @override
  String get labelingCrackVertical => 'Vết nứt dọc';

  @override
  String get labelingCrackDiagonal => 'Vết nứt chéo';

  @override
  String get labelingCrackMap => 'Vết nứt dạng lưới';

  @override
  String get labelingCrackOther => 'Khác';

  @override
  String get labelingConfLow => 'Thấp';

  @override
  String get labelingConfMedium => 'Trung bình';

  @override
  String get labelingConfHigh => 'Cao';

  @override
  String get labelingStatusOpen => 'Đang chờ';

  @override
  String get labelingStatusInProgress => 'Đang làm';

  @override
  String get labelingStatusSubmitted => 'Đã nộp (chờ kiểm duyệt)';

  @override
  String get labelingStatusAgreed => 'Hai nhãn thống nhất';

  @override
  String get labelingStatusAdjudication => 'Không khớp (cần kiểm duyệt)';

  @override
  String get labelingStatusDone => 'Đã duyệt';

  @override
  String get labelingStatusDiscarded => 'Bị từ chối';

  @override
  String get labelingStepLocate => '1. Đánh dấu vị trí vết nứt';

  @override
  String get labelingStepType => '2. Chọn loại vết nứt';

  @override
  String get labelingStepConfidence => '3. Chọn độ tin cậy';

  @override
  String get labelingStepConfirm => '4. Kiểm tra · nộp';

  @override
  String labelingBoxDescribe(
    String n,
    String x0,
    String x1,
    String y0,
    String y1,
  ) {
    return 'Hộp $n: ngang $x0 ~ $x1, dọc $y0 ~ $y1';
  }

  @override
  String get labelingProblemType => 'Hãy chọn loại vết nứt.';

  @override
  String get labelingProblemConfidence => 'Hãy chọn độ tin cậy.';

  @override
  String get labelingProblemNoneWithBox =>
      '\"Không có vết nứt\" thì không được có hộp. Hãy xóa các hộp.';

  @override
  String get labelingProblemNoBox =>
      'Hãy đánh dấu vị trí vết nứt bằng ít nhất 1 hộp.';

  @override
  String labelingWorkload(String n, String minutes) {
    return 'Hôm nay: đã nộp $n · làm việc $minutes phút';
  }

  @override
  String get labelingAgreementNone =>
      'Không so sánh vì số bài nộp không phải là 2.';

  @override
  String get labelingSameType => 'Cùng loại';

  @override
  String get labelingDiffType => 'Khác loại';

  @override
  String labelingAgreement(
    String same,
    String iou,
    String minIou,
    String result,
  ) {
    return '$same · $iou (ngưỡng $minIou) → $result';
  }

  @override
  String get labelingAgreed => 'thống nhất';

  @override
  String get labelingDisagreed => 'không khớp';

  @override
  String labelingOpened(String step) {
    return 'Đã mở nhiệm vụ. $step.';
  }

  @override
  String get labelingNoTask =>
      'Hiện không có nhiệm vụ. Hãy thử lại sau giây lát.';

  @override
  String get labelingSubmittedOk => 'Đã nộp';

  @override
  String get labelingSubmittedNext =>
      'Đã nộp. Nhấn \"Nhận nhiệm vụ tiếp\" để nhận nhiệm vụ tiếp theo.';

  @override
  String get labelingReleaseConfirm =>
      'Trả lại nhiệm vụ này? Người khác sẽ làm tiếp.';

  @override
  String get labelingRelease => 'Trả lại';

  @override
  String get labelingReleasedOk => 'Đã trả lại';

  @override
  String get labelingReleasedSay => 'Đã trả lại.';

  @override
  String labelingSayType(String type) {
    return 'Loại vết nứt: $type.';
  }

  @override
  String labelingSayConfidence(String confidence) {
    return 'Độ tin cậy: $confidence.';
  }

  @override
  String labelingBoxRemoved(String n, String left) {
    return 'Đã xóa hộp $n. Còn $left hộp.';
  }

  @override
  String get labelingFirstCorner =>
      'Đã chọn góc thứ nhất. Hãy chạm vào góc đối diện.';

  @override
  String get labelingBoxTooSmallRetry =>
      'Hộp quá nhỏ nên không được thêm. Hãy chạm lại hai điểm.';

  @override
  String labelingBoxAdded(String box) {
    return 'Đã thêm $box.';
  }

  @override
  String get labelingAddByNumbersTitle => 'Thêm hộp theo tọa độ (%)';

  @override
  String get labelingLeftX => 'Vị trí ngang bên trái %';

  @override
  String get labelingTopY => 'Vị trí dọc phía trên %';

  @override
  String get labelingRightX => 'Vị trí ngang bên phải %';

  @override
  String get labelingBottomY => 'Vị trí dọc phía dưới %';

  @override
  String get labelingInsert => 'Thêm';

  @override
  String get labelingBoxTooSmall =>
      'Hộp quá nhỏ. Mỗi cạnh phải từ 1 % trở lên.';

  @override
  String get labelingTodayWorkload => 'Khối lượng hôm nay';

  @override
  String labelingBreakBanner(String every) {
    return 'Bạn đã làm việc hơn $every phút. Hãy nghỉ 10 phút. Nhiệm vụ vẫn được giữ nguyên trong lúc nghỉ.';
  }

  @override
  String get labelingRested => 'Tôi đã nghỉ';

  @override
  String get labelingBreakRecorded => 'Đã ghi nhận thời gian nghỉ.';

  @override
  String labelingStatusSemantics(String status) {
    return 'Thông báo: $status';
  }

  @override
  String get labelingClaimSection => 'Nhận nhiệm vụ';

  @override
  String get labelingClaimInfo =>
      'Mỗi lần chỉ nhận 1 nhiệm vụ. Ảnh chỉ hiển thị sau khi đã che khuôn mặt · biển số xe.';

  @override
  String get labelingClaimNext => 'Nhận nhiệm vụ tiếp (N)';

  @override
  String labelingTaskTitle(String id, String mode) {
    return 'Nhiệm vụ $id · $mode';
  }

  @override
  String get labelingDual => 'Gắn nhãn kép (2 người)';

  @override
  String get labelingSingle => 'Gắn nhãn đơn';

  @override
  String get labelingPrevKey => 'Quay lại (Esc)';

  @override
  String get labelingSubmitKey => 'Nộp (Ctrl+Enter)';

  @override
  String get labelingNextKey => 'Tiếp (Ctrl+Enter)';

  @override
  String get labelingLocateInfo =>
      'Chạm vào ảnh hai lần để hộp bao trọn hai đầu vết nứt (trên trái → dưới phải, thứ tự tùy ý). Nếu không có vết nứt, nhấn \"Không có vết nứt\".';

  @override
  String labelingImageSemantics(String n) {
    return 'Ảnh nhiệm vụ. Chạm hai lần để tạo hộp. Hiện có $n hộp.';
  }

  @override
  String labelingImageSemanticsPending(String n) {
    return 'Ảnh nhiệm vụ. Chạm hai lần để tạo hộp. Hiện có $n hộp. Đã chọn góc thứ nhất.';
  }

  @override
  String get labelingImageFailed =>
      'Không tải được ảnh. Có thể nhập tọa độ hoặc chọn \"Không có vết nứt\".';

  @override
  String get labelingAddByNumbers => 'Thêm hộp theo tọa độ';

  @override
  String labelingRemoveBox(String n) {
    return 'Xóa hộp $n';
  }

  @override
  String get labelingCrackType => 'Loại vết nứt';

  @override
  String get labelingConfidence => 'Độ tin cậy';

  @override
  String get labelingBoxes => 'Hộp';

  @override
  String get labelingNotChosen => 'Chưa chọn';

  @override
  String labelingBoxCount(String n) {
    return '$n';
  }

  @override
  String get labelingCanSubmit => 'Có thể nộp.';

  @override
  String get labelingShortcuts => 'Phím tắt';

  @override
  String get labelingShortcutHelp =>
      'N nhiệm vụ tiếp · 1~6 loại vết nứt · Q thấp · W trung bình · E cao · Delete xóa hộp cuối · Ctrl+Enter bước tiếp · nộp · Esc bước trước. Dùng Tab để chuyển nút và Enter · Space để nhấn.';

  @override
  String get labelingLetterKeys => 'Dùng phím tắt một ký tự (N · 1~6 · Q W E)';

  @override
  String get labelingLetterKeysHint =>
      'Hãy tắt nếu dùng nhập bằng giọng nói · thiết bị công tắc.';

  @override
  String get labelingAllBeforeDecision => 'Tất cả chưa quyết định';

  @override
  String get labelingQueue => 'Hàng đợi nhãn';

  @override
  String get labelingTask => 'Nhiệm vụ';

  @override
  String get labelingStatus => 'Trạng thái';

  @override
  String get labelingPriority => 'Ưu tiên';

  @override
  String get labelingLabeler => 'Người gắn nhãn';

  @override
  String get labelingSubmitted => 'Đã nộp';

  @override
  String get labelingBlur => 'Làm mờ';

  @override
  String get labelingBlurDone => 'Xong';

  @override
  String get labelingBlurNotDone => 'Chưa xong';

  @override
  String get labelingSource => 'Nguồn';

  @override
  String get labelingOpen => 'Mở';

  @override
  String labelingTaskId(String id) {
    return 'Nhiệm vụ $id';
  }

  @override
  String get labelingDualLabel => 'Nhãn kép';

  @override
  String get labelingYesTwo => 'Có (2 người)';

  @override
  String get labelingNoOne => 'Không (1 người)';

  @override
  String get labelingGuideline => 'Hướng dẫn';

  @override
  String get labelingFirstSubmitter => 'Người nộp đầu tiên';

  @override
  String get labelingAssign => 'Phân công người gắn nhãn';

  @override
  String get labelingLabelerIdField => 'ID nhân viên gắn nhãn (UUID)';

  @override
  String get labelingMakeDual => 'Chuyển sang nhãn kép (2 người)';

  @override
  String get labelingAssignSubmit => 'Phân công';

  @override
  String get labelingAssigned => 'Đã phân công';

  @override
  String labelingCompare(String text) {
    return 'So sánh bài nộp: $text';
  }

  @override
  String get labelingSlot => 'Vị trí';

  @override
  String get labelingPolygons => 'Đa giác';

  @override
  String get labelingDurationSec => 'Thời gian (giây)';

  @override
  String get labelingApprovedWith => 'Đã duyệt theo bài nộp này';

  @override
  String labelingApproveSlot(String slot) {
    return 'Duyệt nhãn này (vị trí $slot)';
  }

  @override
  String get labelingApproved => 'Đã duyệt';

  @override
  String get labelingApprove => 'Duyệt';

  @override
  String get labelingReject => 'Từ chối';

  @override
  String get labelingRejectReason =>
      'Lý do từ chối (lời nhắn cho người gắn nhãn)';

  @override
  String get labelingRejected => 'Đã từ chối';

  @override
  String labelingDecided(String result, String at) {
    return 'Đã quyết định: $result · $at';
  }

  @override
  String get labelingDecisionApproved => 'duyệt';

  @override
  String get labelingDecisionRejected => 'từ chối';

  @override
  String get fldMatchKpiStale => 'Chưa giải quyết từ đợt cũ';

  @override
  String fldMatchStaleTitle(int count) {
    return 'Chưa giải quyết từ đợt cũ ($count) — khuyết tật còn ở trạng thái không tiếp cận được từ các đợt trước đợt liền trước';
  }

  @override
  String get fldMatchStaleIntro =>
      'Khuyết tật của các đợt cũ hơn đợt liền trước có trạng thái kế thừa cuối cùng là không tiếp cận được, sau đó không được nối và không được chỉ định đã sửa chữa · không tìm thấy. Phải chỉ định lại ở đợt này thì mới khóa được khu vực cuối của đợt (BR-FLD-005). Nếu đã tìm thấy cùng vết nứt ở đợt này, hãy nối từ màn hình theo dõi của khuyết tật đó.';

  @override
  String get fldMatchStaleEmpty =>
      'Không có khuyết tật chưa giải quyết từ đợt cũ';

  @override
  String get fldMatchColLastCarryRound => 'Đợt chỉ định không tiếp cận';

  @override
  String get fldMatchColLastCarryReason => 'Lý do khi đó';

  @override
  String get fldAdmIssueStaleOpen => 'Chưa giải quyết từ đợt cũ';

  @override
  String fldAdmCarryStaleNote(int count) {
    return '$count khuyết tật còn ở trạng thái không tiếp cận được từ các đợt trước đợt liền trước cũng phải chỉ định lại trạng thái kế thừa ở đợt này.';
  }

  @override
  String fldAdmLockedWithWarnings(int count) {
    return 'Đã khóa khu vực — $count khuyết tật chưa có trạng thái kế thừa được cho qua theo cấu hình (lock-requires-carry=false) và đã ghi vào nhật ký kiểm toán';
  }

  @override
  String inboxHrqDisabilityExpiringTitle(int count, int days) {
    return '$count người · hết hạn công nhận trong $days ngày';
  }

  @override
  String authOidcError(String error) {
    return 'Lỗi OIDC: $error';
  }

  @override
  String authSessionExpired(String error) {
    return 'Phiên đăng nhập đã hết hạn. Hãy đăng nhập lại ($error)';
  }

  @override
  String authLoginFailed(String error) {
    return 'Đăng nhập OIDC thất bại: $error';
  }

  @override
  String get authOidcUnsupported =>
      'Nền tảng này không hỗ trợ đăng nhập OIDC (dùng chế độ dev)';

  @override
  String get authStateMismatch => 'state không khớp';

  @override
  String authTokenExchangeFailed(String status) {
    return 'Trao đổi token thất bại HTTP $status';
  }

  @override
  String get authNoCode => 'Phản hồi đăng nhập không có code';

  @override
  String authRefreshRejected(String status) {
    return 'refresh bị từ chối HTTP $status';
  }

  @override
  String get authNoRefreshToken => 'không có refresh token';

  @override
  String authRefreshFailed(String status) {
    return 'Làm mới token thất bại HTTP $status';
  }

  @override
  String get cstPerCloseDialog => 'Khóa sổ kỳ kế toán (ADMIN)';

  @override
  String get cstPerMonthField => 'Tháng (yyyy-MM)';

  @override
  String get cstPerClose => 'Khóa sổ';

  @override
  String cstPerClosed(String ym) {
    return 'Đã khóa sổ $ym';
  }

  @override
  String cstPerCloseBlocked(String blockers) {
    return 'Không thể khóa sổ — $blockers';
  }

  @override
  String cstPerReopenDialog(String ym) {
    return 'Mở lại kỳ kế toán (SYSADMIN · bắt buộc lý do) — $ym';
  }

  @override
  String get cstPerReason => 'Lý do';

  @override
  String get cstPerReopen => 'Mở lại';

  @override
  String get cstPerTitle => 'Kỳ kế toán chi phí (CST)';

  @override
  String get cstPerCloseBtn => 'Khóa sổ kỳ';

  @override
  String get cstPerBanner =>
      'Điều kiện khóa sổ: đã nhận khóa sổ tháng HRQ + đối chiếu ngày công HRQ↔CST MATCHED. Chi phí phát sinh trong tháng đã khóa sẽ chuyển sang tháng mở tiếp theo.';

  @override
  String get cstPerListTitle => 'Kỳ kế toán · kết quả đối chiếu';

  @override
  String get cstPerColMonth => 'Tháng';

  @override
  String get cstPerColStatus => 'Trạng thái';

  @override
  String get cstPerColHrqClosed => 'Đã nhận khóa sổ HRQ';

  @override
  String get cstPerColRecon => 'Đối chiếu';

  @override
  String get cstPerColHrqMandays => 'Ngày công HRQ';

  @override
  String get cstPerColCstMandays => 'Ngày công CST';

  @override
  String get cstPerColDiff => 'Chênh lệch';

  @override
  String get cstPerColCloseReopen => 'Khóa sổ / mở lại';

  @override
  String cstPerReconDetail(String ym) {
    return 'Chi tiết đối chiếu $ym';
  }

  @override
  String get cstPerTime => 'Thời điểm';

  @override
  String get cstPerNoDiff => 'Không có chênh lệch';

  @override
  String get cstPerColProject => 'Dự án';

  @override
  String get cstPerColEngineer => 'Kỹ sư';

  @override
  String get cstPerColGrade => 'Cấp';

  @override
  String get cstPerColWork => 'Loại công việc';

  @override
  String get cstPerNoRecon => 'Không có kết quả đối chiếu';

  @override
  String get cstLedTitle => 'Sổ cái chi phí · EVM';

  @override
  String get cstLedQuery => 'Tra cứu';

  @override
  String cstLedEvmTrend(String n) {
    return 'Xu hướng EVM (snapshot hằng ngày $n)';
  }

  @override
  String get cstLedNoSnapshots => 'Không có snapshot';

  @override
  String get cstLedYWon => 'KRW';

  @override
  String get cstLedPv => 'PV giá trị kế hoạch';

  @override
  String get cstLedEv => 'EV giá trị thu được';

  @override
  String get cstLedAc => 'AC chi phí thực tế';

  @override
  String get cstLedYIndex => 'Chỉ số';

  @override
  String get cstLedLedgerTitle =>
      'Sổ cái chi phí (append-only · đính chính = bút toán đảo + dòng mới)';

  @override
  String get cstFxeSubcontract => 'Thầu phụ (địa phương)';

  @override
  String get cstFxeTravel => 'Công tác phí';

  @override
  String get cstFxeLodging => 'Lưu trú';

  @override
  String get cstFxeVehicle => 'Xe cộ';

  @override
  String get cstFxeEquipUse => 'Sử dụng thiết bị';

  @override
  String get cstFxeMaterialTest => 'Thí nghiệm vật liệu';

  @override
  String get cstFxeDrone => 'Drone';

  @override
  String get cstFxePrinting => 'In ấn';

  @override
  String get cstFxeOther => 'Khác';

  @override
  String cstRateCurOption(String code, String name, String digits) {
    return '$code · $name ($digits chữ số thập phân)';
  }

  @override
  String get cstRateDialog =>
      'Nhập tỷ giá (thủ công · tài chính/hỗ trợ quản lý)';

  @override
  String get cstRateCurrency => 'Tiền tệ';

  @override
  String get cstRateDate => 'Ngày tỷ giá';

  @override
  String get cstRateKrwPerUnit => 'KRW mỗi đơn vị (tối đa 6 chữ số thập phân)';

  @override
  String get cstRateKrwHint => 'VD: 1390.25 · VND 0.054712';

  @override
  String get cstRateSource => 'Nguồn';

  @override
  String get cstRateSourceHint =>
      'VD: thủ công · bảng tỷ giá tổng hợp 2026-12-01 tỷ giá cơ sở';

  @override
  String get cstRateMemo => 'Ghi chú';

  @override
  String get cstRateSubmit => 'Nhập';

  @override
  String get cstRateNote =>
      'Tỷ giá đã lưu không sửa được. Nếu sai, hãy nhập giá trị mới cùng tiền tệ · ngày (đính chính).';

  @override
  String get cstRateTitle => 'Chi phí đa tiền tệ · tỷ giá';

  @override
  String get cstRateBanner =>
      'Xem hợp đồng · chi phí của dự án nước ngoài (Timor-Leste USD · Việt Nam VND · Kyrgyzstan KGS, v.v.) theo cả KRW quy đổi và tiền tệ gốc. Tỷ giá được nhập thủ công, không gọi API bên ngoài.';

  @override
  String get cstRateSectionTitle => 'Tỷ giá (KRW mỗi đơn vị ngoại tệ)';

  @override
  String get cstRateAll => 'Tất cả';

  @override
  String get cstRateEnterBtn => 'Nhập tỷ giá';

  @override
  String get cstRateEmpty => 'Chưa nhập tỷ giá nào';

  @override
  String get cstRateColDate => 'Ngày';

  @override
  String get cstRateColKrwPerUnit => 'KRW/đơn vị';

  @override
  String get cstRateColCorrection => 'Đính chính';

  @override
  String get cstRateSuperseded => 'Đã đính chính';

  @override
  String get cstRateCorrectionRow => 'Dòng đính chính';

  @override
  String get cstRateColEntered => 'Thời điểm nhập';

  @override
  String get cstCurPickProject => 'Hãy chọn dự án';

  @override
  String get cstRevalDialog =>
      'Chạy định giá lãi/lỗ chênh lệch tỷ giá (tài chính/hỗ trợ quản lý)';

  @override
  String get cstRevalDate => 'Ngày định giá';

  @override
  String get cstRevalCurrency => 'Tiền tệ (để trống = tất cả)';

  @override
  String get cstRevalOnlyProject => 'Chỉ dự án đã chọn';

  @override
  String get cstRevalSubmit => 'Định giá';

  @override
  String get cstRevalNote =>
      'Ghi vào sổ cái chênh lệch (chưa thực hiện) giữa số tiền hợp đồng quy đổi lại sang KRW theo tỷ giá cuối cùng trước ngày định giá và số KRW cố định khi ký hợp đồng. Mỗi ngày định giá chỉ ghi một lần, ngày sớm hơn ngày định giá trước sẽ bị bỏ qua. Khi khóa sổ tháng, hệ thống tự định giá theo ngày cuối tháng đó.';

  @override
  String get cstRevalTitle =>
      'Bản ghi định giá lãi/lỗ chênh lệch tỷ giá (chưa thực hiện)';

  @override
  String get cstRevalRun => 'Chạy định giá';

  @override
  String get cstRevalPickProject =>
      'Chọn dự án để xem bản ghi định giá của dự án đó';

  @override
  String get cstRevalEmpty => 'Không có bản ghi định giá';

  @override
  String get cstRevalColContractOrig => 'Hợp đồng (tiền tệ gốc)';

  @override
  String get cstRevalColContractKrw => 'Hợp đồng KRW (cố định)';

  @override
  String get cstRevalColRate => 'Tỷ giá định giá';

  @override
  String get cstRevalColDiff => 'Chênh lệch quy đổi lũy kế';

  @override
  String get cstRevalColDelta => 'Thay đổi lần này';

  @override
  String get cstRevalColTrigger => 'Kích hoạt';

  @override
  String get cstRevalPeriodClose => 'Khóa sổ tháng';

  @override
  String get cstRevalManual => 'Thủ công';

  @override
  String cstCurContractDialog(String rev) {
    return 'Đặt tiền tệ hợp đồng — ngân sách thực hiện Rev.$rev (chỉ bản nháp)';
  }

  @override
  String get cstCurAmount => 'Giá trị hợp đồng (tiền tệ gốc)';

  @override
  String get cstCurAmountHint => 'Tối đa số chữ số thập phân theo ISO 4217';

  @override
  String get cstCurFxDate => 'Ngày tham chiếu tỷ giá (ngoại tệ)';

  @override
  String get cstCurSet => 'Đặt';

  @override
  String get cstCurContractNote =>
      'Với ngoại tệ, giá trị hợp đồng KRW được tính lại theo tỷ giá cuối cùng trước ngày tham chiếu (làm tròn HALF_UP theo đơn vị won một lần).';

  @override
  String cstCurContractSet(String orig, String krw) {
    return 'Hợp đồng $orig → $krw';
  }

  @override
  String get cstCurCostDialog =>
      'Ghi sổ chi phí ngoại tệ (tài chính/hỗ trợ quản lý)';

  @override
  String get cstCurCostElement => 'Yếu tố chi phí';

  @override
  String get cstCurPostingDate => 'Ngày ghi sổ';

  @override
  String get cstCurOrigAmount => 'Số tiền theo tiền tệ gốc';

  @override
  String get cstCurOrigAmountHint =>
      'VND · JPY là số nguyên; USD · KGS · EUR tối đa 2 chữ số thập phân';

  @override
  String get cstCurCostFxDate =>
      'Ngày tham chiếu tỷ giá (để trống = ngày ghi sổ)';

  @override
  String get cstCurWbs => 'Mã WBS (tùy chọn)';

  @override
  String get cstCurPost => 'Ghi sổ';

  @override
  String get cstCurCostNote =>
      'Sổ cái không sửa được. Nếu sai, hãy ghi bút toán đảo.';

  @override
  String cstCurPosted(String orig, String krw) {
    return 'Đã ghi sổ $orig → $krw';
  }

  @override
  String get cstCurAlreadyPosted => 'Nguồn đã được ghi sổ (idempotent)';

  @override
  String get cstCurBudgetTitle => 'Tiền tệ hợp đồng của ngân sách thực hiện';

  @override
  String get cstCurPostBtn => 'Ghi sổ chi phí ngoại tệ';

  @override
  String get cstCurNoBudget => 'Không có phiên bản ngân sách thực hiện';

  @override
  String get cstCurColContractCurrency => 'Tiền tệ hợp đồng';

  @override
  String get cstCurColOrigContract => 'Hợp đồng (gốc)';

  @override
  String get cstCurColKrwContract => 'Hợp đồng (KRW)';

  @override
  String get cstCurColRate => 'Tỷ giá';

  @override
  String cstCurViewTitle(String cur) {
    return 'Khả năng sinh lời · EVM — KRW và tiền tệ gốc ($cur)';
  }

  @override
  String cstCurBasis(String basis) {
    return 'Cơ sở $basis';
  }

  @override
  String cstCurValRate(String rate, String date, String days) {
    return 'Tỷ giá định giá $rate ($date, $days ngày trước)';
  }

  @override
  String get cstCurColProfit => 'Khả năng sinh lời';

  @override
  String get cstCurKrwAtContract => 'Hợp đồng KRW (tỷ giá hợp đồng)';

  @override
  String get cstCurKrwAtValuation => 'Hợp đồng KRW (tỷ giá định giá)';

  @override
  String get cstCurTranslationDiff => 'Chênh lệch quy đổi';

  @override
  String get cstCurRecorded => 'Lãi/lỗ quy đổi đã ghi sổ (lũy kế)';

  @override
  String get cstCurActualByCurrency => 'Chi phí thực tế theo tiền tệ gốc';

  @override
  String get cstCurNoCost => 'Không có chi phí';

  @override
  String get cstCurColRows => 'Dòng';

  @override
  String get cstCurNoEvm => 'Không có EVM (cần ngân sách thực hiện đã duyệt)';

  @override
  String get cstRevalStPosted => 'Đã ghi';

  @override
  String get cstRevalStUnchanged => 'Đã định giá (cùng ngày)';

  @override
  String get cstRevalStSkippedEarlier => 'Bỏ qua (sớm hơn ngày định giá trước)';

  @override
  String get cstRevalStSkippedNoRate => 'Bỏ qua (không có tỷ giá)';

  @override
  String get cstRevalStNotForeign => 'Không phải hợp đồng ngoại tệ';

  @override
  String cstRevalSummary(
    String date,
    String posted,
    String same,
    String skipped,
  ) {
    return 'Ngày định giá $date — đã ghi $posted · đã định giá $same · bỏ qua $skipped';
  }

  @override
  String cstMillionKrw(String amount) {
    return '$amount triệu KRW';
  }

  @override
  String get fcdNoFilePicked =>
      'Chưa chọn tệp (tải lên trên Android ở bước sau — hãy tải lên từ web)';

  @override
  String fcdUploaded(String file, String status, String rows, String errors) {
    return '$file — $status · dòng $rows · lỗi $errors';
  }

  @override
  String get fcdRunQueue => 'Chạy hàng đợi kiểm tra';

  @override
  String get fcdPeriodField => 'Kỳ (yyyy-MM)';

  @override
  String get fcdPolicy => 'Chính sách';

  @override
  String get fcdPolicyMonthly => 'MONTHLY_BUDGET (20 trên 1.000 giao dịch)';

  @override
  String get fcdPolicyThreshold => 'THRESHOLD (điểm từ 60)';

  @override
  String get fcdKPer1000 =>
      'Ngoại lệ: số lượng trên 1.000 (để trống = mặc định)';

  @override
  String get fcdMinScore => 'Ngoại lệ: điểm tối thiểu';

  @override
  String get fcdOverrideReason =>
      'Lý do ngoại lệ (bắt buộc nếu nhập giá trị ngoại lệ)';

  @override
  String get fcdRun => 'Chạy';

  @override
  String fcdQueueResult(
    String period,
    String txns,
    String selected,
    String cases,
  ) {
    return 'Hàng đợi kiểm tra $period: chọn $selected trong $txns giao dịch, mở $cases hồ sơ';
  }

  @override
  String get fcdCasesTitle => 'Hàng đợi kiểm tra thẻ công ty';

  @override
  String get fcdUploadStatement => 'Tải lên sao kê';

  @override
  String get fcdCases => 'Hồ sơ';

  @override
  String get fcdColNo => 'Số';

  @override
  String get fcdColStatus => 'Trạng thái';

  @override
  String get fcdColGrade => 'Cấp';

  @override
  String get fcdColScore => 'Điểm';

  @override
  String get fcdColSubject => 'Đối tượng';

  @override
  String get fcdColDue => 'Hạn';

  @override
  String get fcdColSample => 'Mẫu';

  @override
  String get fcdAuditSample => 'Mẫu kiểm toán';

  @override
  String fcdCaseTitle(String no) {
    return 'Hồ sơ $no';
  }

  @override
  String get fcdOpenedReason => 'Lý do mở';

  @override
  String get fcdOpenedAt => 'Mở lúc';

  @override
  String get fcdSuspension => 'Xem xét đình chỉ';

  @override
  String get fcdYes => 'Có';

  @override
  String get fcdNo => 'Không';

  @override
  String get fcdLabel => 'Phán quyết';

  @override
  String get fcdResolution => 'Lý do phán quyết';

  @override
  String fcdExplanationRequested(String to, String due) {
    return 'Đã yêu cầu giải trình → $to (hạn $due)';
  }

  @override
  String get fcdRequestExplanation => 'Yêu cầu giải trình';

  @override
  String get fcdSubmitExplanation => 'Nộp giải trình';

  @override
  String get fcdExplanationSubmitted => 'Đã nộp giải trình';

  @override
  String get fcdPurpose => 'Mục đích';

  @override
  String get fcdPurposeBusiness => 'Công việc (BUSINESS)';

  @override
  String get fcdPurposeMeal => 'Liên hoan · ăn uống (MEAL)';

  @override
  String get fcdPurposeSupplies => 'Mua vật tư (SUPPLIES)';

  @override
  String get fcdPurposeOther => 'Khác (OTHER)';

  @override
  String get fcdExplanationText => 'Nội dung giải trình';

  @override
  String get fcdSubmit => 'Nộp';

  @override
  String get fcdRequestSupplement => 'Yêu cầu bổ sung';

  @override
  String get fcdSupplementRequested => 'Đã yêu cầu bổ sung';

  @override
  String get fcdEscalate => 'Chuyển cấp trên';

  @override
  String get fcdEscalated => 'Đã chuyển cấp trên';

  @override
  String get fcdAuditDecisionDialog => 'Phán quyết kiểm toán';

  @override
  String get fcdReason => 'Lý do';

  @override
  String get fcdRecoveryAmount => 'Số tiền thu hồi (khi sử dụng sai)';

  @override
  String fcdDecided(String label, String status) {
    return 'Phán quyết: $label ($status)';
  }

  @override
  String get fcdTxns => 'Giao dịch';

  @override
  String fcdRiskRules(String merchant) {
    return 'Quy tắc phát hiện (hits) — $merchant';
  }

  @override
  String get fcdColApprovedAt => 'Thời điểm duyệt';

  @override
  String get fcdColMerchant => 'Đơn vị bán';

  @override
  String get fcdColAmount => 'Số tiền';

  @override
  String get fcdColCard => 'Thẻ';

  @override
  String get fcdColRiskScore => 'Điểm rủi ro';

  @override
  String get fcdHistory => 'Lịch sử';

  @override
  String get fcdColTime => 'Thời điểm';

  @override
  String get fcdColEvent => 'Sự kiện';

  @override
  String get fcdColActor => 'Người xử lý';

  @override
  String get fcdColNote => 'Ghi chú';

  @override
  String get fcdImportsTitle => 'Nhập thẻ công ty · kiểm tra trùng';

  @override
  String get fcdTabBatches => 'Lô nhập';

  @override
  String get fcdListCsv => 'CSV danh sách';

  @override
  String fcdBatchTitle(String file) {
    return 'Lô $file';
  }

  @override
  String get fcdColFile => 'Tệp';

  @override
  String get fcdColChannel => 'Kênh';

  @override
  String get fcdColFormat => 'Định dạng';

  @override
  String get fcdColEncoding => 'Mã hóa ký tự';

  @override
  String get fcdColRows => 'Dòng';

  @override
  String get fcdColErrors => 'Lỗi';

  @override
  String get fcdColProfile => 'Hồ sơ cấu hình';

  @override
  String get fcdColUploaded => 'Tải lên';

  @override
  String get fcdErrorsCsv => 'CSV lỗi';

  @override
  String fcdCommitted(String status) {
    return 'Đã xác nhận — $status';
  }

  @override
  String get fcdCommit => 'Xác nhận';

  @override
  String get fcdDiscarded => 'Đã hủy';

  @override
  String get fcdDiscard => 'Hủy bỏ';

  @override
  String get fcdTabDedup => 'Hàng đợi kiểm tra trùng';

  @override
  String get fcdNoDedup => 'Không có ứng viên trùng cần kiểm tra';

  @override
  String get fcdColExistingTxn => 'Giao dịch hiện có';

  @override
  String get fcdColNewTxn => 'Giao dịch mới vào';

  @override
  String get fcdColFeatures => 'Điểm đặc trưng';

  @override
  String get fcdColDecision => 'Quyết định';

  @override
  String get fcdColCreated => 'Tạo lúc';

  @override
  String get fcdMerged => 'Đã gộp thành cùng giao dịch';

  @override
  String get fcdMerge => 'Gộp';

  @override
  String get fcdKeptSeparate => 'Giữ là giao dịch khác';

  @override
  String get fcdSeparate => 'Tách riêng';

  @override
  String get fcdRulesetsTitle => 'Bộ quy tắc phát hiện sử dụng sai';

  @override
  String get fcdDraftDialog => 'Đăng ký bản nháp phiên bản mới (YAML)';

  @override
  String get fcdDraftSubmit => 'Đăng ký bản nháp';

  @override
  String fcdDraftRegistered(String version, String rules) {
    return 'Bản nháp $version — $rules quy tắc';
  }

  @override
  String get fcdFourEyesBanner =>
      '4-eyes: tác giả không thể tự phê duyệt (kiểm toán · lãnh đạo phê duyệt).';

  @override
  String get fcdVersions => 'Phiên bản';

  @override
  String get fcdColVersion => 'Phiên bản';

  @override
  String get fcdColName => 'Tên';

  @override
  String get fcdColEffective => 'Hiệu lực';

  @override
  String get fcdColAuthor => 'Người soạn';

  @override
  String get fcdColApprover => 'Người duyệt';

  @override
  String get fcdColSource => 'Nguồn';

  @override
  String fcdRulesetApproved(String version, String status) {
    return 'Đã duyệt $version → $status';
  }

  @override
  String get fcdFourEyesApprove => 'Phê duyệt 4-eyes';

  @override
  String get fcdCardsTitle => 'Danh sách thẻ công ty';

  @override
  String get fcdCardsSection => 'Thẻ (chỉ lưu · hiển thị số đã che)';

  @override
  String get fcdColCardCompany => 'Tổ chức phát hành';

  @override
  String get fcdColAlias => 'Biệt danh';

  @override
  String get fcdColType => 'Loại';

  @override
  String get fcdColHolder => 'Chủ thẻ';

  @override
  String get fcdColDept => 'Phòng ban';

  @override
  String get fcdColLimitTxn => 'Hạn mức mỗi giao dịch';

  @override
  String get fcdColLimitDaily => 'Hạn mức ngày';

  @override
  String get fcdColLimitMonthly => 'Hạn mức tháng';

  @override
  String fcdDeactivationYes(String reason) {
    return 'Có — $reason';
  }

  @override
  String get inboxSrcSalDiscount => 'Duyệt chiết khấu báo giá';

  @override
  String get inboxSrcCstBudget => 'Duyệt ngân sách thực hiện';

  @override
  String get inboxSrcCstRate => 'Duyệt đơn giá nhân công chuẩn';

  @override
  String get inboxSrcHrqTimesheet => 'Duyệt bảng chấm công';

  @override
  String get inboxSrcQarAssignment => 'Phân công kiểm duyệt QAR';

  @override
  String get inboxSrcFcdRuleset => 'Duyệt bộ quy tắc phát hiện (4-eyes)';

  @override
  String get inboxSrcFcdCase => 'Hồ sơ thẻ công ty';

  @override
  String get inboxSrcAipPromotion => 'Duyệt nâng cấp mô hình AI';

  @override
  String get inboxSrcDem => 'Đính chính giám sát · phiên bản';

  @override
  String get inboxStepQaReview => 'Kiểm duyệt QA';

  @override
  String get inboxStepPeerReview => 'Kiểm duyệt chéo';

  @override
  String get inboxStepFinalApproval => 'Phê duyệt cuối cùng';

  @override
  String get inboxKindDiscount => 'Duyệt chiết khấu';

  @override
  String inboxDiscountTitle(String estimate, String version, String rate) {
    return '$estimate v$version — duyệt chiết khấu $rate';
  }

  @override
  String inboxDiscountDetail(String opportunity, String limit) {
    return '$opportunity · hạn mức $limit';
  }

  @override
  String get inboxKindBudget => 'Duyệt ngân sách';

  @override
  String inboxBudgetTitle(String rev, String status) {
    return 'Duyệt ngân sách thực hiện Rev.$rev ($status)';
  }

  @override
  String inboxBudgetDetail(String bac, String margin) {
    return 'BAC $bac KRW · tỷ suất lợi nhuận dự kiến $margin%';
  }

  @override
  String get inboxKindRate => 'Duyệt đơn giá';

  @override
  String inboxRateTitle(String kind, String code, String value) {
    return 'Duyệt $kind $code $value';
  }

  @override
  String get inboxKindTimesheet => 'Duyệt bảng chấm công';

  @override
  String inboxTimesheetTitle(
    String empNo,
    String name,
    String week,
    String entries,
    String hours,
  ) {
    return '$empNo $name — $week $entries mục · $hours giờ';
  }

  @override
  String inboxTimesheetDetail(String project) {
    return 'Dự án $project (tôi là người phụ trách)';
  }

  @override
  String inboxQarTitle(String type, String step, String round, String rev) {
    return 'Báo cáo $type $step (vòng $round · Rev.$rev)';
  }

  @override
  String inboxDue(String due) {
    return 'Hạn $due';
  }

  @override
  String get inboxKindRuleset => 'Duyệt bộ quy tắc';

  @override
  String inboxRulesetTitle(String version) {
    return 'Duyệt bộ quy tắc $version';
  }

  @override
  String inboxRulesetDetail(String date) {
    return 'Hiệu lực từ $date';
  }

  @override
  String get inboxKindExplain => 'Nộp giải trình';

  @override
  String get inboxKindJudge => 'Phán quyết';

  @override
  String inboxCaseExplainTitle(String no) {
    return '$no yêu cầu giải trình';
  }

  @override
  String inboxCaseJudgeTitle(String no) {
    return '$no chờ phán quyết';
  }

  @override
  String get inboxKindPromotion => 'Duyệt nâng cấp';

  @override
  String inboxPromotionTitle(
    String name,
    String version,
    String to,
    String approver,
  ) {
    return '$name $version → $to phê duyệt ($approver)';
  }

  @override
  String get inboxKindAmend => 'Yêu cầu đính chính';

  @override
  String inboxAmendTitle(String date, String n) {
    return 'Nhật ký giám sát $date: $n yêu cầu đính chính';
  }

  @override
  String get inboxKindRevision => 'Duyệt phiên bản';

  @override
  String inboxRevisionTitle(String doc, String rev) {
    return 'Duyệt kiểm tra nội bộ $doc Rev.$rev';
  }

  @override
  String get inboxTitle => 'Việc của tôi';

  @override
  String get inboxRefresh => 'Làm mới';

  @override
  String get inboxSources => 'Nguồn';

  @override
  String get inboxList => 'Danh sách việc';

  @override
  String get inboxEmpty => 'Không có việc';

  @override
  String get inboxColModule => 'Mô-đun';

  @override
  String get inboxColKind => 'Loại';

  @override
  String get inboxColContent => 'Nội dung';

  @override
  String get inboxColRequestedAt => 'Thời điểm yêu cầu';

  @override
  String get qarCatNumMismatch =>
      'Số liệu không khớp (bảng khối lượng · nội dung)';

  @override
  String get qarCatMissingEvidence => 'Thiếu căn cứ (căn cứ xếp cấp, v.v.)';

  @override
  String get qarCatLogicGap => 'Lập luận thiếu chặt chẽ';

  @override
  String get qarCatRiskyPhrase => 'Cách diễn đạt rủi ro';

  @override
  String get qarCatMissingSection => 'Mục bị thiếu';

  @override
  String get qarSevCritical => 'Nghiêm trọng';

  @override
  String get qarSevMajor => 'Lớn';

  @override
  String get qarSevMinor => 'Nhỏ';

  @override
  String get qarSevInfo => 'Tham khảo';

  @override
  String get qarStOpen => 'Chưa quyết định';

  @override
  String get qarStAdopted => 'Đã chấp nhận (tạo nhận xét)';

  @override
  String get qarStDismissed => 'Đã bác bỏ';

  @override
  String get qarDisFalsePositive => 'Phát hiện sai';

  @override
  String get qarDisNotImportant => 'Không quan trọng';

  @override
  String get qarDisAlreadyFixed => 'Đã sửa';

  @override
  String get qarJobQueued => 'Đang chờ';

  @override
  String get qarJobRunning => 'Đang chạy';

  @override
  String get qarJobDone => 'Hoàn tất';

  @override
  String get qarJobTimeout => 'Hết thời gian';

  @override
  String get qarJobFailed => 'Thất bại';

  @override
  String get qarGuardNoCitation => 'Không có trích dẫn';

  @override
  String get qarGuardNoReportCitation => 'Không có trích dẫn báo cáo';

  @override
  String get qarGuardUnknownBlock => 'Trích dẫn khối không tồn tại';

  @override
  String get qarGuardUnknownAnchor => 'Khối không có neo';

  @override
  String get qarGuardQuoteNotFound => 'Trích dẫn không có trong văn bản gốc';

  @override
  String get qarGuardDataMismatch => 'Giá trị dữ liệu căn cứ không khớp';

  @override
  String get qarGuardInsufficientEvidence =>
      'Phát hiện số liệu không có trích dẫn dữ liệu';

  @override
  String get qarGuardInvalidCategory => 'Phân loại không xác định';

  @override
  String get qarGuardUnknownCitationKind => 'Loại trích dẫn không xác định';

  @override
  String get qarUnknownSection => 'Mục không rõ';

  @override
  String qarCiteWhere(String section, String block) {
    return '$section · khối $block';
  }

  @override
  String qarReportCitation(String where) {
    return 'Trích dẫn báo cáo — $where';
  }

  @override
  String get qarQuoteNotFound =>
      'Không tìm thấy cùng đoạn chữ trong văn bản gốc (khác khoảng trắng · xuống dòng). Hãy kiểm tra toàn bộ khối.';

  @override
  String qarEvidenceData(String ref) {
    return 'Dữ liệu căn cứ $ref';
  }

  @override
  String qarClaimedActual(String claimed, String actual) {
    return 'Giá trị AI trích $claimed · thực tế $actual';
  }

  @override
  String get qarValueMatch => 'Giá trị khớp';

  @override
  String get qarValueDiffer => 'Giá trị khác';

  @override
  String get qarAdoptDialog => 'Chấp nhận phát hiện AI — tạo nhận xét QA';

  @override
  String get qarSeverity => 'Mức độ';

  @override
  String get qarAdopt => 'Chấp nhận';

  @override
  String qarAdopted(String comment) {
    return 'Đã chấp nhận — đã tạo nhận xét $comment';
  }

  @override
  String get qarDismissDialog => 'Bác bỏ phát hiện AI';

  @override
  String get qarDismissReason => 'Lý do bác bỏ';

  @override
  String get qarDismiss => 'Bác bỏ';

  @override
  String get qarDismissedToast => 'Đã bác bỏ';

  @override
  String get qarNote => 'Ghi chú xử lý';

  @override
  String get qarNoteHint => 'Đã sửa gì · vì sao giữ nguyên';

  @override
  String get qarNoteSaved => 'Đã lưu ghi chú xử lý';

  @override
  String qarReasonLine(String reason) {
    return 'Lý do: $reason';
  }

  @override
  String qarModel(String model) {
    return 'Mô hình $model';
  }

  @override
  String qarNotesCount(String n) {
    return 'Ghi chú xử lý: $n';
  }

  @override
  String get qarRerunDialog => 'Yêu cầu AI kiểm duyệt lại';

  @override
  String get qarRerunReason => 'Lý do (đã sửa gì · vì sao xem lại)';

  @override
  String get qarRequest => 'Yêu cầu';

  @override
  String get qarRerunNote =>
      'Thêm một tác vụ AI vào cùng vòng. Trạng thái kiểm duyệt (QA đang duyệt) không đổi.';

  @override
  String qarRerunQueued(String job) {
    return 'Đã yêu cầu xem lại — tác vụ $job đang chờ';
  }

  @override
  String get qarAllDecisions => 'Mọi quyết định';

  @override
  String get qarNoFindings =>
      'Không có phát hiện AI hiển thị. Chỉ hiện các phát hiện đã qua kiểm tra trích dẫn.';

  @override
  String get qarNoFilterMatch => 'Không có phát hiện khớp bộ lọc.';

  @override
  String get qarColRule => 'Quy tắc';

  @override
  String get qarColMessage => 'Nội dung';

  @override
  String get qarColExpected => 'Giá trị mong đợi';

  @override
  String get qarColActual => 'Giá trị thực tế';

  @override
  String get qarColWaiver => 'Miễn trừ';

  @override
  String get qarJobsTitle => 'Lịch sử tác vụ AI';

  @override
  String get qarNoJobs => 'Không có tác vụ AI';

  @override
  String get qarColRequestedAt => 'Yêu cầu lúc';

  @override
  String get qarColMode => 'Cách';

  @override
  String get qarModeAuto => 'Tự động sau khi nộp';

  @override
  String get qarModeManual => 'Thủ công';

  @override
  String get qarColStatus => 'Trạng thái';

  @override
  String get qarColFindingCount => 'Số phát hiện';

  @override
  String get qarColRerunReason => 'Lý do xem lại';

  @override
  String get qarColFinished => 'Kết thúc';

  @override
  String get qarColError => 'Lỗi';

  @override
  String qarBoardTitle(String round) {
    return 'Kết quả kiểm duyệt AI — vòng $round';
  }

  @override
  String get qarBtnRerun => 'Yêu cầu xem lại';

  @override
  String qarJobsProcessed(String processed, String skipped) {
    return 'Đã xử lý tác vụ AI $processed (skip $skipped)';
  }

  @override
  String get qarBtnRunJobs => 'Chạy tác vụ AI';

  @override
  String qarAiSkipped(String reason) {
    return 'Chưa thực hiện kiểm duyệt AI — $reason';
  }

  @override
  String get qarJobActive =>
      'Tác vụ AI đang chờ · đang chạy. Phát hiện sẽ được thêm khi xong.';

  @override
  String get qarPastRound =>
      'Đây là vòng trước. Quyết định · xem lại chỉ thực hiện ở vòng hiện tại.';

  @override
  String get qarKpiVisible => 'Phát hiện hiển thị';

  @override
  String get qarKpiAdopted => 'Đã chấp nhận';

  @override
  String get qarKpiHidden => 'Bị loại khi kiểm tra trích dẫn (ẩn)';

  @override
  String qarHiddenReasons(String reasons) {
    return 'Lý do loại: $reasons';
  }

  @override
  String get qarTabFindings => 'Phát hiện AI';

  @override
  String get qarRoundFound => 'Đã tìm thấy vòng';

  @override
  String get qarResultsTitle => 'Kết quả kiểm duyệt AI';

  @override
  String get qarMyAssignments => 'Phân công QA của tôi';

  @override
  String get qarNoAssignments => 'Không có kiểm duyệt được phân công';

  @override
  String get qarColStep => 'Bước';

  @override
  String get qarColReportType => 'Loại báo cáo';

  @override
  String get qarColReviewStatus => 'Trạng thái kiểm duyệt';

  @override
  String get qarColRound => 'Vòng';

  @override
  String get qarColAssigned => 'Phân công';

  @override
  String get qarColDue => 'Hạn';

  @override
  String get rptNewReportDialog => 'Báo cáo mới (rpt:report:create)';

  @override
  String get rptTitle => 'Tiêu đề';

  @override
  String get rptReportType => 'Loại báo cáo';

  @override
  String get rptInspectionDate => 'Ngày kiểm tra';

  @override
  String get rptReportLanguage => 'Ngôn ngữ báo cáo';

  @override
  String get rptCreate => 'Tạo';

  @override
  String rptCreated(String rev) {
    return 'Đã tạo báo cáo — Rev.$rev';
  }

  @override
  String get rptPageTitle => 'Báo cáo · Kiểm duyệt QAR';

  @override
  String get rptNewReport => 'Báo cáo mới';

  @override
  String get rptListTitle => 'Danh sách báo cáo';

  @override
  String get rptType => 'Loại';

  @override
  String get rptStatus => 'Trạng thái';

  @override
  String get rptTemplate => 'Mẫu';

  @override
  String get rptRefresh => 'Làm mới';

  @override
  String rptRevisionTitle(String rev) {
    return 'Phiên bản Rev.$rev';
  }

  @override
  String get rptComputedGrade => 'Cấp đã tính';

  @override
  String get rptFinalGrade => 'Cấp cuối cùng';

  @override
  String get rptScore => 'Điểm';

  @override
  String get rptPageCount => 'Số trang';

  @override
  String rptFrozen(String defects, String blocking) {
    return 'Đã đóng băng snapshot — khuyết tật $defects · BLOCKING $blocking';
  }

  @override
  String get rptBtnFreeze => '① Đóng băng snapshot (khuyết tật tổng hợp)';

  @override
  String rptComposed(String grade, String score) {
    return 'Đã soạn (compose) — cấp đã tính $grade (điểm $score)';
  }

  @override
  String get rptBtnCompose => '② Soạn (compose) · tính cấp';

  @override
  String get rptDecideGradeDialog => 'Xác nhận cấp cuối cùng (PUT If-Match)';

  @override
  String get rptGradeReason => 'Lý do (từ 100 ký tự nếu khác cấp đã tính)';

  @override
  String get rptConfirm => 'Xác nhận';

  @override
  String rptGradeDecided(String grade) {
    return 'Đã xác nhận cấp cuối cùng $grade';
  }

  @override
  String get rptBtnDecideGrade => '③ Xác nhận cấp cuối cùng';

  @override
  String rptRendered(String converter, String pages) {
    return 'Đã render ($converter, $pages trang) → yêu cầu duyệt (IN_REVIEW)';
  }

  @override
  String get rptBtnRender => '④ Render · yêu cầu duyệt';

  @override
  String rptPublished(String rev) {
    return 'Đã phát hành — Rev.$rev PUBLISHED';
  }

  @override
  String get rptBtnPublish => 'Phát hành (publish)';

  @override
  String get rptDelivered => 'Đã ghi nhận bàn giao';

  @override
  String get rptBtnDeliver => 'Xác nhận bàn giao';

  @override
  String get rptRevisionDetailLink => 'Chi tiết phiên bản · tệp →';

  @override
  String get rptPublishNeedsQar =>
      'Chỉ có thể phát hành sau khi QAR phê duyệt cuối cùng (qar.review.approved).';

  @override
  String get rptRevisionHistory => 'Lịch sử phiên bản';

  @override
  String get rptColPublished => 'Phát hành';

  @override
  String get rptColDelivered => 'Bàn giao';

  @override
  String get rptQarTitle => 'Kiểm duyệt QAR';

  @override
  String get rptQarNone => 'Chưa có kiểm duyệt. ';

  @override
  String get rptQarCreated => 'Đã tạo kiểm duyệt QAR — tự kiểm (SELF_CHECK)';

  @override
  String get rptQarStart => 'Bắt đầu kiểm duyệt QAR';

  @override
  String rptQarRoundTitle(String round) {
    return 'Kiểm duyệt QAR — vòng $round';
  }

  @override
  String get rptQaAssignee => 'Người phụ trách QA';

  @override
  String get rptRejectSummary => 'Tóm tắt trả lại';

  @override
  String rptSelfChecklistPassed(String n) {
    return 'Danh mục tự kiểm: $n mục PASS';
  }

  @override
  String get rptBtnSelfChecklist => 'Danh mục tự kiểm PASS';

  @override
  String rptSubmitted(String status) {
    return 'Đã nộp → $status';
  }

  @override
  String get rptBtnSubmit => 'Nộp';

  @override
  String rptAiJobsDone(String processed, String skipped, String timedOut) {
    return 'Đã xử lý tác vụ AI $processed (skip $skipped, timeout $timedOut)';
  }

  @override
  String get rptBtnRunAiJobs => 'Chạy tác vụ AI (ai-jobs:run)';

  @override
  String rptQaChecklistPassed(String n) {
    return 'Danh mục QA: $n mục PASS';
  }

  @override
  String get rptBtnQaChecklist => 'Danh mục QA PASS';

  @override
  String rptQaPassed(String status) {
    return 'QA đạt → $status';
  }

  @override
  String get rptBtnQaPass => 'QA đạt';

  @override
  String get rptReject => 'Trả lại';

  @override
  String rptRejected(String status) {
    return 'Đã trả lại → $status';
  }

  @override
  String rptApproved(String status) {
    return 'Phê duyệt cuối cùng → $status (qar.review.approved → RPT)';
  }

  @override
  String get rptBtnApprove => 'Phê duyệt cuối cùng';

  @override
  String rptChecklistTitle(String template, String self, String qa) {
    return 'Danh mục $template — chưa trả lời: tự kiểm $self · QA $qa';
  }

  @override
  String get rptColCategory => 'Phân loại';

  @override
  String get rptColQuestion => 'Câu hỏi';

  @override
  String get rptColCriticality => 'Mức quan trọng';

  @override
  String get rptColSelf => 'Tự kiểm';

  @override
  String get rptBackToReport => '← Báo cáo';

  @override
  String get rptRevInfo => 'Thông tin phiên bản';

  @override
  String get rptContentHash => 'Mã băm nội dung';

  @override
  String get rptSupersededBy => 'Thay thế bởi';

  @override
  String get rptChangeNote => 'Ghi chú thay đổi';

  @override
  String get rptFileDownload => 'Tải tệp';

  @override
  String get rptHwpxReport => 'Báo cáo HWPX';

  @override
  String rptDxfFloor(String building, String floor) {
    return 'Bản đồ vết nứt DXF $building $floor';
  }

  @override
  String rptGradeTreeTitle(String computed, String finalGrade) {
    return 'Cây cấp (tòa → tầng → cấu kiện · căn cứ) — đã tính $computed · cuối cùng $finalGrade';
  }

  @override
  String get rptColBuilding => 'Tòa';

  @override
  String get rptColFloor => 'Tầng';

  @override
  String get rptColMember => 'Cấu kiện';

  @override
  String get rptColCount => 'Số lượng';

  @override
  String get rptColGrade => 'Cấp';

  @override
  String get rptColWeight => 'Trọng số';

  @override
  String get rptColEvidence => 'Căn cứ';

  @override
  String get rptBodyTitle => 'Nội dung (xem khối chỉ đọc)';

  @override
  String rptTableRows(String n) {
    return 'Bảng $n hàng';
  }

  @override
  String get rptData => '(dữ liệu)';

  @override
  String get rptLocked => '(đã khóa)';

  @override
  String get rptLangKo => 'Tiếng Hàn';

  @override
  String get rptLangRu => 'Русский (chỉ khung)';

  @override
  String get rptGlsSource => 'Ngôn ngữ gốc';

  @override
  String get rptGlsReviewed => 'Đã duyệt';

  @override
  String get rptGlsNeedsReview => 'Cần duyệt';

  @override
  String get rptGlsSkeleton => 'Chỉ khung (thay bằng tiếng Anh)';

  @override
  String get rptLangPanelTitle => 'Ngôn ngữ báo cáo · xem trước';

  @override
  String rptLangCurrent(String lang) {
    return 'Hiện tại $lang';
  }

  @override
  String rptGlossaryBadge(String version, String status) {
    return 'Thuật ngữ $version · $status';
  }

  @override
  String get rptLanguage => 'Ngôn ngữ';

  @override
  String rptGlossaryOption(String lang, String name, String missing) {
    return '$lang · $name (khóa trống $missing)';
  }

  @override
  String get rptPreview => 'Xem trước';

  @override
  String get rptLangEditTip =>
      'Chỉ PM · ENG · ADMIN, ở trạng thái nháp · đóng băng · đang soạn (COMPOSING)';

  @override
  String rptLangSet(String lang) {
    return 'Đã đặt ngôn ngữ $lang — hãy render lại';
  }

  @override
  String rptLangSetRecomposed(String lang) {
    return 'Đã đặt ngôn ngữ $lang · đã compose lại — hãy render lại';
  }

  @override
  String get rptSetLanguage => 'Dùng ngôn ngữ này';

  @override
  String get rptPreviewNeedsSnapshot =>
      'Có thể xem trước sau khi đóng băng snapshot.';

  @override
  String rptPreviewFailed(String error) {
    return 'Xem trước thất bại: $error';
  }

  @override
  String rptPreviewLang(String lang, String revLang) {
    return '$lang (phiên bản $revLang)';
  }

  @override
  String get rptSource => 'Nguồn';

  @override
  String get rptSourceStored => 'Nội dung đã lưu';

  @override
  String get rptSourceComposed =>
      'Bản xem trước compose bằng ngôn ngữ đó (không lưu)';

  @override
  String get rptGlossary => 'Thuật ngữ';

  @override
  String rptGlossaryFallback(String fallback) {
    return 'thay thế $fallback';
  }

  @override
  String get rptHwpxCheck => 'Kiểm tra HWPX';

  @override
  String rptHwpxPass(String paragraphs, String tables) {
    return 'Đạt (đoạn $paragraphs · bảng $tables)';
  }

  @override
  String rptHwpxFail(String errors) {
    return 'Thất bại $errors';
  }

  @override
  String get rptGlossaryPageTitle => 'Thuật ngữ báo cáo (đa ngôn ngữ)';

  @override
  String get rptGlossaryBanner =>
      'Bản dịch thuật ngữ kỹ thuật chỉ thay đổi qua tệp thuật ngữ này (không có API dịch máy). Ngôn ngữ cần duyệt được nâng lên REVIEWED sau khi kỹ sư chịu trách nhiệm kiểm tra.';

  @override
  String get rptColName => 'Tên';

  @override
  String get rptColVersion => 'Phiên bản';

  @override
  String get rptColReview => 'Duyệt';

  @override
  String get rptColFallback => 'Ngôn ngữ thay thế';

  @override
  String get rptColMissingKeys => 'Khóa trống';

  @override
  String get rptGlossaryCompare =>
      'So sánh thuật ngữ (mục · loại báo cáo · khuyết tật · cấu kiện · cấp)';

  @override
  String get rptNoGlossary => 'Không có thuật ngữ';

  @override
  String get rptColKey => 'Khóa';

  @override
  String get errTusNoOffset => 'Thiếu header Upload-Offset';

  @override
  String get navCstFxAccountMappings =>
      'Ánh xạ tài khoản lãi/lỗ tỷ giá (Douzone)';

  @override
  String get cstFxaTitle => 'Ánh xạ tài khoản lãi/lỗ tỷ giá (Douzone)';

  @override
  String get cstFxaRegisterBtn => 'Đăng ký ánh xạ';

  @override
  String get cstFxaBanner =>
      'Liên kết lãi · lỗ chênh lệch tỷ giá (chưa thực hiện) với mã tài khoản Douzone. Kế toán nhập giá trị và EXEC phê duyệt. Dòng chưa phê duyệt và dòng bị từ chối không được dùng cho chứng từ. Tài khoản đối ứng (tài sản hợp đồng · phải thu ngoại tệ) cũng nhập theo cách này — thiếu một trong ba thì chứng từ chỉ ghi lại FAILED (đánh giá · khóa sổ vẫn tiến hành).';

  @override
  String get cstFxaRegisterDialog =>
      'Đăng ký ánh xạ tài khoản lãi/lỗ tỷ giá (Tài chính/Hỗ trợ quản lý)';

  @override
  String get cstFxaAccountRole => 'Vai trò tài khoản';

  @override
  String get cstFxaEffectiveFrom => 'Ngày hiệu lực';

  @override
  String get cstFxaAccountCode => 'Mã tài khoản Douzone';

  @override
  String get cstFxaAccountCodeHint => 'Chữ · số · -, tối đa 20 ký tự';

  @override
  String get cstFxaAccountName => 'Tên tài khoản';

  @override
  String get cstFxaCompanyCode => 'Mã công ty (để trống = mặc định)';

  @override
  String get cstFxaCompanyCodeHint => 'Mã công ty Douzone';

  @override
  String get cstFxaSource => 'Căn cứ';

  @override
  String get cstFxaSourceHint =>
      'VD: ngày in hệ thống tài khoản Douzone · người kiểm tra';

  @override
  String get cstFxaNote => 'Ghi chú';

  @override
  String get cstFxaRegisterSubmit => 'Đăng ký';

  @override
  String get cstFxaRegisterNote =>
      'Dòng đã đăng ký đang chờ phê duyệt. Chỉ được dùng cho chứng từ sau khi EXEC phê duyệt. Người đăng ký không thể tự phê duyệt (4-eyes).';

  @override
  String cstFxaRegistered(String role, String code) {
    return 'Đã đăng ký $role $code — chờ phê duyệt';
  }

  @override
  String cstFxaApproveConfirm(
    String role,
    String code,
    String name,
    String from,
  ) {
    return 'Phê duyệt $role → $code $name (hiệu lực $from).';
  }

  @override
  String get cstFxaApproveBtn => 'Phê duyệt';

  @override
  String get cstFxaApproved => 'Đã phê duyệt — verified';

  @override
  String cstFxaRejectDialog(String code, String name) {
    return 'Từ chối — $code $name';
  }

  @override
  String get cstFxaReason => 'Lý do';

  @override
  String get cstFxaRejectBtn => 'Từ chối';

  @override
  String get cstFxaRejected => 'Đã từ chối';

  @override
  String cstFxaEffectiveTitle(String company) {
    return 'Ánh xạ áp dụng hôm nay (công ty $company)';
  }

  @override
  String cstFxaEffectiveValue(String code, String name, String from) {
    return '$code $name (hiệu lực $from)';
  }

  @override
  String get cstFxaEffectiveNone => 'Không có — không thể tạo chứng từ';

  @override
  String get cstFxaHistory => 'Lịch sử ánh xạ';

  @override
  String get cstFxaStatus => 'Trạng thái';

  @override
  String get cstFxaAll => 'Tất cả';

  @override
  String get cstFxaEmpty =>
      'Chưa có ánh xạ nào — kế toán phải nhập thì mới tạo được chứng từ lãi/lỗ tỷ giá';

  @override
  String get cstFxaColCompany => 'Công ty';

  @override
  String get cstFxaColAccountCode => 'Mã tài khoản';

  @override
  String get cstFxaColDecided => 'Quyết định';

  @override
  String get cstFxaYes => 'Có';

  @override
  String get cstFxaNoWarn => 'Không ⚠️';

  @override
  String get cstFxaRoleGain => 'Lãi chênh lệch tỷ giá';

  @override
  String get cstFxaRoleLoss => 'Lỗ chênh lệch tỷ giá';

  @override
  String get cstFxaRoleCounterAsset =>
      'Tài khoản đối ứng (tài sản hợp đồng · phải thu ngoại tệ)';

  @override
  String get cstFxaStPending => 'Chờ phê duyệt';

  @override
  String get cstFxaStApproved => 'Đã phê duyệt';

  @override
  String get cstFxaStRejected => 'Bị từ chối';

  @override
  String get cstFxaGateTitle => 'Không thể khóa sổ — thiếu tỷ giá cuối tháng';

  @override
  String cstFxaGateBody(String date, String days) {
    return 'Các ngoại tệ này không có tỷ giá trong vòng $days ngày tính đến $date. Hãy nhập tỷ giá rồi khóa sổ lại.';
  }

  @override
  String get cstFxaGateGo => 'Nhập tỷ giá';

  @override
  String get cstFxaNoRateEntered => 'Chưa nhập tỷ giá';

  @override
  String cstFxaLastRate(String date, String days) {
    return 'tỷ giá gần nhất $date ($days ngày trước)';
  }

  @override
  String cstFxaMissingRateLine(String currency, String last, String projects) {
    return '$currency — $last · dự án $projects';
  }

  @override
  String downloadSavedAt(String name, String bytes, String path) {
    return 'Đã lưu $name ($bytes bytes) — $path';
  }

  @override
  String csvSavedAt(String filename, String rows, String path) {
    return 'Đã lưu $filename ($rows dòng) — $path';
  }

  @override
  String aiFacDupTitle(String count) {
    return '$count cơ sở có thể trùng (FAC-409-001)';
  }

  @override
  String aiFacDupCandidate(String name, String matchedBy) {
    return '$name — khớp theo $matchedBy';
  }

  @override
  String aiFacDupSimilarity(String pct) {
    return ' · độ giống tên $pct%';
  }

  @override
  String aiFacDupPnuDong(String name) {
    return '$name — trùng hoàn toàn PNU · tòa (không thể đăng ký cưỡng chế)';
  }

  @override
  String get aiFacDupBlocked =>
      'Đã có cơ sở trùng PNU và tòa nên không thể đăng ký. Hãy dùng cơ sở hiện có.';

  @override
  String get aiFacForceReason => 'Lý do đăng ký cưỡng chế (từ 5 ký tự)';

  @override
  String get aiFacForceSubmit => 'Đăng ký kèm lý do';

  @override
  String get aiFacUseRestrictionBanner =>
      'Cấp an toàn D trở xuống — khuyến nghị hạn chế sử dụng';

  @override
  String get aiFacMergedBanner =>
      'Bản ghi này đã được gộp vào cơ sở khác (chỉ đọc).';

  @override
  String get aiDemDecisionNote => 'Ghi chú quyết định (bắt buộc khi từ chối)';

  @override
  String get aiDemRejectNeedsNote =>
      'Hãy nhập ghi chú quyết định trước khi từ chối';

  @override
  String get aiDemOwnRequest => 'Yêu cầu của bạn — người khác quyết định';

  @override
  String get aiDemOwnLog => 'Nhật ký của bạn — người khác quyết định';

  @override
  String aiDemAutoResent(String count) {
    return 'Đã kết nối — đã gửi lại $count nhật ký giám sát chờ gửi với cùng clientOpId';
  }

  @override
  String get aiDemGapBanner =>
      'Thiếu giám sát — chứng chỉ của giám sát trưởng đã hết hiệu lực. Không thể ghi nhật ký giám sát cho đến khi chỉ định giám sát trưởng mới (DEM-409-006).';

  @override
  String aiDemCredWarnBanner(String count) {
    return '$count giám sát có chứng chỉ đã hoặc sắp hết hạn — khi hết hạn gói này sẽ thiếu giám sát.';
  }

  @override
  String get aiDemCredExpired => 'Chứng chỉ hết hạn';

  @override
  String aiDemCredExpiring(String days) {
    return 'Chứng chỉ sắp hết hạn (D-$days)';
  }

  @override
  String get aiDemCredValid => 'Còn hiệu lực';

  @override
  String get aiDemCandidateTitle =>
      'Kiểm tra chứng chỉ HRQ trước khi phân công';

  @override
  String get aiDemCandidateNone => 'Không có chứng chỉ đã đăng ký';

  @override
  String get aiDemCandidateContinue => 'Vẫn phân công';

  @override
  String get aiDemAssignRefused => 'Từ chối phân công giám sát';

  @override
  String aiDemRefusedReasons(String reasons) {
    return 'Lý do: $reasons';
  }

  @override
  String get aiDemReasonNoQual => 'Không có chứng chỉ giám sát hợp lệ';

  @override
  String get aiDemReasonTerminated => 'Nhân viên đã nghỉ việc';

  @override
  String aiDemFcBlocked(String docs) {
    return 'Không thể phát hành FOR_CONSTRUCTION — ý kiến xem xét chưa giải quyết: $docs. Hãy đóng các ý kiến trước khi phát hành.';
  }

  @override
  String aiDemFcDocItem(String docNo, String count) {
    return '$docNo ($count)';
  }

  @override
  String aiDemOpenCommentsRefused(String count) {
    return '[DEM-409-002] $count ý kiến xem xét chưa giải quyết — không thể phát hành FOR_CONSTRUCTION';
  }

  @override
  String get aiDemSupersededNoComment =>
      'Không thể thêm ý kiến xem xét mới cho bản sửa đổi SUPERSEDED';

  @override
  String get aiAipAutoRefresh => 'Tự động làm mới mỗi 5 giây';

  @override
  String get aiAipNoTabs =>
      'Không vai trò nào của bạn xem được màn hình AIP (EXEC · PM · ENG · QA · SYSADMIN · AUDITOR).';

  @override
  String get aiAipOtherStepSelf => 'Bạn đã duyệt bước kia — 4-eyes';

  @override
  String get aiFldColLockCheck => 'Kiểm tra khóa';

  @override
  String get aiFldLockedNote => 'Đã khóa — thay đổi cần lý do của PM';

  @override
  String get aiFldNoPermission => 'Không có quyền kiểm tra';

  @override
  String get aiFldSetupRoleWarn =>
      'Chỉ PM (dự án được giao) · ADMIN mới thiết lập được đợt và khu vực — máy chủ sẽ từ chối.';

  @override
  String get fcdAiUploadCommit => 'Tải lên · xác nhận';

  @override
  String fcdAiUploadCommitted(String profile, String rows) {
    return 'Đã xác nhận sao kê — $profile · $rows dòng (tự chấm điểm khi xác nhận)';
  }

  @override
  String fcdAiUploadNotValidated(String status, String warnings) {
    return 'Trạng thái sao kê $status: $warnings';
  }

  @override
  String get fcdAiOverrideReasonRequired => 'Nhập lý do ghi đè (FCD-13).';

  @override
  String get fcdAiOverrideRange =>
      'Phạm vi ghi đè: k trên 1.000 = 5–100 · điểm tối thiểu 20–60';

  @override
  String get fcdAiOverrideAuditorOnly =>
      'Chỉ AUDITOR được ghi đè giá trị mặc định (20 trên 1.000 · điểm tối thiểu).';

  @override
  String get fcdAiDedupFinOnly =>
      'Chỉ FIN quyết định hàng đợi kiểm tra trùng lặp (fcd:dedup:decide).';

  @override
  String get fcdAiDedupOwn =>
      'Giao dịch thẻ của chính bạn — người khác quyết định (SoD)';

  @override
  String fcdAiDedupPending(String count) {
    return 'Chờ kiểm tra trùng lặp: $count';
  }

  @override
  String get fcdAiSelfCase =>
      'Bạn không thể phán quyết hồ sơ của chính mình (máy chủ cũng trả 403 FCD-403-001).';

  @override
  String get fcdAiYamlOpen => 'Mở tệp YAML';

  @override
  String get fcdAiYamlHint =>
      'Máy chủ kiểm tra YAML (căn cứ pháp lý · trọng số · danh sách biểu thức cho phép; lỗi FCD-422-004).';

  @override
  String get portalAiNoClientOrg =>
      'Tài khoản này không có thông tin khách hàng (cid). Vui lòng chọn lại người dùng.';

  @override
  String get portalAiSuperseded =>
      'Không thể tải báo cáo đã được thay bằng bản đính chính (PTL-409-001).';

  @override
  String get portalAiViewOnly => 'Chỉ xem';

  @override
  String get salesAiKpiOpen => 'Cơ hội đang xử lý';

  @override
  String get salesAiKpiWeighted => 'Số tiền dự kiến (có trọng số)';

  @override
  String get salesAiKpiWon => 'Trúng thầu · hợp đồng';

  @override
  String salesAiCount(String count) {
    return '$count';
  }

  @override
  String get salesAiDragHint =>
      'Nhấn giữ thẻ rồi thả sang cột khác, hoặc dùng nút giai đoạn. Viền xanh = cột được phép, đỏ = ngoài bảng chuyển (máy chủ quyết định).';

  @override
  String get salesAiRefused403 =>
      'Vai trò này không thể đổi giai đoạn cơ hội (máy chủ kiểm tra quyền).';

  @override
  String get salesAiRefused412 =>
      'Người dùng khác đã thay đổi trước — đã tải lại bảng. Hãy thử lại.';

  @override
  String get salesAiRefused409 =>
      'Bước chuyển này không có trong bảng chuyển giai đoạn.';

  @override
  String get salesAiBidApprove => 'Duyệt hồ sơ thầu (EXEC)';

  @override
  String get salesAiAll => 'Tất cả';

  @override
  String get salesAiClosingWithin => 'Hạn chót trong (ngày)';

  @override
  String get salesAiMinPrice => 'Giá ước tính tối thiểu (KRW)';

  @override
  String get salesAiHideClosed => 'Ẩn bản cũ · đã hủy';

  @override
  String salesAiNoticesShown(String shown, String total) {
    return 'Hiển thị $shown / $total';
  }

  @override
  String get salesAiSelfApproveBlocked =>
      'Bạn không thể duyệt báo giá do chính mình lập (SoD, SAL-06) — cần EXEC khác duyệt.';

  @override
  String get salesAiApprovedReissue =>
      'EXEC đã duyệt — trở thành ISSUED khi SALES phát hành lại.';

  @override
  String get salesAiWaitingExec =>
      'Chiết khấu vượt hạn mức — đang chờ EXEC duyệt.';

  @override
  String aiEqpOverlapWarn(String list) {
    return 'Khoảng thời gian này đã có đặt trước: $list — máy chủ từ chối khi trùng.';
  }

  @override
  String get aiEqpSendAnyway => 'Vẫn gửi';

  @override
  String aiEqpSwapTo(String code) {
    return 'Đổi sang $code';
  }

  @override
  String aiEqpCalendarTitle(String today, String days) {
    return 'Lịch đặt trước ($days ngày từ $today)';
  }

  @override
  String get aiEqpCellPick => 'Chạm để chọn ngày bắt đầu / kết thúc';

  @override
  String get aiEqpCalendarHint =>
      'Chạm hai ô để chọn khoảng thời gian (cùng thiết bị)';

  @override
  String aiEqpSelected(String code, String from, String to) {
    return 'Đã chọn: $code $from ~ $to — điền sẵn vào yêu cầu đặt';
  }

  @override
  String get aiEqpSelfApprove =>
      'Đặt trước của chính bạn phải do PM · ADMIN khác phê duyệt (EQP-403-003).';

  @override
  String get aiEqpQrEngOnly =>
      'Xuất · trả thiết bị bằng QR do kỹ sư (ENG) thực hiện tại hiện trường.';

  @override
  String get aiEqpKpiCount => 'Thiết bị';

  @override
  String get aiEqpKpiExpired => 'Hết hạn hiệu chuẩn';

  @override
  String get aiEqpKpiDueSoon => 'Hiệu chuẩn trong 60 ngày';

  @override
  String get aiEqpKpiNone => 'Chưa có lịch sử hiệu chuẩn';

  @override
  String aiEqpUnits(String n) {
    return '$n';
  }

  @override
  String get cstAiAll => 'Tất cả';

  @override
  String get cstAiPairsOnly => 'Chỉ cặp điều chỉnh';

  @override
  String cstAiLedgerCount(String rows, String all, String pairs, String sum) {
    return '$rows / $all dòng · $pairs cặp điều chỉnh · tổng chi phí chuẩn $sum';
  }

  @override
  String get cstAiMaskedBanner =>
      'Cột chi phí thực bị ẩn vì không có quyền xem đơn giá thực (cst:cost-real:read — EXEC · ADMIN). Chỉ hiển thị chi phí chuẩn.';

  @override
  String get cstAiColPair => 'Cặp điều chỉnh';

  @override
  String get cstAiColSourceRef => 'Khóa idempotency nghiệp vụ';

  @override
  String get aiHrqKpiEmployees => 'Nhân viên';

  @override
  String get aiHrqKpiPending => 'Chứng chỉ chờ duyệt';

  @override
  String get aiHrqKpiExpiring => 'Hết hạn trong 90 ngày';

  @override
  String get aiHrqKpiExpired => 'Đã hết hạn';

  @override
  String aiHrqPersons(String n) {
    return '$n người';
  }

  @override
  String aiHrqCount(String n) {
    return '$n';
  }
}
