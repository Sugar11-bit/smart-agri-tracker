import '../../../core/network/network_message.dart';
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
  DateTime? _harvestDate;
  bool _referencesVerified = false;

  @override
  void initState() {
    super.initState();

    _detailFuture = _loadDetail();
  }

  Future<Map<String, dynamic>> _loadDetail() {
    final date = _harvestDate;
    return widget.repository.getDetail(
      logId: widget.logId,
      token: widget.token,
      harvestDate: date?.toIso8601String().split('T').first,
      referencesVerified: _referencesVerified,
    );
  }

  Future<void> _chooseHarvestDate() async {
    final date = await showDatePicker(
      context: context,
      initialDate: _harvestDate ?? DateTime.now(),
      firstDate: DateTime(2020),
      lastDate: DateTime(2100),
    );
    if (!mounted || date == null) return;
    setState(() {
      _harvestDate = date;
      _detailFuture = _loadDetail();
    });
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

  Widget _pesticide(Map<String, dynamic> application) {
    final dose = application['appliedDose'];
    final phi = application['phiDays'];
    return Card(
      child: Column(
        children: [
          _info('Tên thuốc', application['productName']),
          _info('Hoạt chất', application['activeIngredient']),
          _info('Lượng sử dụng', dose == null
              ? null
              : '$dose ${application['doseUnit'] ?? ''}'.trim()),
          _info('Thời gian cách ly khai báo', phi == null ? null : '$phi ngày'),
          _info('Căn cứ', application['sourceReference']),
          _info('Ghi chú sử dụng', application['notes']),
        ],
      ),
    );
  }

  Widget _buildDetail(Map<String, dynamic> detail) {
    final log = detail['log'] as Map<String, dynamic>;

    final photos = detail['photos'] as List? ?? [];

    final location = detail['location'] as Map<String, dynamic>?;
    final applications = detail['pesticideApplications'] as List? ?? [];
    final assessment = detail['phiAssessment'] as Map<String, dynamic>?;
    final status = switch (assessment?['status']) {
      'PASS' => 'Đủ thời gian cách ly',
      'FAIL' => 'Chưa đủ thời gian cách ly',
      _ => 'Chưa xác định',
    };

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

        if (log['activityType'] == 'SPRAYING') ...[
          const Divider(),
          Text(
            'Thuốc bảo vệ thực vật (${applications.length})',
            style: Theme.of(context).textTheme.titleMedium,
          ),
          if (applications.isEmpty)
            const Text('Nhật ký chưa có thông tin thuốc'),
          for (final application in applications)
            _pesticide(application as Map<String, dynamic>),
          _info(
            'Ngày sớm nhất theo PHI khai báo',
            assessment?['earliestHarvestDate'],
          ),
          OutlinedButton.icon(
            onPressed: _chooseHarvestDate,
            icon: const Icon(Icons.calendar_month),
            label: Text(_harvestDate == null
                ? 'Chọn ngày thu hoạch để đối chiếu'
                : MaterialLocalizations.of(context).formatMediumDate(_harvestDate!)),
          ),
          CheckboxListTile(
            contentPadding: EdgeInsets.zero,
            title: const Text('Đã đối chiếu các căn cứ PHI đã khai báo'),
            value: _referencesVerified,
            onChanged: applications.isEmpty ? null : (checked) {
              setState(() {
                _referencesVerified = checked ?? false;
                _detailFuture = _loadDetail();
              });
            },
          ),
          _info('Kết quả PHI của nhật ký này', status),
        ],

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
                '${networkMessage(snapshot.error)}',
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
