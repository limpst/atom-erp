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
}
