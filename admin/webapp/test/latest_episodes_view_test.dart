import 'dart:convert';

import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:material_ui/material_ui.dart';
import 'package:provider/provider.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:shikkanime_admin/core/network/http_client.dart';
import 'package:shikkanime_admin/l10n/app_localizations.dart';
import 'package:shikkanime_admin/repositories/episode_repository.dart';
import 'package:shikkanime_admin/viewmodels/latest_episodes_view_model.dart';
import 'package:shikkanime_admin/viewmodels/settings_view_model.dart';
import 'package:shikkanime_admin/views/episodes/episodes_view.dart';
import 'package:shikkanime_admin/views/episodes/widgets/bulk_release_date_dialog.dart';
import 'package:shikkanime_admin/views/episodes/widgets/release_row.dart';

Map<String, dynamic> _episodeJson({required String id, required int number}) =>
    {
      'id': id,
      'animeId': 'anime-1',
      'animeTitle': 'Frieren',
      'season': 1,
      'episodeType': 'EPISODE',
      'number': number,
      'releaseDateTime': '2026-01-04T18:00:00',
      'title': 'Episode $number',
      'releaseCount': 1,
      'localizationCount': 1,
    };

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  setUp(() {
    SharedPreferences.setMockInitialValues({});
  });

  Future<LatestEpisodesViewModel> pumpLatestEpisodesView(
    WidgetTester tester,
  ) async {
    tester.view.physicalSize = const Size(1280, 900);
    tester.view.devicePixelRatio = 1.0;
    addTearDown(tester.view.reset);

    final settings = SettingsViewModel();
    await settings.load();
    final httpClient = HttpClient(
      settings,
      client: MockClient((request) async {
        final body = jsonEncode({
          'data': [
            _episodeJson(id: 'ep-1', number: 1),
            _episodeJson(id: 'ep-2', number: 2),
          ],
          'page': 1,
          'size': 20,
          'totalPages': 1,
          'totalElements': 2,
        });
        return http.Response(body, 200);
      }),
      baseUrl: 'http://localhost:8081',
    );
    final viewModel = LatestEpisodesViewModel(EpisodeRepository(httpClient));

    await tester.pumpWidget(
      ChangeNotifierProvider<LatestEpisodesViewModel>.value(
        value: viewModel,
        child: const MaterialApp(
          localizationsDelegates: [
            ...GlobalMaterialLocalizations.delegates,
            ...AppLocalizations.localizationsDelegates,
          ],
          supportedLocales: AppLocalizations.supportedLocales,
          home: LatestEpisodesView(),
        ),
      ),
    );
    await tester.pumpAndSettle();
    return viewModel;
  }

  testWidgets(
    'renders row checkboxes and reveals AppBar actions and count when selected',
    (tester) async {
      await pumpLatestEpisodesView(tester);

      expect(find.byType(ReleaseRow), findsNWidgets(2));
      expect(find.text('Edit release dates'), findsNothing);
      expect(find.byTooltip('Clear selection'), findsNothing);

      final firstRowCheckbox = find.descendant(
        of: find.byType(ReleaseRow).first,
        matching: find.byType(Checkbox),
      );
      await tester.tap(firstRowCheckbox);
      await tester.pumpAndSettle();

      expect(find.text('Edit release dates'), findsOneWidget);
      expect(find.byTooltip('Clear selection'), findsOneWidget);
      expect(find.text('1 episode selected'), findsOneWidget);
    },
  );

  testWidgets(
    'select-all header checkbox selects and deselects all page rows',
    (tester) async {
      final viewModel = await pumpLatestEpisodesView(tester);

      // First Checkbox on screen is the select-all header checkbox.
      final selectAllCheckbox = find.byType(Checkbox).first;

      await tester.tap(selectAllCheckbox);
      await tester.pumpAndSettle();

      expect(viewModel.selectedCount, 2);
      expect(find.text('2 episodes selected'), findsOneWidget);

      await tester.tap(selectAllCheckbox);
      await tester.pumpAndSettle();

      expect(viewModel.selectedCount, 0);
      expect(find.text('Edit release dates'), findsNothing);
    },
  );

  testWidgets('clear button empties selection and hides AppBar actions', (
    tester,
  ) async {
    final viewModel = await pumpLatestEpisodesView(tester);

    await tester.tap(find.byType(Checkbox).first);
    await tester.pumpAndSettle();

    expect(viewModel.selectedCount, 2);
    expect(find.byTooltip('Clear selection'), findsOneWidget);

    await tester.tap(find.byTooltip('Clear selection'));
    await tester.pumpAndSettle();

    expect(viewModel.hasSelection, isFalse);
    expect(find.text('Edit release dates'), findsNothing);
    expect(find.byTooltip('Clear selection'), findsNothing);
  });

  testWidgets('clicking Edit release dates opens BulkReleaseDateDialog', (
    tester,
  ) async {
    await pumpLatestEpisodesView(tester);

    final firstRowCheckbox = find.descendant(
      of: find.byType(ReleaseRow).first,
      matching: find.byType(Checkbox),
    );
    await tester.tap(firstRowCheckbox);
    await tester.pumpAndSettle();

    await tester.tap(find.text('Edit release dates'));
    await tester.pumpAndSettle();

    expect(find.byType(BulkReleaseDateDialog), findsOneWidget);
    expect(find.text('Update release dates'), findsOneWidget);
  });
}
