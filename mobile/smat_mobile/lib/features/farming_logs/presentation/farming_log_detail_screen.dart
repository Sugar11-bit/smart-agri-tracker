import 'dart:io';

import 'package:flutter/material.dart';

import '../data/farming_log_detail_repository.dart';

class FarmingLogDetailScreen extends StatefulWidget {
  final int userId;
  final String localId;
  final Future<String> Function(String photoId) sendPhoto;
  final FarmingLogDetailRepository repository;

  const FarmingLogDetailScreen({
    super.key,
    required this.userId,
    required this.localId,
    required this.sendPhoto,
    required this.repository,
  });

  @override
  State<FarmingLogDetailScreen> createState() => _FarmingLogDetailScreenState();
}

class _FarmingLogDetailScreenState extends State<FarmingLogDetailScreen> {
  late Future<FarmingLogDetail?> _detailFuture;

  @override
  void initState() {
    super.initState();
    _detailFuture = _loadDetail();
  }

  Future<FarmingLogDetail?> _loadDetail() {
    return widget.repository.getDetail(
      userId: widget.userId,
      localId: widget.localId,
    );
  }

  bool _sendingPhoto = false;

  Future<void> _sendPhoto(String photoId) async {
    if (_sendingPhoto) return;
    setState(() => _sendingPhoto = true);
    try {
      final message = await widget.sendPhoto(photoId);
      if (mounted) {
        ScaffoldMessenger.of(context)
            .showSnackBar(SnackBar(content: Text(message)));
      }
    } catch (_) {
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(
          const SnackBar(content: Text('Chưa xác nhận được ảnh. Hãy thử lại.')),
        );
      }
    } finally {
      if (mounted) {
        setState(() {
          _sendingPhoto = false;
          _detailFuture = _loadDetail();
        });
      }
    }
  }

  void _refresh() {
    setState(() {
      _detailFuture = _loadDetail();
    });
  }

  Color _statusColor(String status) {
    switch (status) {
      case 'SYNCED':
        return Colors.green;
      case 'FAILED':
        return Colors.red;
      case 'SYNCING':
        return Colors.blue;
      default:
        return Colors.orange;
    }
  }

  String _statusLabel(String status) {
    switch (status) {
      case 'SYNCED':
        return 'Đã đồng bộ';
      case 'FAILED':
        return 'Đồng bộ thất bại';
      case 'SYNCING':
        return 'Đang đồng bộ';
      case 'PENDING':
        return 'Chờ đồng bộ';
      default:
        return status;
    }
  }

  Widget _statusChip(Object? value) {
    final status = value?.toString() ?? 'UNKNOWN';

    return Chip(
      label: Text(
        _statusLabel(status),
        style: TextStyle(color: _statusColor(status)),
      ),
    );
  }

  String _formatTime(Object? value) {
    if (value == null) return 'Chưa có';

    final parsed = DateTime.tryParse(value.toString());

    if (parsed == null) {
      return value.toString();
    }

    final local = parsed.toLocal();

    String two(int n) => n.toString().padLeft(2, '0');

    return '${two(local.day)}/'
        '${two(local.month)}/${local.year} '
        '${two(local.hour)}:${two(local.minute)}';
  }

  Widget _infoRow(String label, Object? value) {
    return Padding(
      padding: const EdgeInsets.symmetric(vertical: 6),
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Expanded(child: Text(label)),
          Expanded(
            child: Text(
              value?.toString() ?? 'Chưa có',
              textAlign: TextAlign.end,
              style: const TextStyle(fontWeight: FontWeight.w500),
            ),
          ),
        ],
      ),
    );
  }

  Widget _sectionTitle(String title) {
    return Padding(
      padding: const EdgeInsets.only(top: 20, bottom: 10),
      child: Text(
        title,
        style: const TextStyle(fontSize: 18, fontWeight: FontWeight.bold),
      ),
    );
  }

  void _openPhoto(String path) {
    Navigator.of(context).push(
      MaterialPageRoute(
        builder: (_) => Scaffold(
          appBar: AppBar(title: const Text('Ảnh minh chứng')),
          backgroundColor: Colors.black,
          body: Center(
            child: InteractiveViewer(
              minScale: 1,
              maxScale: 4,
              child: Image.file(
                File(path),
                fit: BoxFit.contain,
                errorBuilder: (_, error, stack) => const Text(
                  'Không đọc được file ảnh',
                  style: TextStyle(color: Colors.white),
                ),
              ),
            ),
          ),
        ),
      ),
    );
  }

  Widget _photoCard(Map<String, Object?> photo) {
    final path = photo['local_path']?.toString() ?? '';

    return Card(
      clipBehavior: Clip.antiAlias,
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          InkWell(
            onTap: path.isEmpty ? null : () => _openPhoto(path),
            child: SizedBox(
              width: double.infinity,
              height: 150,
              child: Image.file(
                File(path),
                fit: BoxFit.cover,
                errorBuilder: (_, error, stack) => const Center(
                  child: Column(
                    mainAxisSize: MainAxisSize.min,
                    children: [
                      Icon(Icons.broken_image),
                      Text('Không tìm thấy ảnh'),
                    ],
                  ),
                ),
              ),
            ),
          ),

          Padding(
            padding: const EdgeInsets.all(8),
            child: _statusChip(photo['sync_status']),
          ),

          if (photo['sync_status'] == 'PENDING')
            TextButton.icon(
              onPressed: _sendingPhoto
                  ? null
                  : () => _sendPhoto(photo['local_photo_id'] as String),
              icon: const Icon(Icons.cloud_upload),
              label: const Text('Gửi ảnh này'),
            ),
          if (photo['last_error'] != null)
            Padding(
              padding: const EdgeInsets.all(8),
              child: Text(
                photo['last_error'].toString(),
                style: const TextStyle(color: Colors.red, fontSize: 12),
              ),
            ),
        ],
      ),
    );
  }

  Widget _locationCard(Map<String, Object?>? location) {
    if (location == null) {
      return const Card(
        child: ListTile(
          leading: Icon(Icons.location_off),
          title: Text('Nhật ký không có dữ liệu GPS'),
        ),
      );
    }

    return Card(
      child: Padding(
        padding: const EdgeInsets.all(12),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            _statusChip(location['sync_status']),

            _infoRow('Vĩ độ', location['latitude']),

            _infoRow('Kinh độ', location['longitude']),

            _infoRow('Độ chính xác', '${location['accuracy_meters']} m'),

            _infoRow(
              'Thời điểm ghi nhận',
              _formatTime(location['captured_at']),
            ),

            if (location['last_error'] != null)
              Text(
                location['last_error'].toString(),
                style: const TextStyle(color: Colors.red),
              ),
          ],
        ),
      ),
    );
  }

  Widget _buildDetail(FarmingLogDetail detail) {
    final log = detail.log;

    return ListView(
      padding: const EdgeInsets.all(16),
      children: [
        Card(
          child: Padding(
            padding: const EdgeInsets.all(16),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  log['activity_type']?.toString() ?? 'Nhật ký canh tác',
                  style: const TextStyle(
                    fontSize: 22,
                    fontWeight: FontWeight.bold,
                  ),
                ),

                const SizedBox(height: 8),

                Text(log['activity_date']?.toString() ?? ''),

                _statusChip(log['sync_status']),

                Text(
                  detail.fullySynced
                      ? 'Toàn bộ dữ liệu đã đồng bộ'
                      : 'Còn dữ liệu chưa đồng bộ',
                  style: TextStyle(
                    color: detail.fullySynced ? Colors.green : Colors.orange,
                  ),
                ),
              ],
            ),
          ),
        ),

        _sectionTitle('Thông tin canh tác'),

        _infoRow('Plot ID', log['plot_id']),

        _infoRow('Planting ID', log['planting_id']),

        _infoRow('Production Cycle ID', log['production_cycle_id']),

        _infoRow('Thời điểm tạo', _formatTime(log['client_created_at'])),

        _sectionTitle('Ghi chú'),

        Text(log['notes']?.toString() ?? 'Không có ghi chú'),

        if (log['activity_type'] == 'SPRAYING') ...[
          _sectionTitle('Thông tin thuốc BVTV'),
          if (detail.pesticideApplications.isEmpty)
            const Text('Nhật ký chưa có thông tin thuốc'),
          for (final application in detail.pesticideApplications) ...[
            _infoRow('Tên thuốc', application.productName),
            if (application.activeIngredient != null)
              _infoRow('Hoạt chất', application.activeIngredient),
            if (application.appliedDose != null)
              _infoRow(
                'Lượng sử dụng',
                '${application.appliedDose} ${application.doseUnit ?? ''}'
                    .trim(),
              ),
            _infoRow(
              'Thời gian cách ly',
              application.phiDays == null
                  ? 'Chưa biết'
                  : '${application.phiDays} ngày',
            ),
            if (application.sourceReference != null)
              _infoRow('Nguồn thông tin PHI', application.sourceReference),
            if (application.notes != null)
              _infoRow('Ghi chú sử dụng thuốc', application.notes),
          ],
        ],

        _sectionTitle('Ảnh minh chứng (${detail.photos.length})'),

        if (detail.photos.isEmpty) const Text('Nhật ký không có ảnh'),

        ...detail.photos.map((photo) => _photoCard(photo)),

        _sectionTitle('Vị trí GPS'),

        _locationCard(detail.location),

        _sectionTitle('Thông tin đồng bộ'),

        _infoRow('Server ID', log['server_id']),

        _infoRow('Local ID', log['local_id']),

        if (log['last_error'] != null)
          Text(
            log['last_error'].toString(),
            style: const TextStyle(color: Colors.red),
          ),
      ],
    );
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(
        title: const Text('Chi tiết nhật ký'),
        actions: [
          IconButton(onPressed: _refresh, icon: const Icon(Icons.refresh)),
        ],
      ),

      body: FutureBuilder<FarmingLogDetail?>(
        future: _detailFuture,
        builder: (context, snapshot) {
          if (snapshot.connectionState == ConnectionState.waiting) {
            return const Center(child: CircularProgressIndicator());
          }

          if (snapshot.hasError) {
            return Center(
              child: Text(
                'Không đọc được nhật ký: '
                '${snapshot.error}',
              ),
            );
          }

          final detail = snapshot.data;

          if (detail == null) {
            return const Center(child: Text('Không tìm thấy nhật ký'));
          }

          return _buildDetail(detail);
        },
      ),
    );
  }
}
