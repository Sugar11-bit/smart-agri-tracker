import 'dart:convert';

import 'package:http/http.dart' as http;

import '../../../core/network/api_config.dart';

import '../../qc/models/qc_inspection_model.dart';
import '../models/harvest_batch_model.dart';
import '../models/harvest_event_model.dart';

class HarvestBatchRepository {
  final http.Client client;

  HarvestBatchRepository({required this.client});

  Future<dynamic> _request({
    required String token,
    required String method,

    String suffix = '',

    Map<String, String>? query,

    Map<String, dynamic>? body,
  }) async {
    final uri = Uri.parse(
      '${ApiConfig.baseUrl}'
      '/api/v1/me/harvest-batches'
      '$suffix',
    ).replace(queryParameters: query);

    final headers = {
      'Authorization': 'Bearer $token',
      'Accept': 'application/json',
      'Content-Type': 'application/json',
    };

    late http.Response response;

    switch (method) {
      case 'GET':
        response = await client
            .get(uri, headers: headers)
            .timeout(const Duration(seconds: 20));

        break;

      case 'POST':
        response = await client
            .post(uri, headers: headers, body: jsonEncode(body))
            .timeout(const Duration(seconds: 20));

        break;

      case 'PUT':
        response = await client
            .put(uri, headers: headers, body: jsonEncode(body))
            .timeout(const Duration(seconds: 20));

        break;

      default:
        throw UnsupportedError(method);
    }

    if (response.statusCode != 200 && response.statusCode != 201) {
      switch (response.statusCode) {
        case 400:
          throw Exception('Thông tin lô không hợp lệ');

        case 401:
          throw Exception('Phiên đăng nhập đã hết hạn');

        case 403:
          throw Exception('Bạn không có quyền');

        case 409:
          throw Exception(
            'Dữ liệu đã thay đổi hoặc lần thu hoạch '
            'đã thuộc lô khác. Hãy tải lại.',
          );

        default:
          throw Exception('Lỗi Backend: ${response.statusCode}');
      }
    }

    return jsonDecode(utf8.decode(response.bodyBytes));
  }

  Future<List<HarvestEventModel>> getAvailableEvents({
    required String token,
    required int productionCycleId,
  }) async {
    final data = await _request(
      token: token,
      method: 'GET',
      suffix: '/available-events',

      query: {'productionCycleId': productionCycleId.toString()},
    ) as List;

    return data
        .map((item) => HarvestEventModel.fromJson(item as Map<String, dynamic>))
        .toList();
  }

  Future<List<HarvestBatchModel>> getBatches({
    required String token,
    required int productionCycleId,
  }) async {
    final data = await _request(
      token: token,
      method: 'GET',

      query: {'productionCycleId': productionCycleId.toString()},
    ) as List;

    return data
        .map((item) => HarvestBatchModel.fromJson(item as Map<String, dynamic>))
        .toList();
  }

  Future<HarvestBatchModel> getDetail({
    required String token,
    required int batchId,
  }) async {
    final data = await _request(
      token: token,
      method: 'GET',
      suffix: '/$batchId',
    );

    return HarvestBatchModel.fromJson(data as Map<String, dynamic>);
  }

  Future<List<QcInspectionModel>> getInspectionHistory({
    required String token,
    required int batchId,
  }) async {
    final data = await _request(
      token: token,
      method: 'GET',
      suffix: '/$batchId/inspections',
    ) as List<dynamic>;
    return data
        .map((row) => QcInspectionModel.fromJson(row as Map<String, dynamic>))
        .toList();
  }

  Future<HarvestBatchModel> create({
    required String token,
    required Map<String, dynamic> payload,
  }) async {
    final data = await _request(token: token, method: 'POST', body: payload);

    return HarvestBatchModel.fromJson(data as Map<String, dynamic>);
  }

  Future<HarvestBatchModel> updateDraft({
    required String token,
    required int batchId,
    required Map<String, dynamic> payload,
  }) async {
    final data = await _request(
      token: token,
      method: 'PUT',
      suffix: '/$batchId',
      body: payload,
    );

    return HarvestBatchModel.fromJson(data as Map<String, dynamic>);
  }

  Future<HarvestBatchModel> submit({
    required String token,
    required int batchId,
    required int version,
  }) async {
    final data = await _request(
      token: token,

      method: 'POST',

      suffix: '/$batchId/submit',

      body: {'version': version},
    );

    return HarvestBatchModel.fromJson(data as Map<String, dynamic>);
  }
}
