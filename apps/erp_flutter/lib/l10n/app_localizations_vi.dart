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
}
