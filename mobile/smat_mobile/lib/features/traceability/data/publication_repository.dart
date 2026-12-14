import 'dart:convert';

import 'package:http/http.dart' as http;

import '../../../core/network/api_config.dart';

import '../models/publication_model.dart';

class PublicationNotFound implements Exception {
  const PublicationNotFound();
}

class PublicationRepository {
  final http.Client client;

  PublicationRepository({required this.client});

  Future<PublicationModel> _request({
    required String token,

    required String path,

    Map<String, dynamic>? payload,
  }) async {
    final uri = Uri.parse('${ApiConfig.baseUrl}$path');

    final headers = {
      'Authorization': 'Bearer $token',
      'Accept': 'application/json',
      'Content-Type': 'application/json',
    };

    final response = payload == null
        ? await client
              .get(uri, headers: headers)
              .timeout(const Duration(seconds: 20))
        : await client
              .post(uri, headers: headers, body: jsonEncode(payload))
              .timeout(const Duration(seconds: 20));

    if (response.statusCode != 200 && response.statusCode != 201) {
      switch (response.statusCode) {
        case 401:
          throw Exception('Phiên đăng nhập đã hết hạn');

        case 403:
          throw Exception('Bạn không có quyền');

        case 404:
          throw const PublicationNotFound();

        case 409:
          throw Exception(
            'Hồ sơ hoặc trạng thái đã thay đổi. '
            'Vui lòng tải lại và kiểm tra.',
          );

        default:
          throw Exception('Lỗi Backend: ${response.statusCode}');
      }
    }

    return PublicationModel.fromJson(
      jsonDecode(utf8.decode(response.bodyBytes)) as Map<String, dynamic>,
    );
  }

  Future<PublicationModel> publish({
    required String token,

    required int batchId,

    required int version,
    bool includeApprovedPhotos = false,
  }) {
    return _request(
      token: token,

      path: '/api/v1/qc/harvest-batches/$batchId/publish',

      payload: {
        'version': version,
        'includeApprovedPhotos': includeApprovedPhotos,
      },
    );
  }

  Future<PublicationModel> getPublication({
    required String token,

    required int batchId,

    required bool isQc,
  }) {
    final rolePath = isQc ? 'qc' : 'me';

    return _request(
      token: token,

      path:
          '/api/v1/$rolePath/harvest-batches/'
          '$batchId/publication',
    );
  }

  Future<PublicationModel> revoke({
    required String token,

    required int batchId,

    required int version,

    required String reason,
  }) {
    return _request(
      token: token,

      path: '/api/v1/qc/harvest-batches/$batchId/revoke',

      payload: {'version': version, 'reason': reason},
    );
  }
}
