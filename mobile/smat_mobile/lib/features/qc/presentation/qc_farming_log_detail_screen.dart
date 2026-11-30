import 'package:flutter/material.dart';

import '../../../core/network/api_config.dart';

import '../data/qc_farming_log_repository.dart';

class QcFarmingLogDetailScreen extends StatefulWidget {
  final int logId;
  final String token;

  final QcFarmingLogRepository repository;

  const QcFarmingLogDetailScreen({
    super.key,
    required this.logId,
    required this.token,
    required this.repository,
  });

  @override
  State<QcFarmingLogDetailScreen> createState() =>
      _QcFarmingLogDetailScreenState();
}

class _QcFarmingLogDetailScreenState extends State<QcFarmingLogDetailScreen> {
  late Future<Map<String, dynamic>> _detailFuture;

  @override
  void initState() {
    super.initState();

    _detailFuture = widget.repository.getDetail(
      logId: widget.logId,
      token: widget.token,
    );
  }

  Widget _info(String label, Object? value) {
    return ListTile(
      dense: true,
      title: Text(label),
      subtitle: Text(value?.toString() ?? 'Chưa có'),
    );
  }

  Widget _photo(Map<String, dynamic> photo) {
    final photoId = photo['id'];

    if (photoId is! int || photoId <= 0) {
      return const Text('Thông tin ảnh không hợp lệ');
    }

    final url =
        '${ApiConfig.baseUrl}'
        '/api/v1/qc/farming-logs/'
        '${widget.logId}/photos/$photoId';

    return Padding(
      padding: const EdgeInsets.only(bottom: 12),

      child: InteractiveViewer(
        minScale: 1,
        maxScale: 4,

        child: Image.network(
          url,

          headers: {'Authorization': 'Bearer ${widget.token}'},

          width: double.infinity,

          fit: BoxFit.contain,

          errorBuilder: (_, error, stack) => const ListTile(
            leading: Icon(Icons.broken_image),

            title: Text('Không tải được ảnh minh chứng'),
          ),
        ),
      ),
    );
  }

  Widget _buildDetail(Map<String, dynamic> detail) {
    final log = detail['log'] as Map<String, dynamic>;

    final photos = detail['photos'] as List? ?? [];

    final location = detail['location'] as Map<String, dynamic>?;

    return ListView(
      padding: const EdgeInsets.all(16),

      children: [
        Text(
          log['activityType']?.toString() ?? 'Nhật ký canh tác',

          style: const TextStyle(fontSize: 24, fontWeight: FontWeight.bold),
        ),

        _info('Ngày hoạt động', log['activityDate']),

        _info('Farmer ID', log['farmerUserId']),

        _info('Plot ID', log['plotId']),

        _info('Planting ID', log['plantingId']),

        _info('Production Cycle ID', log['productionCycleId']),

        _info('Ghi chú', log['notes']),

        const Divider(),

        Text(
          'Ảnh minh chứng (${photos.length})',

          style: const TextStyle(fontSize: 18, fontWeight: FontWeight.bold),
        ),

        if (photos.isEmpty) const Text('Backend chưa có ảnh minh chứng'),

        ...photos.map((photo) => _photo(photo as Map<String, dynamic>)),

        const Divider(),

        const Text(
          'Vị trí GPS',

          style: TextStyle(fontSize: 18, fontWeight: FontWeight.bold),
        ),

        if (location == null) const Text('Backend chưa có dữ liệu GPS'),

        if (location != null) ...[
          _info('Vĩ độ', location['latitude']),

          _info('Kinh độ', location['longitude']),

          _info('Độ chính xác', '${location['accuracyMeters']} m'),

          _info('Thời điểm ghi nhận', location['capturedAt']),
        ],

        const Divider(),

        const Text(
          'Hồ sơ phục vụ kiểm định. '
          'Chưa phải kết quả phê duyệt lô.',
        ),
      ],
    );
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: const Text('Chi tiết nhật ký')),

      body: FutureBuilder<Map<String, dynamic>>(
        future: _detailFuture,

        builder: (context, snapshot) {
          if (snapshot.connectionState == ConnectionState.waiting) {
            return const Center(child: CircularProgressIndicator());
          }

          if (snapshot.hasError) {
            return Center(
              child: Text(
                'Không tải được hồ sơ: '
                '${snapshot.error}',
              ),
            );
          }

          final detail = snapshot.data;

          if (detail == null) {
            return const Center(child: Text('Không tìm thấy hồ sơ'));
          }

          return _buildDetail(detail);
        },
      ),
    );
  }
}
