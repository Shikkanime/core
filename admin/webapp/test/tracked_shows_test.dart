import 'dart:convert';

import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:material_ui/material_ui.dart';
import 'package:provider/provider.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:shikkanime_admin/core/network/api_result.dart';
import 'package:shikkanime_admin/core/network/http_client.dart';
import 'package:shikkanime_admin/l10n/app_localizations.dart';
import 'package:shikkanime_admin/models/enums/platform.dart';
import 'package:shikkanime_admin/models/tracked_show/tracked_show_model.dart';
import 'package:shikkanime_admin/repositories/tracked_show_repository.dart';
import 'package:shikkanime_admin/viewmodels/settings_view_model.dart';
import 'package:shikkanime_admin/viewmodels/tracked_show_list_view_model.dart';
import 'package:shikkanime_admin/views/tracked_shows/tracked_shows_view.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  Map<String, dynamic> showJson({
    String id = 's1',
    String platformId = '0FHCA8284A4JP1BGB6EZM1UHXM',
    String? label = 'Frieren',
    bool enabled = true,
    String? animeId,
    String? animeTitle,
    String? lastDetectedAt,
  }) => {
    'id': id,
    'platform': 'PRIME_VIDEO',
    'platformId': platformId,
    'label': label,
    'enabled': enabled,
    'animeId': animeId,
    'animeTitle': animeTitle,
    'lastDetectedAt': lastDetectedAt,
    'createdAt': '2026-01-01T10:00:00',
    'updatedAt': '2026-01-01T10:00:00',
  };

  Future<TrackedShowListViewModel> createViewModel(
    MockClient client,
  ) async {
    SharedPreferences.setMockInitialValues({});
    final settings = SettingsViewModel();
    await settings.load();
    final httpClient = HttpClient(
      settings,
      client: client,
      baseUrl: 'http://test',
    );
    return TrackedShowListViewModel(TrackedShowRepository(httpClient));
  }

  test('TrackedShowModel parses JSON', () {
    final model = TrackedShowModel.fromJson(
      showJson(
        animeId: 'a1',
        animeTitle: 'Frieren',
        lastDetectedAt: '2026-01-02T12:00:00',
      ),
    );

    expect(model.id, 's1');
    expect(model.platform, Platform.PRIME_VIDEO);
    expect(model.platformId, '0FHCA8284A4JP1BGB6EZM1UHXM');
    expect(model.animeId, 'a1');
    expect(model.animeTitle, 'Frieren');
    expect(model.enabled, isTrue);
  });

  test('create, toggle and delete mutate state through repository', () async {
    final stored = <Map<String, dynamic>>[showJson()];
    final viewModel = await createViewModel(
      MockClient((request) async {
        if (request.method == 'GET' && request.url.path == '/v1/tracked-shows') {
          return http.Response(
            jsonEncode({
              'data': stored,
              'page': 1,
              'size': 20,
              'totalPages': 1,
              'totalElements': stored.length,
            }),
            200,
          );
        }
        if (request.method == 'POST' && request.url.path == '/v1/tracked-shows') {
          final body = jsonDecode(request.body) as Map<String, dynamic>;
          final created = showJson(
            id: 's2',
            platformId: body['platformId'] as String,
            label: body['label'] as String?,
            enabled: body['enabled'] as bool,
          );
          stored.add(created);
          return http.Response(jsonEncode(created), 201);
        }
        if (request.method == 'PATCH' &&
            request.url.path == '/v1/tracked-shows/s1') {
          final body = jsonDecode(request.body) as Map<String, dynamic>;
          final updated = showJson(
            id: 's1',
            label: body['label'] as String?,
            enabled: body['enabled'] as bool,
          );
          stored[0] = updated;
          return http.Response(jsonEncode(updated), 200);
        }
        if (request.method == 'POST' &&
            request.url.path == '/v1/tracked-shows/s2/delete') {
          stored.removeWhere((row) => row['id'] == 's2');
          return http.Response('', 204);
        }
        return http.Response('Not found', 404);
      }),
    );

    await viewModel.load();
    expect(viewModel.shows.length, 1);

    final createResult = await viewModel.createShow(
      platform: Platform.PRIME_VIDEO,
      platformId: '0MNO6WKB8I3016041RSOV5NKH4',
      label: 'Dandadan',
    );
    expect(createResult, isA<ApiSuccess<TrackedShowModel>>());
    expect(viewModel.shows.length, 2);

    final toggleResult = await viewModel.toggleEnabled(viewModel.shows.first);
    expect(toggleResult, isA<ApiSuccess<TrackedShowModel>>());
    expect(viewModel.shows.first.enabled, isFalse);

    final deleteResult = await viewModel.deleteShow(viewModel.shows.last);
    expect(deleteResult, isA<ApiSuccess<void>>());
    expect(viewModel.shows.length, 1);
  });

  testWidgets('adds a tracked show from the dialog and displays it', (
    tester,
  ) async {
    final stored = <Map<String, dynamic>>[];
    final viewModel = await createViewModel(
      MockClient((request) async {
        if (request.method == 'GET' && request.url.path == '/v1/tracked-shows') {
          return http.Response(
            jsonEncode({
              'data': stored,
              'page': 1,
              'size': 20,
              'totalPages': stored.isEmpty ? 0 : 1,
              'totalElements': stored.length,
            }),
            200,
          );
        }
        if (request.method == 'POST' && request.url.path == '/v1/tracked-shows') {
          final body = jsonDecode(request.body) as Map<String, dynamic>;
          final created = showJson(
            id: 's1',
            platformId: '0FHCA8284A4JP1BGB6EZM1UHXM',
            label: body['label'] as String?,
            enabled: body['enabled'] as bool,
          );
          stored.add(created);
          return http.Response(jsonEncode(created), 201);
        }
        return http.Response('', 204);
      }),
    );

    await tester.pumpWidget(
      ChangeNotifierProvider.value(
        value: viewModel,
        child: const MaterialApp(
          localizationsDelegates: [
            ...GlobalMaterialLocalizations.delegates,
            ...AppLocalizations.localizationsDelegates,
          ],
          supportedLocales: AppLocalizations.supportedLocales,
          home: TrackedShowsView(),
        ),
      ),
    );
    await tester.pumpAndSettle();

    expect(find.text('No tracked show configured'), findsOneWidget);

    await tester.tap(find.text('Add show'));
    await tester.pumpAndSettle();

    await tester.enterText(
      find.byType(TextFormField).at(0),
      'https://www.primevideo.com/-/fr/detail/0FHCA8284A4JP1BGB6EZM1UHXM',
    );
    await tester.enterText(find.byType(TextFormField).at(1), 'Frieren');
    await tester.tap(find.text('Save'));
    await tester.pumpAndSettle();

    expect(find.text('Frieren'), findsOneWidget);
    expect(find.text('Tracked show added'), findsOneWidget);
  });

  testWidgets('displays conflict message when show is already tracked', (
    tester,
  ) async {
    final viewModel = await createViewModel(
      MockClient((request) async {
        if (request.method == 'GET') {
          return http.Response(
            jsonEncode({
              'data': [showJson()],
              'page': 1,
              'size': 20,
              'totalPages': 1,
              'totalElements': 1,
            }),
            200,
          );
        }
        return http.Response('{"message":"This show is already tracked"}', 409);
      }),
    );

    await tester.pumpWidget(
      ChangeNotifierProvider.value(
        value: viewModel,
        child: const MaterialApp(
          localizationsDelegates: [
            ...GlobalMaterialLocalizations.delegates,
            ...AppLocalizations.localizationsDelegates,
          ],
          supportedLocales: AppLocalizations.supportedLocales,
          home: TrackedShowsView(),
        ),
      ),
    );
    await tester.pumpAndSettle();

    await tester.tap(find.text('Add show'));
    await tester.pumpAndSettle();
    await tester.enterText(
      find.byType(TextFormField).at(0),
      '0FHCA8284A4JP1BGB6EZM1UHXM',
    );
    await tester.tap(find.text('Save'));
    await tester.pumpAndSettle();

    expect(find.text('This show is already tracked'), findsOneWidget);
  });
}
