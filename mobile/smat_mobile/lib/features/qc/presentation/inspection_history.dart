import 'package:flutter/material.dart';

import '../models/qc_inspection_model.dart';

class InspectionHistory extends StatelessWidget {
  final Future<List<QcInspectionModel>> history;

  const InspectionHistory({super.key, required this.history});

  @override
  Widget build(BuildContext context) => FutureBuilder<List<QcInspectionModel>>(
    future: history,
    builder: (context, snapshot) {
      if (snapshot.connectionState != ConnectionState.done) {
        return const LinearProgressIndicator();
      }
      if (snapshot.hasError) {
        return const Text('Không tải được lịch sử kiểm định.');
      }
      final records = snapshot.data ?? [];
      return Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            'Lịch sử kiểm định',
            style: Theme.of(context).textTheme.titleMedium,
          ),
          if (records.isEmpty) const Text('Chưa có quyết định kiểm định.'),
          for (final record in records)
            ListTile(
              contentPadding: EdgeInsets.zero,
              title: Text(
                QcInspectionModel.decisions[record.decision] ?? record.decision,
              ),
              subtitle: Text(
                '${record.phiLabel}\n${record.notes}\n${record.inspectedAt}',
              ),
            ),
        ],
      );
    },
  );
}
