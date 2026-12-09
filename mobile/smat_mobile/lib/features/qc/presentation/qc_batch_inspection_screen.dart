import 'package:flutter/material.dart';

import '../../../core/network/api_client.dart';
import '../../harvest/models/harvest_batch_model.dart';
import '../../traceability/data/publication_repository.dart';
import '../../traceability/presentation/publication_screen.dart';
import '../data/qc_farming_log_repository.dart';
import '../data/qc_inspection_repository.dart';
import '../models/qc_inspection_model.dart';
import 'inspection_history.dart';
import 'qc_farming_log_detail_screen.dart';

class QcBatchListScreen extends StatefulWidget {
  final int organizationId;
  final int plotId;
  final String token;
  final QcInspectionRepository repository;
  final QcFarmingLogRepository logRepository;

  const QcBatchListScreen({
    super.key,
    required this.organizationId,
    required this.plotId,
    required this.token,
    required this.repository,
    required this.logRepository,
  });

  @override
  State<QcBatchListScreen> createState() => _QcBatchListScreenState();
}

class _QcBatchListScreenState extends State<QcBatchListScreen> {
  late Future<List<HarvestBatchModel>> _batches = _load();

  Future<List<HarvestBatchModel>> _load() => widget.repository.getBatches(
    organizationId: widget.organizationId,
    plotId: widget.plotId,
    token: widget.token,
  );

  void _refresh() => setState(() => _batches = _load());

  Future<void> _open(HarvestBatchModel batch) async {
    await Navigator.of(context).push<void>(
      MaterialPageRoute(
        builder: (_) => _QcBatchInspectionScreen(
          batch: batch,
          token: widget.token,
          repository: widget.repository,
          logRepository: widget.logRepository,
        ),
      ),
    );
    if (mounted) _refresh();
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(
      title: const Text('Kiểm định lô thu hoạch'),
      actions: [
        IconButton(onPressed: _refresh, icon: const Icon(Icons.refresh)),
      ],
    ),
    body: FutureBuilder<List<HarvestBatchModel>>(
      future: _batches,
      builder: (context, snapshot) {
        if (snapshot.connectionState != ConnectionState.done) {
          return const Center(child: CircularProgressIndicator());
        }
        if (snapshot.hasError) {
          return Center(child: Text(_errorMessage(snapshot.error)));
        }
        final batches = snapshot.data ?? [];
        if (batches.isEmpty) {
          return const Center(child: Text('Chưa có lô thu hoạch cần xem.'));
        }
        return ListView(
          children: [
            for (final batch in batches)
              ListTile(
                title: Text(batch.batchName),
                subtitle: Text(
                  '${batch.statusLabel} · ${batch.totalQuantityKg} kg',
                ),
                trailing: const Icon(Icons.chevron_right),
                onTap: () => _open(batch),
              ),
          ],
        );
      },
    ),
  );
}

class _QcBatchInspectionScreen extends StatefulWidget {
  final HarvestBatchModel batch;
  final String token;
  final QcInspectionRepository repository;
  final QcFarmingLogRepository logRepository;

  const _QcBatchInspectionScreen({
    required this.batch,
    required this.token,
    required this.repository,
    required this.logRepository,
  });

  @override
  State<_QcBatchInspectionScreen> createState() =>
      _QcBatchInspectionScreenState();
}

class _QcBatchInspectionScreenState extends State<_QcBatchInspectionScreen> {
  final _formKey = GlobalKey<FormState>();
  final _notes = TextEditingController();
  final _verified = <int>{};
  bool _confirmed = false;
  bool _saving = false;
  String? _decision;
  late Future<List<QcInspectionModel>> _history = _loadHistory();
  late Future<Map<String, dynamic>>? _review =
      widget.batch.status == 'SUBMITTED' ? _loadReview() : null;

  Future<List<QcInspectionModel>> _loadHistory() =>
      widget.repository.getHistory(widget.batch.id, widget.token);

  Future<Map<String, dynamic>> _loadReview() =>
      widget.repository.getReview(widget.batch.id, widget.token);

  @override
  void dispose() {
    _notes.dispose();
    super.dispose();
  }

  void _refresh() {
    setState(() {
      _verified.clear();
      _confirmed = false;
      _history = _loadHistory();
      if (_review != null) _review = _loadReview();
    });
  }

  Future<void> _submit(Map<String, dynamic> review) async {
    if (_saving || !_formKey.currentState!.validate()) return;
    final batch = review['batch'] as Map<String, dynamic>;

    setState(() => _saving = true);
    try {
      await widget.repository.inspect(
        batchId: widget.batch.id,
        token: widget.token,
        version: batch['version'] as int,
        evidenceToken: review['evidenceToken'] as String,
        decision: _decision!,
        notes: _notes.text.trim(),
        historyConfirmed: _confirmed,
        verifiedIds: _verified,
      );
      if (mounted) Navigator.of(context).pop();
    } catch (error) {
      if (mounted) {
        ScaffoldMessenger.of(context)
            .showSnackBar(SnackBar(content: Text(_errorMessage(error))));
      }
    } finally {
      if (mounted) setState(() => _saving = false);
    }
  }

  Future<void> _openPublication() async {
    await Navigator.of(context).push<void>(
      MaterialPageRoute(
        builder: (_) => PublicationScreen(
          batchId: widget.batch.id,
          batchVersion: widget.batch.version,
          batchStatus: widget.batch.status,
          token: widget.token,
          isQc: true,
          repository: PublicationRepository(client: widget.repository.api.client),
        ),
      ),
    );
    if (mounted) Navigator.of(context).pop();
  }

