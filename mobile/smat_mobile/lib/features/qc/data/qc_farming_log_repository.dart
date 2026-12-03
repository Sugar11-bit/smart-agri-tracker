import 'dart:convert';

import 'package:http/http.dart' as http;

import '../../../core/network/api_config.dart';

import '../models/qc_farming_log_model.dart';

class QcFarmingLogRepository {
  final http.Client client;

  QcFarmingLogRepository({required this.client});

  Future<dynamic> _get(Uri uri, String token) async {
    final response = await client
        .get(
          uri,
          headers: {
            'Authorization': 'Bearer $token',
            'Accept': 'application/json',
          },
        )
        .timeout(const Duration(seconds: 20));

    switch (response.statusCode) {
      case 200:
        return jsonDecode(utf8.decode(response.bodyBytes));

      case 401:
        throw Exception('Phiên đăng nhập đã hết hạn');

      case 403:
        throw Exception('Bạn không có quyền xem dữ liệu này');

      case 404:
        throw Exception('Không tìm thấy dữ liệu');

      default:
        throw Exception(
          'Backend trả lỗi HTTP '
          '${response.statusCode}',
        );
    }
  }

  Future<List<QcFarmingLogModel>> getLogs({
    required int organizationId,
    required int plotId,
    required String token,
  }) async {
    final uri =
        Uri.parse(
          '${ApiConfig.baseUrl}'
          '/api/v1/qc/farming-logs',
        ).replace(
          queryParameters: {
            'organizationId': organizationId.toString(),

            'plotId': plotId.toString(),
          },
        );

    final data = await _get(uri, token);

    return (data as List)
        .map((item) => QcFarmingLogModel.fromJson(item as Map<String, dynamic>))
        .toList();
  }

  Future<Map<String, dynamic>> getDetail({
    required int logId,
    required String token,
    String? harvestDate,
    bool referencesVerified = false,
  }) async {
    final uri = Uri.parse(
      '${ApiConfig.baseUrl}'
      '/api/v1/qc/farming-logs/$logId',
    ).replace(
      queryParameters: {
        if (harvestDate != null) 'harvestDate': harvestDate,
        if (referencesVerified) 'referencesVerified': 'true',
      },
    );

    final data = await _get(uri, token);

    return data as Map<String, dynamic>;
  }
}
