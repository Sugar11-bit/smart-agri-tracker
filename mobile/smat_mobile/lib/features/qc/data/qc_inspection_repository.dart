import '../../../core/network/api_client.dart';
import '../../harvest/models/harvest_batch_model.dart';
import '../models/qc_inspection_model.dart';

class QcInspectionRepository {
  final ApiClient api;

  const QcInspectionRepository(this.api);

  static const _path = '/api/v1/qc/harvest-batches';

  Future<List<HarvestBatchModel>> getBatches({
    required int organizationId,
    required int plotId,
    required String token,
  }) async {
    final rows = await api.request(
      '$_path?organizationId=$organizationId&plotId=$plotId',
      token: token,
    ) as List<dynamic>;
    return rows
        .map((row) => HarvestBatchModel.fromJson(row as Map<String, dynamic>))
        .toList();
  }

  Future<Map<String, dynamic>> getReview(int batchId, String token) async =>
      await api.request('$_path/$batchId/review', token: token)
          as Map<String, dynamic>;

  Future<List<QcInspectionModel>> getHistory(int batchId, String token) async {
    final rows = await api.request(
      '$_path/$batchId/inspections',
      token: token,
    ) as List<dynamic>;
    return rows
        .map((row) => QcInspectionModel.fromJson(row as Map<String, dynamic>))
        .toList();
  }

  Future<void> inspect({
    required int batchId,
    required String token,
    required int version,
    required String evidenceToken,
    required String decision,
    required String notes,
    required bool historyConfirmed,
    required Set<int> verifiedIds,
  }) async {
    await api.request(
      '$_path/$batchId/inspections',
      token: token,
      body: {
        'version': version,
        'evidenceToken': evidenceToken,
        'decision': decision,
        'notes': notes,
        'historyConfirmed': historyConfirmed,
        'verifiedApplicationIds': verifiedIds.toList(),
      },
    );
  }
}
