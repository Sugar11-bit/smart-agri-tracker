import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:smat_mobile/features/traceability/data/publication_repository.dart';
import 'package:smat_mobile/features/traceability/presentation/publication_screen.dart';

void main() {
  for (final status in ['NEEDS_REVISION', 'APPROVED']) {
    testWidgets('Revoked publication with batch status $status', (
      tester,
    ) async {
      final repository = PublicationRepository(
        client: MockClient((request) async {
          expect(request.method, 'GET');
          return http.Response(
            '{"batchId":1,"publicationVersion":1,"batchVersion":7,'
            '"status":"REVOKED","traceUrl":"https://example.test/trace/demo"}',
            200,
          );
        }),
      );
      await tester.pumpWidget(
        MaterialApp(
          home: PublicationScreen(
            batchId: 1,
            batchVersion: 7,
            batchStatus: status,
            token: 'test',
            isQc: true,
            repository: repository,
          ),
        ),
      );
      await tester.pumpAndSettle();
      expect(
        find.text('Công bố lại hồ sơ'),
        status == 'APPROVED' ? findsOneWidget : findsNothing,
      );
    });
  }
}