  void _openLog(int logId) {
    Navigator.of(context).push<void>(
      MaterialPageRoute(
        builder: (_) => QcFarmingLogDetailScreen(
          logId: logId,
          token: widget.token,
          repository: widget.logRepository,
        ),
      ),
    );
  }

  Widget _application(Map<String, dynamic> app) {
    final id = app['applicationId'] as int?;
    final source = app['sourceReference'] as String?;
    final days = app['phiDays'] as int?;
    final canVerify =
        id != null &&
        days != null &&
        app['plantingId'] != null &&
        (source?.trim().isNotEmpty ?? false);
    return CheckboxListTile(
      title: Text(
        app['productName'] as String? ?? 'Nhật ký phun chưa có thông tin thuốc',
      ),
      subtitle: Text(
        '${app['applicationDate']} · PHI: ${days == null ? 'Chưa biết' : '$days ngày'}'
        '\nCăn cứ: ${source ?? 'Chưa có'}',
      ),
      value: id != null && _verified.contains(id),
      onChanged: _saving || !canVerify
          ? null
          : (checked) {
              setState(() {
                if (checked == true) {
                  _verified.add(id);
                } else {
                  _verified.remove(id);
                }
              });
            },
    );
  }

  Widget _reviewForm(Map<String, dynamic> review) {
    final logs = (review['logs'] as List<dynamic>).cast<Map<String, dynamic>>();
    final applications = (review['applications'] as List<dynamic>)
        .cast<Map<String, dynamic>>();
    final batch = HarvestBatchModel.fromJson(
      review['batch'] as Map<String, dynamic>,
    );
    return Form(
      key: _formKey,
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Text(
            'Các lần thu hoạch',
            style: Theme.of(context).textTheme.titleMedium,
          ),
          for (final event in batch.events)
            ListTile(
              title: Text(event.harvestDate),
              subtitle: Text(
                '${event.quantityKg} kg · ${event.productFormLabel}',
              ),
            ),
          Text(
            'Nhật ký và minh chứng',
            style: Theme.of(context).textTheme.titleMedium,
          ),
          if (logs.isEmpty)
            const Text('Không có nhật ký trong hồ sơ hiện tại.'),
          for (final log in logs)
            ListTile(
              title: Text('${log['activity_type']} · ${log['activity_date']}'),
              subtitle: Text(log['notes']?.toString() ?? 'Xem ảnh và vị trí'),
              trailing: const Icon(Icons.chevron_right),
              onTap: () => _openLog(log['id'] as int),
            ),
          Text(
            'Đối chiếu căn cứ PHI',
            style: Theme.of(context).textTheme.titleMedium,
          ),
          if (applications.isEmpty)
            const Text('Hồ sơ hiện tại không ghi nhận phun thuốc.'),
          for (final app in applications) _application(app),
          CheckboxListTile(
            title: const Text('Đã đối chiếu tính đầy đủ của lịch sử canh tác'),
            value: _confirmed,
            onChanged: _saving
                ? null
                : (checked) => setState(() => _confirmed = checked ?? false),
          ),
          DropdownButtonFormField<String>(
            initialValue: _decision,
            decoration: const InputDecoration(
              labelText: 'Quyết định kiểm định',
            ),
            items: [
              for (final entry in QcInspectionModel.decisions.entries)
                DropdownMenuItem(value: entry.key, child: Text(entry.value)),
            ],
            onChanged: _saving
                ? null
                : (value) => setState(() => _decision = value),
            validator: (value) => value == null ? 'Chọn quyết định' : null,
          ),
          TextFormField(
            controller: _notes,
            enabled: !_saving,
            maxLength: 2000,
            decoration: const InputDecoration(labelText: 'Lý do và căn cứ'),
            validator: (value) =>
                (value ?? '').trim().isEmpty ? 'Nhập lý do kiểm định' : null,
          ),
          FilledButton(
            onPressed: _saving ? null : () => _submit(review),
            child: Text(_saving ? 'Đang lưu...' : 'Lưu quyết định'),
          ),
        ],
      ),
    );
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(
      title: Text(widget.batch.batchName),
      actions: [
        IconButton(
          onPressed: _saving ? null : _refresh,
          icon: const Icon(Icons.refresh),
        ),
      ],
    ),
    body: ListView(
      padding: const EdgeInsets.all(16),
      children: [
        if (_review != null)
          FutureBuilder<Map<String, dynamic>>(
            future: _review,
            builder: (context, snapshot) {
              if (snapshot.connectionState != ConnectionState.done) {
                return const LinearProgressIndicator();
              }
              if (snapshot.hasError) return Text(_errorMessage(snapshot.error));
              return _reviewForm(snapshot.data!);
            },
          ),
        if (const {
          'APPROVED',
          'PUBLISHED',
          'NEEDS_REVISION',
        }.contains(widget.batch.status))
          OutlinedButton.icon(
            onPressed: _saving ? null : _openPublication,
            icon: const Icon(Icons.qr_code),
            label: const Text('Hồ sơ truy xuất'),
          ),
        InspectionHistory(history: _history),
      ],
    ),
  );
}

String _errorMessage(Object? error) => switch (error) {
  ApiFailure(status: 400) => 'Thông tin kiểm định không hợp lệ.',
  ApiFailure(status: 401) => 'Phiên đăng nhập đã hết hạn.',
  ApiFailure(status: 403) => 'Bạn không được phân công kiểm định lô này.',
  ApiFailure(status: 409) => 'Hồ sơ đã thay đổi hoặc chưa đủ điều kiện duyệt. Hãy tải lại và kiểm tra PHI.',
  _ => 'Không thực hiện được yêu cầu. Kiểm tra kết nối và thử lại.',
};
