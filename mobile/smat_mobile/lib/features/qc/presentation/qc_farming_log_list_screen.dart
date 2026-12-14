import '../../../core/network/network_message.dart';
import 'package:flutter/material.dart';

import '../data/qc_inspection_repository.dart';
import 'qc_batch_inspection_screen.dart';
import '../data/qc_farming_log_repository.dart';
import '../models/qc_farming_log_model.dart';

import 'qc_farming_log_detail_screen.dart';

class QcFarmingLogListScreen extends StatefulWidget {
  final int organizationId;
  final int plotId;
  final String plotName;

  final String token;

  final QcFarmingLogRepository repository;
  final QcInspectionRepository inspectionRepository;

  const QcFarmingLogListScreen({
    super.key,
    required this.organizationId,
    required this.plotId,
    required this.plotName,
    required this.token,
    required this.repository,
    required this.inspectionRepository,
  });

  @override
  State<QcFarmingLogListScreen> createState() => _QcFarmingLogListScreenState();
}

class _QcFarmingLogListScreenState extends State<QcFarmingLogListScreen> {
  late Future<List<QcFarmingLogModel>> _logsFuture;

  @override
  void initState() {
    super.initState();

    _logsFuture = _loadLogs();
  }

  Future<List<QcFarmingLogModel>> _loadLogs() {
    return widget.repository.getLogs(
      organizationId: widget.organizationId,
      plotId: widget.plotId,
      token: widget.token,
    );
  }

  void _refresh() {
    setState(() {
      _logsFuture = _loadLogs();
    });
  }

  void _openDetail(QcFarmingLogModel log) {
    Navigator.of(context).push(
      MaterialPageRoute(
        builder: (_) => QcFarmingLogDetailScreen(
          logId: log.id,
          token: widget.token,
          repository: widget.repository,
        ),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(
        title: Text(widget.plotName),

        actions: [
          IconButton(
            tooltip: 'Kiểm định lô thu hoạch',
            icon: const Icon(Icons.fact_check_outlined),
            onPressed: () => Navigator.of(context).push<void>(
              MaterialPageRoute(
                builder: (_) => QcBatchListScreen(
                  organizationId: widget.organizationId,
                  plotId: widget.plotId,
                  token: widget.token,
                  repository: widget.inspectionRepository,
                  logRepository: widget.repository,
                ),
              ),
            ),
          ),
          IconButton(onPressed: _refresh, icon: const Icon(Icons.refresh)),
        ],
      ),

      body: FutureBuilder<List<QcFarmingLogModel>>(
        future: _logsFuture,

        builder: (context, snapshot) {
          if (snapshot.connectionState == ConnectionState.waiting) {
            return const Center(child: CircularProgressIndicator());
          }

          if (snapshot.hasError) {
            return Center(
              child: Text(
                'Không tải được nhật ký: '
                '${networkMessage(snapshot.error)}',
              ),
            );
          }

          final logs = snapshot.data ?? [];

          if (logs.isEmpty) {
            return const Center(child: Text('Chưa có nhật ký canh tác'));
          }

          return ListView.builder(
            padding: const EdgeInsets.all(12),

            itemCount: logs.length,

            itemBuilder: (context, index) {
              final log = logs[index];

              return Card(
                child: ListTile(
                  leading: const Icon(Icons.agriculture),

                  title: Text(log.activityType),

                  subtitle: Text(
                    '${log.activityDate}\n'
                    'Farmer #${log.farmerUserId}\n'
                    '${log.photoCount} ảnh - '
                    '${log.hasLocation ? "Có GPS" : "Chưa có GPS"}',
                  ),

                  isThreeLine: true,

                  trailing: const Icon(Icons.chevron_right),

                  onTap: () => _openDetail(log),
                ),
              );
            },
          );
        },
      ),
    );
  }
}
