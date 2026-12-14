import '../../../core/network/network_message.dart';
import 'package:flutter/material.dart';

import '../../qc/models/qc_inspection_model.dart';
import '../../traceability/data/publication_repository.dart';
import '../../traceability/presentation/publication_screen.dart';
import '../../qc/presentation/inspection_history.dart';
import '../data/harvest_batch_repository.dart';
import '../models/harvest_batch_model.dart';
import 'harvest_batch_form_screen.dart';

class HarvestBatchDetailScreen extends StatefulWidget {
  final int batchId;
  final String token;

  final HarvestBatchRepository repository;

  const HarvestBatchDetailScreen({
    super.key,
    required this.batchId,
    required this.token,
    required this.repository,
  });

  @override
  State<HarvestBatchDetailScreen> createState() =>
      _HarvestBatchDetailScreenState();
}

class _HarvestBatchDetailScreenState extends State<HarvestBatchDetailScreen> {
  late Future<HarvestBatchModel> _future;
  Future<List<QcInspectionModel>>? _history;

  Future<List<QcInspectionModel>> _loadHistory() => widget.repository
      .getInspectionHistory(token: widget.token, batchId: widget.batchId);

  bool _submitting = false;

  @override
  void initState() {
    super.initState();

    _future = _load();
  }

  Future<HarvestBatchModel> _load() {
    return widget.repository.getDetail(
      token: widget.token,
      batchId: widget.batchId,
    );
  }

  void _refresh() {
    setState(() {
      _future = _load();
      _history = null;
    });
  }

  Future<void> _openPublication(HarvestBatchModel batch) async {
    await Navigator.of(context).push<void>(
      MaterialPageRoute(
        builder: (_) => PublicationScreen(
          batchId: batch.id,
          batchVersion: batch.version,
          batchStatus: batch.status,
          token: widget.token,
          isQc: false,
          repository: PublicationRepository(client: widget.repository.client),
        ),
      ),
    );
    if (mounted) _refresh();
  }

  Future<void> _edit(HarvestBatchModel batch) async {
    await Navigator.of(context).push(
      MaterialPageRoute(
        builder: (_) => HarvestBatchFormScreen(
          productionCycleId: batch.productionCycleId,

          token: widget.token,

          repository: widget.repository,

          existingBatch: batch,
        ),
      ),
    );

    if (!mounted) return;

    _refresh();
  }

  Future<void> _submit(HarvestBatchModel batch) async {
    if (_submitting) return;

    final confirmed = await showDialog<bool>(
      context: context,

      builder: (context) => AlertDialog(
        title: const Text('Gửi kiểm định?'),

        content: Text(
          'Lô có ${batch.events.length} lần thu hoạch, '
          'tổng ${batch.totalQuantityKg} kg. '
          'Sau khi gửi, bạn không thể chỉnh sửa '
          'thành phần lô.',
        ),

        actions: [
          TextButton(
            onPressed: () => Navigator.pop(context, false),

            child: const Text('Hủy'),
          ),

          FilledButton(
            onPressed: () => Navigator.pop(context, true),

            child: const Text('Gửi kiểm định'),
          ),
        ],
      ),
    );

    if (!mounted || confirmed != true || _submitting) return;

    setState(() {
      _submitting = true;
    });

    try {
      final updated = await widget.repository.submit(
        token: widget.token,

        batchId: batch.id,

        version: batch.version,
      );

      if (!mounted) return;

      setState(() {
        _future = Future.value(updated);
      });

      ScaffoldMessenger.of(context)
          .showSnackBar(const SnackBar(content: Text('Đã gửi QC kiểm định')));
    } catch (error) {
      if (!mounted) return;

      ScaffoldMessenger.of(context)
          .showSnackBar(SnackBar(content: Text(networkMessage(error))));
    } finally {
      if (mounted) {
        setState(() {
          _submitting = false;
        });
      }
    }
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(
        title: const Text('Chi tiết lô'),

        actions: [
          IconButton(
            onPressed: _submitting ? null : _refresh,
            icon: const Icon(Icons.refresh),
          ),
        ],
      ),

      body: FutureBuilder<HarvestBatchModel>(
        future: _future,

        builder: (context, snapshot) {
          if (snapshot.connectionState == ConnectionState.waiting) {
            return const Center(child: CircularProgressIndicator());
          }

          if (snapshot.hasError) {
            return Center(child: Text(networkMessage(snapshot.error)));
          }

          final batch = snapshot.data!;

          return ListView(
            padding: const EdgeInsets.all(16),

            children: [
              Text(
                batch.batchName,

                style: const TextStyle(
                  fontSize: 24,
                  fontWeight: FontWeight.bold,
                ),
              ),

              Text('Mã lô: ${batch.batchCode}'),

              const SizedBox(height: 12),

              Chip(label: Text(batch.statusLabel)),

              const SizedBox(height: 20),

              const Text('Tổng sản lượng'),

              Text(
                '${batch.totalQuantityKg} kg',

                style: const TextStyle(
                  fontSize: 32,
                  fontWeight: FontWeight.bold,
                ),
              ),

              const Divider(),

              const Text('Các lần thu hoạch', style: TextStyle(fontSize: 20)),

              ...batch.events.map(
                (event) => Card(
                  child: ListTile(
                    leading: const Icon(Icons.agriculture),

                    title: Text('${event.quantityKg} kg'),

                    subtitle: Text(
                      '${event.harvestDate} · '
                      '${event.productFormLabel}',
                    ),
                  ),
                ),
              ),

              const SizedBox(height: 24),

              if (batch.canSubmit)
                FilledButton(
                  onPressed: _submitting ? null : () => _submit(batch),

                  child: Text(_submitting ? 'Đang gửi...' : 'Gửi QC kiểm định'),
                ),

              if (batch.canEdit)
                OutlinedButton(
                  onPressed: _submitting ? null : () => _edit(batch),

                  child: const Text('Chỉnh sửa lô'),
                ),

              if (batch.status == 'SUBMITTED')
                const Text('Lô đã gửi và đang chờ QC kiểm định.'),

              const Divider(),
              if (const {'PUBLISHED', 'NEEDS_REVISION'}.contains(batch.status))
                OutlinedButton.icon(
                  onPressed: () => _openPublication(batch),
                  icon: const Icon(Icons.qr_code),
                  label: const Text('Hồ sơ truy xuất'),
                ),
              InspectionHistory(history: _history ??= _loadHistory()),
            ],
          );
        },
      ),
    );
  }
}
