import '../../pesticide/models/pesticide_application_model.dart';
import '../../plots/data/plot_cache.dart';

class FarmingLogDetail {
  final Map<String, Object?> log;

  final List<Map<String, Object?>> photos;

  final Map<String, Object?>? location;

  final List<PesticideApplicationModel> pesticideApplications;

  const FarmingLogDetail({
    required this.log,
    required this.photos,
    required this.location,
    required this.pesticideApplications,
  });

  bool get fullySynced {
    final logSynced = log['sync_status'] == 'SYNCED';

    final photosSynced = photos.every(
      (photo) => photo['sync_status'] == 'SYNCED',
    );

    final locationSynced =
        location == null || location!['sync_status'] == 'SYNCED';

    return logSynced && photosSynced && locationSynced;
  }
}

class FarmingLogDetailRepository {
  final PlotCache cache;

  FarmingLogDetailRepository(this.cache);

  Future<FarmingLogDetail?> getDetail({
    required int userId,
    required String localId,
  }) async {
    final db = await cache.database;

    return db.transaction<FarmingLogDetail?>((txn) async {
      final logs = await txn.query(
        'farming_logs',
        where: 'user_id = ? AND local_id = ?',
        whereArgs: [userId, localId],
        limit: 1,
      );

      if (logs.isEmpty) {
        return null;
      }

      final photos = await txn.query(
        'farming_log_photos',
        where: '''
            user_id = ?
            AND farming_log_local_id = ?
          ''',
        whereArgs: [userId, localId],
        orderBy: 'created_at ASC',
      );

      final locations = await txn.query(
        'farming_log_locations',
        where: '''
            user_id = ?
            AND farming_log_local_id = ?
          ''',
        whereArgs: [userId, localId],
        limit: 1,
      );

      final pesticides = await txn.query(
        'farming_log_pesticide_applications',
        where: 'user_id = ? AND farming_log_local_id = ?',
        whereArgs: [userId, localId],
        orderBy: 'local_application_id ASC',
      );

      return FarmingLogDetail(
        log: logs.first,
        photos: photos,
        pesticideApplications: pesticides
            .map(PesticideApplicationModel.fromDatabase)
            .toList(),
        location: locations.isEmpty ? null : locations.first,
      );
    });
  }
}
