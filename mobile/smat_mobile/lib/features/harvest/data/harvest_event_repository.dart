import 'dart:convert';

import 'package:http/http.dart' as http;

import '../../../core/network/api_config.dart';
import '../models/harvest_event_model.dart';

class HarvestEventRepository {
  final http.Client client;

  HarvestEventRepository({required this.client});

  Map<String, String> _headers(String token) {
    return {
      'Authorization': 'Bearer $token',
      'Content-Type': 'application/json',
      'Accept': 'application/json',
    };
  }

  void _checkResponse(http.Response response) {
    if (response.statusCode == 200 || response.statusCode == 201) {
      return;
    }

    switch (response.statusCode) {
      case 400:
        throw Exception('Thông tin thu hoạch không hợp lệ');

      case 401:
        throw Exception('Phiên đăng nhập đã hết hạn');

      case 403:
        throw Exception('Bạn không có quyền trên mùa vụ này');

      case 409:
        throw Exception('Dữ liệu bị xung đột hoặc mùa vụ đã đóng');

      default:
        throw Exception('Lỗi Backend: ${response.statusCode}');
    }
  }

  Future<HarvestEventModel> create({
    required String token,
    required Map<String, dynamic> payload,
  }) async {
    final uri = Uri.parse(
      '${ApiConfig.baseUrl}'
      '/api/v1/me/harvest-events',
    );

    final response = await client
        .post(uri, headers: _headers(token), body: jsonEncode(payload))
        .timeout(const Duration(seconds: 20));

    _checkResponse(response);

    return HarvestEventModel.fromJson(
      jsonDecode(utf8.decode(response.bodyBytes)) as Map<String, dynamic>,
    );
  }

  Future<List<HarvestEventModel>> getEvents({
    required String token,
    required int productionCycleId,
  }) async {
    final uri =
        Uri.parse(
          '${ApiConfig.baseUrl}'
          '/api/v1/me/harvest-events',
        ).replace(
          queryParameters: {'productionCycleId': productionCycleId.toString()},
        );

    final response = await client
        .get(uri, headers: _headers(token))
        .timeout(const Duration(seconds: 20));

    _checkResponse(response);

    final data = jsonDecode(utf8.decode(response.bodyBytes)) as List;

    return data
        .map((item) => HarvestEventModel.fromJson(item as Map<String, dynamic>))
        .toList();
  }
}
