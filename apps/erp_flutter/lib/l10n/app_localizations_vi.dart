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
}
