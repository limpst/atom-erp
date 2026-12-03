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
}
