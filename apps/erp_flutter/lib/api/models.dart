import 'http_client.dart';

/// 형이 고정된 핵심 응답만 클래스로 둔다. 나머지 화면은 서버 JSON(Map)을 그대로 쓴다(서버가 Kotlin 으로 바뀌어도 API 는 같음).

/// 목록 공통 응답 PageResponse (설계 9.1)
class PageResponse<T> {
  PageResponse({required this.content, required this.page, required this.size, required this.totalElements, required this.totalPages});
  final List<T> content;
  final int page;
  final int size;
  final int totalElements;
  final int totalPages;

  factory PageResponse.fromJson(Json j, T Function(Json) item) => PageResponse(
        content: asList(j['content']).map(item).toList(),
        page: (j['page'] as num?)?.toInt() ?? 0,
        size: (j['size'] as num?)?.toInt() ?? 0,
        totalElements: (j['totalElements'] as num?)?.toInt() ?? 0,
        totalPages: (j['totalPages'] as num?)?.toInt() ?? 0,
      );
}

class Project {
  Project({
    required this.id,
    required this.projectNo,
    required this.name,
    required this.serviceType,
    required this.clientId,
    required this.status,
    this.startDate,
    this.endDate,
    this.contractAmount,
    this.currency = 'KRW',
    this.pmId,
    this.version = 0,
  });
  final String id, projectNo, name, serviceType, clientId, status, currency;
  final String? startDate, endDate, pmId;
  final num? contractAmount;
  final int version;

  factory Project.fromJson(Json j) => Project(
        id: j['id'] as String,
        projectNo: (j['projectNo'] ?? '') as String,
        name: (j['name'] ?? '') as String,
        serviceType: (j['serviceType'] ?? '') as String,
        clientId: (j['clientId'] ?? '') as String,
        status: (j['status'] ?? '') as String,
        startDate: j['startDate'] as String?,
        endDate: j['endDate'] as String?,
        contractAmount: j['contractAmount'] as num?,
        currency: (j['currency'] ?? 'KRW') as String,
        pmId: j['pmId'] as String?,
        version: (j['version'] as num?)?.toInt() ?? 0,
      );

  Json toJson() => {
        'id': id, 'projectNo': projectNo, 'name': name, 'serviceType': serviceType, 'clientId': clientId,
        'status': status, 'startDate': startDate, 'endDate': endDate, 'contractAmount': contractAmount,
        'currency': currency, 'pmId': pmId, 'version': version,
      };
}

class CreateProjectRequest {
  CreateProjectRequest({required this.name, required this.serviceType, required this.clientId, this.startDate, this.endDate, this.contractAmount});
  final String name, serviceType, clientId;
  final String? startDate, endDate;
  final num? contractAmount;
  Json toJson() => {
        'name': name,
        'serviceType': serviceType,
        'clientId': clientId,
        if (startDate != null) 'startDate': startDate,
        if (endDate != null) 'endDate': endDate,
        if (contractAmount != null) 'contractAmount': contractAmount,
      };
}

class Client {
  Client({required this.id, required this.clientNo, required this.name, required this.clientType, this.bizRegNo, this.address, this.version = 0});
  final String id, clientNo, name, clientType;
  final String? bizRegNo, address;
  final int version;
  factory Client.fromJson(Json j) => Client(
        id: j['id'] as String,
        clientNo: (j['clientNo'] ?? '') as String,
        name: (j['name'] ?? '') as String,
        clientType: (j['clientType'] ?? '') as String,
        bizRegNo: j['bizRegNo'] as String?,
        address: j['address'] as String?,
        version: (j['version'] as num?)?.toInt() ?? 0,
      );
}

/// "내 할 일" 한 줄(여러 모듈의 승인 대기 목록을 모은 것)
class InboxItem {
  InboxItem({required this.key, required this.module, required this.kind, required this.title, this.detail, required this.link, this.at});
  final String key, module, kind, title, link;
  final String? detail, at;
}
