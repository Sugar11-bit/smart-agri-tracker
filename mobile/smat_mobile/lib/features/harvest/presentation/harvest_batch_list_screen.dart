import '../../../core/network/network_message.dart';
import 'package:flutter/material.dart';

import '../data/harvest_batch_repository.dart';
import '../models/harvest_batch_model.dart';

import 'harvest_batch_form_screen.dart';
import 'harvest_batch_detail_screen.dart';

class HarvestBatchListScreen extends StatefulWidget {
  final int productionCycleId;
  final String token;

  final HarvestBatchRepository repository;

  const HarvestBatchListScreen({
    super.key,
    required this.productionCycleId,
    required this.token,
    required this.repository,
  });

  @override
  State<HarvestBatchListScreen> createState() => _HarvestBatchListScreenState();
}

class _HarvestBatchListScreenState extends State<HarvestBatchListScreen> {
  late Future<List<HarvestBatchModel>> _future;

  @override
  void initState() {
    super.initState();

    _future = _load();
  }

  Future<List<HarvestBatchModel>> _load() {
    return widget.repository.getBatches(
      token: widget.token,

      productionCycleId: widget.productionCycleId,
    );
  }

  void _refresh() {
    setState(() {
      _future = _load();
    });
  }

  Future<void> _openDetail(int batchId) async {
    await Navigator.of(context).push(
      MaterialPageRoute(
        builder: (_) => HarvestBatchDetailScreen(
          batchId: batchId,

          token: widget.token,

          repository: widget.repository,
        ),
      ),
    );

    if (!mounted) return;

    _refresh();
  }

  Future<void> _createBatch() async {
    final created = await Navigator.of(context).push<HarvestBatchModel>(
      MaterialPageRoute(
        builder: (_) => HarvestBatchFormScreen(
          productionCycleId: widget.productionCycleId,

          token: widget.token,

          repository: widget.repository,
        ),
      ),
    );

    if (!mounted) return;

    _refresh();

    if (created != null) {
      await _openDetail(created.id);
    }
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(
        title: const Text('Lô thu hoạch'),

        actions: [
          IconButton(onPressed: _refresh, icon: const Icon(Icons.refresh)),
        ],
      ),

      floatingActionButton: FloatingActionButton.extended(
        onPressed: _createBatch,

        icon: const Icon(Icons.add),

        label: const Text('Tạo lô'),
      ),

      body: FutureBuilder<List<HarvestBatchModel>>(
        future: _future,

        builder: (context, snapshot) {
          if (snapshot.connectionState == ConnectionState.waiting) {
            return const Center(child: CircularProgressIndicator());
          }

          if (snapshot.hasError) {
            return Center(child: Text(networkMessage(snapshot.error)));
          }

          final batches = snapshot.data ?? [];

          if (batches.isEmpty) {
            return const Center(child: Text('Chưa có lô thu hoạch'));
          }

          return ListView.builder(
            padding: const EdgeInsets.fromLTRB(12, 12, 12, 90),

            itemCount: batches.length,

            itemBuilder: (context, index) {
              final batch = batches[index];

              return Card(
                child: ListTile(
                  leading: const Icon(Icons.inventory_2, size: 32),

                  title: Text(batch.batchName),

                  subtitle: Text(
                    '${batch.totalQuantityKg} kg\n'
                    '${batch.events.length} lần thu hoạch\n'
                    '${batch.statusLabel}',
                  ),

                  trailing: const Icon(Icons.chevron_right),

                  onTap: () => _openDetail(batch.id),
                ),
              );
            },
          );
        },
      ),
    );
  }
}
