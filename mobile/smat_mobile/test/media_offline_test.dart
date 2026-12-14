import 'dart:io';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:smat_mobile/features/harvest/data/harvest_event_repository.dart';
import 'package:smat_mobile/features/harvest/presentation/harvest_event_list_screen.dart';
import 'package:smat_mobile/features/farming_logs/data/farming_log_media_remote_repository.dart';
import 'package:smat_mobile/features/farming_logs/data/farming_log_media_local_repository.dart';
import 'package:smat_mobile/features/farming_logs/service/farming_log_media_sync_service.dart';
import 'package:smat_mobile/features/plots/data/plot_cache.dart';

class TestQueue extends FarmingLogMediaLocalRepository {
  final String path;
  TestQueue(this.path) : super(PlotCache());
  String photo = 'PENDING';
  String gps = 'PENDING';
  @override
  Future<void> recoverInterruptedSync(int userId) async {}
  @override
  Future<List<Map<String, Object?>>> pendingPhotos(int userId) async => [
    if (photo == 'PENDING')
      {'local_photo_id': 'photo', 'local_path': path, 'server_id': 7},
  ];
  @override
  Future<List<Map<String, Object?>>> pendingLocations(int userId) async => [
    if (gps == 'PENDING')
      {
        'farming_log_local_id': 'log',
        'server_id': 7,
        'latitude': 10.0,
        'longitude': 106.0,
        'accuracy_meters': 2.0,
        'captured_at': '2026-01-01T00:00:00Z',
      },
  ];
  @override
  Future<int> setPhotoStatus({
    required int userId,
    required String photoId,
    required String from,
    required String to,
    int? serverPhotoId,
    String? error,
  }) async {
    expect(photo, from);
    photo = to;
    return 1;
  }

  @override
  Future<int> setLocationStatus({
    required int userId,
    required String logLocalId,
    required String from,
    required String to,
    String? error,
  }) async {
    expect(gps, from);
    gps = to;
    return 1;
  }
}

void main() {
  testWidgets('Harvest shows recovery guidance when offline and retries', (
    tester,
  ) async {
    var online = false;
    final repo = HarvestEventRepository(
      client: MockClient((request) async {
        if (!online) {
          throw http.ClientException('Failed host lookup', request.url);
        }
        return http.Response('[]', 200);
      }),
    );
    await tester.pumpWidget(
      MaterialApp(
        home: HarvestEventListScreen(
          productionCycleId: 2,
          token: 'test',
          repository: repo,
        ),
      ),
    );
    await tester.pumpAndSettle();
    expect(find.textContaining('Hãy kiểm tra mạng'), findsOneWidget);
    expect(find.textContaining('Failed host lookup'), findsNothing);
    online = true;
    await tester.tap(find.byIcon(Icons.refresh));
    await tester.pumpAndSettle();
    expect(find.text('Chưa có lần thu hoạch'), findsOneWidget);
  });
  test(
    'A temporary photo failure leaves it queued while GPS is acknowledged',
    () async {
      final dir = await Directory.systemTemp.createTemp('smat-media-');
      addTearDown(() => dir.delete(recursive: true));
      final file = await File('${dir.path}/photo.jpg')
          .writeAsBytes([255, 216, 255, 217]);
      final queue = TestQueue(file.path);
      var uploads = 0;
      var locations = 0;
      final client = MockClient((request) async {
        expect(request.headers['Authorization'], 'Bearer test');
        if (request.method == 'POST') {
          expect(request.url.path, '/api/v1/me/farming-logs/7/photos');
          uploads++;
          return uploads == 1
              ? http.Response('', 503)
              : http.Response(
                  '{"id":1,"farmingLogId":7,"clientPhotoId":"photo"}',
                  201,
                );
        }
        expect(request.method, 'PUT');
        expect(request.url.path, '/api/v1/me/farming-logs/7/location');
        locations++;
        return http.Response(
          '{"farmingLogId":7,"latitude":10,"longitude":106,"accuracyMeters":2,"capturedAt":"2026-01-01T00:00:00Z"}',
          201,
        );
      });
      final service = FarmingLogMediaSyncService(
        local: queue,
        remote: FarmingLogMediaRemoteRepository(client: client),
      );
      final first = await service.sync(userId: 1, token: 'test');
      expect(first.retryNeeded, isTrue);
      expect(first.photoError, contains('503'));
      expect(queue.photo, 'PENDING');
      expect(queue.gps, 'SYNCED');
      final other = await service.sync(
        userId: 1,
        token: 'test',
        onlyPhotoId: 'other',
      );
      expect(other.photosSynced, 0);
      expect(uploads, 1);
      final retry = await service.sync(
        userId: 1,
        token: 'test',
        onlyPhotoId: 'photo',
      );
      expect(retry.photosSynced, 1);
      expect(queue.photo, 'SYNCED');
      expect(locations, 1);
    },
  );
}
